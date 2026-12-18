package dev.flay.streamgames.ui.tab;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.config.ModConfig;
import dev.flay.streamgames.core.ClientBridge;
import dev.flay.streamgames.core.StreamGames;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.render.Icons;
import dev.flay.streamgames.tiktok.TikTokChat;
import dev.flay.streamgames.twitch.TwitchChatClient;
import dev.flay.streamgames.ui.BaseScreen;
import dev.flay.streamgames.ui.Theme;
import dev.flay.streamgames.ui.widget.Button;
import dev.flay.streamgames.ui.widget.TextField;
import dev.flay.streamgames.youtube.YouTubeClient;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Accounts: one card per platform with its real connection status, the connected channel, a
 * plain-language error, connect / disconnect / reconnect and "connect when Minecraft starts".
 */
public class AccountsTab extends Tab {
	private static final int TWITCH = 0xFFA24BFF, YOUTUBE = 0xFFFF3350, TIKTOK = 0xFF25F4EE, OK = 0xFF3BE07A;
	private static final int H = 80;
	private final int[] cardY = new int[3];
	private String builtState = "";

	@Override public String titleKey() { return "nav.accounts"; }
	@Override public String subtitleKey() { return "sub.accounts"; }
	@Override public String icon() { return "users"; }

	private static String stateKey() {
		return StreamGames.twitch().status() + "|" + StreamGames.youtube().status() + "|" + StreamGames.tiktok().status();
	}

	@Override
	public boolean needsRebuild() { return !stateKey().equals(builtState); }

	@Override
	protected void build() {
		ModConfig c = ConfigManager.get();
		builtState = stateKey();
		for (int i = 0; i < 3; i++) cardY[i] = y + i * (H + 8);
		int fx = x + 14, fw = w - 14 - 118;

		TextField tw = input(0, fx, fw, () -> c.twitchChannel, v -> c.twitchChannel = v.replace("#", "").replace("@", "").trim().toLowerCase(Locale.ROOT), "tw.channelPh");
		tw.filter = ch -> Character.isLetterOrDigit(ch) || ch == '_';
		tw.maxLength = 25;
		tw.onEnter = AccountsTab::connectTwitch;
		controls(0, TWITCH, StreamGames.twitch().status() != TwitchChatClient.Status.DISCONNECTED, AccountsTab::connectTwitch, () -> {
			c.twitchEnabled = false;
			StreamGames.twitch().disconnect();
		}, () -> c.twitchAutoConnect, v -> c.twitchAutoConnect = v);

		int key = Math.min(150, fw / 2);
		TextField yt = input(1, fx, fw - key - 4, () -> c.youtubeHandle, v -> c.youtubeHandle = v.trim(), "yt.handlePh");
		yt.maxLength = 40;
		yt.onEnter = AccountsTab::connectYouTube;
		TextField yk = input(1, fx + fw - key, key, () -> c.youtubeApiKey, v -> c.youtubeApiKey = v.trim(), "yt.keyPh");
		yk.maxLength = 60;
		yk.masked = () -> true;
		yk.boxIcon = "lock";
		yk.onEnter = AccountsTab::connectYouTube;
		yk.tip(() -> Lang.t("yt.keyHelp"));
		button(fx + fw - key, cardY[1] + 23, key, 12, () -> Lang.t("yt.getKey"), Button.Style.GHOST,
				() -> ClientBridge.openUrl("https://console.cloud.google.com/apis/library/youtube.googleapis.com")).tip(() -> Lang.t("yt.keyHelp"));
		controls(1, YOUTUBE, StreamGames.youtube().status() != YouTubeClient.Status.OFF, AccountsTab::connectYouTube, () -> {
			c.youtubeEnabled = false;
			StreamGames.youtube().disconnect();
		}, () -> c.youtubeAutoConnect, v -> c.youtubeAutoConnect = v);

		TextField tt = input(2, fx, fw, () -> c.tiktokUser, v -> c.tiktokUser = v.replace("@", "").trim(), "tt.userPh");
		tt.maxLength = 32;
		tt.filter = ch -> Character.isLetterOrDigit(ch) || ch == '_' || ch == '.' || ch == '@';
		tt.onEnter = this::askTikTok;
		controls(2, TIKTOK, StreamGames.tiktok().status() != TikTokChat.Status.OFF, this::askTikTok, () -> {
			c.tiktokEnabled = false;
			StreamGames.tiktok().disconnect();
		}, () -> c.tiktokAutoConnect, v -> c.tiktokAutoConnect = v);
		noteWrapped(() -> Lang.t("acc.privacy"), x, cardY[2] + H + 6, w);
	}

