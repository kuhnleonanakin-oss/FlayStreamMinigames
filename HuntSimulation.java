package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.List;
import java.util.Random;

/**
 * Hunt: Flay_W (the configured streamer name, with the streamer skin) hunts everyone else.
 * After a head-start phase the hunter sprints after one target at a time; the others flee when he
 * gets close. Whoever is touched is caught. The last runner standing wins.
 */
public class HuntSimulation extends Simulation {
	private enum Phase { HEADSTART, HUNT }

	private static final float MIN_X = 20, MAX_X = Canvas.W - 20, MIN_Y = 78, MAX_Y = Canvas.H - 14;
	private final Actor hunter;
	private Phase phase = Phase.HEADSTART;
	private float phaseTime;
	private float headStart;
	private Actor target;
	private float nextTarget = 0.5f;
	private int lastCount = -1;
	private final float[][] rocks = {{90, 120}, {200, 210}, {330, 110}, {400, 200}, {250, 150}, {130, 230}};

	public HuntSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		String hunterName = ConfigManager.get().fixedSeeker;
		actors.removeIf(a -> a.name.equalsIgnoreCase(hunterName)); // the hunter never competes for prizes
		hunter = new Actor(hunterName, Canvas.W / 2f, Canvas.H / 2f + 20);
		hunter.alive = false;
		hunter.outline = true;
		hunter.outlineColor = 0xFFFF4A4A;
		hunter.scale = characterAutoScale(actors.size()) * 1.15f;
		for (Actor a : actors) a.teleport(Canvas.W / 2f + rnd(-30, 30), Canvas.H / 2f + 20 + rnd(-14, 14));
		actors.add(hunter);
		headStart = settings.hideSeconds > 0 ? settings.hideSeconds : Math.max(4f, Math.min(10f, duration * 0.1f));
		banner(Lang.t("game.hunt"), Lang.t("hunt.hunterIs", hunterName), 0xFFFF6B5E);
	}

	@Override
	protected void step(float dt) {
		phaseTime += dt;
		if (phase == Phase.HEADSTART) {
			int sec = (int) Math.ceil(headStart - phaseTime);
			if (sec != lastCount && sec > 0) {
				lastCount = sec;
				banner(Lang.t("hunt.run", sec), Lang.t("hunt.hunterIs", hunter.name), 0xFF9FE6FF);
				cue(Cue.TICK);
			}
			for (Actor a : alive()) {
				if (a.arrived()) {
					double ang = Math.atan2(a.y - hunter.y, a.x - hunter.x) + rnd(-0.6f, 0.6f);
					a.moveTo(clampX(a.x + (float) Math.cos(ang) * 60), clampY(a.y + (float) Math.sin(ang) * 40), 85f * pace());
				}
			}
			if (phaseTime > headStart) {
				phase = Phase.HUNT;
				banner(Lang.t("hunt.go"), "", 0xFFFF5555);
				cue(Cue.GO);
			}
			return;
		}
		// choose the next target on the configured pace
		nextTarget -= dt;
		if ((target == null || !target.alive) && nextTarget <= 0) {
			// the hunter goes after the next player when the central schedule says so
			if (victimsForWave() > 0) target = nearest();
			nextTarget = Math.min(1f, waveInterval(2f, 15f));
		}
		if (target != null && target.alive) {
			hunter.moveTo(target.x, target.y, 125f * pace());
			if (Math.hypot(hunter.x - target.x, hunter.y - target.y) < 11) {
				fx.popup(Lang.t("hunt.caught"), target.x, target.y - 40, 0xFFFF6B6B);
				eliminate(target, (target.x - hunter.x) * 3f);
				cue(Cue.FOUND);
				target = null;
			}
		} else if (hunter.arrived()) {
			hunter.moveTo(clampX(hunter.x + rnd(-60, 60)), clampY(hunter.y + rnd(-40, 40)), 70f);
		}
		// runners flee when the hunter comes close, otherwise they move around carefully
		for (Actor a : alive()) {
			float d = (float) Math.hypot(a.x - hunter.x, a.y - hunter.y);
			if (d < 80 || a.arrived()) {
				double ang = Math.atan2(a.y - hunter.y, a.x - hunter.x) + rnd(-0.5f, 0.5f);
				float dist = d < 80 ? 50 : 25;
				float speed = a == target ? 95f : 105f;
				a.moveTo(clampX(a.x + (float) Math.cos(ang) * dist), clampY(a.y + (float) Math.sin(ang) * dist * 0.7f), speed * pace());
			}
		}
	}

	private Actor nearest() {
		Actor best = null;
		float bd = Float.MAX_VALUE;
		for (Actor a : alive()) {
			float d = (float) Math.hypot(a.x - hunter.x, a.y - hunter.y) + rnd(0, 40);
			if (d < bd) { bd = d; best = a; }
		}
		return best;
	}

	private static float clampX(float x) { return Math.max(MIN_X, Math.min(MAX_X, x)); }

	private static float clampY(float y) { return Math.max(MIN_Y, Math.min(MAX_Y, y)); }

	@Override
	public void renderWorld(Canvas c) {
		c.tile("grass_block_top", 0, 0, Canvas.W, Canvas.H, 24, 0xFF5E9E44);
		c.tile("podzol_top", 0, 0, Canvas.W, 70, 24, 0xFFFFFFFF);
		c.tile("spruce_log", 0, 62, Canvas.W, 10, 10, 0xFFFFFFFF);
		for (float[] r : rocks) {
			c.block("mossy_cobblestone", r[0] - 10, r[1] - 12, 20, 12, 0xFFFFFFFF);
			c.block("oak_leaves", r[0] - 14, r[1] - 26, 28, 16, 0xFF4E9A35);
		}
		String legend = Lang.t("hunt.hunter") + ": " + hunter.name + "   " + Lang.t("hunt.runners") + ": " + aliveCount();
		float w = c.textWidth(legend) + 10;
		c.rect(Canvas.W / 2f - w / 2, Canvas.H - 15, w, 12, 0xA0000000);
		c.text(legend, Canvas.W / 2f, Canvas.H - 13, 0xFFFFFFFF, 1f, true, false);
	}
}
