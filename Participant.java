package dev.flay.streamgames.lobby;

/**
 * Someone taking part in the current giveaway.
 *
 * @param ign        Minecraft name shown on the character
 * @param twitchUser twitch login that joined, or null when added manually / as a test bot
 * @param joinedAt   System.currentTimeMillis() at join (drives the HUD slide-in animation)
 */
public record Participant(String ign, String twitchUser, long joinedAt, boolean bot) {
	/** The chat platform this viewer joined from. */
	public String platform() {
		if (twitchUser == null) return null;
		return twitchUser.startsWith("yt:") ? "YouTube" : twitchUser.startsWith("tt:") ? "TikTok" : "Twitch";
	}

	public String source() { return twitchUser == null ? (bot ? "bot" : "manual") : twitchUser; }
}
