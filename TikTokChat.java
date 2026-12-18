package dev.flay.streamgames.tiktok;

import dev.flay.streamgames.twitch.TwitchChatClient;
import dev.flay.streamgames.util.Log;
import io.github.jwdeveloper.tiktok.api.exceptions.TikTokLiveOfflineHostException;
import io.github.jwdeveloper.tiktok.api.live.LiveClient;
import io.github.jwdeveloper.tiktok.client.TikTokLive;

import java.time.Duration;
import java.util.Locale;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Level;

/**
 * TikTok LIVE chat by TikTok username, using the open-source library TikTokLiveJava (MIT licence,
 * github.com/jwdeveloper/TikTokLiveJava). TikTok has no official API for LIVE chat; the library is a
 * community project, so using it is at the streamer's own risk regarding TikTok's terms. Only chat
 * comments are read; nothing is sent to TikTok. Comments become chat messages ("tt:" + username)
 * and are handled exactly like Twitch / YouTube lines (viewers type !!theirname).
 */
public class TikTokChat {
	public enum Status { OFF, CONNECTING, CONNECTED, NOT_LIVE, ERROR }

	private final Queue<TwitchChatClient.ChatMessage> inbox = new ConcurrentLinkedQueue<>();
	private volatile Status status = Status.OFF;
	private volatile String error = "";
	private volatile LiveClient client;
	private volatile String user = "";

	public Status status() { return status; }
	public String error() { return error; }
	public String user() { return user; }
	public TwitchChatClient.ChatMessage poll() { return inbox.poll(); }

	/** Connects to the LIVE of this TikTok user (without @). Keeps retrying while the user is not live. */
	public synchronized void connect(String username) {
		disconnect();
		String name = username == null ? "" : username.trim().replace("@", "");
		if (name.isEmpty()) return;
		user = name;
		status = Status.CONNECTING;
		error = "";
		try {
			LiveClient c = TikTokLive.newClient(name)
					.configure(s -> {
						s.setRetryOnConnectionFailure(true);
						s.setRetryConnectionTimeout(Duration.ofSeconds(15));
						s.setPrintToConsole(false);
						s.setLogLevel(Level.OFF);
						s.setFetchGifts(false);
					})
					.onConnected((live, e) -> {
						status = Status.CONNECTED;
						error = "";
						Log.info("TikTok LIVE connected: @" + name);
					})
					.onDisconnected((live, e) -> { if (status != Status.OFF) status = Status.CONNECTING; })
					.onLiveEnded((live, e) -> { if (status != Status.OFF) status = Status.NOT_LIVE; })
					.onError((live, e) -> {
						Throwable t = e.getException();
						if (t instanceof TikTokLiveOfflineHostException) {
							status = Status.NOT_LIVE;
						} else {
							error = t == null ? "?" : String.valueOf(t.getMessage());
							if (status != Status.CONNECTED) status = Status.ERROR;
							Log.debug("TikTok: " + error);
						}
					})
					.onComment((live, e) -> {
						if (e.getUser() == null || e.getText() == null) return;
						String id = String.valueOf(e.getUser().getName()).toLowerCase(Locale.ROOT);
						String nick = e.getUser().getProfileName() == null ? id : e.getUser().getProfileName();
						inbox.add(new TwitchChatClient.ChatMessage("tt:" + id, nick, e.getText(), ""));
					})
					.build();
			client = c;
			c.connectAsync().exceptionally(t -> {
				Throwable root = t.getCause() != null ? t.getCause() : t;
				if (root instanceof TikTokLiveOfflineHostException) {
					status = Status.NOT_LIVE;
				} else {
					status = Status.ERROR;
					error = String.valueOf(root.getMessage());
				}
				return null;
			});
		} catch (Throwable t) {
			status = Status.ERROR;
			error = String.valueOf(t.getMessage());
			Log.warn("TikTok connect failed: " + error);
		}
	}

	public synchronized void disconnect() {
		status = Status.OFF;
		LiveClient c = client;
		client = null;
		if (c != null) {
			try {
				c.disconnect();
			} catch (Throwable ignored) {
				// already closed
			}
		}
	}
}
