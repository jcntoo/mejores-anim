package dev.craftboy.client.mixin;

import dev.craftboy.client.Console;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;

/** En modo enfoque el ratón no gira la cámara, ni golpea, ni cambia de objeto. */
@Mixin(MouseHandler.class)
public class MouseMixin {
	@Inject(method = {"turnPlayer", "onButton", "onScroll"}, at = @At("HEAD"), cancellable = true)
	private void craftboy$mouse(CallbackInfo ci) {
		if (Console.focused && Minecraft.getInstance().gui.screen() == null) ci.cancel();
	}
}
