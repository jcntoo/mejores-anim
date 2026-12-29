package dev.craftboy;

import com.mojang.serialization.Codec;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class CraftBoyMod implements ModInitializer {
	public static final String ID = "craftboy";
	/** Nombre de la ROM del cartucho que hay dentro de la consola. */
	public static DataComponentType<String> ROM;
	public static Item CONSOLE, CARTRIDGE;

	@Override
	public void onInitialize() {
		ROM = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Identifier.fromNamespaceAndPath(ID, "rom"),
				DataComponentType.<String>builder().persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8).build());

		ResourceKey<Item> consoleKey = key("craftboy_devace");
		CONSOLE = Registry.register(BuiltInRegistries.ITEM, consoleKey.identifier(),
				new CraftBoyItem(new Item.Properties().setId(consoleKey).stacksTo(1)));
		ResourceKey<Item> cartridgeKey = key("cartridge");
		CARTRIDGE = Registry.register(BuiltInRegistries.ITEM, cartridgeKey.identifier(),
				new CraftBoyItem(new Item.Properties().setId(cartridgeKey).stacksTo(1)));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
			entries.accept(CONSOLE);
			entries.accept(CARTRIDGE);
		});

		ServerTickEvents.END_SERVER_TICK.register(server ->
				server.getPlayerList().getPlayers().forEach(CraftBoyMod::keepOutOfOffhand));

		PayloadTypeRegistry.serverboundPlay().register(CartridgeAction.TYPE, CartridgeAction.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(CartridgeAction.TYPE,
				(payload, context) -> handle(context.player(), payload));
	}

	private static ResourceKey<Item> key(String name) {
		return ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(ID, name));
	}

	private static void handle(Player player, CartridgeAction packet) {
		ItemStack main = player.getMainHandItem();
		ItemStack off = player.getOffhandItem();
		switch (packet.action()) {
			case CartridgeAction.WRITE -> {
				if (main.getItem() == CARTRIDGE && !packet.rom().isBlank() && packet.rom().length() <= 200) {
					main.set(DataComponents.CUSTOM_NAME, Component.literal(packet.rom()));
				}
			}
			case CartridgeAction.INSERT -> {
				if (main.getItem() != CONSOLE || off.getItem() != CARTRIDGE) return;
				Component name = off.get(DataComponents.CUSTOM_NAME);
				if (name == null) return;
				String previous = main.get(ROM);
				main.set(ROM, name.getString());
				player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
				if (previous != null) store(player, cartridge(previous));
			}
			case CartridgeAction.EJECT -> {
				String rom = main.getItem() == CONSOLE ? main.get(ROM) : null;
				if (rom == null) return;
				main.remove(ROM);
				store(player, cartridge(rom));
			}
			default -> { }
		}
	}

	/** Al hueco libre más cercano: primero la barra, desde la casilla en uso, y después el resto. */
	private static void store(Player player, ItemStack stack) {
		Inventory inventory = player.getInventory();
		int selected = inventory.getSelectedSlot();
		for (int distance = 1; distance < 9; distance++) {
			for (int slot : new int[] {selected + distance, selected - distance}) {
				if (slot >= 0 && slot < 9 && inventory.getItem(slot).isEmpty()) {
					inventory.setItem(slot, stack);
					return;
				}
			}
		}
		for (int slot = 9; slot < 36; slot++) {
			if (inventory.getItem(slot).isEmpty()) {
				inventory.setItem(slot, stack);
				return;
			}
		}
		player.drop(stack, false); // inventario lleno: cae al suelo
	}

	/** La consola no puede estar en la mano secundaria: se devuelve enseguida. */
	private static void keepOutOfOffhand(Player player) {
		ItemStack off = player.getOffhandItem();
		if (off.getItem() != CONSOLE) return;
		ItemStack console = off.copy();
		player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
		if (player.getMainHandItem().isEmpty()) player.setItemInHand(InteractionHand.MAIN_HAND, console);
		else store(player, console);
	}

	private static ItemStack cartridge(String rom) {
		ItemStack stack = new ItemStack(CARTRIDGE);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(rom));
		return stack;
	}
}
