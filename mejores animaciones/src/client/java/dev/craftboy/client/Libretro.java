package dev.craftboy.client;

import static java.lang.foreign.ValueLayout.*;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Puente mínimo con un núcleo libretro (mGBA) mediante la API FFM de Java.
 * No depende de Minecraft. Todas las llamadas deben hacerse desde un solo hilo.
 */
public final class Libretro implements AutoCloseable {
	public static final int WIDTH = 240, HEIGHT = 160;

	/** Recibe audio estéreo de 16 bits (little endian). */
	public interface AudioSink { void write(byte[] pcm); }

	private final Arena arena = Arena.ofShared();
	private final Linker linker = Linker.nativeLinker();
	private final SymbolLookup lib;
	private final MemorySegment directory;
	private final byte[] frame = new byte[WIDTH * HEIGHT * 4]; // RGBA
	private int pixelFormat = 0;
	private volatile int buttons;
	private AudioSink audio = pcm -> { };
	private boolean initialised, loaded;
	public double fps = 59.7275, sampleRate = 32768;

	public Libretro(Path core, Path rom, Path systemDir) throws IOException {
		try {
			lib = SymbolLookup.libraryLookup(core.toAbsolutePath(), arena);
			directory = arena.allocateFrom(systemDir.toAbsolutePath().toString());

			callback("retro_set_environment", "environment", boolean.class,
					FunctionDescriptor.of(JAVA_BOOLEAN, JAVA_INT, ADDRESS), int.class, MemorySegment.class);
			call("retro_init", FunctionDescriptor.ofVoid());
			initialised = true;
			callback("retro_set_video_refresh", "video", void.class,
					FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT, JAVA_INT, JAVA_LONG),
					MemorySegment.class, int.class, int.class, long.class);
			callback("retro_set_audio_sample", "sample", void.class,
					FunctionDescriptor.ofVoid(JAVA_SHORT, JAVA_SHORT), short.class, short.class);
			callback("retro_set_audio_sample_batch", "batch", long.class,
					FunctionDescriptor.of(JAVA_LONG, ADDRESS, JAVA_LONG), MemorySegment.class, long.class);
			callback("retro_set_input_poll", "poll", void.class, FunctionDescriptor.ofVoid());
			callback("retro_set_input_state", "input", short.class,
					FunctionDescriptor.of(JAVA_SHORT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT),
					int.class, int.class, int.class, int.class);

			byte[] data = Files.readAllBytes(rom);
			MemorySegment buffer = arena.allocate(data.length);
			buffer.copyFrom(MemorySegment.ofArray(data));
			MemorySegment info = arena.allocate(32); // struct retro_game_info
			info.set(ADDRESS, 0, arena.allocateFrom(rom.toAbsolutePath().toString()));
			info.set(ADDRESS, 8, buffer);
			info.set(JAVA_LONG, 16, data.length);
			loaded = (boolean) call("retro_load_game", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS), info);
			if (!loaded) throw new IOException("El núcleo no pudo abrir la ROM");

