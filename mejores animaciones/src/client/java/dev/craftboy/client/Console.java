package dev.craftboy.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import dev.craftboy.CartridgeAction;
import dev.craftboy.CraftBoyMod;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** Estado de la consola: cartucho, encendido, animaciones, enfoque y botones. */
public final class Console {
	enum Anim {
		NONE(1), INSERT(40), EJECT(36), SWITCH(26);

		final int ticks;

		Anim(int ticks) { this.ticks = ticks; }
	}

	private static final float FOCUS_PITCH = 55;

	public static boolean focused;
	static int buttons;
	static float zoom, previousZoom;
	static EmuSession session;
	static boolean powered;
	static Anim anim = Anim.NONE;
	static int animTicks;
	static String status = "";
	private static String running;
	private static boolean returning;
	private static float returnPitch;
	private static int cooldown, nextRom;
	/** 0 = en el bolsillo, 1 = en las manos. Los valores "previous" sirven para interpolar. */
	static float equip, previousEquip;
	static float pressX, pressY, dip, previousPressX, previousPressY, previousDip;
	static int bootTicks;
	static final int BOOT = 34;
	static boolean inserted;

	static boolean isConsole(ItemStack stack) { return stack.getItem() == CraftBoyMod.CONSOLE; }

	static boolean isCartridge(ItemStack stack) { return stack.getItem() == CraftBoyMod.CARTRIDGE; }

	/** La consola que se tiene en las manos, o null. */
	static ItemStack held(LocalPlayer player) {
		if (isConsole(player.getMainHandItem())) return player.getMainHandItem();
		return isConsole(player.getOffhandItem()) ? player.getOffhandItem() : null;
	}

