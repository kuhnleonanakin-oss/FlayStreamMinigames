package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.List;
import java.util.Random;

/**
 * Elytra Fly Race: a long sky course full of floating rings. Every ring is a checkpoint and must be
 * flown through. Gliding physics: diving gains speed, climbing costs speed, everybody gets the same
 * number of firework rockets. A pilot who misses a ring turns around in a smooth loop and tries
 * again. The first pilot through all rings and over the finish wins.
 */
public class ElytraRaceSimulation extends FlightRaceSimulation {
	private static final float RING_R = 19f;

	private float[] ringX, ringY;

	public ElytraRaceSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		int rings = Math.max(5, Math.min(40, (int) (worldLen / 210f)));
		ringX = new float[rings];
		ringY = new float[rings];
		float gap = (worldLen - START_X - 120f) / rings;
		float y = 150f;
		for (int i = 0; i < rings; i++) {
			ringX[i] = START_X + 120f + gap * i + gap * 0.5f;
			y = Math.max(TOP + 30, Math.min(BOTTOM - 30, y + (random.nextFloat() - 0.5f) * 110f));
			ringY[i] = y;
		}
		for (Pilot p : pilots.values()) {
			p.y = 70f + (p.laneY - TOP) * 0.25f;   // everyone starts high on the launch tower
			p.vx = 0;
			p.aim = aimError(false);
		}
		planBoosts(Math.max(2, rings / 6));
	}

	@Override
	protected void extendCourse(float from, float to) {
		int old = ringX.length, more = Math.max(1, (int) ((to - from) / 210f));
		ringX = java.util.Arrays.copyOf(ringX, old + more);
		ringY = java.util.Arrays.copyOf(ringY, old + more);
		float gap = (to - from) / more, y = ringY[old - 1];
		for (int i = 0; i < more; i++) {
			ringX[old + i] = from + gap * (i + 0.5f);
			y = Math.max(TOP + 30, Math.min(BOTTOM - 30, y + (random.nextFloat() - 0.5f) * 110f));
			ringY[old + i] = y;
		}
	}

	private float aimError(boolean retry) {
		// the same random spread for everybody; a retry is usually cleaner
		return (float) random.nextGaussian() * (retry ? 7f : 12f);
	}

	@Override protected String name() { return Lang.t("game.elytra"); }
	@Override protected String rule() { return Lang.t("elytra.rule", ringX.length); }
	@Override protected int accent() { return 0xFFAE86FF; }

	@Override protected boolean canFinish(Pilot p) { return p.checkpoint >= ringX.length; }

	@Override protected float score(Pilot p) { return p.checkpoint * 0.001f + Math.min(p.x, p.checkpoint < ringX.length ? ringX[p.checkpoint] + 5 : worldLen + 999); }

	@Override protected String status(Pilot p) { return "CP " + p.checkpoint + "/" + ringX.length; }

	@Override
	protected void fly(Pilot p, float dt, float cruise) {
		boolean allRings = p.checkpoint >= ringX.length;
		float tx = allRings ? worldLen : ringX[p.checkpoint];
		float ty = allRings ? 190f : ringY[p.checkpoint] + p.aim;
		// turning back after a missed ring: smooth loop, then line up again
		p.dir += (p.dirTarget - p.dir) * Math.min(1f, dt * 2.2f);
		if (p.dirTarget < 0 && p.x < tx - 70f) {
			p.dirTarget = 1f;
			p.aim = aimError(true);
		}
		// pitch control (spring + damping) towards the target height
		float steer = (ty - p.y) * 3.2f - p.vy * 2.4f;
		p.vy += steer * dt;
		p.vy = Math.max(-90f, Math.min(90f, p.vy));
		// glide physics: diving speeds you up, climbing slows you down, drag pulls to cruise speed
		float speed = Math.abs(p.vx);
		speed += (cruise - speed) * 0.9f * dt + p.vy * 0.35f * dt;
		if (p.boost > 0) {
			p.boost -= dt;
			speed += 140f * dt;
			if (random.nextFloat() < dt * 30) fx.dust(sx(p.x) - 10 * p.dir, p.y - 8, 1, 0xFFFFE27A);
		}
		speed = Math.max(cruise * 0.45f, Math.min(cruise * 2.2f, speed));
		p.vx = speed * p.dir;
		float prevX = p.x;
		p.x += p.vx * dt;
		p.y += p.vy * dt;
		// ring check when crossing a ring forwards
		if (!allRings && p.dirTarget > 0 && prevX < tx && p.x >= tx) {
			int ring = p.checkpoint;
			if (Math.abs(p.y - ringY[ring]) <= RING_R) {
				p.checkpoint++;
				p.aim = aimError(false);
				fx.burst(sx(tx), ringY[ring], 8, 0xFFFFE27A);
				if (leader() == p.actor) fx.popup(Lang.t("elytra.ring", p.checkpoint, ringX.length), sx(p.x), p.y - 26, 0xFFFFD54A);
			} else {
				p.dirTarget = -1f;
				fx.popup(Lang.t("elytra.miss"), sx(p.x), p.y - 22, 0xFFFF6B6B);
			}
		}
	}

	@Override
	protected void onBoost(Pilot p) {
		fx.burst(sx(p.x) - 8, p.y - 10, 10, 0xFFFF9F43);
		fx.popup(Lang.t("elytra.rocket"), sx(p.x), p.y - 30, 0xFFFF9F43);
		cue(Cue.TICK);
	}

	@Override
	protected void pose(Pilot p, Actor a) {
		if (countdown > 0) { a.rotation = 0f; return; }
		float pitch = (float) Math.atan2(p.vy, Math.max(20f, Math.abs(p.vx)));
		float side = p.dir >= 0 ? 1f : -1f;
		a.rotation = side * (1.25f + pitch * 0.6f);
	}

	// ------------------------------------------------------------------ drawing

	@Override
	protected void drawBackground(Canvas c) {
		for (int i = 0; i < 9; i++) c.rect(0, i * 30, Canvas.W, 30, blend(0xFF5FA9F5, 0xFFD6ECFF, i / 8f));
		// far mountains + clouds with parallax
		for (int i = 0; i < 14; i++) {
			float x = ((i * 90 - camX * 0.15f) % (Canvas.W + 90) + Canvas.W + 90) % (Canvas.W + 90) - 45;
			float h = 30 + (i * 37 % 50);
			c.rect(x, Canvas.H - h, 60, h, 0xFF8FA8C8);
			c.rect(x + 18, Canvas.H - h - 8, 24, 8, 0xFFE8F0FA);
		}
		for (int i = 0; i < 9; i++) {
			float x = ((i * 131 - camX * 0.4f) % (Canvas.W + 120) + Canvas.W + 120) % (Canvas.W + 120) - 60;
			float y = 40 + (i * 53 % 170);
			c.rect(x, y, 52, 8, 0xC8FFFFFF);
			c.rect(x + 10, y - 5, 30, 6, 0xC8FFFFFF);
		}
	}

	@Override
	protected void drawCourse(Canvas c) {
		// launch tower
		float tx = sx(START_X - 24);
		if (tx > -40) c.tile("stone_bricks", tx, 76, 26, Canvas.H - 76, 13, 0xFFFFFFFF);
		int lead = pilots.get(leader()).checkpoint;
		for (int i = 0; i < ringX.length; i++) {
			float x = sx(ringX[i]);
			if (x < -30 || x > Canvas.W + 30) continue;
			int color = i < lead ? 0xFF5CE08A : i == lead ? 0xFFFFD54A : 0xFFFFB020;
			ring(c, x, ringY[i], color, i + 1);
		}
	}

	private void ring(Canvas c, float cx, float cy, int color, int n) {
		int steps = 28;
		float pulse = 1f + 0.04f * (float) Math.sin(c.time() * 3 + n);
		for (int k = 0; k < steps; k++) {
			double a0 = k * Math.PI * 2 / steps, a1 = (k + 1) * Math.PI * 2 / steps;
			c.line(cx + (float) Math.cos(a0) * 7, cy + (float) Math.sin(a0) * (RING_R + 5) * pulse,
					cx + (float) Math.cos(a1) * 7, cy + (float) Math.sin(a1) * (RING_R + 5) * pulse, 2.2f, color);
		}
		c.text(String.valueOf(n), cx, cy - RING_R - 16, color, 0.7f, true, true);
	}

	private static int blend(int a, int b, float t) {
		int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
		int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
		int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
		return 0xFF000000 | r << 16 | g << 8 | bl;
	}

	@Override
	protected void drawBehind(Canvas c, Actor a) {
		Pilot p = pilots.get(a);
		if (p == null || countdown > 0 || !a.alive && p.finishedAt < 0) return;
		// elytra wings + rocket trail
		float s = a.scale;
		float flap = (float) Math.sin(c.time() * 7 + p.phase) * 1.5f * s;
		float back = p.dir >= 0 ? -1 : 1;
		c.rect(a.x + back * 9 * s - 6 * s, a.y - 21 * s - flap, 12 * s, 4 * s, 0xFF9E9EB5);
		c.rect(a.x + back * 13 * s - 4 * s, a.y - 17 * s + flap, 8 * s, 3 * s, 0xFF7E7E95);
		c.rect(a.x + back * 15 * s - 6 * s, a.y - 13 * s, 10 * s, 1.5f * s, p.color);
		if (p.boost > 0) c.rect(a.x + back * 22 * s - 8 * s, a.y - 11 * s, 16 * s, 2 * s, 0xC0FFB347);
	}
}
