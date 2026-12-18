package dev.flay.streamgames.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.util.Log;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.stream.Stream;

/**
 * Loads and saves the central {@link ModConfig}. Also provides undo (snapshots of earlier states),
 * backups, restore, reset to defaults and export/import.
 */
public final class ConfigManager {
	public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("flaystream");
	private static final Path FILE = DIR.resolve("config.json");
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

	private static ModConfig config = new ModConfig();
	private static final Deque<String> undo = new ArrayDeque<>();
	private static String lastSaved = "";
	private static boolean dirty = false;

	private ConfigManager() {}

	public static ModConfig get() { return config; }
	public static Path dir() { return DIR; }
	public static boolean dirty() { return dirty; }
	public static boolean canUndo() { return dirty || !undo.isEmpty(); }

	public static void load() {
		dev.flay.streamgames.i18n.LangFiles.load();
		try {
			if (Files.exists(FILE)) {
				ModConfig c = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), ModConfig.class);
				if (c != null) config = c;
			}
		} catch (Exception e) {
			Log.warn("Could not read config, using defaults: " + e.getMessage());
			config = new ModConfig();
		}
		apply();
		save();
		undo.clear();
	}

	private static void apply() {
		config.sanitize();
		Lang.set(config.language);
	}

	/** Called by every setting widget after a change. Takes effect at once; the file is written a moment later. */
	public static void changed() {
		config.sanitize();
		Lang.set(config.language);
		dirty = true;
		dirtySince = System.currentTimeMillis();
	}

	private static long dirtySince;

	/** Client tick: writes changes shortly after the last one (dragging a slider is one save, not hundreds). */
	public static void tick() {
		if (dirty && System.currentTimeMillis() - dirtySince > 400) save();
	}

	public static void save() {
		String json = GSON.toJson(config);
		if (!lastSaved.isEmpty() && !lastSaved.equals(json)) {
			undo.push(lastSaved);
			while (undo.size() > 30) undo.removeLast();
		}
		lastSaved = json;
		dirty = false;
		writeAtomic(FILE, json);
	}

	/** Restores the state before the last saved change. */
	public static boolean undo() {
		if (dirty) save();
		if (undo.isEmpty()) return false;
		String prev = undo.pop();
		ModConfig c = GSON.fromJson(prev, ModConfig.class);
		if (c == null) return false;
		config = c;
		apply();
		lastSaved = prev;
		writeAtomic(FILE, prev);
		return true;
	}

	public static void resetToDefaults() {
		ModConfig fresh = new ModConfig();
		// keep login, links and channel so a reset never logs the streamer out by surprise
		fresh.twitchChannel = config.twitchChannel;
		fresh.twitchClientId = config.twitchClientId;
		fresh.twitchAccessToken = config.twitchAccessToken;
		fresh.twitchRefreshToken = config.twitchRefreshToken;
		fresh.twitchLogin = config.twitchLogin;
		fresh.youtubeHandle = config.youtubeHandle;
		fresh.youtubeApiKey = config.youtubeApiKey;
		fresh.tiktokUser = config.tiktokUser;
		fresh.linkedAccounts = config.linkedAccounts;
		fresh.language = config.language;
		config = fresh;
		apply();
		save();
	}

	public static Path backupDir() { return DIR.resolve("backups"); }
	public static Path exportDir() { return DIR.resolve("exports"); }

	/** Writes a backup without tokens. Returns the file. */
	public static Path backup() {
		ModConfig copy = GSON.fromJson(GSON.toJson(config), ModConfig.class);
		copy.twitchAccessToken = "";
		copy.twitchRefreshToken = "";
		copy.youtubeApiKey = "";
		Path f = backupDir().resolve("config_" + LocalDateTime.now().format(STAMP) + ".json");
		writeAtomic(f, GSON.toJson(copy));
		return f;
	}

	public static List<Path> backups() {
		List<Path> l = new ArrayList<>();
		if (!Files.isDirectory(backupDir())) return l;
		try (Stream<Path> s = Files.list(backupDir())) {
			s.filter(p -> p.toString().endsWith(".json")).sorted((a, b) -> b.getFileName().toString().compareTo(a.getFileName().toString())).forEach(l::add);
		} catch (IOException e) {
			Log.warn("Could not list backups: " + e.getMessage());
		}
		return l;
	}

	/** Restore settings from a backup (keeps the current Twitch login). */
	public static boolean restore(Path file) {
		try {
			ModConfig c = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), ModConfig.class);
			if (c == null) return false;
			c.twitchAccessToken = config.twitchAccessToken;
			c.twitchRefreshToken = config.twitchRefreshToken;
			c.twitchLogin = config.twitchLogin;
			c.youtubeApiKey = config.youtubeApiKey;
			config = c;
			apply();
			save();
			return true;
		} catch (Exception e) {
			Log.warn("Restore failed: " + e.getMessage());
			return false;
		}
	}

	public static Path export(String baseName, String ext, String content) {
		Path f = exportDir().resolve(baseName + "_" + LocalDateTime.now().format(STAMP) + "." + ext);
		writeAtomic(f, content);
		return f;
	}

	public static void writeAtomic(Path file, String json) {
		try {
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, json, StandardCharsets.UTF_8);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			try {
				Files.writeString(file, json, StandardCharsets.UTF_8);
			} catch (IOException e2) {
				Log.error("Could not save " + file + ": " + e2.getMessage());
			}
		}
	}
}
