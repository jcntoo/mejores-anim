package dev.craftboy.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import net.fabricmc.loader.api.FabricLoader;

/** mods/roms, con las subcarpetas core (emulador) y saves (partidas). */
public final class Folders {
	public static Path roms() { return FabricLoader.getInstance().getGameDir().resolve("mods").resolve("roms"); }
	public static Path saves() { return roms().resolve("saves"); }

	public static Path core() {
		String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
		String ext = os.contains("win") ? "dll" : os.contains("mac") ? "dylib" : "so";
		return roms().resolve("core").resolve("mgba_libretro." + ext);
	}

	public static void create() {
		try {
			Files.createDirectories(saves());
			Files.createDirectories(core().getParent());
		} catch (IOException e) {
			throw new RuntimeException("No se pudo crear mods/roms", e);
		}
	}

	public static List<Path> listRoms() {
		try (Stream<Path> files = Files.list(roms())) {
			return files.filter(Files::isRegularFile)
					.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).matches(".*\\.(gba|gbc|gb)"))
					.sorted().toList();
		} catch (IOException e) {
			return List.of();
		}
	}
}
