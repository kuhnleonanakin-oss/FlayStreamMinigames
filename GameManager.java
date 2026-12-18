package dev.flay.streamgames.game;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.config.ModConfig;
import dev.flay.streamgames.core.ActivityLog;
import dev.flay.streamgames.core.ClientBridge;
import dev.flay.streamgames.core.StreamGames;
import dev.flay.streamgames.game.sim.Simulation;
import dev.flay.streamgames.history.GameHistory;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.lobby.Lobby;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The giveaway workflow. One button starts everything:
 * <pre>
 * IDLE --Start Giveaway--> ENTRY (viewers join, entry timer) --timer ends--> RUNNING (game, game timer)
 *      --winner decided--> RESULTS (announced + saved automatically) --> IDLE
 * </pre>
 * If too few viewers joined when the entry time ends, the giveaway stops with a short message.
 * Client thread only.
 */
public class GameManager {
	public enum State { IDLE, ENTRY, RUNNING, RESULTS }

	/** Notification kinds: decide the icon and the colour. */
	public enum ToastKind { INFO, JOIN, SUCCESS, WARN }

	public record Toast(String text, long time, ToastKind kind) {
		public Toast(String text, long time) { this(text, time, ToastKind.INFO); }
	}

	private State state = State.IDLE;
	private Simulation simulation;
	private GameType runningType;
	private GameSettings runningSettings;
	private List<String> runningPlayers = List.of();
	private boolean preview;
	private long entryEndsAt;
	private long entryStartedAt;
	private List<String> ranking = List.of();
	private final List<Toast> toasts = new ArrayList<>();
	private final Random random = new Random();
	private String notice = "";
	private long noticeTime;
	public static final int EXTRA_SECONDS = 30;
	private GameHistory.Record winner;
	private boolean winnerPreview;
	private long winnerSince;
	private final java.util.Map<String, String> platforms = new java.util.HashMap<>();
	private int lastBeep = -1;
	private long lastFrame = System.nanoTime();

	// ------------------------------------------------------------------ queries

	public State state() { return state; }
	public Simulation simulation() { return simulation; }
	public GameType runningType() { return runningType == null || state == State.IDLE || state == State.ENTRY ? cfg().selectedGame : runningType; }
	public GameSettings runningSettings() { return runningSettings == null || state == State.IDLE || state == State.ENTRY ? cfg().settings : runningSettings; }
	public boolean isPreview() { return preview; }
	public List<String> ranking() { return ranking; }
	public List<Toast> toasts() { return toasts; }

	/** True while viewers can join. */
	public boolean entryOpen() { return state == State.ENTRY; }

	/** A giveaway is in progress (joining or playing). */
	public boolean busy() { return state == State.ENTRY || state == State.RUNNING; }

	/** Short message for the host, e.g. "Not enough players". Empty when there is none. */
	public String notice() { return System.currentTimeMillis() - noticeTime < 60_000 ? notice : ""; }

	/** Milliseconds of entry time left, or -1 when joining is not open. */
	public long entryRemainingMs() {
		if (state != State.ENTRY) return -1;
		return Math.max(0, entryEndsAt - System.currentTimeMillis());
	}

	/** 0..1 how much of the entry time has passed. */
	public float entryProgress() {
		if (state != State.ENTRY) return 0f;
		long total = Math.max(1, entryEndsAt - entryStartedAt);
		return 1f - Math.min(1f, Math.max(0f, (entryEndsAt - System.currentTimeMillis()) / (float) total));
	}

	/** Seconds of game time left, or -1 when no game runs. */
	public float gameRemainingSeconds() {
		if (state != State.RUNNING || simulation == null) return -1;
		return simulation.remaining();
	}

	/** 0..1 how much of the game time has passed. */
	public float gameProgress() {
		if (state != State.RUNNING || simulation == null) return 0f;
		return Math.min(1f, Math.max(0f, 1f - simulation.remaining() / Math.max(1f, simulation.duration())));
	}

	/** Players the selected game needs before it can start. */
	public int requiredPlayers() {
		return Math.max(cfg().settings.minPlayers, cfg().selectedGame.minPlayers());
	}

	public String statusText() {
		if (preview && state == State.RUNNING) return Lang.t("status.preview");
		return switch (state) {
			case IDLE -> Lang.t("status.idle");
			case ENTRY -> Lang.t("status.entry");
			case RUNNING -> Lang.t("status.running");
			case RESULTS -> Lang.t("status.results");
		};
	}

	/** One line describing what happens next. */
	public String startInfo() {
		Lobby lobby = StreamGames.lobby();
		return switch (state) {
			case IDLE -> notice().isEmpty() ? Lang.t("start.ready") : notice();
			case ENTRY -> lobby.size() < requiredPlayers() ? Lang.t("start.waiting", lobby.size(), requiredPlayers())
					: Lang.t("start.in", humanDuration(entryRemainingMs()));
			case RUNNING -> Lang.t("start.playing");
			case RESULTS -> Lang.t("status.results");
		};
	}

