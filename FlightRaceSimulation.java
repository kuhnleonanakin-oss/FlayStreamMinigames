package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Shared engine for the flying races (Elytra Fly Race, UFO Space Race): a long course from LEFT to
 * RIGHT with a following camera, real velocity based movement (acceleration, steering, damping) and
 * a central pace controller. The course length is derived from the game length so pilots always fly
 * at a natural speed and the leader reaches the finish just before the game clock runs out.
 */
public abstract class FlightRaceSimulation extends Simulation {
	protected static final float START_X = 40f;
	protected static final float TOP = 52f, BOTTOM = 250f;
	protected static final float CRUISE = 72f;           // px per second at pace 1
	private static final float INTRO = 3.5f;

	protected float worldLen;                      // finish line x in world space
	protected final Map<Actor, Pilot> pilots = new HashMap<>();
	protected final List<Actor> finishOrder = new ArrayList<>();
	protected float camX;
	protected float raceTime;
	protected float countdown = INTRO;
	private float finishAt;
	private float pace = 1f;
	private int lastCount = -1;
	private boolean over;

	/** Physics state of one racer, in world coordinates. */
	protected static class Pilot {
		final Actor actor;
		float x, y, vx, vy;
		float laneY;
		float boost;          // seconds of boost left
		float spin;           // seconds of spin-out left (UFO bump)
		float dir = 1f;       // +1 forward, -1 turning back (smoothed)
		float dirTarget = 1f;
		int checkpoint;
		float aim;            // personal aiming error for the next target
		float react = -1f;    // reaction timer for the next obstacle
		Object dodging;       // obstacle currently being dodged
		float dodgeY;
		float[] boostTimes = new float[0];
		int boostsUsed;
		float phase;
		float finishedAt = -1;
		int color;

		Pilot(Actor a) { this.actor = a; }
	}

