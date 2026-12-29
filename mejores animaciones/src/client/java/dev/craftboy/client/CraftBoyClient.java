package dev.craftboy.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.craftboy.CraftBoyItem;
import dev.craftboy.CraftBoyMod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public class CraftBoyClient implements ClientModInitializer {
	// El índice de cada tecla es su bit de libretro; los huecos (Y, X) no existen en la consola.
	static final KeyMapping[] BUTTONS = new KeyMapping[12];
	static KeyMapping save, load, power, exit;

	/** Las teclas de la consola solo cuentan en modo enfoque, así no chocan con las del juego. */
	private static final KeyMappingContext FOCUSED = new KeyMappingContext() {
		@Override
		public boolean isActive(Minecraft client) {
			return Console.focused;
		}

		@Override
		public boolean conflicts(KeyMappingContext other) {
			return this == other;
		}
	};

	@Override
	public void onInitializeClient() {
		Folders.create();
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(CraftBoyMod.ID, "controls"));
		BUTTONS[0] = key("b", InputConstants.KEY_Z, category);
		BUTTONS[2] = key("select", InputConstants.KEY_BACKSPACE, category);
		BUTTONS[3] = key("start", InputConstants.KEY_RETURN, category);
		BUTTONS[4] = key("up", InputConstants.KEY_UP, category);
		BUTTONS[5] = key("down", InputConstants.KEY_DOWN, category);
		BUTTONS[6] = key("left", InputConstants.KEY_LEFT, category);
		BUTTONS[7] = key("right", InputConstants.KEY_RIGHT, category);
		BUTTONS[8] = key("a", InputConstants.KEY_X, category);
		BUTTONS[10] = key("l", InputConstants.KEY_A, category);
		BUTTONS[11] = key("r", InputConstants.KEY_S, category);
		save = key("save", InputConstants.KEY_F5, category);
		load = key("load", InputConstants.KEY_F8, category);
		// La U funciona también sin enfocar, por eso no usa el contexto
		power = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.craftboy.power", InputConstants.KEY_U, category));
		exit = key("exit", InputConstants.KEY_I, category);

		// Sin mira mientras se sostiene la consola
		HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, crosshair -> new HudElement() {
			@Override
			public void extractRenderState(GuiGraphicsExtractor graphics) {
				LocalPlayer player = Minecraft.getInstance().player;
				if (player == null || Console.held(player) == null) crosshair.extractRenderState(graphics);
			}

			@Override
			public void update(DeltaTracker deltaTracker) {
				crosshair.update(deltaTracker);
			}
		});

		CraftBoyItem.onUse = Console::use;
		ClientTickEvents.END_CLIENT_TICK.register(Console::tick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Console.powerOff());
	}

	private static KeyMapping key(String name, int code, KeyMapping.Category category) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.craftboy." + name, code, category), FOCUSED);
	}
}
