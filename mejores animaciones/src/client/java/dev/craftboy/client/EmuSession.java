package dev.craftboy.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.locks.LockSupport;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/** Ejecuta el emulador en su propio hilo para que no dependa de los FPS de Minecraft. */
public final class EmuSession {
	private static EmuSession current;

	private final Libretro core;
	private final Path sav, state;
	private final ConcurrentLinkedQueue<Runnable> tasks = new ConcurrentLinkedQueue<>();
	private final Thread thread;
	private volatile boolean running = true;
	private byte[] lastSaved;
	private SourceDataLine line;
	public volatile String message = "";
	public volatile boolean paused;

	public static EmuSession start(Path rom) throws IOException {
		stopCurrent(); // mGBA solo admite una partida a la vez
		current = new EmuSession(rom);
		return current;
	}

	public static void stopCurrent() {
		if (current != null) current.stop();
		current = null;
	}

	private EmuSession(Path rom) throws IOException {
		String name = rom.getFileName().toString();
		sav = Folders.saves().resolve(name + ".sav");
		state = Folders.saves().resolve(name + ".state");
		core = new Libretro(Folders.core(), rom, Folders.saves());
		try {
			if (Files.exists(sav)) core.loadSaveRam(Files.readAllBytes(sav));
		} catch (IOException e) {
			core.close(); // no jugar encima de una partida que no se pudo leer
			throw e;
		}
		lastSaved = core.saveRam();
		openAudio();
		thread = new Thread(this::loop, "CraftBoy-emulador");
		thread.setDaemon(true);
		thread.start();
	}

	private void openAudio() {
		try {
			AudioFormat format = new AudioFormat((float) core.sampleRate, 16, 2, true, false);
			line = AudioSystem.getSourceDataLine(format);
			line.open(format, (int) (core.sampleRate / 8) * 4);
			line.start();
			core.setAudioSink(pcm -> line.write(pcm, 0, Math.min(pcm.length, line.available()) & ~3));
		} catch (Exception e) {
			message = "Sin audio: " + e.getMessage();
		}
	}

	private void loop() {
		long frameNanos = (long) (1_000_000_000L / core.fps);
		long next = System.nanoTime();
		int frames = 0;
		while (running) {
			Runnable task;
			while ((task = tasks.poll()) != null) task.run();
			if (!paused) {
				core.run();
				if (++frames % 300 == 0) writeSave();
			}
			next += frameNanos;
			long wait = next - System.nanoTime();
			if (wait > 0) LockSupport.parkNanos(wait);
			else if (wait < -200_000_000L) next = System.nanoTime();
		}
		writeSave();
		core.close();
	}

	public void setButtons(int mask) { core.setButtons(mask); }

	public void copyFrame(byte[] target) {
		if (running) core.copyFrame(target);
	}

	public void quickSave() {
		tasks.add(() -> {
			byte[] data = core.saveState();
			message = data != null && write(state, data) ? "Estado guardado" : "No se pudo guardar";
		});
	}

	public void quickLoad() {
		tasks.add(() -> {
			try {
				message = Files.exists(state) && core.loadState(Files.readAllBytes(state)) ? "Estado cargado" : "No hay estado válido";
			} catch (IOException e) {
				message = "Error al cargar: " + e.getMessage();
			}
		});
	}

	private void writeSave() {
		byte[] ram = core.saveRam();
		if (ram != null && !Arrays.equals(ram, lastSaved) && write(sav, ram)) lastSaved = ram;
	}

	/** Escribe en un temporal y luego sustituye, para no corromper la partida. */
	private boolean write(Path file, byte[] data) {
		try {
			Path temp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.write(temp, data);
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
			return true;
		} catch (IOException e) {
			message = "Error al guardar: " + e.getMessage();
			return false;
		}
	}

	private void stop() {
		running = false;
		try { thread.join(3000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
		if (line != null) line.close();
	}
}
