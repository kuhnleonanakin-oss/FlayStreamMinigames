package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Spleef: the snow floor cracks and breaks away in sections; whoever is standing on it falls. */
public class SpleefSimulation extends Simulation {
	private enum Phase { INTRO, WANDER, CRACK }

	private static final int ROWS = 7;
	private static final float TW = 24, TH = 18;
	private static final float Y0 = 82;
	private final int COLS;
	private final float X0;

	private final boolean[] present;
	private final float[] fallen; // >0 = falling block animation time
	private final Set<Integer> cracking = new HashSet<>();
	private final Map<Actor, Integer> tileOf = new HashMap<>();
	private final List<Actor> victims = new ArrayList<>();

	private Phase phase = Phase.INTRO;
	private float phaseTime;
	private float wanderTime;
	private float crackTime = 1.4f;

	public SpleefSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		COLS = Math.max(6, Math.min(16, Math.max(s.spleefColumns, (int) Math.ceil(players.size() / (double) ROWS) + 1)));
		X0 = (Canvas.W - COLS * TW) / 2f;
		present = new boolean[COLS * ROWS];
		fallen = new float[COLS * ROWS];
		java.util.Arrays.fill(present, true);
		List<Integer> tiles = new ArrayList<>();
		for (int i = 0; i < present.length; i++) tiles.add(i);
		Collections.shuffle(tiles, random);
		int i = 0;
		for (Actor a : actors) {
			int t = tiles.get(i++ % tiles.size());
			tileOf.put(a, t);
			a.teleport(cx(t), cy(t));
		}
		banner(Lang.t("game.spleef"), Lang.t("sim.getReady"), 0xFF9FE6FF);
	}

	private float cx(int t) { return X0 + (t % COLS) * TW + TW / 2f; }
	private float cy(int t) { return Y0 + (t / COLS) * TH + TH * 0.7f; }

	private void setPhase(Phase p) { phase = p; phaseTime = 0; }

	@Override
	protected void step(float dt) {
		phaseTime += dt;
		for (int t = 0; t < fallen.length; t++) if (fallen[t] > 0) fallen[t] += dt;
		switch (phase) {
			case INTRO -> {
				if (phaseTime > 2f) {
					wanderTime = waveInterval(3f, 20f) - crackTime;
					setPhase(Phase.WANDER);
					cue(Cue.GO);
				}
			}
			case WANDER -> {
				wander(dt, Set.of());
				if (phaseTime > Math.max(1.2f, wanderTime)) startCrack();
			}
			case CRACK -> {
				wander(dt, cracking);
				for (Actor v : victims) if (v.alive && random.nextFloat() < dt * 3) v.jump();
				if (phaseTime > crackTime) breakTiles();
			}
		}
	}

	private void wander(float dt, Set<Integer> avoid) {
		for (Actor a : alive()) {
			if (victims.contains(a)) continue;
			if (a.arrived() && random.nextFloat() < dt * 0.9f) {
				int t = tileOf.get(a);
				List<Integer> options = neighbours(t, avoid);
				if (!options.isEmpty()) {
					int n = options.get(random.nextInt(options.size()));
					tileOf.put(a, n);
					a.moveTo(cx(n), cy(n), 45f * pace());
				}
			}
		}
	}

	private List<Integer> neighbours(int t, Set<Integer> avoid) {
		List<Integer> l = new ArrayList<>();
		int c = t % COLS, r = t / COLS;
		int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		for (int[] o : d) {
			int nc = c + o[0], nr = r + o[1];
			if (nc < 0 || nr < 0 || nc >= COLS || nr >= ROWS) continue;
			int n = nr * COLS + nc;
			if (present[n] && !avoid.contains(n)) l.add(n);
		}
		return l;
	}

	private void startCrack() {
		victims.clear();
		cracking.clear();
		int k = victimsForWave();
		victims.addAll(pickVictims(k));
		Set<Actor> victimSet = new HashSet<>(victims);
		for (Actor v : victims) {
			cracking.add(tileOf.get(v));
			v.tx = v.x; v.ty = v.y; // freeze in place
		}
		// extra empty tiles break too, but always keep enough floor for the survivors
		int survivors = aliveCount() - victims.size();
		List<Integer> free = new ArrayList<>();
		Set<Integer> occupiedBySurvivors = new HashSet<>();
		for (Actor a : alive()) if (!victimSet.contains(a)) occupiedBySurvivors.add(tileOf.get(a));
		for (int t = 0; t < present.length; t++) if (present[t] && !cracking.contains(t) && !occupiedBySurvivors.contains(t)) free.add(t);
		Collections.shuffle(free, random);
		int remainingAfter = countPresent() - cracking.size();
		int extra = Math.min(free.size(), Math.max(0, Math.min(k * 2 + 2, remainingAfter - Math.max(survivors * 2, 6))));
		// prefer tiles next to already-broken ones so the floor erodes in sections
		free.sort((a, b) -> Integer.compare(brokenNeighbours(b), brokenNeighbours(a)));
		for (int i = 0; i < extra; i++) cracking.add(free.get(i));
		// survivors sharing a cracking tile step off
		for (Actor a : alive()) {
			if (victimSet.contains(a)) continue;
			int t = tileOf.get(a);
			if (cracking.contains(t)) {
				int safe = safeTile(t);
				tileOf.put(a, safe);
				a.moveTo(cx(safe), cy(safe), 90f * pace());
				a.jump();
			}
		}
		banner(Lang.t("sim.floorBreaks"), eliminatedText(victims.size()), 0xFF9FE6FF);
		cue(Cue.TICK);
		crackTime = Math.max(0.9f, Math.min(1.6f, waveInterval(3f, 20f) * 0.3f));
		setPhase(Phase.CRACK);
	}

	private int brokenNeighbours(int t) {
		int c = t % COLS, r = t / COLS, n = 0;
		if (c > 0 && !present[t - 1]) n++;
		if (c < COLS - 1 && !present[t + 1]) n++;
		if (r > 0 && !present[t - COLS]) n++;
		if (r < ROWS - 1 && !present[t + COLS]) n++;
		if (c == 0 || c == COLS - 1 || r == 0 || r == ROWS - 1) n++;
		return n;
	}

	private int safeTile(int from) {
		int best = -1;
		float bd = Float.MAX_VALUE;
		for (int t = 0; t < present.length; t++) {
			if (!present[t] || cracking.contains(t)) continue;
			float d = (float) Math.hypot(cx(t) - cx(from), cy(t) - cy(from));
			if (d < bd) { bd = d; best = t; }
		}
		return best < 0 ? from : best;
	}

	private int countPresent() {
		int n = 0;
		for (boolean b : present) if (b) n++;
		return n;
	}

	private void breakTiles() {
		for (int t : cracking) {
			present[t] = false;
			fallen[t] = 0.0001f;
			fx.dust(cx(t), cy(t) - 4, 5, 0xFFF4FBFF);
		}
		for (Actor v : victims) eliminate(v, rnd(-15, 15));
		cue(Cue.BREAK);
		if (victims.size() > 0) cue(victims.size() > 3 ? Cue.BIG_ELIMINATE : Cue.ELIMINATE);
		cracking.clear();
		victims.clear();
		wanderTime = waveInterval(3f, 20f) - crackTime;
		setPhase(Phase.WANDER);
	}

	@Override
	public void renderWorld(Canvas c) {
		// arena walls + void
		c.tile("packed_ice", 0, 0, Canvas.W, 70, 20, 0xFFFFFFFF);
		c.rect(0, 0, Canvas.W, 70, 0x30001020);
		c.rect(0, 70, Canvas.W, Canvas.H - 70, 0xFF0A0E1A);
		for (int i = 0; i < 6; i++) c.rect(0, 70 + i * 34, Canvas.W, 34, (0x10 * i) << 24 | 0x40203A);
		c.tile("blue_ice", 0, 66, Canvas.W, 6, 6, 0xFFFFFFFF);
		// platform shadow
		c.rect(X0 + 4, Y0 + ROWS * TH, COLS * TW - 8, 8, 0x60000000);
		for (int t = 0; t < present.length; t++) {
			float x = X0 + (t % COLS) * TW, y = Y0 + (t / COLS) * TH;
			if (present[t]) {
				boolean crack = cracking.contains(t);
				float shake = crack ? (float) Math.sin(c.time() * 60 + t) * 1.2f : 0f;
				c.block("snow", x + shake, y, TW, TH, crack ? 0xFFFFC9C9 : 0xFFFFFFFF);
				c.rect(x + shake, y + TH - 3, TW, 3, 0xFFB9CCD8);
				if (crack) {
					int a = (int) (120 + 100 * Math.sin(c.time() * 20));
					c.line(x + 4, y + 3, x + TW / 2, y + TH / 2, 1f, a << 24 | 0x4A2A2A);
					c.line(x + TW / 2, y + TH / 2, x + TW - 5, y + TH - 5, 1f, a << 24 | 0x4A2A2A);
				}
			} else if (fallen[t] > 0 && fallen[t] < 1.2f) {
				float f = fallen[t];
				float drop = f * f * 160;
				int alpha = (int) (255 * Math.max(0, 1 - f / 1.2f));
				c.block("snow", x + 2, y + drop, TW - 4, TH - 4, alpha << 24 | 0xFFFFFF);
			}
		}
	}
}