	/** Clic derecho con la consola o con un cartucho. */
	static void use(InteractionHand hand) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || anim != Anim.NONE || cooldown > 0 || (isConsole(player.getItemInHand(hand)) && equip < 1)) return;
		cooldown = 8;
		ItemStack used = player.getItemInHand(hand);
		if (isCartridge(used)) {
			if (hand == InteractionHand.MAIN_HAND) writeCartridge();
			return;
		}
		ItemStack off = player.getOffhandItem();
		if (hand == InteractionHand.MAIN_HAND && isCartridge(off)) {
			if (off.get(DataComponents.CUSTOM_NAME) == null) {
				notice("Cartucho vacío: ponlo en la mano principal y haz clic derecho");
			} else {
				start(Anim.INSERT);
			}
		} else if (hand == InteractionHand.MAIN_HAND && player.isSecondaryUseActive()) {
			if (used.get(CraftBoyMod.ROM) != null) start(Anim.EJECT);
		} else {
			focus(player);
		}
	}

	/** Un cartucho en la mano principal pasa a la siguiente ROM con cada clic. */
	private static void writeCartridge() {
		Folders.create();
		List<Path> roms = Folders.listRoms();
		if (roms.isEmpty()) {
			notice("No hay ROMs en mods/roms");
			return;
		}
		String name = roms.get(Math.floorMod(nextRom++, roms.size())).getFileName().toString();
		ClientPlayNetworking.send(new CartridgeAction(CartridgeAction.WRITE, name));
		notice("Cartucho grabado: " + name);
	}

	private static void notice(String text) {
		Minecraft.getInstance().gui.hud.setOverlayMessage(Component.literal(text), false);
	}

	private static void start(Anim next) {
		unfocus();
		if (next != Anim.SWITCH) setPower(false); // no se cambia de cartucho encendida
		anim = next;
		animTicks = 0;
	}

	static void togglePower() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null && held(player) != null && anim == Anim.NONE && equip >= 1) {
			anim = Anim.SWITCH;
			animTicks = 0;
		}
	}

	private static void setPower(boolean on) {
		if (on && !powered) bootTicks = BOOT;
		powered = on;
		if (!on) stopGame();
	}

	private static void stopGame() {
		session = null;
		running = null;
		buttons = 0;
		EmuSession.stopCurrent(); // guarda la partida
	}

	private static void focus(LocalPlayer player) {
		if (focused) return;
		focused = true;
		returning = false;
		returnPitch = player.getXRot();
		KeyMapping.releaseAll(); // que el jugador no siga andando o usando el objeto
	}

	static void unfocus() {
		if (!focused) return;
		focused = false;
		returning = true;
		buttons = 0;
		if (session != null) session.setButtons(0);
	}

	static void powerOff() {
		unfocus();
		anim = Anim.NONE;
		setPower(false);
	}

	static void tick(Minecraft client) {
		previousZoom = zoom;
		zoom += ((focused ? 1 : 0) - zoom) * 0.35f;
		if (cooldown > 0) cooldown--;
		while (CraftBoyClient.power.consumeClick()) togglePower();

		LocalPlayer player = client.player;
		ItemStack console = player == null || !player.isAlive() ? null : held(player);
		previousEquip = equip;
		if (player == null || !player.isAlive()) equip = previousEquip = 0;
		else if (console != null) {
			if (equip == 0) sound(player, 0.25f, 0.6f); // sale del bolsillo
			equip = Math.min(1, equip + 1f / 16);
			inserted = console.get(CraftBoyMod.ROM) != null;
		} else equip = Math.max(0, equip - 1f / 11);
		previousPressX = pressX;
		previousPressY = pressY;
		previousDip = dip;
		pressX += (((buttons >> 7 & 1) - (buttons >> 6 & 1)) - pressX) * 0.5f;
		pressY += (((buttons >> 5 & 1) - (buttons >> 4 & 1)) - pressY) * 0.5f;
		dip += (((buttons & 0b1100_0000_1101) != 0 || (buttons & 0x100) != 0 ? 1 : 0) - dip) * 0.55f;
		if (bootTicks > 0 && powered) bootTicks--;
		if (console == null) {
			if (powered || focused || anim != Anim.NONE) powerOff();
			returning = false;
			return;
		}
		tickAnimation(player, console);
		updateGame(console.get(CraftBoyMod.ROM));
		if (session != null) session.paused = client.isPaused();
		if (player.hurtTime > 0) unfocus(); // si te atacan, levantas la vista
		if (focused) {
			player.setXRot(Mth.lerp(0.4f, player.getXRot(), FOCUS_PITCH));
		} else if (returning) {
			player.setXRot(Mth.lerp(0.4f, player.getXRot(), returnPitch));
			returning = Math.abs(player.getXRot() - returnPitch) > 0.5f;
		}
	}

	private static void tickAnimation(LocalPlayer player, ItemStack console) {
		if (anim == Anim.NONE) return;
		boolean valid = switch (anim) {
			case INSERT -> isConsole(player.getMainHandItem()) && isCartridge(player.getOffhandItem());
			case EJECT -> isConsole(player.getMainHandItem());
			default -> true;
		};
		if (!valid) {
			anim = Anim.NONE;
			return;
		}
		animTicks++;
		// Chasquidos en el momento en que encaja cada cosa
		if (anim == Anim.SWITCH && animTicks == anim.ticks / 2) sound(player, 0.5f, powered ? 1.3f : 1.7f);
		if (anim == Anim.INSERT && animTicks == Math.round(anim.ticks * 0.85f)) sound(player, 0.7f, 0.8f);
		if (anim == Anim.EJECT && animTicks == Math.round(anim.ticks * 0.15f)) sound(player, 0.6f, 1.1f);
		if (anim == Anim.SWITCH && animTicks == anim.ticks / 2) setPower(!powered);
		if (animTicks < anim.ticks) return;
		if (anim == Anim.INSERT) ClientPlayNetworking.send(new CartridgeAction(CartridgeAction.INSERT, ""));
		if (anim == Anim.EJECT) ClientPlayNetworking.send(new CartridgeAction(CartridgeAction.EJECT, ""));
		anim = Anim.NONE;
		cooldown = 8; // margen para que el servidor responda
	}

	private static void sound(LocalPlayer player, float volume, float pitch) {
		player.playSound(SoundEvents.LEVER_CLICK, volume, pitch);
	}

	/** Arranca o detiene el emulador según el encendido y el cartucho. */
	private static void updateGame(String rom) {
		if (!powered) return;
		if (rom == null) {
			if (running != null) stopGame();
			status = "SIN CARTUCHO";
			return;
		}
		if (rom.equals(running)) return; // en marcha, o ya falló
		stopGame();
		running = rom;
		Folders.create();
		// Solo se abren archivos que estén de verdad en mods/roms
		Path file = Folders.listRoms().stream().filter(p -> p.getFileName().toString().equals(rom)).findFirst().orElse(null);
		if (file == null) {
			status = "No encuentro la ROM\nen mods/roms";
		} else if (!Files.exists(Folders.core())) {
			status = "Falta el nucleo mGBA\nen mods/roms/core";
		} else {
			try {
				session = EmuSession.start(file);
			} catch (Exception e) {
				status = "No se pudo abrir\nel juego";
			}
		}
	}

	/** Devuelve true si la tecla es para la consola y Minecraft no debe verla. */
	public static boolean onKey(KeyEvent event, boolean down, boolean repeat) {
		// Esc y las teclas de sistema (F1, F2, F3, F11) siguen siendo de Minecraft.
		int code = event.key();
		if (code == InputConstants.KEY_ESCAPE || code == InputConstants.KEY_F1 || code == InputConstants.KEY_F2
				|| code == InputConstants.KEY_F3 || code == InputConstants.KEY_F11) return false;

		if (CraftBoyClient.exit.matches(event)) {
			if (down) unfocus();
		} else if (CraftBoyClient.power.matches(event)) {
			if (down && !repeat) togglePower();
		} else if (CraftBoyClient.save.matches(event)) {
			if (down && !repeat && session != null) session.quickSave();
		} else if (CraftBoyClient.load.matches(event)) {
			if (down && !repeat && session != null) session.quickLoad();
		} else {
			for (int bit = 0; bit < CraftBoyClient.BUTTONS.length; bit++) {
				KeyMapping key = CraftBoyClient.BUTTONS[bit];
				if (key == null || !key.matches(event)) continue;
				buttons = down ? buttons | 1 << bit : buttons & ~(1 << bit);
				if (session != null) session.setButtons(buttons);
			}
		}
		return true;
	}
}
