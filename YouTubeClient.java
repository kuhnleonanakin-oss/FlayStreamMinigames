package dev.flay.streamgames.youtube;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.flay.streamgames.twitch.TwitchChatClient;
import dev.flay.streamgames.util.Log;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * YouTube live chat by channel handle, using only the official YouTube Data API v3 with an API key
 * (public data, no Google login, no password):
 * <ol>
 *   <li>channels.list(forHandle) – finds the channel, its name, picture and uploads playlist</li>
 *   <li>playlistItems.list + videos.list – finds the running livestream and its live chat id
 *       (cheap: about 2 quota units per check)</li>
 *   <li>liveChatMessages.list – reads the public chat, only while joining is open, to save quota</li>
 * </ol>
 * Members-only chats cannot be read this way (YouTube requires OAuth for those).
 */
public class YouTubeClient {
	public enum Status { OFF, CONNECTING, WAITING_FOR_LIVE, CONNECTED, ERROR }

	private static final String API = "https://www.googleapis.com/youtube/v3/";

	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "flaystream-youtube");
		t.setDaemon(true);
		return t;
	});
	private final Queue<TwitchChatClient.ChatMessage> inbox = new ConcurrentLinkedQueue<>();

	private volatile Status status = Status.OFF;
	private volatile String error = "";
	private volatile String channelTitle = "";
	private volatile String channelId = "";
	private volatile String pictureUrl = "";
	private volatile String uploads = "";
	private volatile String liveChatId = "";
	private volatile String liveTitle = "";
	private volatile String lastLine = "";
	private volatile String key = "";
	private volatile boolean reading;          // only read chat while joining is open
	private volatile long readSince;           // ignore messages published before this (ms)
	private volatile String pageToken = "";
	private volatile int generation;
	private ScheduledFuture<?> task;

	public Status status() { return status; }
	public String error() { return error; }
	public String channelTitle() { return channelTitle; }
	public String pictureUrl() { return pictureUrl; }
	public String liveTitle() { return liveTitle; }
	public String lastLine() { return lastLine; }
	public TwitchChatClient.ChatMessage poll() { return inbox.poll(); }

	/** Connects to a channel by handle (e.g. "@Flay_W"); keeps checking until a livestream is running. */
	public synchronized void connect(String handle, String apiKey) {
		disconnect();
		String h = handle == null ? "" : handle.trim();
		if (h.isEmpty()) { fail("needHandle"); return; }
		if (apiKey == null || apiKey.isBlank()) { fail("needKey"); return; }
		key = apiKey.trim();
		status = Status.CONNECTING;
		error = "";
		int gen = ++generation;
		task = scheduler.schedule(() -> resolve(gen, h.startsWith("@") ? h : "@" + h), 0, TimeUnit.SECONDS);
	}

	public synchronized void disconnect() {
		generation++;
		if (task != null) task.cancel(false);
		task = null;
		status = Status.OFF;
		liveChatId = "";
		pageToken = "";
		channelTitle = "";
		pictureUrl = "";
		liveTitle = "";
	}

	/** Chat is read only while viewers can join (saves the daily API quota). */
	public void setReading(boolean on) {
		if (on && !reading) {
			readSince = System.currentTimeMillis();
			pageToken = "";
		}
		reading = on;
	}

	private void fail(String code) {
		status = Status.ERROR;
		error = code;
	}

	// ------------------------------------------------------------------ steps

	private void resolve(int gen, String handle) {
		try {
			JsonObject r = get("channels?part=snippet,contentDetails&forHandle=" + enc(handle));
			if (gen != generation) return;
			JsonArray items = r.has("items") ? r.getAsJsonArray("items") : new JsonArray();
			if (items.isEmpty()) { fail("notFound"); return; }
			JsonObject ch = items.get(0).getAsJsonObject();
			channelId = ch.get("id").getAsString();
			JsonObject sn = ch.getAsJsonObject("snippet");
			channelTitle = sn.get("title").getAsString();
			pictureUrl = sn.getAsJsonObject("thumbnails").getAsJsonObject("default").get("url").getAsString();
			uploads = ch.getAsJsonObject("contentDetails").getAsJsonObject("relatedPlaylists").get("uploads").getAsString();
			Log.info("YouTube channel found: " + channelTitle);
			findLive(gen);
		} catch (ApiException e) {
			if (gen == generation) fail(e.code);
		} catch (Exception e) {
			if (gen == generation) { fail("network"); Log.debug("YouTube: " + e); }
		}
	}

	/** Looks at the newest uploads for a running livestream; checks again every 45 seconds. */
	private void findLive(int gen) {
		if (gen != generation) return;
		try {
			JsonObject pl = get("playlistItems?part=contentDetails&maxResults=5&playlistId=" + enc(uploads));
			StringBuilder ids = new StringBuilder();
			for (JsonElement e : pl.getAsJsonArray("items")) {
				if (!ids.isEmpty()) ids.append(',');
				ids.append(e.getAsJsonObject().getAsJsonObject("contentDetails").get("videoId").getAsString());
			}
			String chat = "";
			String title = "";
			if (!ids.isEmpty()) {
				JsonObject v = get("videos?part=liveStreamingDetails,snippet&id=" + enc(ids.toString()));
				for (JsonElement e : v.getAsJsonArray("items")) {
					JsonObject o = e.getAsJsonObject();
					JsonObject lsd = o.has("liveStreamingDetails") ? o.getAsJsonObject("liveStreamingDetails") : null;
					if (lsd != null && lsd.has("activeLiveChatId") && !lsd.has("actualEndTime")) {
						chat = lsd.get("activeLiveChatId").getAsString();
						title = o.getAsJsonObject("snippet").get("title").getAsString();
						break;
					}
				}
			}
			if (gen != generation) return;
			if (chat.isEmpty()) {
				status = Status.WAITING_FOR_LIVE;
				task = scheduler.schedule(() -> findLive(gen), 45, TimeUnit.SECONDS);
				return;
			}
			liveChatId = chat;
			liveTitle = title;
			status = Status.CONNECTED;
			error = "";
			readChat(gen);
		} catch (ApiException e) {
			if (gen == generation) { fail(e.code); retryLater(gen); }
		} catch (Exception e) {
			if (gen == generation) { fail("network"); retryLater(gen); }
		}
	}

	private void retryLater(int gen) {
		task = scheduler.schedule(() -> findLive(gen), 60, TimeUnit.SECONDS);
	}

	private void readChat(int gen) {
		if (gen != generation) return;
		long wait = 2000;
		try {
			if (reading) {
				String url = "liveChat/messages?part=snippet,authorDetails&maxResults=200&liveChatId=" + enc(liveChatId)
						+ (pageToken.isEmpty() ? "" : "&pageToken=" + enc(pageToken));
				JsonObject r = get(url);
				if (gen != generation) return;
				pageToken = r.has("nextPageToken") ? r.get("nextPageToken").getAsString() : "";
				wait = Math.max(5000, r.has("pollingIntervalMillis") ? r.get("pollingIntervalMillis").getAsLong() : 5000);
				for (JsonElement e : r.getAsJsonArray("items")) {
					JsonObject m = e.getAsJsonObject();
					JsonObject sn = m.getAsJsonObject("snippet");
					if (!sn.has("displayMessage")) continue;
					long at = Instant.parse(sn.get("publishedAt").getAsString()).toEpochMilli();
					if (at < readSince - 2000) continue; // only messages since joining opened
					JsonObject au = m.getAsJsonObject("authorDetails");
					String text = sn.get("displayMessage").getAsString();
					String name = au.get("displayName").getAsString();
					inbox.add(new TwitchChatClient.ChatMessage("yt:" + au.get("channelId").getAsString(), name, text, ""));
					lastLine = name + ": " + text;
				}
			}
			status = Status.CONNECTED;
		} catch (ApiException e) {
			if (gen != generation) return;
			if (e.code.equals("liveEnded")) {
				liveChatId = "";
				status = Status.WAITING_FOR_LIVE;
				task = scheduler.schedule(() -> findLive(gen), 30, TimeUnit.SECONDS);
				return;
			}
			fail(e.code);
			wait = 30000;
		} catch (Exception e) {
			if (gen != generation) return;
			wait = 10000;
		}
		task = scheduler.schedule(() -> readChat(gen), wait, TimeUnit.MILLISECONDS);
	}

	// ------------------------------------------------------------------ HTTP

	private static final class ApiException extends Exception {
		final String code;
		ApiException(String code) { super(code); this.code = code; }
	}

	private JsonObject get(String path) throws Exception {
		HttpRequest req = HttpRequest.newBuilder(URI.create(API + path + "&key=" + enc(key))).timeout(Duration.ofSeconds(15)).GET().build();
		HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
		JsonObject body = JsonParser.parseString(res.body()).getAsJsonObject();
		if (res.statusCode() >= 400) {
			String reason = "";
			try {
				reason = body.getAsJsonObject("error").getAsJsonArray("errors").get(0).getAsJsonObject().get("reason").getAsString();
			} catch (Exception ignored) {
				// no reason given
			}
			Log.debug("YouTube API " + res.statusCode() + " " + reason);
			throw new ApiException(switch (reason) {
				case "keyInvalid", "badRequest" -> "badKey";
				case "quotaExceeded", "dailyLimitExceeded" -> "quota";
				case "liveChatEnded", "liveChatNotFound", "liveChatDisabled" -> "liveEnded";
				case "accessNotConfigured" -> "apiOff";
				case "forbidden" -> "forbidden";
				default -> res.statusCode() == 403 ? "forbidden" : "network";
			});
		}
		return body;
	}

	private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

	public void shutdown() {
		disconnect();
		scheduler.shutdownNow();
	}
}