	protected FlightRaceSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		finishAt = Math.max(INTRO + 10f, duration - 4f);
		worldLen = Math.max(700f, CRUISE * (finishAt - INTRO) * 1.04f);
		int[] colors = {0xFFE5574F, 0xFF3CCFE6, 0xFFF5C451, 0xFF35D07F, 0xFFAE86FF, 0xFFFF8A3D, 0xFF5B8CFF, 0xFFFF6B9A};
		int n = actors.size();
		for (int i = 0; i < n; i++) {
			Actor a = actors.get(i);
			Pilot p = new Pilot(a);
			p.laneY = TOP + 20 + (BOTTOM - TOP - 40) * (n == 1 ? 0.5f : i / (float) (n - 1));
			p.x = START_X - (i % 3) * 10f;
			p.y = p.laneY;
			p.phase = random.nextFloat() * 6.28f;
			p.color = colors[i % colors.length];
			pilots.put(a, p);
			a.scale *= n > 14 ? 0.55f : 0.7f;
			a.forceSide = true;
			a.facingLeft = false;
		}
	}

	protected abstract String name();
	protected abstract String rule();
	protected abstract int accent();

	/** Move one pilot for dt seconds (world coordinates). cruise = desired forward speed. */
	protected abstract void fly(Pilot p, float dt, float cruise);

	/** Whether this pilot may finish when reaching the finish line (e.g. all rings passed). */
	protected boolean canFinish(Pilot p) { return true; }

	/** Ranking value: bigger is better. */
	protected float score(Pilot p) { return p.x; }

	protected abstract void drawBackground(Canvas c);

	/** Draw the course (obstacles, rings...) in screen space using {@link #sx(float)}. */
	protected abstract void drawCourse(Canvas c);

	/** Short status text for the standings column, e.g. "CP 3/8" or "64%". */
	protected String status(Pilot p) { return Math.round(Math.min(1f, Math.max(0f, p.x / worldLen)) * 100) + "%"; }

	protected float sx(float worldX) { return worldX - camX; }

	private boolean introShown;

	@Override
	protected void step(float dt) {
		if (!introShown) {
			introShown = true;
			banner(name(), rule(), accent());
		}
		if (countdown > 0) {
			countdown -= dt;
			int sec = (int) Math.ceil(countdown);
			if (sec != lastCount && sec <= 3) {
				lastCount = sec;
				if (sec > 0) { banner(String.valueOf(sec), name(), accent()); cue(Cue.TICK); }
				else { banner(Lang.t("sim.go"), "", 0xFF5CE08A); cue(Cue.GO); }
			}
			sync(dt);
			return;
		}
		raceTime += dt;
		// central pace controller: the leader follows the plan, so the race fills the game length
		if (finishOrder.isEmpty()) {
			float planned = Math.min(1f, (time - INTRO) / (finishAt - INTRO));
			float lead = score(pilots.get(leader())) / worldLen;
			float target = Math.max(0.5f, Math.min(2f, 1f + (planned - lead) * 5f));
			pace += (target - pace) * Math.min(1f, dt * 1.2f);
		}
		for (Pilot p : pilots.values()) {
			if (p.finishedAt >= 0) {
				p.vx += (CRUISE * 0.5f - p.vx) * Math.min(1f, dt);
				p.x += p.vx * dt;
				p.vy += ((p.laneY - p.y) * 2f - p.vy * 2f) * dt;
				p.y += p.vy * dt;
				continue;
			}
			// fair, evenly spread boosts (fireworks / afterburner): same number for everyone
			if (p.boostsUsed < p.boostTimes.length && raceTime >= p.boostTimes[p.boostsUsed]) {
				p.boostsUsed++;
				p.boost = 1.2f;
				onBoost(p);
			}
			fly(p, dt, CRUISE * pace);
			p.y = Math.max(TOP, Math.min(BOTTOM, p.y));
			if (p.x >= worldLen && canFinish(p)) {
				p.finishedAt = raceTime;
				finishOrder.add(p.actor);
				if (finishOrder.size() == 1) {
					banner(Lang.t("race.finish"), p.actor.name, 0xFFFFD54A);
					fx.confetti(sx(p.x), p.y - 20, 50);
					cue(Cue.WIN);
				} else {
					fx.popup("#" + finishOrder.size(), sx(p.x), p.y - 26, 0xFFFFFFFF);
				}
			}
		}
		sync(dt);
		if (finishOrder.size() == actors.size() || (!finishOrder.isEmpty() && raceTime - pilots.get(finishOrder.get(0)).finishedAt > 4f)) {
			endRace();
		}
	}

	/** Gives each pilot the same number of boosts at random moments (called by subclasses). */
	protected void planBoosts(int count) {
		float race = finishAt - INTRO;
		for (Pilot p : pilots.values()) {
			p.boostTimes = new float[count];
			for (int i = 0; i < count; i++) p.boostTimes[i] = race * (i + 0.15f + random.nextFloat() * 0.7f) / count;
		}
	}

	/** More time = a longer course, so everybody keeps flying at a natural speed. */
	@Override
	protected void onTimeAdded(float seconds) {
		if (!finishOrder.isEmpty()) return;
		float old = worldLen;
		finishAt += seconds;
		worldLen += CRUISE * seconds * 1.04f;
		extendCourse(old, worldLen);
	}

	/** Add obstacles / rings between the old and the new finish line. */
	protected void extendCourse(float from, float to) {}

	protected void onBoost(Pilot p) {}

	/** Camera follows the leader smoothly; actors are placed in screen space. */
	private void sync(float dt) {
		Pilot lead = pilots.get(leader());
		float target = Math.max(0f, Math.min(worldLen + 80f - Canvas.W, lead.x - Canvas.W * 0.62f));
		camX += (target - camX) * Math.min(1f, dt * 2.5f);
		for (Pilot p : pilots.values()) {
			Actor a = p.actor;
			float x = sx(p.x);
			a.teleport(x, p.y);
			a.alpha = x > -20 && x < Canvas.W + 20 ? 1f : 0f;
			a.facingLeft = p.dir < 0;
			a.walkPhase += dt * 6f;
			pose(p, a);
		}
	}

	/** Body angle while flying. */
	protected void pose(Pilot p, Actor a) {}

	private void endRace() {
		over = true;
		Actor winner = finishOrder.get(0);
		for (Actor a : actors) if (a != winner) a.alive = false;
	}

	protected Actor leader() { return standings().get(0); }

	protected List<Actor> standings() {
		List<Actor> l = new ArrayList<>(actors);
		l.sort(Comparator.comparingDouble((Actor a) -> {
			Pilot p = pilots.get(a);
			return p.finishedAt >= 0 ? -1e9f + p.finishedAt : -score(p);
		}));
		return l;
	}

	@Override protected boolean done() { return over; }
	@Override protected boolean showAliveCounter() { return false; }

	@Override
	public List<String> ranking() {
		List<String> r = new ArrayList<>();
		for (Actor a : standings()) r.add(a.name);
		return r;
	}

	@Override
	public void forceFinish() {
		if (finishOrder.isEmpty()) {
			Actor lead = leader();
			pilots.get(lead).finishedAt = raceTime;
			finishOrder.add(lead);
		}
		endRace();
		super.forceFinish();
	}

	// ------------------------------------------------------------------ drawing

	@Override
	public final void renderWorld(Canvas c) {
		drawBackground(c);
		drawCourse(c);
		// start + finish line
		line(c, sx(START_X + 14), 0xFFFFFFFF, Lang.t("race.start"));
		float fx0 = sx(worldLen);
		if (fx0 > -10 && fx0 < Canvas.W + 10) {
			for (float y = TOP - 8; y < BOTTOM + 8; y += 4) {
				boolean even = ((int) (y / 4)) % 2 == 0;
				c.rect(fx0, y, 3, 4, even ? 0xFFFFFFFF : 0xFF111111);
				c.rect(fx0 + 3, y, 3, 4, even ? 0xFF111111 : 0xFFFFFFFF);
			}
			c.text(Lang.t("race.finishLine"), fx0 + 3, TOP - 20, 0xFFFFD54A, 0.7f, true, true);
		}
	}

	private void line(Canvas c, float x, int color, String label) {
		if (x < -10 || x > Canvas.W + 10) return;
		c.rect(x - 1, TOP - 8, 2, BOTTOM - TOP + 16, color);
		c.text(label, x, TOP - 20, color, 0.7f, true, true);
	}

	@Override
	protected void drawInFront(Canvas c, Actor a) {
		Pilot p = pilots.get(a);
		if (p == null || countdown > 0) return;
		int pos = standings().indexOf(a) + 1;
		if (pos <= 3) c.text("#" + pos, a.x, a.y + 6, pos == 1 ? 0xFFFFD54A : 0xFFE0E0E0, 0.6f, true, true);
	}

	@Override
	protected void renderHud(Canvas c) {
		super.renderHud(c);
		// course map: every pilot as a dot, the leader highlighted
		float mx = 10, mw = 300, my = 12;
		c.rect(6, 5, mw + 8, 16, 0xA0000000);
		c.rect(mx, my, mw, 2, 0x50FFFFFF);
		for (Pilot p : pilots.values()) c.rect(mx + mw * Math.min(1f, Math.max(0f, p.x / worldLen)) - 1, my - 2, 2, 6, p.color);
		Actor lead = leader();
		c.text(Lang.t("race.leader") + ": " + lead.name, mx, 15.5f, 0xFFFFFFFF, 0.55f, false, false);
		// view window on the map
		c.rect(mx + mw * camX / worldLen, my + 3, Math.max(4, mw * Canvas.W / worldLen), 1, accent());
		// standings
		List<Actor> st = standings();
		int rows = Math.min(6, st.size());
		c.rect(Canvas.W - 118, 24, 112, rows * 9 + 13, 0xA0000000);
		c.text(Lang.t("race.positions"), Canvas.W - 114, 27, accent(), 0.7f, false, false);
		for (int i = 0; i < rows; i++) {
			Actor a = st.get(i);
			Pilot p = pilots.get(a);
			String right = p.finishedAt >= 0 ? "✔" : status(p);
			c.text((i + 1) + ". " + a.name, Canvas.W - 114, 36 + i * 9, i == 0 ? 0xFFFFD54A : 0xFFFFFFFF, 0.65f, false, false);
			c.text(right, Canvas.W - 38, 36 + i * 9, 0xFFB0B0B0, 0.6f, false, false);
		}
		// pilots behind the camera
		int behind = 0;
		for (Pilot p : pilots.values()) if (sx(p.x) < -20) behind++;
		if (behind > 0) {
			String t = "◀ " + Lang.t("race.behind", behind);
			c.rect(4, Canvas.H - 18, c.textWidth(t) * 0.7f + 8, 12, 0xA0000000);
			c.text(t, 8, Canvas.H - 15, 0xFFFFFFFF, 0.7f, false, false);
		}
	}
}
