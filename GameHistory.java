package dev.flay.streamgames.history;

import com.google.gson.reflect.TypeToken;
import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.game.GameType;
import dev.flay.streamgames.util.Log;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Finished giveaways, newest first. The same record feeds the winner popup and the Winner History. Stored in history.json. */
public final class GameHistory {
	public static class Winner {
		public int place;
		public String ign;
		public String prize;
		/** "Twitch", "YouTube", "TikTok" or null (older records). */
		public String platform;
		/** Seconds survived in the game (0 in older records). */
		public float survived;

		public Winner(int place, String ign, String prize, String platform, float survived) {
			this.place = place;
			this.ign = ign;
			this.prize = prize;
			this.platform = platform;
			this.survived = survived;
		}
	}

	public static class Record {
		public long time;
		public GameType game;
		public int participants;
		/** Real length of the game in seconds, including added time. */
		public int seconds;
		public List<String> players = new ArrayList<>();
		public List<Winner> winners = new ArrayList<>();

		/** What was won (the same for every place). */
		public String prizeText() { return winners.isEmpty() || winners.get(0).prize == null ? "" : winners.get(0).prize; }
	}

	private static final int MAX = 300;
	private static final List<Record> records = new ArrayList<>();

	private GameHistory() {}

	private static Path file() { return ConfigManager.dir().resolve("history.json"); }

	public static void load() {
		records.clear();
		try {
			if (Files.exists(file())) {
				List<Record> l = ConfigManager.GSON.fromJson(Files.readString(file(), StandardCharsets.UTF_8),
						new TypeToken<List<Record>>() {}.getType());
				if (l != null) for (Record r : l) if (r != null && r.game != null && r.winners != null) records.add(r);
			}
		} catch (Exception e) {
			Log.warn("Could not read history: " + e.getMessage());
		}
	}

	public static void add(Record r) {
		records.add(0, r);
		while (records.size() > MAX) records.remove(records.size() - 1);
		save();
	}

	public static void clear() {
		records.clear();
		save();
	}

	public static List<Record> all() { return Collections.unmodifiableList(records); }

	private static void save() { ConfigManager.writeAtomic(file(), ConfigManager.GSON.toJson(records)); }
}
