package dev.flay.streamgames.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Recent activity / system notifications shown on the dashboard. Client thread only. */
public final class ActivityLog {
	public enum Kind { INFO, JOIN, GAME, TWITCH, WARN }

	public record Entry(long time, Kind kind, String text) {}

	private static final List<Entry> ENTRIES = new ArrayList<>();

	private ActivityLog() {}

	public static void add(Kind kind, String text) {
		ENTRIES.add(0, new Entry(System.currentTimeMillis(), kind, text));
		while (ENTRIES.size() > 60) ENTRIES.remove(ENTRIES.size() - 1);
		if (dev.flay.streamgames.config.ConfigManager.get().debug) dev.flay.streamgames.util.Log.info("[activity] " + kind + " " + text);
	}

	public static List<Entry> all() { return Collections.unmodifiableList(ENTRIES); }

	public static void clear() { ENTRIES.clear(); }
}
