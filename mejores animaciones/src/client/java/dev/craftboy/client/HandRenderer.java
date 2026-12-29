package dev.craftboy.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Quaternionf;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

/** Sostiene la consola como un mapa y mueve brazos, consola y cartucho en las animaciones. */
public final class HandRenderer {
	/** Devuelve true si ha dibujado (o ocultado) el objeto en lugar del juego. */
	public static boolean render(PlayerRenderState playerState, PoseStack poses, SubmitNodeCollector collector, InteractionHand hand) {
		Minecraft minecraft = Minecraft.getInstance();
		LocalPlayer player = minecraft.player;
		if (player == null) return false;
		boolean mainConsole = Console.isConsole(player.getMainHandItem());
		float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		float equip = Mth.lerp(partial, Console.previousEquip, Console.equip);
		// La consola se sigue dibujando mientras se guarda, aunque ya no esté en la mano
		boolean console = hand == InteractionHand.MAIN_HAND && (mainConsole || equip > 0);
		if (hand == InteractionHand.OFF_HAND) {
			ItemStack off = player.getOffhandItem();
			if (Console.isConsole(off)) return true;
			if (Console.anim != Console.Anim.NONE || mainConsole && Console.isCartridge(off)) return true;
		}
		if (!console && !Console.isCartridge(player.getItemInHand(hand))) return false;
		AvatarRenderState avatar = playerState.avatarRenderState;
		if (avatar == null) return true;
		int light = avatar.lightCoords;
		boolean right = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT);
		if (!console) {
			cartridgeAlone(poses, collector, light, avatar, right);
			return true;
		}

		float zoom = Mth.lerp(partial, Console.previousZoom, Console.zoom);
		boolean twoHands = !mainConsole || Console.anim != Console.Anim.NONE
				|| player.getOffhandItem().isEmpty() || Console.isCartridge(player.getOffhandItem());

		Console.Anim anim = Console.anim;
		int kind = switch (anim) {
			case INSERT -> Choreography.INSERT;
			case EJECT -> Choreography.EJECT;
			case SWITCH -> Choreography.SWITCH;
			default -> Choreography.NONE;
		};
		float time = anim == Console.Anim.NONE ? 0 : Math.min(1, (Console.animTicks + partial) / anim.ticks);
		boolean turningOn = Console.animTicks < anim.ticks / 2 ? !Console.powered : Console.powered;
		Choreography.Frame frame = Choreography.compute(kind, time, Console.powered, turningOn,
				twoHands && mainConsole && Console.isCartridge(player.getOffhandItem()));
		Choreography.motion(frame, kind, time, equip, player.tickCount + partial,
				Mth.lerp(partial, Console.previousPressX, Console.pressX), Mth.lerp(partial, Console.previousPressY, Console.pressY),
				Mth.lerp(partial, Console.previousDip, Console.dip));
		boolean drawCartridge = twoHands && frame.cartridge;

		float drop = Choreography.DROP;
		float size = twoHands ? Choreography.SIZE : (0.42f + 0.3f * zoom) / 440f;
		poses.pushPose();
		if (twoHands) {
			float t = Math.clamp(1 - player.getViewXRot(partial) / 45f + 0.1f, 0f, 1f);
			float tilt = -(float) Math.cos(t * Math.PI) * 0.5f + 0.5f;
			poses.translate(0, 0.04f - tilt * 0.5f + zoom * 0.1f, -0.72f + zoom * 0.1f);
			poses.rotateDegrees(Axis.XP, tilt * -85);
			// Movimiento de todo el conjunto (consola y brazos) alrededor del centro de la consola
			poses.translate(frame.moveX, frame.moveY - drop, frame.moveZ);
			poses.rotateDegrees(Axis.ZP, frame.roll);
			poses.rotateDegrees(Axis.YP, frame.yaw);
			poses.rotateDegrees(Axis.XP, frame.pitch + 32 * frame.tip);
			poses.translate(0, drop, 0);
			if (!avatar.isInvisible) {
				arm(poses, collector, light, avatar, HumanoidArm.RIGHT, frame.right);
				arm(poses, collector, light, avatar, HumanoidArm.LEFT, frame.left);
			}
			poses.translate(0, -drop, 0); // baja la consola hasta las manos
		} else {
			float side = right ? 1 : -1;
			poses.translate(side * 0.42f * (1 - zoom), -0.3f * (1 - zoom) - 0.7f * (1 - equip), -0.72f);
		}
		toCanvas(poses, size);
		boolean inside = !drawCartridge && Console.inserted;
		ConsoleModel.submit(poses, collector, light, frame.slider, inside);
		if (drawCartridge) ConsoleModel.submitCartridge(poses, collector, light, frame.cartX, frame.cartY, frame.cartZ, frame.cartYaw);
		poses.popPose();
		return true;
	}

	/** De las coordenadas de la mano a las del lienzo de la consola. */
	private static void toCanvas(PoseStack poses, float size) {
		poses.rotateDegrees(Axis.XP, 180);
		poses.scale(size, size, size);
		poses.translate(-220, -115, 0);
	}

	/** Cartucho en la mano: el mismo modelo 3D que se ve junto a la consola. */
	private static void cartridgeAlone(PoseStack poses, SubmitNodeCollector collector, int light, AvatarRenderState avatar, boolean right) {
		Choreography.Frame frame = Choreography.held(right ? 1 : -1);
		poses.pushPose();
		poses.translate(0, 0, -0.72f);
		if (!avatar.isInvisible) {
			arm(poses, collector, light, avatar, right ? HumanoidArm.RIGHT : HumanoidArm.LEFT, right ? frame.right : frame.left);
		}
		poses.translate(0, -Choreography.DROP, 0);
		toCanvas(poses, Choreography.SIZE);
		ConsoleModel.submitCartridge(poses, collector, light, frame.cartX, frame.cartY, frame.cartZ, frame.cartYaw);
		poses.popPose();
	}

	/** La mano del jugador, colocada donde diga la coreografía. */
	private static void arm(PoseStack poses, SubmitNodeCollector collector, int light, AvatarRenderState avatar, HumanoidArm arm,
			Choreography.Arm place) {
		AvatarRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(avatar);
		poses.pushPose();
		poses.translate(place.pos[0], place.pos[1], place.pos[2]);
		poses.rotate(new Quaternionf(place.rot[0], place.rot[1], place.rot[2], place.rot[3]));
		if (arm == HumanoidArm.RIGHT) {
			renderer.submitRightHand(poses, collector, light, avatar.skin.body().texturePath(), avatar.showRightSleeve);
		} else {
			renderer.submitLeftHand(poses, collector, light, avatar.skin.body().texturePath(), avatar.showLeftSleeve);
		}
		poses.popPose();
	}
}
