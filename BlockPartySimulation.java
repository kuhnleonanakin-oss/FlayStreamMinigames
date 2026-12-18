package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Block Party: a colourful floor, music, then a colour is called. Everyone runs to a tile of that
 * colour; all other tiles disappear and whoever is still on a wrong colour falls.
 */
public class BlockPartySimulation extends Simulation {
	private enum Phase { DANCE, CALL, DROP }

	private static final String[] COLORS = {"red", "lime", "light_blue", "yellow", "magenta", "orange", "white", "purple"};
	private static final int[] COLOR_ARGB = {0xFFE5574F, 0xFF7CF29A, 0xFF55C8FF, 0xFFFFE27A, 0xFFFF6BD6, 0xFFFF9F43, 0xFFFFFFFF, 0xFFB57BFF};
	private static final int COLS = 16, ROWS = 8;
	private static final float TW = 26, TH = 18, X0 = (Canvas.W - COLS * TW) / 2f, Y0 = 82;

	private final int[] floor = new int[COLS * ROWS];
	private final boolean[] gone = new boolean[COLS * ROWS];
	private Phase phase = Phase.DANCE;
	private float phaseLeft = 3f;
	private int called = -1;
	private int round = 0;
	private final Set<Actor> victims = new HashSet<>();

	public BlockPartySimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		newFloor();
		for (Actor a : actors) {
			int t = random.nextInt(floor.length);
			a.teleport(cx(t), cy(t));
		}
		banner(Lang.t("game.blockparty"), Lang.t("sim.getReady"), 0xFFFF6BD6);
	}

	private float cx(int t) { return X0 + (t % COLS) * TW + TW / 2f; }

	private float cy(int t) { return Y0 + (t / COLS) * TH + TH * 0.7f; }

	private void newFloor() {
		int colors = Math.min(COLORS.length, 4 + round);
		for (int i = 0; i < floor.length; i++) {
			floor[i] = random.nextInt(colors);
			gone[i] = false;
		}
	}

	private int tileAt(float x, float y) {
		int c = (int) ((x - X0) / TW), r = (int) ((y - Y0) / TH);
		if (c < 0 || r < 0 || c >= COLS || r >= ROWS) return -1;
		return r * COLS + c;
	}

	@Override
	protected void step(float dt) {
		phaseLeft -= dt;
		switch (phase) {
			case DANCE -> {
				if (random.nextFloat() < dt * 5) fx.popup("♪", rnd(40, Canvas.W - 40), rnd(70, 90), COLOR_ARGB[random.nextInt(COLOR_ARGB.length)]);
				for (Actor a : alive()) if (a.arrived() && random.nextFloat() < dt * 1.2f) {
					int t = random.nextInt(floor.length);
					a.moveTo(cx(t), cy(t), 55f * pace());
				}
				if (phaseLeft <= 0) {
					round++;
					called = floor[random.nextInt(floor.length)];
					phase = Phase.CALL;
					phaseLeft = Math.max(1.4f, 3.5f - round * 0.25f);
					banner(Lang.t("blockparty.color." + COLORS[called]), Lang.t("blockparty.run"), COLOR_ARGB[called]);
					cue(Cue.GO);
					victims.clear();
					victims.addAll(pickVictims(victimsForWave()));
					List<Integer> safe = new ArrayList<>();
					for (int i = 0; i < floor.length; i++) if (floor[i] == called) safe.add(i);
					for (Actor a : alive()) {
						if (victims.contains(a)) {
							// a bit too slow: ends up next to the right colour
							int wrong;
							do { wrong = random.nextInt(floor.length); } while (floor[wrong] == called);
							a.moveTo(cx(wrong), cy(wrong), 60f);
						} else {
							int best = safe.get(0);
							float bd = Float.MAX_VALUE;
							for (int t : safe) {
								float d = (float) Math.hypot(cx(t) - a.x, cy(t) - a.y);
								if (d < bd) { bd = d; best = t; }
							}
							a.moveTo(cx(best) + rnd(-4, 4), cy(best) + rnd(-2, 2), Math.max(70f, bd / (phaseLeft * 0.8f)));
						}
					}
				}
			}
			case CALL -> {
				if (phaseLeft <= 0) {
					for (int i = 0; i < floor.length; i++) if (floor[i] != called) gone[i] = true;
					for (Actor a : alive()) {
						int t = tileAt(a.x, a.y);
						if (t < 0 || gone[t]) {
							eliminate(a, rnd(-15, 15));
						}
					}
					cue(Cue.BREAK);
					phase = Phase.DROP;
					phaseLeft = 1.6f;
				}
			}
			case DROP -> {
				if (phaseLeft <= 0) {
					newFloor();
					phase = Phase.DANCE;
					phaseLeft = Math.max(1.5f, waveInterval(4f, 16f) - 3.2f);
					banner(Lang.t("blockparty.dance"), Lang.t("sim.alive", aliveCount()), 0xFFFF6BD6);
				}
			}
		}
	}

	@Override
	public void renderWorld(Canvas c) {
		c.rect(0, 0, Canvas.W, Canvas.H, 0xFF0A0A14);
		for (int i = 0; i < 6; i++) {
			float x = (float) ((Math.sin(c.time() * 0.7 + i) * 0.5 + 0.5) * Canvas.W);
			c.rect(x - 20, 0, 40, Canvas.H, (0x10 << 24) | (COLOR_ARGB[i] & 0xFFFFFF));
		}
		for (int i = 0; i < floor.length; i++) {
			if (gone[i]) continue;
			float x = X0 + (i % COLS) * TW, y = Y0 + (i / COLS) * TH;
			c.block(COLORS[floor[i]] + "_wool", x, y, TW, TH, 0xFFFFFFFF);
		}
		if (phase == Phase.CALL && called >= 0) {
			c.rect(Canvas.W / 2f - 18, Canvas.H - 22, 36, 18, 0xA0000000);
			c.block(COLORS[called] + "_wool", Canvas.W / 2f - 14, Canvas.H - 20, 28, 14, 0xFFFFFFFF);
		}
	}
}
