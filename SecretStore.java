package dev.flay.streamgames.config;

import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps API keys and tokens encrypted in config.json (AES-256-GCM). The key is created once per
 * computer user and stored outside the Minecraft folder, so a shared config, backup or screenshot
 * of the config folder does not reveal any credentials. This does not protect against software that
 * already runs as the same user on this PC.
 */
public final class SecretStore {
	private static final String PREFIX = "enc1:";
	private static final SecureRandom RANDOM = new SecureRandom();
	/** Same text -> same stored value while running, so saving does not look like a change. */
	private static final Map<String, String> CACHE = new ConcurrentHashMap<>();
	static Path keyFile = Path.of(System.getProperty("user.home", "."), ".cloud-mod", "secret.key");
	private static byte[] key;

	private SecretStore() {}

	private static synchronized byte[] key() throws IOException {
		if (key != null) return key;
		if (Files.exists(keyFile)) {
			byte[] k = Base64.getDecoder().decode(Files.readString(keyFile).trim());
			if (k.length == 32) return key = k;
		}
		byte[] k = new byte[32];
		RANDOM.nextBytes(k);
		Files.createDirectories(keyFile.getParent());
		Files.writeString(keyFile, Base64.getEncoder().encodeToString(k));
		return key = k;
	}

	public static String encrypt(String plain) {
		if (plain == null || plain.isEmpty()) return "";
		return CACHE.computeIfAbsent(plain, p -> {
			try {
				byte[] iv = new byte[12];
				RANDOM.nextBytes(iv);
				Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
				c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key(), "AES"), new GCMParameterSpec(128, iv));
				byte[] data = c.doFinal(p.getBytes(StandardCharsets.UTF_8));
				byte[] all = Arrays.copyOf(iv, iv.length + data.length);
				System.arraycopy(data, 0, all, iv.length, data.length);
				return PREFIX + Base64.getEncoder().encodeToString(all);
			} catch (Exception e) {
				// never write a credential in plain text: rather ask for it again after a restart
				return "";
			}
		});
	}

	/** Reads encrypted values; plain values from older versions are accepted and encrypted on the next save. */
	public static String decrypt(String stored) {
		if (stored == null || !stored.startsWith(PREFIX)) return stored == null ? "" : stored;
		try {
			byte[] all = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
			Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
			c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key(), "AES"), new GCMParameterSpec(128, all, 0, 12));
			String plain = new String(c.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8);
			CACHE.put(plain, stored);
			return plain;
		} catch (Exception e) {
			return ""; // other PC or damaged file: the value has to be entered again
		}
	}

	/** Put on config fields that must never be saved as plain text. */
	public static final class Adapter extends TypeAdapter<String> {
		@Override
		public void write(JsonWriter out, String value) throws IOException { out.value(encrypt(value)); }

		@Override
		public String read(JsonReader in) throws IOException {
			if (in.peek() == JsonToken.NULL) { in.nextNull(); return ""; }
			return decrypt(in.nextString());
		}
	}
}
