package dev.craftboy.client;

/** Aspecto de pantalla LCD: triplica la imagen, marca la rejilla y añade un reflejo en el cristal. */
final class Lcd {
	static final int WIDTH = 720, HEIGHT = 480;
	private static final int[] SHADE = new int[WIDTH * HEIGHT]; // 256 = sin cambios

	static {
		for (int y = 0; y < HEIGHT; y++) {
			for (int x = 0; x < WIDTH; x++) {
				float grid = (x % 3 == 2 ? 0.86f : 1) * (y % 3 == 2 ? 0.84f : 1);
				float dx = x / (float) WIDTH - 0.5f, dy = y / (float) HEIGHT - 0.5f;
				float edge = 1 - 0.55f * (float) Math.pow(dx * dx + dy * dy, 1.6); // bordes algo más oscuros
				SHADE[y * WIDTH + x] = Math.round(256 * grid * edge);
			}
		}
	}

	/** source: RGBA de 240x160; out: RGBA de 720x480; glare: posición del reflejo, de 0 a 1. */
	static void render(byte[] source, byte[] out, float glare) {
		float center = -0.2f + 1.8f * glare;
		int[] shine = new int[WIDTH + HEIGHT]; // el reflejo es una banda diagonal
		for (int d = 0; d < shine.length; d++) {
			float at = d / (float) WIDTH;
			float wide = Math.max(0, 1 - Math.abs(at - center) / 0.2f);
			float thin = Math.max(0, 1 - Math.abs(at - center - 0.29f) / 0.04f);
			shine[d] = Math.round(22 * wide * wide + 12 * thin);
		}
		for (int y = 0; y < HEIGHT; y++) {
			for (int x = 0; x < WIDTH; x++) {
				int from = ((y / 3) * 240 + x / 3) * 4, to = (y * WIDTH + x) * 4;
				int shade = SHADE[y * WIDTH + x], light = shine[x + y];
				for (int c = 0; c < 3; c++) {
					out[to + c] = (byte) Math.min(255, ((source[from + c] & 255) * shade >> 8) + light);
				}
				out[to + 3] = (byte) 255;
			}
		}
	}
}
