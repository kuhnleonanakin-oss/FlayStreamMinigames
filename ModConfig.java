package dev.flay.streamgames.config;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.game.GameType;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The single central settings object. Every tab, the HUD, the arena and the chat integration read
 * from and write to this instance; it is saved to config/flaystream/config.json.
 */
public class ModConfig {
	public enum CharSize { SMALL, MEDIUM, LARGE }
	public enum Backdrop { BLUR, DIM, NONE }

	// ---------------------------------------------------------------- general
	public Lang.Language language = Lang.Language.EN;
	public boolean autoSave = true;
	public boolean sounds = true;
	public float soundVolume = 0.8f;
	public boolean notifications = true;
	public boolean notificationSound = true;
	public boolean debug = false;
	public boolean streamerMode = false;     // privacy: masks channel / client id / linked twitch names
	public int maxDrawnCharacters = 60;      // performance
	public boolean reduceEffects = false;    // performance

	// ---------------------------------------------------------------- style / look
	public List<StyleTheme> themes = new ArrayList<>();
	public String activeTheme = "Cloud";
	/** Raised when defaults change in a way older configs should follow once. */
	public int configVersion = 0;
	public Backdrop backdrop = Backdrop.DIM;
	public float backdropOpacity = 0.6f;
	public float animationIntensity = 1f;     // 0 = off .. 1.5 = lively
	public boolean glowEffects = true;
	public boolean animatedBackground = true;
	public boolean tooltips = true;

	// game visuals
	public boolean particles = true;
	public boolean nameTags = true;
	public float animationSpeed = 1.0f;
	public CharSize charSize = CharSize.MEDIUM;
	public boolean fullscreenGames = true;
	/** Everybody gets a random built-in Minecraft character instead of their own skin. */
	public boolean randomCharacters = false;

	// winner popup
	public enum PopupPosition { CENTER, TOP, BOTTOM }
	public int popupSeconds = 8;
	public boolean popupAnimation = true;
	public float popupScale = 1f;
	public PopupPosition popupPosition = PopupPosition.CENTER;

	// ---------------------------------------------------------------- HUD
	public boolean hudVisible = true;
	public HudLayout hud = new HudLayout();
	/** The streamer's own saved HUD presets (look + position). */
	public java.util.Map<String, HudLayout> hudPresets = new LinkedHashMap<>();

	// ---------------------------------------------------------------- chats / twitch
	public boolean twitchEnabled = true;
	public String twitchChannel = "";
	public String twitchClientId = "";
	@com.google.gson.annotations.JsonAdapter(SecretStore.Adapter.class)
	public String twitchAccessToken = "";
	@com.google.gson.annotations.JsonAdapter(SecretStore.Adapter.class)
	public String twitchRefreshToken = "";
	public String twitchLogin = "";
	public boolean twitchAutoConnect = true;
	/** TikTok LIVE chat by username (off until the streamer connects). */
	public boolean tiktokEnabled = false;
	/** The streamer confirmed that TikTok works through an unofficial community library. */
	public boolean tiktokAccepted = false;
	/** Connect again by itself when Minecraft starts (only when it was connected before). */
	public boolean youtubeAutoConnect = true;
	public boolean tiktokAutoConnect = false;
	public String tiktokUser = "";
	// youtube: channel handle + free API key (official YouTube Data API, public live chat only)
	public boolean youtubeEnabled = false;
	/** YouTube channel handle, e.g. "@Flay_W". */
	public String youtubeHandle = "";
	/** Free YouTube Data API key (public data only; stored encrypted on this PC). */
	@com.google.gson.annotations.JsonAdapter(SecretStore.Adapter.class)
	public String youtubeApiKey = "";
	/** Join prefix: viewers type the prefix directly followed by their Minecraft name, e.g. "!!Steve". */
	public String cmdJoin = "!!";
	public String cmdLeave = "!leave";
	public String ignoredUsers = "nightbot, streamelements, moobot, fossabot";

	// twitch login (lowercase) -> minecraft IGN
	public Map<String, String> linkedAccounts = new LinkedHashMap<>();

