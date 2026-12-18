package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Sumo: everyone on a small round platform. Players shove each other with knockback; simple
 * circle collisions keep them apart. Leave the platform and you fall. Last one on the platform wins.
 */
public class SumoSimulation extends Simulation {
	private static final float CX = Canvas.W / 2f, CY = 165f;
	private final float radius;
	private final Map<Actor, float[]> vel = new HashMap<>();   // vx, vy
	private float countdown = 3.5f;
	private int lastCount = -1;
	private float nextShove = 1f;

	public SumoSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		radius = Math.min(170, 70 + actors.size() * 5);
		for (int i = 0; i < actors.size(); i++) {
			double ang = i * Math.PI * 2 / actors.size();
			Actor a = actors.get(i);
			a.teleport(CX + (float) Math.cos(ang) * radius * 0.6f, CY + (float) Math.sin(ang) * radius * 0.6f * 0.42f);
			vel.put(a, new float[]{0, 0});
		}
		banner(Lang.t("game.sumo"), Lang.t("sim.getReady"), 0xFFF5C451);
	}

	private boolean onPlatform(float x, float y) {
		float dx = (x - CX) / radius, dy = (y - CY) / (radius * 0.42f);
		return dx * dx + dy * dy <= 1f;
	}

	@Override
	protected void step(float dt) {
		if (countdown > 0) {
			countdown -= dt;
			int sec = (int) Math.ceil(countdown);
			if (sec != lastCount) {
				lastCount = sec;
				if (sec > 0) { banner(String.valueOf(sec), Lang.t("game.sumo"), 0xFFF5C451); cue(Cue.TICK); }
				else { banner(Lang.t("sim.go"), "", 0xFF5CE08A); cue(Cue.GO); }
			}
			return;
		}
		List<Actor> alive = alive();
		// shoves: a pusher charges a victim and knocks them outwards
		nextShove -= dt;
		if (nextShove <= 0 && alive.size() > 1) {
			int k = victimsForWave();
			for (Actor victim : pickVictims(k)) {
				Actor pusher = alive.get(random.nextInt(alive.size()));
				if (pusher == victim) continue;
				float ox = victim.x - CX, oy = (victim.y - CY) / 0.42f;
				float len = (float) Math.max(1, Math.hypot(ox, oy));
				float power = 220f + radius * 1.2f;
				float[] v = vel.get(victim);
				v[0] += ox / len * power;
				v[1] += oy / len * power * 0.42f;
				pusher.jump();
				fx.burst(victim.x, victim.y - 12, 8, 0xFFFFFFFF);
				fx.popup(Lang.t("sumo.shove"), victim.x, victim.y - 40, 0xFFF5C451);
			}
			cue(Cue.TICK);
			nextShove = waveInterval(2f, 14f);
		}
		// small random scuffles so it looks alive
		for (Actor a : alive) {
			float[] v = vel.get(a);
			if (random.nextFloat() < dt * 1.5f) { v[0] += rnd(-30, 30); v[1] += rnd(-12, 12); }
		}
		// collisions between players
		for (int i = 0; i < alive.size(); i++) {
			for (int j = i + 1; j < alive.size(); j++) {
				Actor a = alive.get(i), b = alive.get(j);
				float dx = b.x - a.x, dy = (b.y - a.y) / 0.6f;
				float d = (float) Math.hypot(dx, dy);
				float min = 12f * a.scale;
				if (d < min && d > 0.01f) {
					float push = (min - d) / 2f;
					float nx = dx / d, ny = dy / d;
					a.x -= nx * push; a.y -= ny * push * 0.6f;
					b.x += nx * push; b.y += ny * push * 0.6f;
					float[] va = vel.get(a), vb = vel.get(b);
					float rel = (vb[0] - va[0]) * nx + (vb[1] - va[1]) * ny;
					if (rel < 0) {
						va[0] += nx * rel * 0.5f; va[1] += ny * rel * 0.5f;
						vb[0] -= nx * rel * 0.5f; vb[1] -= ny * rel * 0.5f;
					}
				}
			}
		}
		// integrate + friction + edge check
		for (Actor a : alive) {
			float[] v = vel.get(a);
			float nx = a.x + v[0] * dt, ny = a.y + v[1] * dt;
			v[0] *= Math.max(0, 1 - 3.2f * dt);
			v[1] *= Math.max(0, 1 - 3.2f * dt);
			if (Math.abs(nx - a.x) > 0.05f) a.facingLeft = nx < a.x;
			a.teleport(nx, ny);
			if (Math.hypot(v[0], v[1]) > 20) a.setState(Actor.State.RUN);
			if (!onPlatform(a.x, a.y)) {
				if (canLose()) {
					eliminate(a, v[0] * 0.5f);
					cue(Cue.ELIMINATE);
				} else {
					// teeters on the edge and gets back in
					float ox = a.x - CX, oy = (a.y - CY) / 0.42f;
					float len = (float) Math.max(1, Math.hypot(ox, oy));
					a.teleport(CX + ox / len * radius * 0.9f, CY + oy / len * radius * 0.9f * 0.42f);
					v[0] = -ox / len * 90f;
					v[1] = -oy / len * 90f * 0.42f;
					saved(a);
				}
			}
		}
	}

	@Override
	public void renderWorld(Canvas c) {
		c.rect(0, 0, Canvas.W, Canvas.H, 0xFF7EC8E3);
		c.rect(0, 120, Canvas.W, Canvas.H - 120, 0xFF3B7BB0);
		for (int i = 0; i < 8; i++) c.rect(0, 130 + i * 18, Canvas.W, 2, 0x30FFFFFF);
		// platform: rim + top
		ellipse(c, radius + 6, 0xFF6B4423, 8);
		ellipse(c, radius, 0xFFE8D9A8, 0);
		ellipse(c, radius * 0.92f, 0xFFF0E4BA, 0);
	}

	private void ellipse(Canvas c, float r, int color, float yOff) {
		float ry = r * 0.42f;
		for (float y = -ry; y < ry; y += 2) {
			float yy = y + 1;
			float half = r * (float) Math.sqrt(Math.max(0, 1 - yy * yy / (ry * ry)));
			c.rect(CX - half, CY + y + yOff, half * 2, 2, color);
		}
	}
}
