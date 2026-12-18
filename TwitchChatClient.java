package dev.flay.streamgames.twitch;

import dev.flay.streamgames.util.Log;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.Locale;
import java.util.Queue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

/**
 * Twitch chat over Twitch's official IRC WebSocket endpoint (wss://irc-ws.chat.twitch.tv).
 * <ul>
 *   <li>Without a token it uses Twitch's documented anonymous "justinfan" login, which can only read.</li>
 *   <li>With an OAuth user token (scopes chat:read chat:edit) it can also send short replies.</li>
 * </ul>
 * Incoming messages are queued; the client thread drains them with {@link #poll()}.
 */
public class TwitchChatClient {
	public enum Status { DISCONNECTED, CONNECTING, CONNECTED, ERROR }

	/** @param badges raw Twitch badges tag, e.g. "subscriber/12,vip/1" */
	public record ChatMessage(String login, String displayName, String text, String badges) {}

	private static final URI ENDPOINT = URI.create("wss://irc-ws.chat.twitch.tv:443");

	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "FlayStream-Twitch");
		t.setDaemon(true);
		return t;
	});
	private final Queue<ChatMessage> inbox = new ConcurrentLinkedQueue<>();
	private final Queue<String> outbox = new ConcurrentLinkedQueue<>();

	private volatile WebSocket socket;
	private volatile Status status = Status.DISCONNECTED;
	private volatile String lastError = "";
	private volatile String channel = "";
	private volatile String token = "";
	private volatile String login = "";
	private volatile boolean wantConnected = false;
	private volatile int retry = 0;
	private volatile String lastChatLine = "";
	private volatile long generation = 0;
	private volatile Status lastReported = Status.DISCONNECTED;

	/** Returns the new status once whenever it changed since the last call (for the activity log). */
	public Status pollStatusChange() {
		Status s = status;
		if (s != lastReported) {
			lastReported = s;
			return s;
		}
		return null;
	}

	public TwitchChatClient() {
		// send at most one chat message every 1.6 s (well under Twitch's limits)
		scheduler.scheduleAtFixedRate(this::flushOutbox, 2, 1600, TimeUnit.MILLISECONDS);
	}

	public Status status() { return status; }
	public String lastError() { return lastError; }
	public String channel() { return channel; }
	public boolean canSend() { return status == Status.CONNECTED && !token.isEmpty(); }
	public String lastChatLine() { return lastChatLine; }
	public ChatMessage poll() { return inbox.poll(); }

	/** @param oauthToken empty = anonymous read-only */
	public synchronized void connect(String channelName, String oauthToken, String userLogin) {
		disconnect();
		channel = channelName.trim().toLowerCase(Locale.ROOT).replace("#", "");
		token = oauthToken == null ? "" : oauthToken.trim();
		login = userLogin == null ? "" : userLogin.trim().toLowerCase(Locale.ROOT);
		if (channel.isEmpty()) return;
		wantConnected = true;
		retry = 0;
		open();
	}

	public synchronized void disconnect() {
		wantConnected = false;
		generation++;
		WebSocket ws = socket;
		socket = null;
		if (ws != null) {
			try { ws.sendClose(WebSocket.NORMAL_CLOSURE, "bye"); } catch (Exception ignored) {}
			ws.abort();
		}
		outbox.clear();
		status = Status.DISCONNECTED;
	}

	public void reconnect() {
		if (!channel.isEmpty()) connect(channel, token, login);
	}

	/** Queue a chat message (only sent when logged in). */
	public void send(String text) {
		if (!canSend() || text == null || text.isBlank()) return;
		if (outbox.size() < 20) outbox.add(text.replace('\n', ' ').replace('\r', ' '));
	}

	public void shutdown() {
		disconnect();
		scheduler.shutdownNow();
	}

	// ------------------------------------------------------------------ internals

	private void open() {
		status = Status.CONNECTING;
		lastError = "";
		long gen = generation;
		http.newWebSocketBuilder()
				.connectTimeout(Duration.ofSeconds(10))
				.buildAsync(ENDPOINT, new Listener(gen))
				.whenComplete((ws, err) -> {
					if (gen != generation) {
						if (ws != null) ws.abort();
						return;
					}
					if (err != null) {
						fail("connect failed: " + rootMessage(err));
						return;
					}
					socket = ws;
					boolean anon = token.isEmpty();
					String nick = anon ? "justinfan" + (10000 + ThreadLocalRandom.current().nextInt(80000)) : login;
					sendRaw("CAP REQ :twitch.tv/tags twitch.tv/commands");
					if (!anon) sendRaw("PASS oauth:" + token);
					sendRaw("NICK " + nick);
					sendRaw("JOIN #" + channel);
				});
	}

	private void fail(String msg) {
		lastError = msg;
		status = Status.ERROR;
		Log.warn("Twitch: " + msg);
		socket = null;
		if (wantConnected) {
			long delay = Math.min(60, 2L << Math.min(retry, 5));
			retry++;
			long gen = generation;
			scheduler.schedule(() -> {
				if (wantConnected && gen == generation) open();
			}, delay, TimeUnit.SECONDS);
		}
	}

	private void sendRaw(String line) {
		WebSocket ws = socket;
		if (ws == null) return;
		try {
			ws.sendText(line + "\r\n", true);
		} catch (Exception e) {
			Log.debug("send failed " + e);
		}
	}

	private void flushOutbox() {
		if (!canSend()) return;
		String msg = outbox.poll();
		if (msg != null) sendRaw("PRIVMSG #" + channel + " :" + msg);
	}

	private void handleLine(String line) {
		if (line.isEmpty()) return;
		Log.debug("< " + line);
		if (line.startsWith("PING")) {
			sendRaw("PONG" + line.substring(4));
			return;
		}
		String tags = "";
		String rest = line;
		if (rest.startsWith("@")) {
			int sp = rest.indexOf(' ');
			if (sp < 0) return;
			tags = rest.substring(1, sp);
			rest = rest.substring(sp + 1);
		}
		String prefix = "";
		if (rest.startsWith(":")) {
			int sp = rest.indexOf(' ');
			if (sp < 0) return;
			prefix = rest.substring(1, sp);
			rest = rest.substring(sp + 1);
		}
		int sp = rest.indexOf(' ');
		String command = sp < 0 ? rest : rest.substring(0, sp);
		String params = sp < 0 ? "" : rest.substring(sp + 1);

		switch (command) {
			case "001" -> {
				status = Status.CONNECTED;
				retry = 0;
				Log.info("Twitch: connected to #" + channel + (token.isEmpty() ? " (read-only)" : " as " + login));
			}
			case "PRIVMSG" -> {
				int colon = params.indexOf(" :");
				if (colon < 0) return;
				String text = params.substring(colon + 2).trim();
				String loginName = prefix.contains("!") ? prefix.substring(0, prefix.indexOf('!')) : prefix;
				String display = tag(tags, "display-name");
				if (display.isEmpty()) display = loginName;
				lastChatLine = display + ": " + text;
				if (inbox.size() < 5000) inbox.add(new ChatMessage(loginName.toLowerCase(Locale.ROOT), display, text, tag(tags, "badges")));
			}
			case "NOTICE" -> {
				int colon = params.indexOf(" :");
				String text = colon < 0 ? params : params.substring(colon + 2);
				if (text.toLowerCase(Locale.ROOT).contains("authentication failed") || text.toLowerCase(Locale.ROOT).contains("improperly formatted auth")) {
					wantConnected = false;
					fail("login rejected – log in again");
				} else {
					lastError = text;
				}
			}
			case "RECONNECT" -> {
				Log.info("Twitch asked us to reconnect");
				scheduler.execute(this::reconnect);
			}
			default -> { }
		}
	}

	private static String tag(String tags, String key) {
		for (String kv : tags.split(";")) {
			int eq = kv.indexOf('=');
			if (eq > 0 && kv.substring(0, eq).equals(key)) return kv.substring(eq + 1).replace("\\s", " ");
		}
		return "";
	}

	private static String rootMessage(Throwable t) {
		while (t.getCause() != null) t = t.getCause();
		return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
	}

	private final class Listener implements WebSocket.Listener {
		private final long gen;
		private final StringBuilder buffer = new StringBuilder();

		Listener(long gen) { this.gen = gen; }

		@Override
		public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
			if (gen == generation) {
				buffer.append(data);
				if (last) {
					String all = buffer.toString();
					buffer.setLength(0);
					for (String l : all.split("\r\n")) {
						try { handleLine(l); } catch (Exception e) { Log.debug("parse error " + e); }
					}
				}
			}
			ws.request(1);
			return null;
		}

		@Override
		public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
			if (gen == generation) {
				if (wantConnected) fail("closed by Twitch (" + code + ")");
				else status = Status.DISCONNECTED;
			}
			return null;
		}

		@Override
		public void onError(WebSocket ws, Throwable error) {
			if (gen == generation) fail(rootMessage(error));
		}
	}
}
