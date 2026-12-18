package dev.flay.streamgames.lobby;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.config.ModConfig;
import dev.flay.streamgames.core.ActivityLog;
import dev.flay.streamgames.core.ClientBridge;
import dev.flay.streamgames.core.StreamGames;
import dev.flay.streamgames.game.GameManager;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.twitch.TwitchChatClient;
import dev.flay.streamgames.util.Log;

import java.util.Locale;

/**
 * Turns chat lines (Twitch / YouTube) into lobby actions:
 * <pre>
 *   !!Steve    join the giveaway as Minecraft name "Steve"
 *   !!         join again with the name you used before
 *   !leave     leave the giveaway while joining is open
 * </pre>
 * Every viewer can join; there are no subscriber / VIP / moderator restrictions.
 */
public class CommandHandler {

	private static boolean ignored(String user) {
		for (String u : ConfigManager.get().ignoredUsers.split("[,\\s]+"))
			if (!u.isBlank() && u.trim().toLowerCase(Locale.ROOT).equals(user)) return true;
		return false;
	}

	/** Handles one chat line from any platform. */
	public void handle(TwitchChatClient.ChatMessage msg) {
		ModConfig cfg = ConfigManager.get();
		String text = msg.text().trim();
		if (text.isEmpty()) return;
		String user = Lobby.norm(msg.login());
		String lower = text.toLowerCase(Locale.ROOT);
		boolean isLeave = lower.split("\\s+")[0].equals(cfg.cmdLeave.toLowerCase(Locale.ROOT));
		String prefix = cfg.cmdJoin.toLowerCase(Locale.ROOT);
		boolean isJoin = !isLeave && lower.startsWith(prefix);
		if (!isJoin && !isLeave) return;
		if (ignored(user)) return; // chat bots (Nightbot, StreamElements, ...)
		Lobby lobby = StreamGames.lobby();
		GameManager gm = StreamGames.manager();

		if (isJoin) {
			String arg = text.substring(prefix.length()).trim();
			String ign = arg.isEmpty() ? cfg.linkedAccounts.get(user) : arg.split("\\s+")[0].replace("@", "");
			if (ign == null) {
				ActivityLog.add(ActivityLog.Kind.INFO, Lang.t("join.hint", msg.displayName(), cfg.joinExample()));
				return;
			}
			if (gm.state() == GameManager.State.RUNNING) {
				ActivityLog.add(ActivityLog.Kind.INFO, Lang.t("join.running", msg.displayName()));
				return;
			}
			Lobby.JoinResult r = lobby.add(ign, user, false, false);
			Log.debug("join " + user + " as " + ign + " -> " + r);
			switch (r) {
				case OK -> {
					String old = cfg.linkedAccounts.put(user, ign);
					if (!ign.equals(old)) ConfigManager.save();
					ActivityLog.add(ActivityLog.Kind.JOIN, Lang.t("toast.joined", ign));
					gm.toast(Lang.t("toast.joined", ign), GameManager.ToastKind.JOIN);
					ClientBridge.sound(ClientBridge.Sfx.JOIN);
				}
				case DUPLICATE -> ActivityLog.add(ActivityLog.Kind.INFO, Lang.t("join.duplicate", msg.displayName()));
				case CLOSED -> ActivityLog.add(ActivityLog.Kind.INFO, Lang.t("join.closed", msg.displayName()));
				case INVALID -> ActivityLog.add(ActivityLog.Kind.INFO, Lang.t("join.invalid", msg.displayName(), ign));
			}
		} else if (lobby.isOpen()) {
			String ign = null;
			for (Participant p : lobby.participants()) if (user.equals(p.twitchUser())) ign = p.ign();
			if (ign != null && lobby.removeByTwitch(user)) ActivityLog.add(ActivityLog.Kind.INFO, Lang.t("toast.left", ign));
		}
	}

	/** Fills {user} {ign} {cmd} {prize} {game} in a text. */
	public static String format(String template, String user, String ign) {
		ModConfig c = ConfigManager.get();
		return template.replace("{user}", user == null ? "" : user).replace("{ign}", ign == null ? "" : ign)
				.replace("{cmd}", c.joinExample()).replace("{prize}", c.prize()).replace("{game}", c.selectedGame.displayName());
	}
}
