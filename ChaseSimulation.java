package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Shared engine for chase games (Zombie Apocalypse, Escape Police): computer-controlled hunters
 * chase the players across a map with obstacles. Players flee with steering (run away from nearby
 * hunters, avoid walls and buildings); hunters pick the closest player, predict where they run and
 * get faster and more numerous over time. A caught player is out; the last one standing wins.
 * Catches follow the central schedule, so the game fills its configured length.
 */
public abstract class ChaseSimulation extends Simulation {
	protected static final float TOP = 40f, BOTTOM = 262f, LEFT = 10f, RIGHT = Canvas.W - 10f;

	/** One computer-controlled hunter (zombie, police officer, patrol car...). */
	protected static class Hunter {
		float x, y, vx, vy;
		float speed;          // px / s at difficulty 1
		float reach;          // catch radius
		int kind;             // game specific look / behaviour
		float phase;          // walk animation
		float cooldown;       // seconds before it may catch again
		float spawn;          // spawn animation 0..1
		Actor target;
		boolean left;
	}

	/** Static obstacle (house, car, wall). */
	protected static final class Block {
		final float x, y, w, h;
		final int kind;
		Block(float x, float y, float w, float h, int kind) { this.x = x; this.y = y; this.w = w; this.h = h; this.kind = kind; }
		boolean contains(float px, float py, float pad) { return px > x - pad && px < x + w + pad && py > y - pad && py < y + h + pad; }
	}

	protected final List<Hunter> hunters = new ArrayList<>();
	protected final List<Block> blocks = new ArrayList<>();
	private final Map<Actor, float[]> vel = new HashMap<>();
	protected float countdown = 4f;
	private int lastCount = -1;
	private float nextSpawn;
	private float difficulty = 1f;
	private int waveNo = 1;