			MemorySegment av = arena.allocate(40); // struct retro_system_av_info
			call("retro_get_system_av_info", FunctionDescriptor.ofVoid(ADDRESS), av);
			fps = av.get(JAVA_DOUBLE, 24);
			sampleRate = av.get(JAVA_DOUBLE, 32);
		} catch (IOException e) {
			close();
			throw e;
		} catch (Throwable e) {
			close();
			throw new IOException("No se pudo iniciar el núcleo: " + e.getMessage(), e);
		}
	}

	public void setAudioSink(AudioSink sink) { audio = sink; }

	/** Bits según RETRO_DEVICE_ID_JOYPAD. */
	public void setButtons(int mask) { buttons = mask; }

	public void run() {
		try { call("retro_run", FunctionDescriptor.ofVoid()); } catch (Throwable e) { throw new IllegalStateException(e); }
	}

	public void copyFrame(byte[] target) {
		synchronized (frame) { System.arraycopy(frame, 0, target, 0, frame.length); }
	}

	/** Memoria de la pila del cartucho (la partida guardada). */
	public byte[] saveRam() {
		MemorySegment ram = ramSegment();
		return ram == null ? null : ram.toArray(JAVA_BYTE);
	}

	public void loadSaveRam(byte[] data) {
		MemorySegment ram = ramSegment();
		if (ram != null) MemorySegment.copy(data, 0, ram, JAVA_BYTE, 0, (int) Math.min(data.length, ram.byteSize()));
	}

	private MemorySegment ramSegment() {
		try {
			long size = (long) call("retro_get_memory_size", FunctionDescriptor.of(JAVA_LONG, JAVA_INT), 0);
			MemorySegment p = (MemorySegment) call("retro_get_memory_data", FunctionDescriptor.of(ADDRESS, JAVA_INT), 0);
			return size <= 0 || p.equals(MemorySegment.NULL) ? null : p.reinterpret(size);
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}

	public byte[] saveState() {
		try (Arena temp = Arena.ofConfined()) {
			long size = (long) call("retro_serialize_size", FunctionDescriptor.of(JAVA_LONG));
			MemorySegment out = temp.allocate(size);
			boolean ok = (boolean) call("retro_serialize", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_LONG), out, size);
			return ok ? out.toArray(JAVA_BYTE) : null;
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}

	public boolean loadState(byte[] state) {
		try (Arena temp = Arena.ofConfined()) {
			MemorySegment in = temp.allocateFrom(JAVA_BYTE, state);
			return (boolean) call("retro_unserialize", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_LONG), in, (long) state.length);
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}

	@Override
	public void close() {
		if (!arena.scope().isAlive()) return;
		try {
			if (loaded) call("retro_unload_game", FunctionDescriptor.ofVoid());
			if (initialised) call("retro_deinit", FunctionDescriptor.ofVoid());
		} catch (Throwable e) {
			e.printStackTrace();
		} finally {
			loaded = initialised = false;
			arena.close();
		}
	}

	private Object call(String name, FunctionDescriptor type, Object... args) throws Throwable {
		return linker.downcallHandle(lib.find(name).orElseThrow(), type).invokeWithArguments(args);
	}

	private void callback(String setter, String method, Class<?> result, FunctionDescriptor type, Class<?>... params) throws Throwable {
		MethodHandle handle = MethodHandles.lookup()
				.findVirtual(Libretro.class, method, MethodType.methodType(result, params)).bindTo(this);
		call(setter, FunctionDescriptor.ofVoid(ADDRESS), linker.upcallStub(handle, type, arena));
	}

	// ---- Callbacks llamados desde el núcleo (una excepción aquí cerraría el juego) ----

	private boolean environment(int command, MemorySegment data) {
		switch (command) {
			case 3 -> { data.reinterpret(1).set(JAVA_BOOLEAN, 0, true); return true; }   // CAN_DUPE
			case 9, 31 -> { data.reinterpret(8).set(ADDRESS, 0, directory); return true; } // carpetas
			case 10 -> { pixelFormat = data.reinterpret(4).get(JAVA_INT, 0); return true; }
			case 17 -> { data.reinterpret(1).set(JAVA_BOOLEAN, 0, false); return true; }  // sin cambios de opciones
			default -> { return false; }
		}
	}

	private void video(MemorySegment data, int width, int height, long pitch) {
		if (data.equals(MemorySegment.NULL)) return; // fotograma repetido
		MemorySegment src = data.reinterpret(pitch * height);
		int w = Math.min(width, WIDTH), h = Math.min(height, HEIGHT);
		int left = (WIDTH - w) / 2, top = (HEIGHT - h) / 2; // centra las pantallas de GB/GBC
		synchronized (frame) {
			for (int i = 0; i < frame.length; i++) frame[i] = (byte) ((i & 3) == 3 ? 255 : 0);
			for (int y = 0; y < h; y++) {
				for (int x = 0; x < w; x++) {
					int r, g, b;
					if (pixelFormat == 1) { // XRGB8888
						int p = src.get(JAVA_INT_UNALIGNED, y * pitch + x * 4L);
						r = p >> 16 & 255; g = p >> 8 & 255; b = p & 255;
					} else {
						int p = src.get(JAVA_SHORT_UNALIGNED, y * pitch + x * 2L) & 0xFFFF;
						if (pixelFormat == 2) { r = (p >> 11) * 255 / 31; g = (p >> 5 & 63) * 255 / 63; }
						else { r = (p >> 10 & 31) * 255 / 31; g = (p >> 5 & 31) * 255 / 31; }
						b = (p & 31) * 255 / 31;
					}
					int o = ((y + top) * WIDTH + x + left) * 4;
					frame[o] = (byte) r; frame[o + 1] = (byte) g; frame[o + 2] = (byte) b;
				}
			}
		}
	}

	private void sample(short left, short right) {
		audio.write(new byte[] {(byte) left, (byte) (left >> 8), (byte) right, (byte) (right >> 8)});
	}

	private long batch(MemorySegment data, long frames) {
		try {
			audio.write(data.reinterpret(frames * 4).toArray(JAVA_BYTE));
		} catch (Throwable e) {
			e.printStackTrace();
		}
		return frames;
	}

	private void poll() { }

	private short input(int port, int device, int index, int id) {
		return (short) (port == 0 && device == 1 && id >= 0 && id < 16 ? buttons >> id & 1 : 0);
	}
}