	private TextField input(int card, int fx, int fw, Supplier<String> get, Consumer<String> set, String placeholder) {
		TextField f = field(fx, cardY[card] + 37, fw, null, get, set, placeholder);
		f.masked = () -> ConfigManager.get().streamerMode;
		return f;
	}

	/** Connect, or disconnect + reconnect, on the right; the start-up switch above them. */
	private void controls(int card, int brand, boolean on, Runnable connect, Runnable disconnect, BooleanSupplier auto, Consumer<Boolean> setAuto) {
		int bx = x + w - 110, by = cardY[card] + 35;
		if (on) {
			button(bx, by - 2, 102, 14, () -> Lang.t("btn.disconnect"), Button.Style.DANGER, () -> {
				disconnect.run();
				ConfigManager.changed();
				screen.rebuildSoon();
			});
			button(bx, by + 15, 102, 14, () -> Lang.t("btn.reconnect"), Button.Style.SECONDARY, connect).icon("reset", brand);
		} else {
			button(bx, by - 2, 102, 22, () -> Lang.t("btn.connectNow"), Button.Style.BRAND, connect).brand(brand).icon("link", 0);
		}
		toggle(x + w - 176, cardY[card] + 7, 168, "acc.auto", auto, setAuto);
	}

	/** Connect to the Twitch chat of the typed channel (official chat, read-only, no login). */
	public static void connectTwitch() {
		ModConfig c = ConfigManager.get();
		if (c.twitchChannel.isBlank()) { toast(Lang.t("tw.needChannel")); return; }
		c.twitchEnabled = true;
		ConfigManager.changed();
		StreamGames.connectTwitch();
	}

	public static void connectYouTube() {
		ModConfig c = ConfigManager.get();
		if (c.youtubeHandle.isBlank()) { toast(Lang.t("yt.err.needHandle")); return; }
		if (c.youtubeApiKey.isBlank()) { toast(Lang.t("yt.err.needKey")); return; }
		c.youtubeEnabled = true;
		ConfigManager.changed();
		StreamGames.youtube().connect(c.youtubeHandle, c.youtubeApiKey);
	}

	/** TikTok has no official API: the streamer has to agree once before the library is used at all. */
	private void askTikTok() {
		ModConfig c = ConfigManager.get();
		if (c.tiktokUser.isBlank()) { toast(Lang.t("tt.needUser")); return; }
		Runnable go = () -> {
			c.tiktokAccepted = true;
			c.tiktokEnabled = true;
			ConfigManager.changed();
			StreamGames.tiktok().connect(c.tiktokUser);
		};
		if (c.tiktokAccepted) go.run();
		else screen.confirm(Lang.t("tt.askTitle"), Lang.t("tt.ask"), go);
	}

	// ------------------------------------------------------------------ drawing

