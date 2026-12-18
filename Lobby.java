package dev.flay.streamgames.lobby;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Participant list for the current giveaway. Only touched from the client thread. */
public class Lobby {
	/** Java names, plus Bedrock names on crossplay servers (dot or star prefix, e.g. ".Cool_Gamer"). */
	public static final Pattern IGN = Pattern.compile("^[.*]?[A-Za-z0-9_]{3,16}$");

	public enum JoinResult { OK, INVALID, DUPLICATE, CLOSED }

	private final List<Participant> participants = new ArrayList<>();
	private boolean open = false;

	public boolean isOpen() { return open; }
	public void setOpen(boolean open) { this.open = open; }
	public List<Participant> participants() { return Collections.unmodifiableList(participants); }
	public int size() { return participants.size(); }

	public int min() { return ConfigManager.get().settings.minPlayers; }

	public static boolean validIgn(String ign) { return ign != null && IGN.matcher(ign).matches(); }

	public JoinResult add(String ign, String twitchUser, boolean bot, boolean ignoreClosed) {
		if (!validIgn(ign)) return JoinResult.INVALID;
		if (!open && !ignoreClosed) return JoinResult.CLOSED;
		for (Participant p : participants) {
			if (p.ign().equalsIgnoreCase(ign)) return JoinResult.DUPLICATE;
			if (twitchUser != null && twitchUser.equals(p.twitchUser())) return JoinResult.DUPLICATE;
		}
		participants.add(new Participant(ign, twitchUser, System.currentTimeMillis(), bot));
		return JoinResult.OK;
	}

	public boolean remove(String ign) {
		return participants.removeIf(p -> p.ign().equalsIgnoreCase(ign));
	}

	public boolean removeByTwitch(String twitchUser) {
		return participants.removeIf(p -> twitchUser.equals(p.twitchUser()));
	}

	public void clear() { participants.clear(); }

	public List<String> igns() {
		List<String> l = new ArrayList<>();
		for (Participant p : participants) l.add(p.ign());
		return l;
	}

	public static String message(JoinResult r) {
		return switch (r) {
			case OK -> "";
			case INVALID -> Lang.t("part.invalidIgn");
			case DUPLICATE -> Lang.t("part.duplicate");
			case CLOSED -> Lang.t("part.lobbyClosed");
		};
	}

	public static String norm(String twitch) { return twitch.toLowerCase(Locale.ROOT); }
}
