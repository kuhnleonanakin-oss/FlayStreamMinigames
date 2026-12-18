package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Base class of every visual minigame. A simulation is pure logic + drawing through {@link Canvas};
 * it never touches the world or the server. It runs until one character is left and produces a
 * full ranking (1st = last survivor, then reverse elimination order).
 */
public abstract class Simulation {
	protected final List<Actor> actors = new ArrayList<>();
	protected final GameSettings settings;
	protected final Random random;
	protected final Effects fx = new Effects();

	/** Elimination order; index 0 = first out. */
	private final List<String> eliminated = new ArrayList<>();
	private final List<String> finishedRanking = new ArrayList<>();
	private final java.util.Map<String, Float> outAt = new java.util.HashMap<>();

	private void recordOut(Actor a) {
		eliminated.add(a.name);
		outAt.put(a.name, time);
	}

	protected float time;          // seconds since start
	protected float duration;      // planned total seconds
	protected String banner = "";
	protected String subBanner = "";
	protected float bannerTime;
	protected int bannerColor = 0xFFFFFFFF;
	private boolean finished;
	private float finishedFor;

	/** Simple sound cue queue consumed by the client layer. */
	public enum Cue { TICK, GO, ELIMINATE, BIG_ELIMINATE, WIN, FOUND, BREAK, LIGHTNING, EXPLODE }
	private final List<Cue> cues = new ArrayList<>();

	protected Simulation(List<String> players, GameSettings settings, Random random) {
		this.settings = settings;
		this.random = random;
		this.duration = settings.durationSeconds;
		for (String p : players) actors.add(new Actor(p, Canvas.W / 2f, Canvas.H / 2f));
		Collections.shuffle(actors, random);
		float s = characterAutoScale(actors.size());
		for (Actor a : actors) a.scale = s;
	}

	public abstract void renderWorld(Canvas c);

	/** Optional per-character decorations (vehicles, health bars...). */
	protected void drawBehind(Canvas c, Actor a) {}

	protected void drawInFront(Canvas c, Actor a) {}

	/** Games that do not end by elimination (races, raffle) return true when they are over. */
	protected boolean done() { return false; }

	/** Whether the generic "N alive" counter is shown. */
	protected boolean showAliveCounter() { return true; }

	protected abstract void step(float dt);

	/** Performance setting: maximum characters drawn per frame. */
	public static volatile int maxDrawn = 60;

	/** Character height in virtual pixels before the per-actor scale. */
	public float baseCharacterHeight = 30f;

	// ------------------------------------------------------------------ public API

	public final void tick(float dt) {
		if (dt <= 0) return;
		time += dt;
		bannerTime += dt;
		if (!finished) {
			if (aliveCount() <= 1 || done()) finish();
			else if (time >= duration) {                // the game length is exact: time up = game over
				forceFinish();
				if (!finished) finish();
			}
			else step(dt);
		} else {
			finishedFor += dt;
		}
		for (Actor a : actors) a.update(dt);
		fx.update(dt);
	}

	public final void render(Canvas c) {
		renderWorld(c);
		List<Actor> sorted = new ArrayList<>();
		for (Actor a : actors) if (a.visible()) sorted.add(a);
		if (sorted.size() > maxDrawn) {
			// performance limit: keep the alive / animated ones
			sorted.sort(Comparator.comparingInt(a -> a.alive || a.state == Actor.State.FALL ? 0 : 1));
			sorted = new ArrayList<>(sorted.subList(0, maxDrawn));
		}
		sorted.sort(Comparator.comparingDouble(a -> a.y));
		for (Actor a : sorted) {
			drawBehind(c, a);
			c.character(a, baseCharacterHeight * a.scale);
			drawInFront(c, a);
		}
		fx.render(c);
		renderHud(c);
	}

	public boolean finished() { return finished; }
	/** Seconds since the last player was decided – lets the UI hold the victory animation briefly. */
	public float finishedFor() { return finishedFor; }
	public float time() { return time; }
	public float duration() { return duration; }
	public List<Actor> actors() { return actors; }

	/** Whether this game knocks players out (shows joined / alive / out statistics). */
	public boolean hasEliminations() { return showAliveCounter(); }

	/** Players who joined this game. */
	public int joinedCount() { return actors.size(); }

	public int aliveCount() {
		int n = 0;
		for (Actor a : actors) if (a.alive) n++;
		return n;
	}

	public List<Actor> alive() {
		List<Actor> l = new ArrayList<>();
		for (Actor a : actors) if (a.alive) l.add(a);
		return l;
	}

	/** Final ranking, best first. Only complete once {@link #finished()} is true. */
	public List<String> ranking() {
		if (!finishedRanking().isEmpty()) return finishedRanking();
		List<String> r = new ArrayList<>();
		for (Actor a : actors) if (a.alive) r.add(a.name);
		for (int i = eliminated.size() - 1; i >= 0; i--) r.add(eliminated.get(i));
		return r;
	}

	public List<Cue> drainCues() {
		List<Cue> c = new ArrayList<>(cues);
		cues.clear();
		return c;
	}

