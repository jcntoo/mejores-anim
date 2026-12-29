package dev.craftboy.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.craftboy.client.HandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class HandsMixin {
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void craftboy$submit(CallbackInfo ci,
			@Local(argsOnly = true) PlayerRenderState playerState,
			@Local(argsOnly = true) PoseStack poses,
			@Local(argsOnly = true) SubmitNodeCollector collector,
			@Local(argsOnly = true) InteractionHand hand) {
		if (HandRenderer.render(playerState, poses, collector, hand)) ci.cancel();
	}
}