	public static String humanDuration(long ms) {
		long s = Math.max(0, (ms + 999) / 1000);
		if (s < 60) return Lang.t("time.seconds", s);
		long m = (s + 30) / 60;
		return m == 1 ? Lang.t("time.minute") : Lang.t("time.minutes", m);
	}

	// ------------------------------------------------------------------ the one button

	/** Starts the whole giveaway: joining opens now, the game starts by itself when the entry time is over. */
	public boolean startGiveaway() {
		if (busy()) return false;
		ModConfig c = cfg();
		c.settings.sanitize();
		Lobby lobby = StreamGames.lobby();
		lobby.clear();
		ClientBridge.newCharacters();
		lobby.setOpen(true);
		simulation = null;
		winner = null;
		preview = false;
		ranking = List.of();
		notice = "";
		state = State.ENTRY;
		entryStartedAt = System.currentTimeMillis();
		entryEndsAt = entryStartedAt + c.settings.entrySeconds * 1000L;
		lastBeep = -1;
		toast(Lang.t("toast.giveawayStarted", c.joinExample()));
		ClientBridge.sound(ClientBridge.Sfx.OPEN);
		ActivityLog.add(ActivityLog.Kind.GAME, Lang.t("toast.giveawayStarted", c.joinExample()) + " – " + c.selectedGame.displayName());
		return true;
	}

	/** Cancels the giveaway (during joining or the game). Nobody wins. */
	public void cancelGiveaway() {
		if (state == State.IDLE) return;
		StreamGames.lobby().setOpen(false);
		if (state == State.ENTRY) StreamGames.lobby().clear();
		simulation = null;
		preview = false;
		state = State.IDLE;
		toast(Lang.t("toast.cancelled"), ToastKind.WARN);
		ClientBridge.sound(ClientBridge.Sfx.CLICK);
	}

	/** Ends the running game right now; the current leader wins. */
	public void endGame() {
		if (state == State.RUNNING && simulation != null) simulation.forceFinish();
	}

	/** Plays the selected game with sample characters. Never saved, nobody wins anything. */
	public void startPreview() {
		if (busy()) return;
		launch(CharacterPool.sampleNames(10), true);
	}

	/** Leaves the results and goes back to the setup. */
	public void closeGame() {
		state = State.IDLE;
		simulation = null;
		preview = false;
	}

	private void entryFinished() {
		Lobby lobby = StreamGames.lobby();
		lobby.setOpen(false);
		int need = requiredPlayers();
		if (lobby.size() < need) {
			state = State.IDLE;
			notice = Lang.t("notice.notEnough", lobby.size(), need);
			noticeTime = System.currentTimeMillis();
			toast(notice, ToastKind.WARN);
			ClientBridge.sound(ClientBridge.Sfx.ERROR);
			ActivityLog.add(ActivityLog.Kind.GAME, notice);
			return;
		}
		toast(Lang.t("toast.joinClosed", lobby.size()), ToastKind.SUCCESS);
		platforms.clear();
		for (dev.flay.streamgames.lobby.Participant p : lobby.participants()) platforms.put(p.ign(), p.platform());
		launch(lobby.igns(), false);
	}

	private void launch(List<String> players, boolean isPreview) {
		ModConfig c = cfg();
		c.settings.sanitize();
		runningType = c.selectedGame;
		runningSettings = c.settings.copy();
		runningPlayers = List.copyOf(players);
		if (!isPreview) {
			c.recentGames.remove(runningType);
			c.recentGames.add(0, runningType);
			while (c.recentGames.size() > 5) c.recentGames.remove(c.recentGames.size() - 1);
			ConfigManager.save();
		}
		preview = isPreview;
		List<String> shuffled = new ArrayList<>(players);
		Collections.shuffle(shuffled, random);
		simulation = runningType.create(shuffled, runningSettings, random);
		ranking = List.of();
		state = State.RUNNING;
		ClientBridge.sound(ClientBridge.Sfx.START);
		ActivityLog.add(ActivityLog.Kind.GAME,
				(isPreview ? Lang.t("status.preview") + ": " : "") + runningType.displayName() + " · " + Lang.t("hist.players", players.size()));
		ClientBridge.openArena();
	}

