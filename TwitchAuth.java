package dev.flay.streamgames.twitch;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.flay.streamgames.util.Log;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Twitch's official OAuth "Device Code Grant Flow" for public clients
 * (https://dev.twitch.tv/docs/authentication/getting-tokens-oauth/#device-code-grant-flow).
 * No client secret and no local web server are needed: the streamer opens twitch.tv/activate,
 * types the code shown in the mod and approves. Tokens are stored only in the local config.
 */
public class TwitchAuth {
	public static final String SCOPES = "chat:read chat:edit";

	public enum State { IDLE, WAITING_FOR_USER, SUCCESS, FAILED }

	public record Tokens(String accessToken, String refreshToken, String login) {}

	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

	private volatile State state = State.IDLE;
	private volatile String userCode = "";
	private volatile String verificationUri = "";
	private volatile String error = "";
	private volatile boolean cancelled = false;

	public State state() { return state; }
	public String userCode() { return userCode; }
	public String verificationUri() { return verificationUri; }
	public String error() { return error; }

	public void cancel() {
		cancelled = true;
		state = State.IDLE;
	}

	/** Starts the device flow; {@code onDone} is called (on a background thread) with tokens on success. */
	public void start(String clientId, Consumer<Tokens> onDone) {
		cancelled = false;
		error = "";
		state = State.WAITING_FOR_USER;
		userCode = "…";
		CompletableFuture.runAsync(() -> {
			try {
				JsonObject dev = post("https://id.twitch.tv/oauth2/device", Map.of("client_id", clientId, "scopes", SCOPES));
				if (!dev.has("device_code")) throw new IllegalStateException(msg(dev));
				String deviceCode = dev.get("device_code").getAsString();
				userCode = dev.get("user_code").getAsString();
				verificationUri = dev.get("verification_uri").getAsString();
				int interval = dev.has("interval") ? dev.get("interval").getAsInt() : 5;
				long expires = System.currentTimeMillis() + (dev.has("expires_in") ? dev.get("expires_in").getAsInt() : 1800) * 1000L;

				while (!cancelled && System.currentTimeMillis() < expires) {
					Thread.sleep(interval * 1000L);
					Map<String, String> form = new LinkedHashMap<>();
					form.put("client_id", clientId);
					form.put("scopes", SCOPES);
					form.put("device_code", deviceCode);
					form.put("grant_type", "urn:ietf:params:oauth:grant-type:device_code");
					JsonObject tok = post("https://id.twitch.tv/oauth2/token", form);
					if (tok.has("access_token")) {
						String access = tok.get("access_token").getAsString();
						String refresh = tok.has("refresh_token") ? tok.get("refresh_token").getAsString() : "";
						String login = validate(access);
						if (login == null) throw new IllegalStateException("token validation failed");
						state = State.SUCCESS;
						onDone.accept(new Tokens(access, refresh, login));
						return;
					}
					String m = msg(tok);
					if (m.contains("slow_down")) interval++;
					else if (!m.contains("authorization_pending")) throw new IllegalStateException(m);
				}
				if (!cancelled) throw new IllegalStateException("code expired");
			} catch (Exception e) {
				if (!cancelled) {
					error = e.getMessage() == null ? e.toString() : e.getMessage();
					state = State.FAILED;
					Log.warn("Twitch login failed: " + error);
				}
			}
		});
	}

	/** @return login name if the token is valid, otherwise null. Blocking. */
	public String validate(String accessToken) {
		try {
			HttpRequest req = HttpRequest.newBuilder(URI.create("https://id.twitch.tv/oauth2/validate"))
					.timeout(Duration.ofSeconds(10))
					.header("Authorization", "OAuth " + accessToken).GET().build();
			HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
			if (res.statusCode() != 200) return null;
			JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
			return o.has("login") ? o.get("login").getAsString() : null;
		} catch (Exception e) {
			Log.warn("Twitch validate failed: " + e.getMessage());
			return null;
		}
	}

	/** Refresh an expired token (public clients need no secret). Blocking; null on failure. */
	public Tokens refresh(String clientId, String refreshToken) {
		if (refreshToken == null || refreshToken.isEmpty()) return null;
		try {
			JsonObject tok = post("https://id.twitch.tv/oauth2/token",
					Map.of("client_id", clientId, "grant_type", "refresh_token", "refresh_token", refreshToken));
			if (!tok.has("access_token")) return null;
			String access = tok.get("access_token").getAsString();
			String refresh = tok.has("refresh_token") ? tok.get("refresh_token").getAsString() : refreshToken;
			String login = validate(access);
			return login == null ? null : new Tokens(access, refresh, login);
		} catch (Exception e) {
			Log.warn("Twitch refresh failed: " + e.getMessage());
			return null;
		}
	}

	/** Revoke a token on logout. Fire and forget. */
	public void revoke(String clientId, String accessToken) {
		if (clientId.isEmpty() || accessToken.isEmpty()) return;
		CompletableFuture.runAsync(() -> {
			try { post("https://id.twitch.tv/oauth2/revoke", Map.of("client_id", clientId, "token", accessToken)); }
			catch (Exception ignored) {}
		});
	}

	private JsonObject post(String url, Map<String, String> form) throws Exception {
		StringJoiner body = new StringJoiner("&");
		for (Map.Entry<String, String> e : form.entrySet())
			body.add(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
		HttpRequest req = HttpRequest.newBuilder(URI.create(url))
				.timeout(Duration.ofSeconds(15))
				.header("Content-Type", "application/x-www-form-urlencoded")
				.POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
		HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
		String b = res.body() == null || res.body().isBlank() ? "{}" : res.body();
		try {
			return JsonParser.parseString(b).getAsJsonObject();
		} catch (Exception e) {
			JsonObject o = new JsonObject();
			o.addProperty("message", "HTTP " + res.statusCode());
			return o;
		}
	}

	private static String msg(JsonObject o) {
		if (o.has("message")) return o.get("message").getAsString();
		if (o.has("error")) return o.get("error").getAsString();
		return o.toString();
	}
}