	// ---------------------------------------------------------------- game
	public GameType selectedGame = GameType.DOORS;
	public GameSettings settings = new GameSettings();
	public String giveawayTitle = "";
	public String giveawayDescription = "";
	/** Personal bests, e.g. "parkour:steve" -> seconds. */
	public Map<String, Float> personalBests = new LinkedHashMap<>();
	/** Most recently played games, newest first. */
	public List<GameType> recentGames = new ArrayList<>();
	/** Favourite minigames (shown first). */
	public List<GameType> favorites = new ArrayList<>();
	/** Hide and Seek seeker and Hunt hunter: always this name (and the bundled streamer skin). */
	public String fixedSeeker = "Flay_W";
	/** The bundled streamer skin uses the slim (Alex) arms. */
	public boolean streamerSkinSlim = false;

	// ---------------------------------------------------------------- helpers

	/** What viewers have to type, e.g. "!!username". */
	public String joinExample() { return joinExample(Lang.t("join.sample")); }

	public String joinExample(String name) {
		boolean needsSpace = !cmdJoin.isEmpty() && Character.isLetterOrDigit(cmdJoin.charAt(cmdJoin.length() - 1));
		return cmdJoin + (needsSpace ? " " : "") + name;
	}

	public StyleTheme theme() {
		for (StyleTheme t : themes) if (t.name.equals(activeTheme)) return t;
		return themes.get(0);
	}

	public StyleTheme findTheme(String name) {
		for (StyleTheme t : themes) if (t.name.equalsIgnoreCase(name)) return t;
		return null;
	}

	/** The prize every winner gets. */
	public String prize() {
		return settings.prize == null || settings.prize.isBlank() ? "?" : settings.prize.trim();
	}

	/** Name of the streamer's own colours (created by the first change in the DESIGN tab). */
	public static final String CUSTOM = "My design";

	/** The theme the DESIGN tab edits: built-in designs are copied first and stay unchanged. */
	public StyleTheme editableTheme() {
		StyleTheme t = theme();
		if (t.name.equals(CUSTOM)) return t;
		StyleTheme copy = t.copy(CUSTOM);
		themes.removeIf(x -> x.name.equals(CUSTOM));
		themes.add(copy);
		activeTheme = CUSTOM;
		return copy;
	}

	/** The selectable built-in designs. */
	public static final String[] STYLE_NAMES = {"Cloud", "Modern Dark", "Minimal", "Glass", "Neon", "Classic", "AMOLED"};

	public static List<StyleTheme> builtInThemes() {
		List<StyleTheme> l = new ArrayList<>();
		StyleTheme cloud = StyleTheme.preset("Cloud", 0xFF3BE05A, false);
		cloud.primary = 0xFFB14CFF; cloud.secondary = 0xFF3D8BFF; cloud.background = 0xFF060616; cloud.surface = 0xFF0E0F26;
		cloud.borderColor = 0xFF4A3FA8; cloud.text = 0xFFF4F2FF; cloud.hover = 0xFF7A5CFF; cloud.glow = 0xFF8A3CFF;
		cloud.radius = 4; cloud.border = StyleTheme.Border.ACCENT; cloud.buttons = StyleTheme.ButtonStyle.FILLED;
		cloud.panelOpacity = 0.96f;
		l.add(cloud);

		StyleTheme dark = StyleTheme.preset("Modern Dark", 0xFF2EE6F0, false);
		dark.background = 0xFF0C1826; dark.surface = 0xFF122437; dark.text = 0xFFE6F7FF;
		dark.radius = 3; dark.buttons = StyleTheme.ButtonStyle.SOFT;
		l.add(dark);

		StyleTheme minimal = StyleTheme.preset("Minimal", 0xFFE6E8EB, false);
		minimal.background = 0xFF16181B; minimal.surface = 0xFF1C1F23; minimal.text = 0xFFE9ECEF;
		minimal.radius = 2; minimal.border = StyleTheme.Border.NONE; minimal.buttons = StyleTheme.ButtonStyle.OUTLINE;
		minimal.animation = StyleTheme.Animation.SNAPPY;
		l.add(minimal);

		StyleTheme glass = StyleTheme.preset("Glass", 0xFF9AD8FF, false);
		glass.background = 0xFF1A2433; glass.surface = 0xFF26334A; glass.text = 0xFFF2F8FF;
		glass.radius = 6; glass.panelOpacity = 0.62f; glass.blur = true; glass.buttons = StyleTheme.ButtonStyle.SOFT;
		l.add(glass);

		StyleTheme neon = StyleTheme.preset("Neon", 0xFFFF3EC8, false);
		neon.background = 0xFF0A0614; neon.surface = 0xFF140C26; neon.text = 0xFFF6E9FF;
		neon.radius = 3; neon.border = StyleTheme.Border.ACCENT; neon.buttons = StyleTheme.ButtonStyle.OUTLINE;
		neon.typography = StyleTheme.TextStyle.SHADOW;
		l.add(neon);

		StyleTheme classic = StyleTheme.preset("Classic", 0xFF7FCB5A, false);
		classic.background = 0xFF2B2B2B; classic.surface = 0xFF3C3C3C; classic.text = 0xFFFFFFFF;
		classic.radius = 0; classic.buttons = StyleTheme.ButtonStyle.FILLED; classic.typography = StyleTheme.TextStyle.SHADOW;
		classic.animation = StyleTheme.Animation.NONE;
		l.add(classic);

		StyleTheme amoled = StyleTheme.preset("AMOLED", 0xFF35D07F, false);
		amoled.background = 0xFF000000; amoled.surface = 0xFF0A0A0A; amoled.text = 0xFFFFFFFF;
		amoled.radius = 3; amoled.panelOpacity = 1f; amoled.buttons = StyleTheme.ButtonStyle.SOFT;
		l.add(amoled);
		return l;
	}

