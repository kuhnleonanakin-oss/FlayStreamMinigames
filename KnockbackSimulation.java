package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Knockback: a floating sky island. Everybody has a knockback stick; players chase each other and
 * hit opponents, who fly back and slide. Whoever slides over the edge falls into the void and is
 * out. The island slowly crumbles from the outside so the game always ends within its length.
 * The last player standing wins. Who gets knocked out is decided fairly at random.
 */
public class KnockbackSimulation extends Simulation {
	private static final float CX = Canvas.W / 2f, CY = 168f;
	private static final float TILE = 16f, SQUASH = 0.5f;

	private final int startRadius;
	private int radius;                 // in tiles (half width of the square island)
	private float crackTimer;
	private boolean cracking;
	private final Map<Actor, float[]> vel = new HashMap<>();
	private final List<Attack> attacks = new ArrayList<>();
	private float countdown = 3.5f;
	private int lastCount = -1;
	private float nextWave = 2.5f;
	private float nextScuffle = 0.8f;
	private float shrinkTimer;

	private static final class Attack {
		final Actor attacker, victim;
		final boolean lethal;
		float t;
		Attack(Actor a, Actor v, boolean lethal) { this.attacker = a; this.victim = v; this.lethal = lethal; }
	}

	public KnockbackSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		startRadius = radius = Math.max(4, Math.min(9, 3 + actors.size() / 3));
		for (int i = 0; i < actors.size(); i++) {
			Actor a = actors.get(i);
			double ang = i * Math.PI * 2 / actors.size();
			float r = radius * TILE * 0.55f;
			a.teleport(CX + (float) Math.cos(ang) * r, CY + (float) Math.sin(ang) * r * SQUASH);
			vel.put(a, new float[]{0, 0});
		}
		shrinkTimer = shrinkInterval();
		banner(Lang.t("game.knockback"), Lang.t("knock.rule"), 0xFF5CE08A);
	}

	private float shrinkInterval() { return Math.max(6f, (duration - 10f) / Math.max(1, startRadius - 2)); }

	private float halfW() { return radius * TILE; }

	private boolean onIsland(float x, float y) {
		return Math.abs(x - CX) <= halfW() + 2 && Math.abs(y - CY) <= halfW() * SQUASH + 2;
	}

	@Override
	protected void step(float dt) {
		if (countdown > 0) {
			countdown -= dt;
			int sec = (int) Math.ceil(countdown);
			if (sec != lastCount) {
				lastCount = sec;
				if (sec > 0) { banner(String.valueOf(sec), Lang.t("game.knockback"), 0xFF5CE08A); cue(Cue.TICK); }
				else { banner(Lang.t("sim.go"), Lang.t("knock.fight"), 0xFF5CE08A); cue(Cue.GO); }
			}
			return;
		}
		List<Actor> alive = alive();

		// the island crumbles from the outside (warning first, then the ring breaks away)
		shrinkTimer -= dt;
		if (!cracking && shrinkTimer <= 2f && radius > 2) {
			cracking = true;
			crackTimer = 2f;
			banner(Lang.t("knock.crumble"), "", 0xFFFFB020);
			cue(Cue.BREAK);
		}
		if (cracking) {
			crackTimer -= dt;
			// players on the cracking ring step inside
			float inner = (radius - 1) * TILE;
			for (Actor a : alive) {
				float[] v = vel.get(a);
				if (Math.abs(a.x - CX) > inner - 4) v[0] -= Math.signum(a.x - CX) * 120 * dt;
				if (Math.abs(a.y - CY) > inner * SQUASH - 2) v[1] -= Math.signum(a.y - CY) * 60 * dt;
			}
			if (crackTimer <= 0) {
				cracking = false;
				radius--;
				shrinkTimer = shrinkInterval();
				fx.dust(CX - halfW(), CY, 14, 0xFF7A5A3A);
				fx.dust(CX + halfW(), CY, 14, 0xFF7A5A3A);
			}
		}

		// knockout waves: an attacker chases a victim and hits them off the island
		nextWave -= dt;
		if (nextWave <= 0 && alive.size() > 1) {
			for (Actor victim : pickVictims(victimsForWave())) {
				Actor attacker = nearest(victim, alive);
				if (attacker != null) attacks.add(new Attack(attacker, victim, true));
			}
			nextWave = waveInterval(2.5f, 14f);
		}
		// harmless scuffles keep everybody moving
		nextScuffle -= dt;
		if (nextScuffle <= 0 && alive.size() > 1) {
			Actor a = alive.get(random.nextInt(alive.size()));
			Actor b = nearest(a, alive);
			if (b != null && !busy(a) && !busy(b)) attacks.add(new Attack(a, b, false));
			nextScuffle = rnd(0.5f, 1.3f);
		}
		for (Attack at : new ArrayList<>(attacks)) {
			at.t += dt;
			if (!at.victim.alive || !at.attacker.alive) { attacks.remove(at); continue; }
			float dx = at.victim.x - at.attacker.x, dy = (at.victim.y - at.attacker.y) / SQUASH;
			float d = (float) Math.hypot(dx, dy);
			if (d > 14f && at.t < 1.4f) {
				float[] v = vel.get(at.attacker);
				v[0] += dx / Math.max(1, d) * 260 * dt;
				v[1] += dy / Math.max(1, d) * 260 * dt * SQUASH;
				continue;
			}
			hit(at);
			attacks.remove(at);
		}
		// wander a little
		for (Actor a : alive) {
			if (busy(a)) continue;
			float[] v = vel.get(a);
			if (random.nextFloat() < dt * 1.2f) { v[0] += rnd(-40, 40); v[1] += rnd(-16, 16); }
			// stay away from the edge on your own
			if (Math.abs(a.x - CX) > halfW() - 14) v[0] -= Math.signum(a.x - CX) * 60 * dt;
			if (Math.abs(a.y - CY) > halfW() * SQUASH - 8) v[1] -= Math.signum(a.y - CY) * 30 * dt;
		}
		// integrate + friction + edge check
		for (Actor a : alive) {
			float[] v = vel.get(a);
			float nx = a.x + v[0] * dt, ny = a.y + v[1] * dt;
			v[0] *= Math.max(0, 1 - 3.2f * dt);
			v[1] *= Math.max(0, 1 - 3.2f * dt);
			if (Math.abs(nx - a.x) > 0.05f) a.facingLeft = nx < a.x;
			a.teleport(nx, ny);
			a.setState(Math.hypot(v[0], v[1]) > 20 ? Actor.State.RUN : Actor.State.IDLE);
			if (Math.hypot(v[0], v[1]) > 20) a.walkPhase += dt * 12f;
			if (!onIsland(a.x, a.y)) {
				if (canLose()) {
					eliminate(a, v[0] * 0.4f);
					fx.popup(Lang.t("knock.fell", a.name), a.x, a.y - 30, 0xFFFF6B6B);
					cue(Cue.ELIMINATE);
				} else {
					// grabs the edge and climbs back up
					a.teleport(CX + Math.max(-halfW() + 6, Math.min(halfW() - 6, a.x - CX)),
							CY + Math.max(-halfW() * SQUASH + 4, Math.min(halfW() * SQUASH - 4, a.y - CY)));
					v[0] = -v[0] * 0.3f;
					v[1] = -v[1] * 0.3f;
					a.jump();
					saved(a);
				}
			}
		}
	}

	private boolean busy(Actor a) {
		for (Attack at : attacks) if (at.attacker == a || at.victim == a) return true;
		return false;
	}

	private Actor nearest(Actor from, List<Actor> alive) {
		Actor best = null;
		float bd = Float.MAX_VALUE;
		for (Actor o : alive) {
			if (o == from) continue;
			float d = (float) Math.hypot(o.x - from.x, (o.y - from.y) / SQUASH);
			if (d < bd) { bd = d; best = o; }
		}
		return best;
	}

	private void hit(Attack at) {
		Actor v = at.victim;
		float[] vv = vel.get(v);
		at.attacker.jump();
		float dx, dy;
		if (at.lethal) {
			// out towards the nearest edge, hard enough to slide off
			float ox = v.x - CX, oy = (v.y - CY) / SQUASH;
			if (Math.abs(ox) >= Math.abs(oy)) { dx = Math.signum(ox == 0 ? 1 : ox); dy = oy / Math.max(1, Math.abs(ox)) * 0.3f; }
			else { dx = ox / Math.max(1, Math.abs(oy)) * 0.3f; dy = Math.signum(oy); }
			float dist = halfW() - Math.max(Math.abs(ox), Math.abs(oy)) + 24;
			float power = dist * 3.2f * 1.35f + 60;
			vv[0] += dx * power;
			vv[1] += dy * power * SQUASH;
			fx.popup(Lang.t("knock.hit"), v.x, v.y - 34, 0xFF5CE08A);
		} else {
			dx = v.x - at.attacker.x;
			dy = (v.y - at.attacker.y) / SQUASH;
			float d = (float) Math.max(1, Math.hypot(dx, dy));
			vv[0] += dx / d * 70;
			vv[1] += dy / d * 70 * SQUASH;
		}
		fx.burst(v.x, v.y - 12, at.lethal ? 10 : 4, 0xFFFFFFFF);
		cue(Cue.TICK);
	}

	// ------------------------------------------------------------------ drawing

	@Override
	public void renderWorld(Canvas c) {
		// sky + void
		for (int i = 0; i < 9; i++) c.rect(0, i * 30, Canvas.W, 30, 0xFF000000 | (0x5A + i * 6) << 16 | (0x9A + i * 4) << 8 | 0xE8);
		for (int i = 0; i < 6; i++) {
			float x = ((i * 113 + c.time() * 5) % (Canvas.W + 80)) - 60;
			c.rect(x, 40 + (i * 53) % 190, 50, 7, 0x90FFFFFF);
		}
		// island underside (dirt + stone hanging down)
		float hw = halfW(), hh = hw * SQUASH;
		c.tile("dirt", CX - hw, CY + hh, hw * 2, 14, 8, 0xFFFFFFFF);
		c.tile("stone", CX - hw * 0.8f, CY + hh + 14, hw * 1.6f, 12, 8, 0xFFFFFFFF);
		c.tile("stone", CX - hw * 0.45f, CY + hh + 26, hw * 0.9f, 10, 8, 0xFFFFFFFF);
		// top: grass tiles, the outer ring blinks while it cracks
		for (int gx = -radius; gx < radius; gx++) {
			for (int gy = -radius; gy < radius; gy++) {
				boolean edge = gx == -radius || gx == radius - 1 || gy == -radius || gy == radius - 1;
				int tint = edge && cracking && ((int) (c.time() * 8)) % 2 == 0 ? 0xFFFF9F7F : ((gx + gy) & 1) == 0 ? 0xFFFFFFFF : 0xFFE6E6E6;
				c.block("grass_block_top", CX + gx * TILE, CY + gy * TILE * SQUASH, TILE, TILE * SQUASH, multiply(tint, 0xFF7CC25A));
			}
		}
		c.frame(CX - hw, CY - hh, hw * 2, hh * 2, 1, 0x40000000);
	}

	private static int multiply(int a, int b) {
		int r = ((a >> 16) & 255) * ((b >> 16) & 255) / 255;
		int g = ((a >> 8) & 255) * ((b >> 8) & 255) / 255;
		int bl = (a & 255) * (b & 255) / 255;
		return 0xFF000000 | r << 16 | g << 8 | bl;
	}

	@Override
	protected void drawInFront(Canvas c, Actor a) {
		if (!a.alive) return;
		// knockback stick
		float s = a.scale;
		float dir = a.facingLeft ? -1 : 1;
		boolean swing = false;
		for (Attack at : attacks) if (at.attacker == a && at.t > 0.2f) swing = true;
		float ang = swing ? (float) Math.sin(c.time() * 18) * 0.8f : 0.3f;
		float hx = a.x + dir * 5 * s, hy = a.y - 14 * s;
		c.line(hx, hy, hx + dir * (float) Math.cos(ang) * 10 * s, hy - (float) Math.sin(ang + 0.9f) * 10 * s, 1.6f * s, 0xFF8B5A2B);
	}
}
