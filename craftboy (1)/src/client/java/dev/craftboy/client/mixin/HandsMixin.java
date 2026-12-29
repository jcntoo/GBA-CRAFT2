package dev.craftboy.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.craftboy.client.HandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class HandsMixin {
	@Unique
	private boolean craftboy$lowered;

	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void craftboy$submit(CallbackInfo ci,
			@Local(argsOnly = true) PlayerRenderState playerState,
			@Local(argsOnly = true) PoseStack poses,
			@Local(argsOnly = true) SubmitNodeCollector collector,
			@Local(argsOnly = true) InteractionHand hand) {
		if (HandRenderer.render(playerState, poses, collector, hand)) {
			ci.cancel();
			return;
		}
		// Tras guardar la consola, la mano sube desde abajo en vez de aparecer de golpe
		float drop = hand == InteractionHand.MAIN_HAND ? HandRenderer.returnDrop() : 0;
		if (drop > 0) {
			poses.pushPose();
			poses.translate(0, -drop, 0);
			craftboy$lowered = true;
		}
	}

	@Inject(method = "submitArmWithItem", at = @At("RETURN"))
	private void craftboy$restore(CallbackInfo ci, @Local(argsOnly = true) PoseStack poses) {
		if (craftboy$lowered) {
			poses.popPose();
			craftboy$lowered = false;
		}
	}
}