	void sanitize() {
		if (language == null) language = Lang.Language.EN;
		autoSave = true; // there is no save button in the simple interface
		notifications = true; // notifications are switched in the HUD tab
		if (charSize == null) charSize = CharSize.MEDIUM;
		if (backdrop == null) backdrop = Backdrop.DIM;
		if (selectedGame == null) selectedGame = GameType.DOORS;
		if (settings == null) settings = new GameSettings();
		settings.sanitize();
		if (hud == null) hud = new HudLayout();
		hud.sanitize();
		if (hudPresets == null) hudPresets = new LinkedHashMap<>();
		hudPresets.values().removeIf(java.util.Objects::isNull);
		hudPresets.values().forEach(HudLayout::sanitize);
		if (themes == null) themes = new ArrayList<>();
		themes.removeIf(java.util.Objects::isNull);
		// make sure all six design styles exist (older configs may lack some)
		for (StyleTheme b : builtInThemes()) if (findTheme(b.name) == null) themes.add(b);
		themes.forEach(StyleTheme::sanitize);
		if (configVersion < 1) {
			configVersion = 1;
			activeTheme = "Cloud"; // the new look; the former designs stay selectable in DESIGN
		}
		if (activeTheme == null || findTheme(activeTheme) == null) activeTheme = themes.get(0).name;
		if (linkedAccounts == null) linkedAccounts = new LinkedHashMap<>();
		if (cmdJoin == null || cmdJoin.isBlank() || cmdJoin.equals("!join")) cmdJoin = "!!";
		if (cmdLeave == null || cmdLeave.isBlank()) cmdLeave = "!leave";
		if (fixedSeeker == null || fixedSeeker.isBlank() || fixedSeeker.equals("play_flay_w")) fixedSeeker = "Flay_W";
		ignoredUsers = nn(ignoredUsers);
		tiktokUser = nn(tiktokUser);
		youtubeHandle = nn(youtubeHandle); youtubeApiKey = nn(youtubeApiKey);
		twitchChannel = nn(twitchChannel); twitchClientId = nn(twitchClientId);
		twitchAccessToken = nn(twitchAccessToken); twitchRefreshToken = nn(twitchRefreshToken); twitchLogin = nn(twitchLogin);
		animationSpeed = HudLayout.clampF(animationSpeed, 0.5f, 2f);
		popupSeconds = Math.max(3, Math.min(30, popupSeconds));
		popupScale = HudLayout.clampF(popupScale, 0.6f, 1.5f);
		if (popupPosition == null) popupPosition = PopupPosition.CENTER;
		soundVolume = HudLayout.clampF(soundVolume, 0f, 1f);
		backdropOpacity = HudLayout.clampF(backdropOpacity, 0f, 0.95f);
		animationIntensity = HudLayout.clampF(animationIntensity, 0f, 1.5f);
		maxDrawnCharacters = Math.max(10, Math.min(100, maxDrawnCharacters));
		if (favorites == null) favorites = new ArrayList<>();
		favorites.removeIf(java.util.Objects::isNull);
		if (recentGames == null) recentGames = new ArrayList<>();
		recentGames.removeIf(java.util.Objects::isNull);
		if ("GIVEAWAY".equals(giveawayTitle) || giveawayTitle == null) giveawayTitle = ""; // empty = translated default
		if (personalBests == null) personalBests = new LinkedHashMap<>();
	}

	private static String nn(String s) { return s == null ? "" : s; }
}
