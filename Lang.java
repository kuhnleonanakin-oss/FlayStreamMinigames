package dev.flay.streamgames.i18n;

/**
 * Language manager. Every visible text of Cloud is a key; the texts live in two separate files,
 * {@code assets/flaystream/i18n/en.json} and {@code de.json}. Switching applies at once because all
 * screens ask for their texts while drawing. Missing German texts fall back to English, unknown
 * keys to the key itself.
 */
public final class Lang {
	public enum Language { EN, DE }

	/** Where the texts come from (JSON files in the mod, a script in the OBS overlay). */
	public interface Source {
		/** @return the text or null when this language does not have the key */
		String get(Language language, String key);
	}

	private static Language current = Language.EN;
	private static Source source = (l, k) -> null;

	private Lang() {}

	public static void install(Source s) { source = s; }
	public static void set(Language l) { current = l == null ? Language.EN : l; }
	public static Language get() { return current; }

	/** Translate a key, then replace {0}, {1}, ... with args. */
	public static String t(String key, Object... args) {
		String s = source.get(current, key);
		if (s == null && current != Language.EN) s = source.get(Language.EN, key);
		if (s == null) s = key;
		for (int i = 0; i < args.length; i++) s = s.replace("{" + i + "}", String.valueOf(args[i]));
		return s;
	}

	/** Like {@link #t} for counted things: uses "key.one" for exactly one. */
	public static String n(String key, int count) { return t(count == 1 ? key + ".one" : key, count); }

	public static boolean has(String key) { return source.get(Language.EN, key) != null; }
}
