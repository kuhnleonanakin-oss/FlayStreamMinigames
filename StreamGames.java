package dev.flay.streamgames.core;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.config.ModConfig;
import dev.flay.streamgames.game.GameManager;
import dev.flay.streamgames.history.GameHistory;
import dev.flay.streamgames.lobby.CommandHandler;
import dev.flay.streamgames.lobby.Lobby;
import dev.flay.streamgames.twitch.TwitchAuth;
import dev.flay.streamgames.twitch.TwitchChatClient;
import dev.flay.streamgames.util.Log;

import java.util.concurrent.CompletableFuture;

/** Central access point wiring config, lobby, Twitch and the game manager together. */
public final class StreamGames {
	private static final Lobby LOBBY = new Lobby();
	private static final GameManager MANAGER = new GameManager();
	private static final CommandHandler COMMANDS = new CommandHandler();
	private static TwitchChatClient twitch;
	private static final TwitchAuth AUTH = new TwitchAuth();
	private static final dev.flay.streamgames.youtube.YouTubeClient YOUTUBE = new dev.flay.streamgames.youtube.YouTubeClient();
	private static final dev.flay.streamgames.tiktok.TikTokChat TIKTOK = new dev.flay.streamgames.tiktok.TikTokChat();

	private StreamGames() {}

	public static Lobby lobby() { return LOBBY; }
	public static GameManager manager() { return MANAGER; }
	public static CommandHandler commands() { return COMMANDS; }
	public static TwitchChatClient twitch() { return twitch; }
	public static TwitchAuth auth() { return AUTH; }
	public static dev.flay.streamgames.youtube.YouTubeClient youtube() { return YOUTUBE; }
	public static dev.flay.streamgames.tiktok.TikTokChat tiktok() { return TIKTOK; }

	/** Sends a reply to the chats that support sending (Twitch when logged in). */
	public static void chatSend(String text) {
		if (twitch != null) twitch.send(text);
	}

	public static void init() {
		ConfigManager.load();
		GameHistory.load();
		twitch = new TwitchChatClient();
		ModConfig c = ConfigManager.get();
		if (c.twitchAutoConnect && c.twitchEnabled && !c.twitchChannel.isBlank()) connectTwitch();
		if (c.youtubeAutoConnect && c.youtubeEnabled && !c.youtubeHandle.isBlank()) YOUTUBE.connect(c.youtubeHandle, c.youtubeApiKey);
		if (c.tiktokAutoConnect && c.tiktokAccepted && c.tiktokEnabled && !c.tiktokUser.isBlank()) TIKTOK.connect(c.tiktokUser);
	}

	/** Connect using the saved token if there is one (validating / refreshing it first), else read-only. */
	public static void connectTwitch() {
		ModConfig c = ConfigManager.get();
		if (c.twitchChannel.isBlank() || !c.twitchEnabled) return;
		if (c.twitchAccessToken.isBlank()) {
			twitch.connect(c.twitchChannel, "", "");
			return;
		}
		CompletableFuture.runAsync(() -> {
			String login = AUTH.validate(c.twitchAccessToken);
			if (login == null) {
				TwitchAuth.Tokens t = AUTH.refresh(c.twitchClientId, c.twitchRefreshToken);
				if (t != null) {
					ClientBridge.runOnClient(() -> applyTokens(t));
					twitch.connect(c.twitchChannel, t.accessToken(), t.login());
					return;
				}
				Log.warn("Saved Twitch token invalid – falling back to read-only");
				ClientBridge.runOnClient(() -> {
					c.twitchAccessToken = "";
					c.twitchRefreshToken = "";
					c.twitchLogin = "";
					ConfigManager.save();
				});
				twitch.connect(c.twitchChannel, "", "");
			} else {
				twitch.connect(c.twitchChannel, c.twitchAccessToken, login);
			}
		});
	}

	public static void applyTokens(TwitchAuth.Tokens t) {
		ModConfig c = ConfigManager.get();
		c.twitchAccessToken = t.accessToken();
		c.twitchRefreshToken = t.refreshToken();
		c.twitchLogin = t.login();
		ConfigManager.save();
	}

	public static void logoutTwitch() {
		ModConfig c = ConfigManager.get();
		AUTH.revoke(c.twitchClientId, c.twitchAccessToken);
		c.twitchAccessToken = "";
		c.twitchRefreshToken = "";
		c.twitchLogin = "";
		ConfigManager.save();
		connectTwitch();
	}

	/** Client tick: process chat and lobby timers. */
	public static void tick() {
		TwitchChatClient.ChatMessage m;
		int budget = 200;
		while (budget-- > 0 && (m = twitch.poll()) != null) {
			try {
				COMMANDS.handle(m);
			} catch (Exception e) {
				Log.error("chat command failed", e);
			}
		}
		YOUTUBE.setReading(MANAGER.entryOpen());
		budget = 200;
		while (budget-- > 0 && (m = YOUTUBE.poll()) != null) {
			try {
				if (ConfigManager.get().youtubeEnabled) COMMANDS.handle(m);
			} catch (Exception e) {
				Log.error("youtube command failed", e);
			}
		}
		budget = 200;
		while (budget-- > 0 && (m = TIKTOK.poll()) != null) {
			try {
				if (ConfigManager.get().tiktokEnabled) COMMANDS.handle(m);
			} catch (Exception e) {
				Log.error("tiktok command failed", e);
			}
		}
		TwitchChatClient.Status changed = twitch.pollStatusChange();
		if (changed != null) {
			String text = "Twitch: " + dev.flay.streamgames.i18n.Lang.t("tw." + changed.name()) + (changed == TwitchChatClient.Status.ERROR ? " – " + twitch.lastError() : "");
			ActivityLog.add(changed == TwitchChatClient.Status.ERROR ? ActivityLog.Kind.WARN : ActivityLog.Kind.TWITCH, text);
		}
		MANAGER.tick();
		ConfigManager.tick();
	}

	public static void shutdown() {
		if (twitch != null) twitch.shutdown();
		AUTH.cancel();
		YOUTUBE.shutdown();
		TIKTOK.disconnect();
		ConfigManager.save();
	}
}