	protected ChaseSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
	}

	/** Builds the map and places players; call at the end of the subclass constructor. */
	protected void setup() {
		buildMap();
		for (Actor a : actors) {
			float[] p = freeSpot(Canvas.W / 2f, (TOP + BOTTOM) / 2f, 140f);
			a.teleport(p[0], p[1]);
			a.scale *= actors.size() > 24 ? 0.7f : 0.82f;
			vel.put(a, new float[]{0, 0});
		}
		int start = Math.max(1, Math.min(4, actors.size() / 6));
		for (int i = 0; i < start; i++) spawnHunter();
		nextSpawn = spawnInterval();
	}

	protected abstract void buildMap();

	protected abstract Hunter newHunter(int wave);

	protected abstract String name();

	protected abstract int accent();

	protected abstract String caughtText();

	protected abstract void drawHunter(Canvas c, Hunter h);

	/** Called when a hunter catches a player (effects). */
	protected void onCatch(Hunter h, Actor a) {}

	private float spawnInterval() { return Math.max(4f, (duration - 8f) / 7f); }

	protected float[] freeSpot(float cx, float cy, float radius) {
		for (int tries = 0; tries < 60; tries++) {
			float x = cx + rnd(-radius, radius), y = cy + rnd(-radius * 0.5f, radius * 0.5f);
			x = Math.max(LEFT + 12, Math.min(RIGHT - 12, x));
			y = Math.max(TOP + 12, Math.min(BOTTOM - 4, y));
			if (!blocked(x, y, 6)) return new float[]{x, y};
		}
		return new float[]{cx, cy};
	}

	protected boolean blocked(float x, float y, float pad) {
		for (Block b : blocks) if (b.contains(x, y, pad)) return true;
		return false;
	}

	private void spawnHunter() {
		Hunter h = newHunter(waveNo);
		// hunters come in from a random edge
		int edge = random.nextInt(4);
		h.x = edge == 0 ? LEFT + 4 : edge == 1 ? RIGHT - 4 : rnd(LEFT + 20, RIGHT - 20);
		h.y = edge == 2 ? TOP + 6 : edge == 3 ? BOTTOM - 2 : rnd(TOP + 20, BOTTOM - 10);
		h.phase = random.nextFloat() * 6.28f;
		h.cooldown = 1.5f;
		hunters.add(h);
	}

	@Override
	protected void step(float dt) {
		if (countdown > 0) {
			countdown -= dt;
			int sec = (int) Math.ceil(countdown);
			if (sec != lastCount && sec <= 3) {
				lastCount = sec;
				if (sec > 0) { banner(String.valueOf(sec), name(), accent()); cue(Cue.TICK); }
				else { banner(Lang.t("chase.run"), "", 0xFFFF5555); cue(Cue.GO); }
			}
			for (Hunter h : hunters) h.spawn = Math.min(1f, h.spawn + dt);
			return;
		}
		// difficulty rises over time; if catches fall behind the clock, hunters push harder
		difficulty = 1f + progress() * 0.9f + (maxLossesNow() > 0 ? 0.35f : 0f);
		nextSpawn -= dt;
		if (nextSpawn <= 0 && hunters.size() < 3 + actors.size() / 3) {
			waveNo++;
			spawnHunter();
			banner(Lang.t("chase.more"), name(), accent());
			cue(Cue.TICK);
			nextSpawn = spawnInterval();
		}
		List<Actor> alive = alive();
		moveHunters(dt, alive);
		movePlayers(dt, alive);
	}

	private void moveHunters(float dt, List<Actor> alive) {
		for (Hunter h : hunters) {
			h.spawn = Math.min(1f, h.spawn + dt * 1.5f);
			h.cooldown -= dt;
			// chase the closest player, aiming a little ahead of where they run
			if (h.target == null || !h.target.alive || random.nextFloat() < dt * 0.5f) h.target = closest(h, alive);
			if (h.target == null) continue;
			float[] tv = vel.get(h.target);
			float tx = h.target.x + (tv == null ? 0 : tv[0] * 0.35f), ty = h.target.y + (tv == null ? 0 : tv[1] * 0.35f);
			float dx = tx - h.x, dy = ty - h.y;
			float d = (float) Math.max(1, Math.hypot(dx, dy));
			float sp = h.speed * difficulty * h.spawn;
			float ax = dx / d * sp, ay = dy / d * sp;
			// steer around buildings
			float nx = h.x + ax * 0.25f, ny = h.y + ay * 0.25f;
			if (blocked(nx, ny, 4)) {
				float side = (h.phase % 2 > 1) ? 1 : -1;
				ax = -dy / d * sp * side;
				ay = dx / d * sp * side;
			}
			h.vx += (ax - h.vx) * Math.min(1f, dt * 5f);
			h.vy += (ay - h.vy) * Math.min(1f, dt * 5f);
			float px = h.x + h.vx * dt, py = h.y + h.vy * dt;
			if (!blocked(px, h.y, 3)) h.x = px;
			if (!blocked(h.x, py, 3)) h.y = py;
			h.x = Math.max(LEFT, Math.min(RIGHT, h.x));
			h.y = Math.max(TOP, Math.min(BOTTOM, h.y));
			if (Math.abs(h.vx) > 2) h.left = h.vx < 0;
			h.phase += dt * (6f + sp * 0.08f);
			// catch
			if (h.cooldown <= 0 && h.target.alive && Math.hypot(h.target.x - h.x, h.target.y - h.y) < h.reach) {
				Actor a = h.target;
				if (canLose()) {
					onCatch(h, a);
					fx.popup(caughtText(), a.x, a.y - 40, 0xFFFF6B6B);
					eliminate(a, h.vx * 0.6f);
					cue(Cue.ELIMINATE);
					h.target = null;
					h.cooldown = 1.2f;
				} else {
					// a last-second dodge keeps the game on the clock
					float[] v = vel.get(a);
					float ex = a.x - h.x, ey = a.y - h.y;
					float el = (float) Math.max(1, Math.hypot(ex, ey));
					v[0] += ex / el * 160f;
					v[1] += ey / el * 160f;
					a.jump();
					saved(a);
					h.cooldown = 1.0f;
				}
			}
		}
	}

	private Actor closest(Hunter h, List<Actor> alive) {
		Actor best = null;
		float bd = Float.MAX_VALUE;
		for (Actor a : alive) {
			float d = (float) Math.hypot(a.x - h.x, a.y - h.y) + rnd(0, 25);
			if (d < bd) { bd = d; best = a; }
		}
		return best;
	}

	private void movePlayers(float dt, List<Actor> alive) {
		float run = 56f * pace();
		for (Actor a : alive) {
			float[] v = vel.get(a);
			float fx0 = 0, fy0 = 0;
			// flee from every hunter nearby (closer = stronger)
			for (Hunter h : hunters) {
				float dx = a.x - h.x, dy = a.y - h.y;
				float d = (float) Math.max(4, Math.hypot(dx, dy));
				if (d < 110) {
					float w = (110 - d) / 110f;
					fx0 += dx / d * w * 2.2f;
					fy0 += dy / d * w * 2.2f;
				}
			}
			// keep away from the map edge
			fx0 += edge(a.x - LEFT) - edge(RIGHT - a.x);
			fy0 += edge(a.y - TOP) - edge(BOTTOM - a.y);
			// a little personal wandering
			fx0 += (float) Math.sin(time * 0.7f + a.name.hashCode()) * 0.25f;
			fy0 += (float) Math.cos(time * 0.9f + a.name.hashCode() * 0.3f) * 0.25f;
			float len = (float) Math.hypot(fx0, fy0);
			float want = len > 0.05f ? Math.min(1f, len) * run : 0f;
			float tx = len > 0 ? fx0 / len * want : 0, ty = len > 0 ? fy0 / len * want : 0;
			v[0] += (tx - v[0]) * Math.min(1f, dt * 4f);
			v[1] += (ty - v[1]) * Math.min(1f, dt * 4f);
			float nx = a.x + v[0] * dt, ny = a.y + v[1] * dt;
			// slide along buildings instead of walking into them
			if (blocked(nx, a.y, 3)) { v[0] = -v[0] * 0.3f; nx = a.x; }
			if (blocked(a.x, ny, 3)) { v[1] = -v[1] * 0.3f; ny = a.y; }
			nx = Math.max(LEFT + 4, Math.min(RIGHT - 4, nx));
			ny = Math.max(TOP + 6, Math.min(BOTTOM, ny));
			if (Math.abs(nx - a.x) > 0.05f) a.facingLeft = nx < a.x;
			a.teleport(nx, ny);
			float sp = (float) Math.hypot(v[0], v[1]);
			a.setState(sp > 40 ? Actor.State.RUN : sp > 6 ? Actor.State.WALK : Actor.State.IDLE);
			a.walkPhase += dt * sp * 0.2f;
		}
	}

	private static float edge(float dist) { return dist < 30 ? (30 - dist) / 30f * 1.6f : 0f; }

	// ------------------------------------------------------------------ drawing

	@Override
	protected void drawBehind(Canvas c, Actor a) {
		// hunters are drawn between the players, sorted by height on screen
		for (Hunter h : hunters) if (h.y <= a.y && h.y > a.y - 2.5f) drawHunter(c, h);
	}

	@Override
	public final void renderWorld(Canvas c) {
		drawMap(c);
		// hunters that are not drawn next to a player (keeps the depth order roughly right)
		for (Hunter h : hunters) {
			boolean near = false;
			for (Actor a : actors) if (a.visible() && h.y <= a.y && h.y > a.y - 2.5f) near = true;
			if (!near) drawHunter(c, h);
		}
	}

	protected abstract void drawMap(Canvas c);

	@Override
	protected void renderHud(Canvas c) {
		super.renderHud(c);
		String t = Lang.t("chase.hunters", hunters.size());
		c.rect(6, 22, c.textWidth(t) * 0.85f + 10, 12, 0xA0000000);
		c.text(t, 11, 24, accent(), 0.85f, false, false);
	}

	/** Small helper: a Minecraft-like humanoid made of boxes (side view), used for NPCs. */
	protected static void humanoid(Canvas c, float x, float y, float h, boolean left, float phase, int head, int body, int legs, int arms, boolean armsForward, float alpha) {
		float u = h / 32f;
		int a = (int) (alpha * 255) << 24;
		float dir = left ? -1 : 1;
		float swing = (float) Math.sin(phase) * 4 * u;
		// legs
		c.rect(x - 2 * u + swing * 0.5f, y - 12 * u, 4 * u, 12 * u, (legs & 0xFFFFFF) | a);
		c.rect(x - 2 * u - swing * 0.5f, y - 12 * u, 4 * u, 12 * u, darker(legs) | a);
		// body
		c.rect(x - 2 * u, y - 24 * u, 4 * u, 12 * u, (body & 0xFFFFFF) | a);
		// arms: stretched forward (zombie) or swinging
		if (armsForward) c.rect(left ? x - 12 * u : x, y - 23 * u + swing * 0.15f, 12 * u, 3.5f * u, (arms & 0xFFFFFF) | a);
		else c.rect(x - 1.5f * u + dir * swing * 0.4f, y - 24 * u, 3 * u, 11 * u, (arms & 0xFFFFFF) | a);
		// head
		c.rect(x - 4 * u, y - 32 * u, 8 * u, 8 * u, (head & 0xFFFFFF) | a);
		c.rect(x + dir * 2.2f * u - 0.8f * u, y - 29.5f * u, 1.6f * u, 1.6f * u, 0x101010 | a);
	}

	private static int darker(int c) {
		int r = (int) (((c >> 16) & 255) * 0.75f), g = (int) (((c >> 8) & 255) * 0.75f), b = (int) ((c & 255) * 0.75f);
		return r << 16 | g << 8 | b;
	}
}
