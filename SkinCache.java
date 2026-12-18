package dev.flay.streamgames.render;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import dev.flay.streamgames.game.CharacterPool;
import dev.flay.streamgames.util.Log;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Resolves a Minecraft name to its public skin the same way the vanilla client does
 * (Mojang profile API + session server + Minecraft's own SkinManager). Results are cached; while
 * loading or on failure a random built-in character is used. Names only come from what viewers typed in
 * chat; nothing is read from the server or from players in the world.
 */
public final class SkinCache {
	public record Skin(Identifier texture, boolean slim) {}

	private static final Map<String, Skin> CACHE = new ConcurrentHashMap<>();
	private static final Map<String, Boolean> REQUESTED = new ConcurrentHashMap<>();
	private static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> {
		Thread t = new Thread(r, "FlayStream-Skins");
		t.setDaemon(true);
		return t;
	});
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

	private SkinCache() {}

	/** Bundled skin slot for the streamer (Hide and Seek seeker / Hunt hunter). */
	public static final Identifier STREAMER_SKIN = Identifier.fromNamespaceAndPath("flaystream", "textures/skin/streamer.png");
	private static Boolean streamerSkinPresent;

	private static boolean streamerSkinPresent() {
		if (streamerSkinPresent == null) {
			try {
				streamerSkinPresent = Minecraft.getInstance().getResourceManager().getResource(STREAMER_SKIN).isPresent();
			} catch (Exception e) {
				streamerSkinPresent = false;
			}
		}
		return streamerSkinPresent;
	}

	public static Skin get(String name) {
		if (name.equalsIgnoreCase(dev.flay.streamgames.config.ConfigManager.get().fixedSeeker) && streamerSkinPresent())
			return new Skin(STREAMER_SKIN, dev.flay.streamgames.config.ConfigManager.get().streamerSkinSlim);
		if (dev.flay.streamgames.config.ConfigManager.get().randomCharacters) return fallback(name);
		String key = name.toLowerCase(Locale.ROOT);
		Skin s = CACHE.get(key);
		if (s != null) return s;
		if (name.matches("[A-Za-z0-9_]{3,16}") && !CharacterPool.SAMPLE_NAMES.contains(name) && REQUESTED.putIfAbsent(key, Boolean.TRUE) == null) POOL.execute(() -> load(name, key));
		return fallback(name);
	}

	// ---- random characters: the skins built into Minecraft, shared out without quick repeats
	private static CharacterPool<Skin> pool;
	private static final Map<String, Skin> ASSIGNED = new ConcurrentHashMap<>();

	/** Every player name keeps its random character until the next giveaway. */
	private static Skin fallback(String name) { return ASSIGNED.computeIfAbsent(name.toLowerCase(Locale.ROOT), k -> randomCharacter()); }

	private static synchronized Skin randomCharacter() {
		if (pool == null) {
			// the same character exists with slim and wide arms: keep one of each, so nobody looks alike
			Map<String, Skin> all = new java.util.LinkedHashMap<>();
			for (int i = 0; i < 400; i++) {
				Skin s = toSkin(DefaultPlayerSkin.get(new UUID(i * 7919L, i * 104729L)));
				String path = String.valueOf(s.texture());
				all.putIfAbsent(path.substring(path.lastIndexOf('/') + 1), s);
			}
			pool = new CharacterPool<>(new java.util.ArrayList<>(all.values()), new java.util.Random());
			if (pool.isEmpty()) Log.warn("No built-in characters found, using the standard one");
		}
		Skin s = pool.next();
		return s != null ? s : toSkin(DefaultPlayerSkin.get(new UUID(0, 0)));
	}

	/** New giveaway, new random characters. */
	public static synchronized void shuffleCharacters() {
		ASSIGNED.clear();
		pool = null;
	}

	private static Skin toSkin(PlayerSkin skin) {
		return new Skin(skin.body().texturePath(), skin.model() == net.minecraft.world.entity.player.PlayerModelType.SLIM);
	}

	private static void load(String name, String key) {
		try {
			HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.mojang.com/users/profiles/minecraft/" + name))
					.timeout(Duration.ofSeconds(8)).GET().build();
			HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
			if (res.statusCode() != 200) {
				Log.debug("no profile for " + name + " (" + res.statusCode() + ")");
				return;
			}
			JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
			String raw = o.get("id").getAsString();
			UUID uuid = UUID.fromString(raw.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5"));
			Minecraft mc = Minecraft.getInstance();
			var result = mc.services().sessionService().fetchProfile(uuid, false);
			if (result == null) return;
			GameProfile profile = result.profile();
			mc.getSkinManager().get(profile).thenAccept(opt -> {
				Optional<PlayerSkin> skin = opt;
				skin.ifPresent(s -> CACHE.put(key, toSkin(s)));
			});
		} catch (Exception e) {
			Log.debug("skin lookup failed for " + name + ": " + e);
		}
	}
}