	/**
	 * Force an immediate end (game length reached or "End now"). The current ranking decides:
	 * the best placed survivor wins, the others go out from the worst upwards.
	 */
	public void forceFinish() {
		if (finished) return;
		List<String> order = ranking();
		List<Actor> alive = alive();
		alive.sort(Comparator.comparingInt(a -> {
			int i = order.indexOf(a.name);
			return i < 0 ? Integer.MAX_VALUE : i;
		}));
		for (int i = alive.size() - 1; i >= 1; i--) eliminate(alive.get(i), 0);
		finish();
	}

	/** Seconds of game time left (shown in every HUD). One clock for every game: duration - time. */
	public final float remaining() { return Math.max(0f, duration - time); }

	/**
	 * "+30 SEC": extends the one authoritative game clock while the game runs. Nothing is restarted
	 * or reset; the elimination schedule and the pace of races are re-planned for the new end.
	 */
	public final boolean addTime(float seconds) {
		if (finished || seconds <= 0) return false;
		duration += seconds;
		nextWaveAt = -1f;
		onTimeAdded(seconds);
		return true;
	}

	/** Games with their own plan (races, boss...) adjust it here. */
	protected void onTimeAdded(float seconds) {}

	/** Seconds this player stayed in the game (the full time for survivors). */
	public float survivalTime(String name) { return outAt.getOrDefault(name, time); }

	// ------------------------------------------------------------------ helpers for subclasses

	private List<String> finishedRanking() { return finishedRanking; }

	protected void eliminate(Actor a, float pushX) {
		if (!a.alive) return;
		a.fall(pushX);
		recordOut(a);
		if (settings != null) fx.burst(a.x, a.y - 10, 10, 0xFFFF5555);
	}

	/** Mark as out without the falling animation (e.g. found in hide and seek). */
	protected void eliminateQuietly(Actor a) {
		if (!a.alive) return;
		a.alive = false;
		recordOut(a);
	}

	protected void cue(Cue c) { cues.add(c); }

	protected void banner(String title, String sub, int color) {
		banner = title;
		subBanner = sub == null ? "" : sub;
		bannerColor = color;
		bannerTime = 0;
	}

	protected final void finish() {
		if (finished) return;
		finished = true;
		finishedRanking.clear();
		finishedRanking.addAll(ranking());
		for (Actor a : actors) {
			if (a.alive) {
				a.celebrate();
				a.alpha = 1f;
				a.outline = true;
				a.outlineColor = 0xFFFFD700;
				fx.confetti(a.x, a.y - 30, 70);
			}
		}
		List<String> top = ranking();
		banner(Lang.t("sim.winner"), top.isEmpty() ? "" : top.get(0), 0xFFFFD54A);
		cue(Cue.WIN);
	}

	/** Seconds left of the planned duration (the single game clock, including intros). */
	protected final float timeLeft() { return Math.max(0f, duration - time); }

	/** 0..1 share of the game length that has passed. */
	protected final float progress() { return Math.min(1f, time / Math.max(1f, duration)); }

	// ------------------------------------------------------------------ central elimination schedule

	/** Last elimination is planned this many seconds before the end of the game length. */
	private static final float FINAL_GAP = 2f;
	private float nextWaveAt = -1f;
	private float waveMin = 3f;

	private int plannedWaves(float minSec) {
		float t = timeLeft() - FINAL_GAP;
		int remaining = aliveCount() - 1;
		if (remaining <= 0) return 0;
		if (t <= minSec) return 1;
		return Math.max(1, Math.min(remaining, (int) Math.floor(t / minSec)));
	}

	/**
	 * Central schedule for planned eliminations: the remaining players are knocked out in evenly
	 * spaced waves, and the final duel is decided just before the game clock runs out. Returns 0
	 * while it is not yet time for the next wave, so every game fills its configured length.
	 */
	protected int victimsForWave() {
		int alive = aliveCount();
		if (alive <= 1) return 0;
		if (timeLeft() <= FINAL_GAP + 0.5f) return alive - 1;   // final showdown
		int waves = plannedWaves(waveMin);
		if (nextWaveAt < 0) {
			nextWaveAt = time + (timeLeft() - FINAL_GAP) / Math.max(1, waves);
			return 0;
		}
		if (time < nextWaveAt - 0.05f) return 0;
		int k = (int) Math.ceil((alive - 1) / (double) Math.max(1, waves));
		k = Math.max(1, Math.min(alive - 1, k));
		int wavesAfter = Math.max(1, plannedWaves(waveMin) - 1);
		nextWaveAt = time + (timeLeft() - FINAL_GAP) / wavesAfter;
		return k;
	}

	/** Seconds until the sim should look for the next wave again (aligned with the central schedule). */
	protected float waveInterval(float minSeconds, float maxSeconds) {
		waveMin = Math.max(1.5f, minSeconds);
		if (nextWaveAt < 0) nextWaveAt = time + (timeLeft() - FINAL_GAP) / Math.max(1, plannedWaves(waveMin));
		return Math.max(0.5f, Math.min(Math.max(minSeconds, 0.5f) + 60f, nextWaveAt - time));
	}

