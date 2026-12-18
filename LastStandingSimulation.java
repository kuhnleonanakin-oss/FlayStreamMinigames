package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Last Man Standing: random hazards (lightning, TNT, arrow rain) and a shrinking border. */
public class LastStandingSimulation extends Simulation {
	private enum Event { LIGHTNING, TNT, ARROWS, BORDER }

	private static final float CX = Canvas.W / 2f, CY = 170f;
	private static final float START_R = 205f;

	private float radius = START_R;
	private float targetRadius = START_R;
	private float nextEvent = 2.5f;
	private float pending = -1;        // time until the queued event resolves
	private Event pendingEvent;
	private final List<Actor> pendingVictims = new ArrayList<>();
	private float tntX, tntY, tntFall;
	private final List<float[]> arrows = new ArrayList<>(); // x, y, targetY, delay

	public LastStandingSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		for (Actor a : actors) {
			float[] p = randomInside(radius * 0.8f);
			a.teleport(p[0], p[1]);
		}
		banner(Lang.t("game.lms"), Lang.t("sim.getReady"), 0xFFFF9F43);
	}

	private float[] randomInside(float r) {
		double ang = random.nextDouble() * Math.PI * 2;
		double d = Math.sqrt(random.nextDouble()) * r;
		return new float[]{CX + (float) (Math.cos(ang) * d), CY + (float) (Math.sin(ang) * d * 0.42)};
	}

	private boolean inside(float x, float y, float r) {
		float dx = (x - CX) / r, dy = (y - CY) / (r * 0.42f);
		return dx * dx + dy * dy <= 1f;
	}

	@Override
	protected void step(float dt) {
		radius += (targetRadius - radius) * Math.min(1f, dt * 1.5f);
		// wandering
		for (Actor a : alive()) {
			if (pendingVictims.contains(a)) continue;
			if (!inside(a.tx, a.ty, radius * 0.9f) || (a.arrived() && random.nextFloat() < dt * 0.7f)) {
				float[] p = randomInside(radius * 0.8f);
				a.moveTo(p[0], p[1], rnd(40, 75) * pace());
			}
		}
		updateArrows(dt);
		if (pending >= 0) {
			pending -= dt;
			if (pendingEvent == Event.TNT) tntFall = Math.min(1f, tntFall + dt * 1.6f);
			if (pending < 0) resolve();
			return;
		}
		nextEvent -= dt;
		if (nextEvent <= 0 && time > 2f) queueEvent();
	}

	private void queueEvent() {
		int k = victimsForWave();
		if (k <= 0) return;
		Event e;
		float progress = Math.min(1f, time / Math.max(1f, duration));
		List<Event> options = new ArrayList<>();
		if (settings.lmsLightning && k <= 2) options.add(Event.LIGHTNING);
		if (settings.lmsTnt) options.add(Event.TNT);
		if (settings.lmsArrows) options.add(Event.ARROWS);
		if (settings.lmsBorder && targetRadius > START_R * (1f - progress * 0.75f) + 10) {
			options.clear();
			options.add(Event.BORDER);
		}
		if (options.isEmpty()) {
			if (settings.lmsLightning) options.add(Event.LIGHTNING);
			else if (settings.lmsBorder) options.add(Event.BORDER);
			else options.add(Event.TNT);
		}
		e = options.get(random.nextInt(options.size()));
		pendingEvent = e;
		pendingVictims.clear();
		pendingVictims.addAll(pickVictims(k));
		switch (e) {
			case LIGHTNING -> {
				banner(Lang.t("sim.lightning"), eliminatedText(k), 0xFF9FD8FF);
				pending = 0.9f;
			}
			case TNT -> {
				// gather victims around one spot
				float[] p = randomInside(radius * 0.55f);
				tntX = p[0];
				tntY = p[1];
				tntFall = 0;
				for (Actor v : pendingVictims) {
					double ang = random.nextDouble() * Math.PI * 2;
					float d = rnd(4, 22);
					v.moveTo(tntX + (float) Math.cos(ang) * d, tntY + (float) Math.sin(ang) * d * 0.5f, 80f * pace());
				}
				for (Actor a : alive()) {
					if (pendingVictims.contains(a)) continue;
					if (Math.hypot(a.x - tntX, a.y - tntY) < 40) {
						float[] q = randomInside(radius * 0.8f);
						if (Math.hypot(q[0] - tntX, q[1] - tntY) > 50) a.moveTo(q[0], q[1], 110f * pace());
					}
				}
				banner(Lang.t("sim.tnt"), eliminatedText(k), 0xFFFF5E4A);
				pending = 1.8f;
			}
			case ARROWS -> {
				banner(Lang.t("sim.arrows"), eliminatedText(k), 0xFFE0C08A);
				for (Actor v : pendingVictims) arrows.add(new float[]{v.x, -10, v.y - 12, rnd(0, 0.5f)});
				for (int i = 0; i < 12; i++) {
					float[] p = randomInside(radius);
					arrows.add(new float[]{p[0], -10, p[1], rnd(0, 0.8f)});
				}
				for (Actor v : pendingVictims) { v.tx = v.x; v.ty = v.y; }
				pending = 1.4f;
			}
			case BORDER -> {
				float progressR = START_R * (1f - Math.min(1f, (time + 4) / duration) * 0.78f);
				targetRadius = Math.max(40f, Math.min(targetRadius - 20, progressR));
				banner(Lang.t("sim.border"), eliminatedText(k), 0xFFFF6B9A);
				// victims are the ones caught near the edge
				for (Actor v : pendingVictims) {
					double ang = random.nextDouble() * Math.PI * 2;
					v.moveTo(CX + (float) Math.cos(ang) * targetRadius * 1.05f, CY + (float) Math.sin(ang) * targetRadius * 0.44f, 60f * pace());
				}
				pending = 1.6f;
			}
		}
		cue(Cue.TICK);
	}

	private void resolve() {
		switch (pendingEvent) {
			case LIGHTNING -> {
				for (Actor v : pendingVictims) {
					fx.lightning(v.x, v.y);
					eliminate(v, rnd(-30, 30));
				}
				cue(Cue.LIGHTNING);
			}
			case TNT -> {
				fx.explosion(tntX, tntY);
				for (Actor v : pendingVictims) eliminate(v, (v.x - tntX) * 6f + rnd(-20, 20));
				cue(Cue.EXPLODE);
			}
			case ARROWS -> {
				for (Actor v : pendingVictims) eliminate(v, rnd(-20, 20));
				cue(Cue.ELIMINATE);
			}
			case BORDER -> {
				for (Actor v : pendingVictims) {
					fx.burst(v.x, v.y - 10, 14, 0xFFFF4A7A);
					eliminate(v, (v.x - CX) * 0.3f);
				}
				cue(Cue.ELIMINATE);
			}
		}
		pendingVictims.clear();
		pending = -1;
		nextEvent = waveInterval(2.5f, 20f) - 1.2f;
	}

	private void updateArrows(float dt) {
		for (int i = arrows.size() - 1; i >= 0; i--) {
			float[] a = arrows.get(i);
			if (a[3] > 0) { a[3] -= dt; continue; }
			a[1] += 420 * dt;
			if (a[1] >= a[2]) {
				fx.dust(a[0], a[2] + 12, 3, 0xFF8A6A40);
				arrows.remove(i);
			}
		}
	}

	@Override
	public void renderWorld(Canvas c) {
		c.tile("netherrack", 0, 0, Canvas.W, Canvas.H, 24, 0xFF7A3A3A);
		c.rect(0, 0, Canvas.W, Canvas.H, 0x50000000);
		// arena floor (ellipse made of strips)
		drawEllipse(c, START_R + 8, "polished_blackstone", 0xFF606060);
		drawEllipse(c, radius, "smooth_stone", 0xFFFFFFFF);
		// border ring
		int steps = 72;
		int col = ((int) (170 + 60 * Math.sin(c.time() * 5)) << 24) | 0xFF3A6A;
		for (int i = 0; i < steps; i++) {
			double a0 = i * Math.PI * 2 / steps, a1 = (i + 1) * Math.PI * 2 / steps;
			c.line(CX + (float) Math.cos(a0) * radius, CY + (float) Math.sin(a0) * radius * 0.42f,
					CX + (float) Math.cos(a1) * radius, CY + (float) Math.sin(a1) * radius * 0.42f, 2f, col);
		}
		// TNT
		if (pending >= 0 && pendingEvent == Event.TNT) {
			float y = tntY - 14 - (1 - tntFall) * 120;
			boolean blink = ((int) (c.time() * 8)) % 2 == 0;
			c.block("tnt_side", tntX - 7, y, 14, 14, blink && tntFall >= 1 ? 0xFFFFFFFF : 0xFFE0E0E0);
			if (blink && tntFall >= 1) c.rect(tntX - 7, y, 14, 14, 0x80FFFFFF);
		}
		// arrows
		for (float[] a : arrows) {
			if (a[3] > 0) continue;
			c.line(a[0], a[1] - 12, a[0], a[1], 1.4f, 0xFF8A6A40);
			c.rect(a[0] - 1.5f, a[1], 3, 3, 0xFFCCCCCC);
		}
	}

	private void drawEllipse(Canvas c, float r, String tex, int tint) {
		float ry = r * 0.42f;
		for (float y = -ry; y < ry; y += 6) {
			float yy = y + 3;
			float half = r * (float) Math.sqrt(Math.max(0, 1 - (yy * yy) / (ry * ry)));
			if (half > 1) c.tile(tex, CX - half, CY + y, half * 2, 6, 16, tint);
		}
	}
}
