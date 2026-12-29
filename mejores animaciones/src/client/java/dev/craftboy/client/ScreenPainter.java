package dev.craftboy.client;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/** Dibuja con Java2D lo que no viene del emulador: menú de cartuchos y rótulos. No usa Minecraft. */
final class ScreenPainter {
	static byte[] message(String value) {
		BufferedImage image = new BufferedImage(240, 160, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		g.setColor(new Color(0x1B1030));
		g.fillRect(0, 0, 240, 160);
		int y = 70;
		for (String line : value.split("\n")) {
			g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
			text(g, line, Math.max(2, (240 - g.getFontMetrics().stringWidth(line)) / 2), y, 12, 0xC9B6FF);
			y += 18;
		}
		g.dispose();
		return rgba(image);
	}

	/** Animación de arranque: el nombre baja, se detiene y brilla. t de 0 a 1. */
	static byte[] boot(float t) {
		BufferedImage image = new BufferedImage(240, 160, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		g.setColor(new Color(0x1B1030));
		g.fillRect(0, 0, 240, 160);
		float fall = Math.min(1, t / 0.55f);
		int y = Math.round(-10 + 95 * (1 - (1 - fall) * (1 - fall)));
		text(g, "CraftBoy", 66, y, 22, t > 0.6f && t < 0.72f ? 0xFFFFFF : 0xC9B6FF);
		if (t > 0.62f) text(g, "D E V A C E", 81, 104, 11, 0x8E74CE);
		g.dispose();
		return rgba(image);
	}

	private static void text(Graphics2D g, String value, int x, int y, int size, int color) {
		g.setFont(new Font(Font.MONOSPACED, Font.BOLD, size));
		g.setColor(new Color(color));
		g.drawString(value, x, y);
	}

	private static byte[] rgba(BufferedImage image) {
		int w = image.getWidth(), h = image.getHeight();
		int[] argb = image.getRGB(0, 0, w, h, null, 0, w);
		byte[] out = new byte[w * h * 4];
		for (int i = 0; i < argb.length; i++) {
			out[i * 4] = (byte) (argb[i] >> 16);
			out[i * 4 + 1] = (byte) (argb[i] >> 8);
			out[i * 4 + 2] = (byte) argb[i];
			out[i * 4 + 3] = (byte) (argb[i] >>> 24);
		}
		return out;
	}
}