	/** How many players may go out right now without running ahead of the game clock. */
	protected int maxLossesNow() {
		int alive = aliveCount();
		if (alive <= 1) return 0;
		if (timeLeft() <= FINAL_GAP + 0.5f) return alive - 1;
		int out = actors.size() - alive;
		int allowed = (int) Math.floor((actors.size() - 1) * progress() + 1f) - out;
		return Math.max(0, Math.min(alive - 2, allowed));
	}

	/** A short "saved!" popup used when a game rescues a player to keep the schedule. */
	protected void saved(Actor a) {
		fx.popup(Lang.t("sim.saved"), a.x, a.y - 36, 0xFF7CF29A);
	}

	/**
	 * Whether an unplanned elimination (a fall, a hit, a catch...) may happen right now: never more
	 * players out than the clock allows, and the last two survive until the final seconds. Games
	 * rescue the player instead when this returns false.
	 */
	protected boolean canLose() {
		int alive = aliveCount();
		if (alive <= 1) return false;
		if (timeLeft() <= FINAL_GAP + 0.5f) return true;
		if (alive <= 2) return false;
		int out = actors.size() - alive;
		float allowed = (actors.size() - 1) * progress() + 1f;
		return out < allowed;
	}

	protected List<Actor> pickVictims(int k) {
		List<Actor> alive = alive();
		Collections.shuffle(alive, random);
		return new ArrayList<>(alive.subList(0, Math.min(k, Math.max(0, alive.size() - 1))));
	}

	/** Elimination announcement. */
	protected String eliminatedText(int n) { return Lang.t("sim.eliminated", n); }

	protected float rnd(float lo, float hi) { return lo + random.nextFloat() * (hi - lo); }

	protected static float characterAutoScale(int n) {
		if (n <= 8) return 1.15f;
		if (n <= 16) return 1f;
		if (n <= 30) return 0.85f;
		if (n <= 50) return 0.72f;
		return 0.6f;
	}

	/** Movement speed multiplier so characters keep up when the game is short. */
	protected float pace() {
		return Math.max(0.8f, Math.min(1.6f, 120f / Math.max(30f, duration)));
	}

	protected void renderHud(Canvas c) {
		// live player statistics: joined · alive · out (games without eliminations show their own panel)
		if (showAliveCounter()) {
			int alive = aliveCount(), joined = actors.size(), out = joined - alive;
			String a = Lang.t("stat.joined", joined), b = Lang.t("stat.alive", alive), d = Lang.t("stat.out", out);
			float w = (c.textWidth(a) + c.textWidth(b) + c.textWidth(d)) * 0.85f + 34;
			c.rect(6, 6, w, 13, 0xA0000000);
			float x = 11;
			c.text(a, x, 9, 0xFFDDDDDD, 0.85f, false, false);
			x += c.textWidth(a) * 0.85f + 8;
			c.text(b, x, 9, 0xFF7CF29A, 0.85f, false, false);
			x += c.textWidth(b) * 0.85f + 8;
			c.text(d, x, 9, 0xFFFF8A80, 0.85f, false, false);
		}

		// timer
		int left = (int) Math.ceil(Math.max(0f, timeLeft()));
		String tl = String.format("%d:%02d", left / 60, left % 60);
		int tw = c.textWidth(tl);
		c.rect(Canvas.W - tw - 16, 6, tw + 10, 13, 0xA0000000);
		c.text(tl, Canvas.W - tw - 11, 9, 0xFFFFFFFF, 1f, false, false);

		// who went out in the last seconds (bottom left)
		if (showAliveCounter() && !finished) {
			int line = 0;
			for (int i = eliminated.size() - 1; i >= 0 && line < 3; i--) {
				float age = time - outAt.get(eliminated.get(i));
				if (age > 3f) break;
				int al = (int) (Math.min(1f, 3f - age) * 255);
				String t = Lang.t("feed.out", eliminated.get(i));
				c.rect(6, Canvas.H - 17 - line * 12, c.textWidth(t) * 0.8f + 9, 11, (al * 5 / 8) << 24);
				c.text(t, 10, Canvas.H - 15 - line * 12, Math.max(8, al) << 24 | 0xFF8A80, 0.8f, false, false);
				line++;
			}
		}

		// banner
		if (!banner.isEmpty() && (bannerTime < 2.6f || finished)) {
			float a = finished ? 1f : Math.min(1f, Math.min(bannerTime * 5f, (2.6f - bannerTime) * 3f));
			int alpha = (int) (a * 255) << 24;
			float pop = finished ? 1f + 0.04f * (float) Math.sin(time * 4) : 1f + Math.max(0f, 0.25f - bannerTime) * 1.2f;
			float scale = 2.2f * pop;
			c.rect(0, 28, Canvas.W, subBanner.isEmpty() ? 26 : 38, (int) (a * 0x90) << 24);
			c.text(banner, Canvas.W / 2f, 33, (bannerColor & 0xFFFFFF) | alpha, scale, true, true);
			if (!subBanner.isEmpty()) c.text(subBanner, Canvas.W / 2f, 54, 0xFFFFFF | alpha, 1f, true, true);
		}
	}
}
