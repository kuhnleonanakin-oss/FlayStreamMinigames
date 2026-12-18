package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * TNT Run: three stacked floors. Blocks vanish shortly after someone steps on them; fall through a
 * hole and you land on the floor below. Falling through the bottom floor eliminates you.
 */
public class TntRunSimulation extends Simulation {
	private static final int COLS = 18, ROWS = 3, LEVELS = 3;
	private static final float X0 = 15, TW = 25, TH = 11;
	private static final float[] LEVEL_Y = {82, 146, 210};

	private final float[][][] decay = new float[LEVELS][ROWS][COLS]; // 0 = solid, >0 = vanishing timer, <0 = gone
	private final Map<Actor, int[]> pos = new HashMap<>();          // level, row, col
	private final Map<Actor, Float> falling = new HashMap<>();
	private float countdown = 3.5f;
	private int lastCount = -1;
	private float crumble;                                          // end-game crumbling
	private final float decaySpeed;                                 // paced so the game fills its length

	public TntRunSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		for (Actor a : actors) {
			int r = random.nextInt(ROWS), col = random.nextInt(COLS);
			pos.put(a, new int[]{0, r, col});
			a.scale *= 0.62f;
			a.teleport(cx(col), cy(0, r));
		}
		float perLevel = Math.max(6f, (duration - 8f) * 0.8f / LEVELS);
		decaySpeed = Math.max(0.08f, Math.min(3f, COLS * ROWS * 0.6f / (Math.max(1, actors.size()) * perLevel)));
		banner(Lang.t("game.tntrun"), Lang.t("tntrun.levels", LEVELS), 0xFFFF5E4A);
	}

	private static float cx(int col) { return X0 + col * TW + TW / 2f; }

	private static float cy(int level, int row) { return LEVEL_Y[level] + row * TH + TH * 0.8f; }

	@Override
	protected void step(float dt) {
		if (countdown > 0) {
			countdown -= dt;
			int sec = (int) Math.ceil(countdown);
			if (sec != lastCount) {
				lastCount = sec;
				if (sec > 0) { banner(String.valueOf(sec), Lang.t("game.tntrun"), 0xFFFF5E4A); cue(Cue.TICK); }
				else { banner(Lang.t("tntrun.run"), "", 0xFFFF9F43); cue(Cue.GO); }
			}
			return;
		}
		// blocks fade after being stepped on
		float speed = decaySpeed;
		for (int l = 0; l < LEVELS; l++)
			for (int r = 0; r < ROWS; r++)
				for (int c = 0; c < COLS; c++)
					if (decay[l][r][c] > 0) {
						decay[l][r][c] += dt * speed;
						if (decay[l][r][c] >= 1f) {
							decay[l][r][c] = -1;
							fx.dust(cx(c), cy(l, r), 2, 0xFFD6C38A);
						}
					}
		// when time is up the remaining floor crumbles from the edges
		if (timeLeft() <= 0) {
			crumble += dt;
			if (crumble > 0.25f) {
				crumble = 0;
				int l = random.nextInt(LEVELS), r = random.nextInt(ROWS), c = random.nextInt(COLS);
				if (decay[l][r][c] == 0) decay[l][r][c] = 0.01f;
			}
		}
		for (Actor a : alive()) {
			int[] p = pos.get(a);
			Float f = falling.get(a);
			if (f != null) {
				// falling to the next level
				f += dt;
				falling.put(a, f);
				a.teleport(a.x, a.y + 140 * dt);
				if (p[0] >= LEVELS - 1) {
					if (f > 0.25f) {
						falling.remove(a);
						if (canLose()) {
							eliminate(a, rnd(-20, 20));
							cue(Cue.ELIMINATE);
						} else {
							// lands on a fresh emergency block of the bottom floor
							int r = random.nextInt(ROWS), col = random.nextInt(COLS);
							decay[LEVELS - 1][r][col] = 0;
							p[1] = r;
							p[2] = col;
							a.teleport(cx(col), cy(LEVELS - 1, r));
							saved(a);
						}
					}
				} else if (a.y >= cy(p[0] + 1, p[1])) {
					p[0]++;
					falling.remove(a);
					a.teleport(a.x, cy(p[0], p[1]));
					fx.dust(a.x, a.y, 4, 0xFFD6C38A);
					cue(Cue.BREAK);
				}
				continue;
			}
			// standing on a missing block -> fall
			if (decay[p[0]][p[1]][p[2]] < 0) {
				falling.put(a, 0f);
				a.teleport(a.x, a.y);
				continue;
			}
			// mark the block under us
			if (decay[p[0]][p[1]][p[2]] == 0) decay[p[0]][p[1]][p[2]] = 0.01f;
			// step to a neighbouring solid block before the one under us is gone
			if (a.arrived() && (decay[p[0]][p[1]][p[2]] > 0.55f || random.nextFloat() < dt * 0.4f)) {
				int[] best = null;
				int tries = 8;
				while (tries-- > 0) {
					int nr = Math.max(0, Math.min(ROWS - 1, p[1] + random.nextInt(3) - 1));
					int nc = Math.max(0, Math.min(COLS - 1, p[2] + random.nextInt(3) - 1));
					if ((nr != p[1] || nc != p[2]) && decay[p[0]][nr][nc] == 0) { best = new int[]{nr, nc}; break; }
				}
				if (best != null) {
					p[1] = best[0];
					p[2] = best[1];
					a.moveTo(cx(p[2]), cy(p[0], p[1]), 70f * pace());
				}
			}
		}
	}

	@Override
	public void renderWorld(Canvas c) {
		c.rect(0, 0, Canvas.W, Canvas.H, 0xFF101826);
		for (int l = 0; l < LEVELS; l++) {
			c.text(Lang.t("tntrun.level", l + 1), 4, LEVEL_Y[l] - 10, 0x90FFFFFF, 0.6f, false, false);
			for (int r = 0; r < ROWS; r++)
				for (int col = 0; col < COLS; col++) {
					float d = decay[l][r][col];
					if (d < 0) continue;
					float x = X0 + col * TW, y = LEVEL_Y[l] + r * TH;
					c.block("sand", x, y, TW, TH, d > 0 ? 0xFFFFB0A0 : 0xFFFFFFFF);
					c.rect(x, y + TH - 2, TW, 2, 0xFFB0332A); // TNT underneath
				}
		}
	}
}
