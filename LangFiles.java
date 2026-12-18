package dev.flay.streamgames.i18n;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.flay.streamgames.util.Log;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/** Loads the German and English translation files from the mod jar. */
public final class LangFiles {
	private LangFiles() {}

	public static void load() {
		Map<Lang.Language, Map<String, String>> all = new EnumMap<>(Lang.Language.class);
		for (Lang.Language l : Lang.Language.values()) all.put(l, read(l.name().toLowerCase(Locale.ROOT)));
		Lang.install((l, key) -> all.get(l).get(key));
	}

	private static Map<String, String> read(String code) {
		String path = "/assets/flaystream/i18n/" + code + ".json";
		try (InputStream in = LangFiles.class.getResourceAsStream(path)) {
			if (in == null) throw new IllegalStateException("missing");
			Map<String, String> m = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), new TypeToken<Map<String, String>>() {}.getType());
			return m == null ? Map.of() : m;
		} catch (Exception e) {
			Log.error("Could not load translations " + path, e);
			return Map.of();
		}
	}
}