	private void card(GuiGraphics g, int i, int brand, String name, String status, int color, String label, String line, int lineColor) {
		int cy = cardY[i];
		Draw.round(g, x, cy, w, H, 5, Theme.mix(Theme.surface(), Theme.withAlpha(brand, Theme.surface() >>> 24), 0.07f));
		Draw.gradientFrame(g, x, cy, w, H, 5, brand, color == OK ? OK : Theme.mix(brand, Theme.secondary(), 0.6f), Theme.glowOn());
		Draw.round(g, x + 6, cy + 6, 4, 14, 2, brand);
		Draw.scaled(g, name, x + 16, cy + 8, 1.25f, Theme.text(), false, Theme.shadowText());
		int px = x + 24 + (int) (Draw.font().width(name) * 1.25f);
		Draw.panel(g, px, cy + 6, Draw.font().width(status) + 17, 13, 6, Theme.withAlpha(color, 0x2C), Theme.withAlpha(color, 0xB0));
		Draw.round(g, px + 6, cy + 10, 4, 4, 2, color);
		Draw.text(g, status, px + 13, cy + 9, color);
		Icons.draw(g, "person", x + 14, cy + 25, 9, brand);
		Draw.scaled(g, label, x + 27, cy + 26, 0.85f, Theme.mix(Theme.text(), Theme.muted(), 0.3f), false, false);
		List<String> lines = BaseScreen.wrap(line, (int) ((w - 14 - 118) / 0.75f));
		for (int k = 0; k < Math.min(2, lines.size()); k++) Draw.scaled(g, lines.get(k), x + 14, cy + 57 + k * 9, 0.75f, lineColor, false, false);
	}

	@Override
	protected void draw(GuiGraphics g, int mx, int my) {
		boolean hide = ConfigManager.get().streamerMode;
		TwitchChatClient tw = StreamGames.twitch();
		TwitchChatClient.Status ts = tw.status();
		int tc = switch (ts) {
			case CONNECTED -> OK;
			case CONNECTING -> Theme.WARN;
			case ERROR -> Theme.DANGER;
			case DISCONNECTED -> Theme.muted();
		};
		String tl = switch (ts) {
			case CONNECTED -> Lang.t("acc.connectedAs", hide ? "••••" : "#" + tw.channel());
			case ERROR -> Lang.t("acc.twitchError", tw.lastError());
			default -> Lang.t("tw.simpleHelp");
		};
		card(g, 0, TWITCH, "Twitch", Lang.t("tw." + ts.name()), tc, Lang.t("tw.channelSimple"), tl, tc);

		YouTubeClient yt = StreamGames.youtube();
		YouTubeClient.Status ys = yt.status();
		int yc = switch (ys) {
			case CONNECTED -> OK;
			case ERROR -> Theme.DANGER;
			case OFF -> Theme.muted();
			default -> Theme.WARN;
		};
		String yl = switch (ys) {
			case CONNECTED -> Lang.t("yt.liveOn", hide ? "••••" : yt.channelTitle(), yt.liveTitle());
			case WAITING_FOR_LIVE -> Lang.t("yt.found", hide ? "••••" : yt.channelTitle());
			case ERROR -> Lang.t("yt.err." + yt.error());
			case CONNECTING -> Lang.t("yt.searching");
			case OFF -> Lang.t("yt.help");
		};
		card(g, 1, YOUTUBE, "YouTube", Lang.t("yt." + ys.name()), yc, Lang.t("yt.name"), yl, yc);

		TikTokChat tt = StreamGames.tiktok();
		TikTokChat.Status ks = tt.status();
		int kc = switch (ks) {
			case CONNECTED -> OK;
			case ERROR -> Theme.DANGER;
			case OFF -> Theme.muted();
			default -> Theme.WARN;
		};
		String kl = switch (ks) {
			case CONNECTED -> Lang.t("acc.connectedAs", hide ? "••••" : "@" + tt.user());
			case ERROR -> Lang.t("tt.errorLine", tt.error());
			default -> Lang.t("tt.short");
		};
		card(g, 2, TIKTOK, "TikTok", Lang.t("tt." + ks.name()), kc, Lang.t("tt.user"), kl, kc);
	}
}