	/**
	 * Game over: the winners are decided once here. The same record is announced, shown in the
	 * winner popup and stored in the Winner History, so the three can never differ.
	 */
	private void gameFinished() {
		ranking = List.copyOf(simulation.ranking());
		state = State.RESULTS;
		GameHistory.Record r = new GameHistory.Record();
		r.time = System.currentTimeMillis();
		r.game = runningType;
		r.participants = runningPlayers.size();
		r.players = new ArrayList<>(runningPlayers);
		r.seconds = Math.round(simulation.time() - simulation.finishedFor());
		List<String> w = winners();
		for (int i = 0; i < w.size(); i++)
			r.winners.add(new GameHistory.Winner(i + 1, w.get(i), prizeFor(i), platforms.get(w.get(i)), simulation.survivalTime(w.get(i))));
		if (!preview && !w.isEmpty()) {
			GameHistory.add(r);
			ClientBridge.announce(buildAnnouncementLines(w));
			ActivityLog.add(ActivityLog.Kind.GAME, Lang.t("sim.winner") + ": " + String.join(", ", w));
		}
		showWinner(r, preview);
		ClientBridge.closeArena();
	}

	/** Shows the winner popup for a finished giveaway (also used to show the last winner again). */
	public void showWinner(GameHistory.Record r, boolean isPreview) {
		winner = r;
		winnerPreview = isPreview;
		winnerSince = System.currentTimeMillis();
	}

	/** The giveaway shown in the winner popup right now, or null. */
	public GameHistory.Record winner() {
		return winner != null && System.currentTimeMillis() - winnerSince < cfg().popupSeconds * 1000L ? winner : null;
	}

	public long winnerSince() { return winnerSince; }
	public boolean winnerIsPreview() { return winnerPreview; }

	/** "+30 SEC": adds exactly 30 seconds to the running game. Does nothing once the game is decided. */
	public boolean addTime() {
		if (!canAddTime() || !simulation.addTime(EXTRA_SECONDS)) return false;
		toast(Lang.t("toast.timeAdded", EXTRA_SECONDS), ToastKind.SUCCESS);
		return true;
	}

	public boolean canAddTime() { return state == State.RUNNING && simulation != null && !simulation.finished(); }

	/** The winners in place order; never more than the number of players. */
	public List<String> winners() {
		int n = runningSettings().winners;
		return ranking.subList(0, Math.min(n, ranking.size()));
	}

	public String prizeFor(int place) { return cfg().prize(); }

	public List<String> buildAnnouncementLines(List<String> w) {
		List<String> lines = new ArrayList<>();
		String prefix = Lang.t("chat.prefix") + " ";
		if (w.size() == 1) {
			lines.add(prefix + Lang.t("chat.congrats", w.get(0), prizeFor(0)));
		} else {
			lines.add(prefix + Lang.t("chat.congratsMany", String.join(", ", w), prizeFor(0)));
		}
		return lines;
	}

	public void toast(String text) { toast(text, ToastKind.INFO); }

	public void toast(String text, ToastKind kind) {
		if (cfg().notifications && kind != ToastKind.JOIN) ClientBridge.sound(ClientBridge.Sfx.NOTIFY);
		toasts.add(new Toast(text, System.currentTimeMillis(), kind));
		while (toasts.size() > 4) toasts.remove(0);
	}

	// ------------------------------------------------------------------ ticking

	/** Called every client tick (20/s): entry timer and the automatic game start. */
	public void tick() {
		toasts.removeIf(t -> System.currentTimeMillis() - t.time() > cfg().hud.toastSeconds * 1000L + 500);
		if (state == State.RESULTS && winner() == null) closeGame(); // popup is over, ready for the next giveaway
		if (state != State.ENTRY) return;
		long ms = entryEndsAt - System.currentTimeMillis();
		if (ms <= 0) {
			entryFinished();
		} else if (ms <= 5000) {
			int sec = (int) Math.ceil(ms / 1000.0);
			if (sec != lastBeep) {
				lastBeep = sec;
				ClientBridge.sound(ClientBridge.Sfx.TICK);
			}
		}
	}

	/**
	 * Advance the running game by real elapsed (wall clock) time. Long frames are split into small
	 * steps, so the game clock never drifts from real time even at low FPS. Safe to call several
	 * times per frame. When the game length is reached the simulation ends itself.
	 */
	public void frame() {
		long now = System.nanoTime();
		float dt = Math.min(5f, (now - lastFrame) / 1e9f);
		lastFrame = now;
		if (state != State.RUNNING || simulation == null) return;
		dev.flay.streamgames.game.sim.Actor.speedMul = 1f; // fixed: game speed must match the game clock
		while (dt > 0 && state == State.RUNNING) {
			float step = Math.min(0.05f, dt);
			dt -= step;
			simulation.tick(step);
			for (Simulation.Cue c : simulation.drainCues()) ClientBridge.cue(c);
			if (simulation.finished() && simulation.finishedFor() > 3.5f) gameFinished();
		}
	}

	private static ModConfig cfg() { return ConfigManager.get(); }
}
