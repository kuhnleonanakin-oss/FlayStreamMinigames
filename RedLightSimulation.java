package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.List;
import java.util.Random;

/** Red Light, Green Light: run on green, freeze on red. Whoever is caught moving is out. */
public class RedLightSimulation extends Simulation {
	private static final float START_X = 40, FINISH_X = 420;
	private boolean green;
	private float phaseLeft = 2.5f;
	private int light = 0;

	public RedLightSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		int n = actors.size();
		for (int i = 0; i < n; i++) {
			Actor a = actors.get(i);
			a.teleport(START_X, 80 + (175f * (i + 0.5f) / n));
		}
		banner(Lang.t("game.rlgl"), Lang.t("sim.getReady"), 0xFF5CE08A);
	}

	@Override
	protected void step(float dt) {
		phaseLeft -= dt;
		if (phaseLeft > 0) return;
		if (!green) {
			green = true;
			phaseLeft = Math.max(1.5f, waveInterval(3f, 14f) * 0.6f);
			banner(Lang.t("rlgl.green"), "", 0xFF5CE08A);
			cue(Cue.GO);
			for (Actor a : alive()) {
				float dist = (FINISH_X - START_X) * rnd(0.06f, 0.14f) * pace();
				a.moveTo(Math.min(FINISH_X - 10, a.x + dist), a.y, rnd(45, 85));
			}
		} else {
			green = false;
			light++;
			banner(Lang.t("rlgl.red"), "", 0xFFFF5555);
			cue(Cue.TICK);
			// a few runners don't stop in time
			for (Actor v : pickVictims(victimsForWave())) {
				fx.popup(Lang.t("rlgl.caught"), v.x, v.y - 40, 0xFFFF6B6B);
				eliminate(v, 20f);
			}
			for (Actor a : alive()) a.moveTo(a.x, a.y, 200f); // everyone else freezes
			phaseLeft = Math.max(1.2f, waveInterval(3f, 14f) * 0.4f);
		}
	}

	@Override
	public void renderWorld(Canvas c) {
		c.tile("sand", 0, 0, Canvas.W, Canvas.H, 24, 0xFFE8D9A8);
		c.rect(START_X - 6, 70, 3, 190, 0xFFFFFFFF);
		for (int i = 0; i < 10; i++) c.rect(FINISH_X, 70 + i * 19, 6, 19, i % 2 == 0 ? 0xFFFFFFFF : 0xFF111111);
		// the big light
		int col = green ? 0xFF5CE08A : 0xFFFF5555;
		c.rect(Canvas.W - 40, 80, 26, 60, 0xFF222222);
		c.rect(Canvas.W - 36, 84 + (green ? 30 : 0), 18, 22, col);
		c.rect(Canvas.W - 40, 140, 26, 4, 0xFF111111);
	}
}
