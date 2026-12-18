package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Musical Chairs: walk around the chairs while the music plays; when it stops, grab a seat. */
public class MusicalChairsSimulation extends Simulation {
	private static final float CX = Canvas.W / 2f, CY = 160f;
	private enum Phase { MUSIC, RUSH, SEATED }

	private Phase phase = Phase.MUSIC;
	private float phaseLeft = 3f;
	private float orbit;
	private int chairs;
	private final List<Actor> losers = new ArrayList<>();

	public MusicalChairsSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		chairs = Math.max(1, actors.size() - 1);
		banner(Lang.t("game.chairs"), Lang.t("sim.getReady"), 0xFFB57BFF);
		placeWalkers(true);
	}

	private float ringR() { return 40 + Math.min(70, aliveCount() * 4); }

	private void placeWalkers(boolean instant) {
		List<Actor> a = alive();
		for (int i = 0; i < a.size(); i++) {
			double ang = orbit + i * Math.PI * 2 / a.size();
			float x = CX + (float) Math.cos(ang) * (ringR() + 26), y = CY + (float) Math.sin(ang) * (ringR() + 26) * 0.45f;
			if (instant) a.get(i).teleport(x, y);
			else a.get(i).moveTo(x, y, 140f);
		}
	}

	private float[] chairPos(int i) {
		double ang = i * Math.PI * 2 / Math.max(1, chairs);
		return new float[]{CX + (float) Math.cos(ang) * ringR(), CY + (float) Math.sin(ang) * ringR() * 0.45f};
	}

	@Override
	protected void step(float dt) {
		phaseLeft -= dt;
		switch (phase) {
			case MUSIC -> {
				orbit += dt * 0.6f;
				placeWalkers(false);
				if (random.nextFloat() < dt * 4) fx.popup("♪", CX + rnd(-80, 80), CY - 60 + rnd(-10, 10), 0xFFB57BFF);
				if (phaseLeft <= 0) {
					phase = Phase.RUSH;
					phaseLeft = 1.4f;
					banner(Lang.t("chairs.stop"), "", 0xFFFF9F43);
					cue(Cue.GO);
					int k = Math.min(victimsForWave(), aliveCount() - 1);
					losers.clear();
					losers.addAll(pickVictims(k));
					chairs = aliveCount() - losers.size();
					List<Actor> seated = new ArrayList<>(alive());
					seated.removeAll(losers);
					Collections.shuffle(seated, random);
					for (int i = 0; i < seated.size(); i++) {
						float[] p = chairPos(i);
						seated.get(i).moveTo(p[0], p[1] + 2, 150f);
					}
					for (Actor l : losers) l.moveTo(CX + rnd(-30, 30), CY + rnd(-8, 8), 110f);
				}
			}
			case RUSH -> {
				if (phaseLeft <= 0) {
					for (Actor l : losers) {
						fx.popup(Lang.t("chairs.noSeat"), l.x, l.y - 40, 0xFFFF6B6B);
						eliminate(l, rnd(-40, 40));
					}
					cue(Cue.ELIMINATE);
					phase = Phase.SEATED;
					phaseLeft = 1.2f;
				}
			}
			case SEATED -> {
				if (phaseLeft <= 0) {
					chairs = Math.max(1, aliveCount() - 1);
					phase = Phase.MUSIC;
					phaseLeft = Math.max(2f, waveInterval(4f, 16f) - 2.6f);
					banner(Lang.t("chairs.music"), Lang.t("sim.alive", aliveCount()), 0xFFB57BFF);
				}
			}
		}
	}

	@Override
	public void renderWorld(Canvas c) {
		c.tile("oak_planks", 0, 0, Canvas.W, Canvas.H, 24, 0xFFFFFFFF);
		c.rect(0, 0, Canvas.W, Canvas.H, 0x30000000);
		for (int i = 0; i < chairs; i++) {
			float[] p = chairPos(i);
			c.block("spruce_planks", p[0] - 6, p[1] - 12, 12, 10, 0xFFFFFFFF);
			c.rect(p[0] - 6, p[1] - 2, 2, 5, 0xFF5A3A1A);
			c.rect(p[0] + 4, p[1] - 2, 2, 5, 0xFF5A3A1A);
		}
	}
}
