package dev.craftboy.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.craftboy.client.Console;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

@Mixin(KeyboardHandler.class)
public class KeyboardMixin {
	@Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
	private void craftboy$key(CallbackInfo ci, @Local(name = "action", argsOnly = true) int action,
			@Local(argsOnly = true) KeyEvent event) {
		if (!Console.focused || Minecraft.getInstance().gui.screen() != null) return;
		boolean down = action != 0;
		if (Console.onKey(event, down, down && action != 1)) ci.cancel();
	}
}
