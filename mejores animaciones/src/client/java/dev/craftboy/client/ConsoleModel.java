package dev.craftboy.client;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;

import javax.imageio.ImageIO;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.craftboy.CraftBoyMod;
import org.lwjgl.system.MemoryUtil;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** Envía a Minecraft la malla de la consola y la pantalla en vivo. */
final class ConsoleModel {
	private static final Identifier ATLAS = Identifier.fromNamespaceAndPath(CraftBoyMod.ID, "console_atlas");
	private static final Identifier SCREEN = Identifier.fromNamespaceAndPath(CraftBoyMod.ID, "console_screen");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static TextureResources screen;
	private static ByteBuffer upload;
	private static final byte[] frame = new byte[240 * 160 * 4];
	private static final byte[] shown = new byte[Lcd.WIDTH * Lcd.HEIGHT * 4];

	private static TextureResources create(Identifier id, int width, int height, FilterMode filter) {
		TextureResources texture = TextureResources.from2dImage(id::toString, new NativeImage(width, height, true),
				RenderSystem.getSamplerCache().getClampToEdge(filter));
		Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
		return texture;
	}

	private static void write(TextureResources texture, ByteBuffer buffer, byte[] pixels, int w, int h) {
		buffer.clear();
		buffer.put(pixels).flip();
		RenderSystem.getDevice().createCommandEncoder()
				.writeToTexture(texture.textureView().texture(), buffer, 0, 0, 0, 0, w, h);
	}

	private static void loadTextures() {
		BufferedImage image;
		try (InputStream in = ConsoleModel.class.getResourceAsStream("/assets/craftboy/model/atlas.png")) {
			image = ImageIO.read(in);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		int w = image.getWidth(), h = image.getHeight();
		int[] argb = image.getRGB(0, 0, w, h, null, 0, w);
		byte[] rgba = new byte[w * h * 4];
		for (int i = 0; i < argb.length; i++) {
			rgba[i * 4] = (byte) (argb[i] >> 16);
			rgba[i * 4 + 1] = (byte) (argb[i] >> 8);
			rgba[i * 4 + 2] = (byte) argb[i];
			rgba[i * 4 + 3] = (byte) 255;
		}
		ByteBuffer big = MemoryUtil.memAlloc(rgba.length);
		write(create(ATLAS, w, h, FilterMode.LINEAR), big, rgba, w, h);
		MemoryUtil.memFree(big);
		upload = MemoryUtil.memAlloc(shown.length);
		screen = create(SCREEN, Lcd.WIDTH, Lcd.HEIGHT, FilterMode.LINEAR);
	}

	private static void updateScreen() {
		if (screen == null) loadTextures();
		byte[] source = frame;
		if (!Console.powered) {
			for (int i = 0; i < frame.length; i++) frame[i] = (byte) ((i & 3) == 3 ? 255 : 14);
		} else if (Console.bootTicks > 0) {
			source = ScreenPainter.boot(1 - Console.bootTicks / (float) Console.BOOT);
		} else if (Console.session != null) {
			Console.session.copyFrame(frame);
		} else {
			source = ScreenPainter.message(Console.status);
		}
		// El reflejo se desplaza al mover la mirada
		LocalPlayer player = Minecraft.getInstance().player;
		float glare = player == null ? 0.5f : 0.5f + 0.45f * (float) Math.sin(player.getYRot() * 0.03 + player.getXRot() * 0.05);
		Lcd.render(source, shown, glare);
		write(screen, upload, shown, Lcd.WIDTH, Lcd.HEIGHT);
	}

	static void submit(PoseStack poses, SubmitNodeCollector collector, int light, float slider, boolean inserted) {
		updateScreen();
		int buttons = Console.buttons;
		boolean powered = Console.powered;
		collector.submitCustomGeometry(poses, RenderTypes.entitySolid(ATLAS),
				(pose, out) -> ConsoleShape.build(sink(out, pose, light), buttons, slider, powered, inserted));
		// La pantalla va justo delante del cristal; encendida se ve también de noche
		int screenLight = powered ? FULL_BRIGHT : light;
		collector.submitCustomGeometry(poses, RenderTypes.entitySolid(SCREEN), (pose, out) -> {
			float[][] corners = {{126.5f, 41.3f, 0, 0}, {126.5f, 164.2f, 0, 1}, {310.5f, 164.2f, 1, 1}, {310.5f, 41.3f, 1, 0}};
			for (float[] c : corners) vertex(out, pose, c[0], c[1], -38, c[2], c[3], 0xFFFFFF, screenLight);
		});
	}

	static void submitCartridge(PoseStack poses, SubmitNodeCollector collector, int light, float x, float y, float z, float yaw) {
		collector.submitCustomGeometry(poses, RenderTypes.entitySolid(ATLAS),
				(pose, out) -> ConsoleShape.cartridge(sink(out, pose, light), x, y, z, yaw));
	}

	private static ConsoleShape.Sink sink(VertexConsumer out, PoseStack.Pose pose, int light) {
		return (p, colors, glow) -> {
			for (int i = 0; i < 4; i++) {
				vertex(out, pose, p[i * 5], p[i * 5 + 1], p[i * 5 + 2], p[i * 5 + 3], p[i * 5 + 4], colors[i], glow ? FULL_BRIGHT : light);
			}
		};
	}

	private static void vertex(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z, float u, float v, int color, int light) {
		out.addVertex(pose, x, y, z)
				.setColor(0xFF000000 | color)
				.setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(light)
				.setNormal(0, 1, 0);
	}
}
