package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * UFO Space Race: flying saucers race through an asteroid field. Real flight physics: saucers
 * accelerate, bank and steer smoothly (spring + damping), dodge asteroids after a short reaction
 * time and fly through blue speed gates. Hitting an asteroid sends a saucer spinning and costs
 * speed. Everybody gets the same reaction-time spread, the same field and the same afterburners,
 * so the race is fair. First saucer across the finish wins.
 */
public class UfoRaceSimulation extends FlightRaceSimulation {
	private static final class Rock { float x, y, r, spin; }
	private static final class Gate { float x, y; }

	private final List<Rock> rocks = new ArrayList<>();
	private final List<Gate> gates = new ArrayList<>();

	public UfoRaceSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		fill(START_X, worldLen);
		planBoosts(Math.max(1, (int) (worldLen / 1400f)));
	}

	/** Same density of asteroids and speed gates everywhere. */
	private void fill(float from, float to) {
		for (float x = from + 160; x < to - 60; x += 70 + random.nextFloat() * 60) {
			Rock r = new Rock();
			r.x = x;
			r.y = TOP + 15 + random.nextFloat() * (BOTTOM - TOP - 30);
			r.r = 7 + random.nextFloat() * 8;
			r.spin = random.nextFloat() * 6.28f;
			rocks.add(r);
		}
		for (float x = from + 320; x < to - 120; x += 380 + random.nextFloat() * 160) {
			Gate g = new Gate();
			g.x = x;
			g.y = TOP + 30 + random.nextFloat() * (BOTTOM - TOP - 60);
			gates.add(g);
		}
	}

	@Override
	protected void extendCourse(float from, float to) { fill(from - 60, to); }

	@Override protected String name() { return Lang.t("game.ufo"); }
	@Override protected String rule() { return Lang.t("ufo.rule"); }
	@Override protected int accent() { return 0xFF7CF2FF; }

	@Override
	protected void fly(Pilot p, float dt, float cruise) {
		// spinning after a hit: no control for a moment
		if (p.spin > 0) {
			p.spin -= dt;
			p.vx += (cruise * 0.3f - p.vx) * Math.min(1f, dt * 2f);
			p.vy *= Math.max(0, 1 - dt * 2f);
			p.x += p.vx * dt;
			p.y += p.vy * dt;
			return;
		}
		// look ahead for the closest asteroid in our way
		Rock threat = null;
		for (Rock r : rocks) {
			float dx = r.x - p.x;
			if (dx < 0 || dx > 90) continue;
			if (Math.abs(r.y - p.y) < r.r + 12 && (threat == null || r.x < threat.x)) threat = r;
		}
		if (threat != p.dodging) {
			p.dodging = threat;
			p.react = threat == null ? -1 : 0.08f + random.nextFloat() * 0.55f;   // human-like reaction time
			if (threat != null) p.dodgeY = threat.y + (p.y <= threat.y ? -1 : 1) * (threat.r + 20);
		}
		float targetY;
		if (p.dodging != null && (p.react -= dt) <= 0) {
			targetY = p.dodgeY;
		} else {
			// cruise line: own lane, or a speed gate ahead
			targetY = p.laneY;
			for (Gate g : gates) {
				float dx = g.x - p.x;
				if (dx > 0 && dx < 220) { targetY = g.y; break; }
			}
		}
		targetY = Math.max(TOP + 6, Math.min(BOTTOM - 6, targetY));
		// smooth steering: spring towards the target height with damping (no snapping)
		p.vy += ((targetY - p.y) * 5f - p.vy * 3.4f) * dt;
		p.vy = Math.max(-110f, Math.min(110f, p.vy));
		// thrust: accelerate towards cruise speed (+ boost), banking costs a little speed
		float want = cruise * (p.boost > 0 ? 1.55f : 1f) * (1f - Math.min(0.25f, Math.abs(p.vy) / 500f));
		p.vx += (want - p.vx) * Math.min(1f, dt * 1.3f);
		if (p.boost > 0) p.boost -= dt;
		float prevX = p.x;
		p.x += p.vx * dt;
		p.y += p.vy * dt;
		// collisions
		for (Rock r : rocks) {
			if (Math.abs(r.x - p.x) > r.r + 10) continue;
			float d = (float) Math.hypot(r.x - p.x, r.y - p.y);
			if (d < r.r + 6) {
				p.spin = 0.9f;
				p.vx *= 0.35f;
				p.vy += (p.y < r.y ? -1 : 1) * 70f;
				p.dodging = null;
				fx.burst(sx(p.x), p.y - 8, 10, 0xFFB0B0B0);
				fx.popup(Lang.t("ufo.bonk"), sx(p.x), p.y - 30, 0xFFFF6B6B);
				cue(Cue.BREAK);
				break;
			}
		}
		// speed gates
		for (Gate g : gates) {
			if (prevX < g.x && p.x >= g.x && Math.abs(p.y - g.y) < 18) {
				p.boost = 1.4f;
				fx.burst(sx(g.x), g.y, 8, 0xFF7CF2FF);
				if (leader() == p.actor) fx.popup(Lang.t("ufo.boost"), sx(p.x), p.y - 30, 0xFF7CF2FF);
			}
		}
		if (random.nextFloat() < dt * 18) fx.dust(sx(p.x) - 14, p.y - 6, 1, p.boost > 0 ? 0xFF7CF2FF : 0xFFB57BFF);
	}

	@Override
	protected void onBoost(Pilot p) {
		fx.popup(Lang.t("ufo.afterburner"), sx(p.x), p.y - 30, 0xFFFF9F43);
	}

	@Override
	protected void pose(Pilot p, Actor a) {
		// bank with the vertical speed, spin after a hit; the rider sits in the dome
		a.rotation = p.spin > 0 ? (float) Math.sin(p.spin * 20) * 0.6f : Math.max(-0.3f, Math.min(0.3f, p.vy * 0.004f));
		a.seatedLegAngle = 1.45f;
		a.jumpHeight = 6 * a.scale + (float) Math.sin(raceTime * 3 + p.phase) * 1.5f;
	}

	// ------------------------------------------------------------------ drawing

	@Override
	protected void drawBackground(Canvas c) {
		c.rect(0, 0, Canvas.W, Canvas.H, 0xFF05060F);
		Random st = new Random(7);
		for (int i = 0; i < 140; i++) {
			float depth = 0.1f + (i % 4) * 0.15f;
			float x = ((st.nextFloat() * Canvas.W * 2 - camX * depth) % Canvas.W + Canvas.W) % Canvas.W;
			float y = st.nextFloat() * Canvas.H;
			int a = (int) (110 + 110 * Math.sin(c.time() * 2 + i));
			c.rect(x, y, 1 + depth, 1 + depth, (Math.max(30, a) << 24) | 0xFFFFFF);
		}
		// planets with parallax
		float px = ((420 - camX * 0.05f) % (Canvas.W + 140) + Canvas.W + 140) % (Canvas.W + 140) - 70;
		c.rect(px, 30, 44, 44, 0xFF6B4FBF);
		c.rect(px + 6, 36, 18, 8, 0x40FFFFFF);
		float px2 = ((120 - camX * 0.08f) % (Canvas.W + 100) + Canvas.W + 100) % (Canvas.W + 100) - 50;
		c.rect(px2, 210, 22, 22, 0xFFD9804A);
		// track edges
		c.rect(0, TOP - 9, Canvas.W, 1.5f, 0x8030E0FF);
		c.rect(0, BOTTOM + 8, Canvas.W, 1.5f, 0x80B57BFF);
	}

	@Override
	protected void drawCourse(Canvas c) {
		for (Gate g : gates) {
			float x = sx(g.x);
			if (x < -20 || x > Canvas.W + 20) continue;
			float glow = 0.6f + 0.4f * (float) Math.sin(c.time() * 5);
			int col = ((int) (glow * 255) << 24) | 0x7CF2FF;
			c.rect(x - 2, g.y - 20, 4, 3, col);
			c.rect(x - 2, g.y + 17, 4, 3, col);
			c.rect(x - 0.5f, g.y - 17, 1, 34, 0x407CF2FF);
		}
		for (Rock r : rocks) {
			float x = sx(r.x);
			if (x < -30 || x > Canvas.W + 30) continue;
			float wob = (float) Math.sin(c.time() + r.spin) * 1.5f;
			c.rect(x - r.r, r.y - r.r * 0.8f + wob, r.r * 2, r.r * 1.6f, 0xFF6E6A66);
			c.rect(x - r.r * 0.7f, r.y - r.r + wob, r.r * 1.4f, r.r * 2, 0xFF7C7873);
			c.rect(x - r.r * 0.3f, r.y - r.r * 0.4f + wob, r.r * 0.5f, r.r * 0.4f, 0xFF55524E);   // crater
			c.rect(x + r.r * 0.2f, r.y + r.r * 0.2f + wob, r.r * 0.35f, r.r * 0.3f, 0xFF55524E);
		}
	}

	@Override
	protected void drawBehind(Canvas c, Actor a) {
		Pilot p = pilots.get(a);
		if (p == null) return;
		float s = a.scale;
		c.rect(a.x - 3 * s, a.y + 2 * s, 6 * s, 9 * s, 0x2230E0FF); // tractor beam glow
		if (p.boost > 0) c.rect(a.x - 30 * s, a.y - 8 * s, 14 * s, 3 * s, 0xC07CF2FF);
	}

	@Override
	protected void drawInFront(Canvas c, Actor a) {
		Pilot p = pilots.get(a);
		if (p == null) return;
		float s = a.scale;
		float tilt = Math.max(-4f, Math.min(4f, p.vy * 0.05f)) * s;
		float y = a.y - a.jumpHeight - 12 * s;
		// saucer: two halves offset by the bank angle
		c.rect(a.x - 16 * s, y + tilt, 16 * s, 6 * s, 0xFF9AA4B5);
		c.rect(a.x, y - tilt, 16 * s, 6 * s, 0xFF9AA4B5);
		c.rect(a.x - 10 * s, y + 5 * s, 20 * s, 3 * s, 0xFF5E6676);
		for (int i = 0; i < 4; i++) {
			boolean on = ((int) (c.time() * 6) + i) % 2 == 0;
			float lx = a.x - 13 * s + i * 8 * s;
			c.rect(lx, y + 1.5f * s + (lx < a.x ? tilt : -tilt), 3 * s, 2 * s, on ? p.color : 0xFF333333);
		}
		c.rect(a.x - 8 * s, y - 20 * s, 16 * s, 20 * s, 0x3088E0FF); // glass dome
		super.drawInFront(c, a);
	}
}
