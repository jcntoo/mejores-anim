package dev.craftboy.client;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * La malla de la consola (convertida desde gba.blend) y el movimiento de sus piezas. Sin nada de Minecraft.
 * Lienzo de 440 de ancho, Y hacia abajo, Z negativa hacia el jugador.
 * Cada vértice son seis números: x, y, z, u, v, sombra. Cada tres vértices, un triángulo.
 */
final class ConsoleShape {
	interface Sink {
		/** p: cuatro vértices x,y,z,u,v (u,v de 0 a 1). */
		void quad(float[] p, int[] colors, boolean glow);
	}

	private static final float[] CART_HOME = {221.5f, 48.5f, 26.5f};
	private static final Map<String, float[]> PARTS = load();

	private static Map<String, float[]> load() {
		try (InputStream raw = ConsoleShape.class.getResourceAsStream("/assets/craftboy/model/gba.bin");
				DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(raw))) {
			Map<String, float[]> parts = new LinkedHashMap<>();
			for (int n = in.readInt(); n > 0; n--) {
				String name = in.readUTF();
				float[] data = new float[in.readInt() * 6];
				for (int i = 0; i < data.length; i++) data[i] = in.readFloat();
				parts.put(name, data);
			}
			return parts;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static void build(Sink out, int buttons, float slider, boolean powered, boolean inserted) {
		PARTS.forEach((name, data) -> {
			switch (name) {
				case "cartridge" -> { if (inserted) emit(out, data, 0, 0, 0, 0xFFFFFF, false); }
				case "button_A" -> emit(out, data, 0, 0, on(buttons, 8) ? 4.5f : 0, 0xFFFFFF, false);
				case "button_B" -> emit(out, data, 0, 0, on(buttons, 0) ? 4.5f : 0, 0xFFFFFF, false);
				case "button_start" -> emit(out, data, 0, 0, on(buttons, 3) ? 4.5f : 0, 0xFFFFFF, false);
				case "button_select" -> emit(out, data, 0, 0, on(buttons, 2) ? 4.5f : 0, 0xFFFFFF, false);
				case "button_L" -> emit(out, data, 0, on(buttons, 10) ? 5 : 0, 0, 0xFFFFFF, false);
				case "button_R" -> emit(out, data, 0, on(buttons, 11) ? 5 : 0, 0, 0xFFFFFF, false);
				case "powerswitch" -> emit(out, data, 12 * slider, 0, 0, 0xFFFFFF, false);
				case "led" -> emit(out, data, 0, 0, 0, powered ? 0x60FF60 : 0xFFFFFF, powered);
				case "dpad" -> dpad(out, data, buttons);
				case "screen_glass" -> emit(out, data, 0, 0, 0, 0x303030, false); // cristal oscuro
				default -> emit(out, data, 0, 0, 0, 0xFFFFFF, false);
			}
		});
	}

	/** El cartucho centrado en (x, y, z) y girado "yaw" grados sobre su eje vertical. */
	static void cartridge(Sink out, float x, float y, float z, float yaw) {
		float[] data = PARTS.get("cartridge").clone();
		float cos = (float) Math.cos(Math.toRadians(yaw)), sin = (float) Math.sin(Math.toRadians(yaw));
		for (int i = 0; i < data.length; i += 6) {
			float dx = data[i] - CART_HOME[0], dz = data[i + 2] - CART_HOME[2];
			data[i] = x + dx * cos - dz * sin;
			data[i + 1] += y - CART_HOME[1];
			data[i + 2] = z + dx * sin + dz * cos;
		}
		emit(out, data, 0, 0, 0, 0xFFFFFF, false);
	}

	/** La cruceta se inclina hacia la dirección pulsada. */
	private static void dpad(Sink out, float[] data, int buttons) {
		float[] tilted = data.clone();
		for (int i = 0; i < tilted.length; i += 6) {
			float side = (tilted[i] - 63) / 26, down = (tilted[i + 1] - 95) / 26;
			float push = 0;
			if (on(buttons, 4)) push -= down;
			if (on(buttons, 5)) push += down;
			if (on(buttons, 6)) push -= side;
			if (on(buttons, 7)) push += side;
			tilted[i + 2] += 4.5f * push;
		}
		emit(out, tilted, 0, 0, 0, 0xFFFFFF, false);
	}

	private static void emit(Sink out, float[] data, float dx, float dy, float dz, int tint, boolean glow) {
		float[] p = new float[20];
		int[] colors = new int[4];
		for (int t = 0; t < data.length; t += 18) {
			for (int corner = 0; corner < 4; corner++) {
				int i = t + Math.min(corner, 2) * 6; // un triángulo es un cuadrilátero con dos vértices iguales
				p[corner * 5] = data[i] + dx;
				p[corner * 5 + 1] = data[i + 1] + dy;
				p[corner * 5 + 2] = data[i + 2] + dz;
				p[corner * 5 + 3] = data[i + 3];
				p[corner * 5 + 4] = data[i + 4];
				float s = glow ? 1.2f : data[i + 5];
				colors[corner] = Math.min(255, (int) ((tint >> 16 & 255) * s)) << 16
						| Math.min(255, (int) ((tint >> 8 & 255) * s)) << 8 | Math.min(255, (int) ((tint & 255) * s));
			}
			out.quad(p, colors, glow);
		}
	}

	private static boolean on(int mask, int bit) { return (mask >> bit & 1) != 0; }
}
