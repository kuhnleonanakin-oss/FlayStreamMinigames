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
 * Shared race engine for Kart Race, Horse Race, UFO Space Race and Boat Race: a straight track from
 * LEFT (start line) to RIGHT (finish line), one lane per racer. Every racer gets the same speed
 * distribution (smooth random variation, boosts, and in the boat race the same number of obstacles
 * per lane), so the result is fair and decided on the track. The first racer across the line wins.
 */
public class RaceSimulation extends Simulation {
	public enum Style { KART, UFO, HORSE, BOAT }

	private static final float START_X = 46f, FINISH_X = 448f;
	private static final float TRACK_TOP = 64f, TRACK_BOTTOM = 258f;

	private final Style style;
	private final Map<Actor, Racer> racers = new HashMap<>();
	private final List<Actor> finishOrder = new ArrayList<>();
	private final int lanes;
	private final float laneH;
	private float countdown = 3.5f;
	private float raceTime;
	private float baseSpeed;      // track fraction per second for an average racer
	private float finishAt;       // game time when the leader should cross the line
	private float pace = 1f;            // central pace controller (keeps the race on the game clock)
	private int lastCount = -1;
	private boolean over;
	private float planFrom = 3.5f, planStart;   // the plan: leader at planStart at time planFrom, at 1 at finishAt
	private float leaderMark;           // last 25% mark announced

	private static final class Racer {
		float progress;            // 0 = start line, 1 = finish line
		int lane;
		float laneOffset;
		float phase1, phase2, phase3;
		float boost;               // seconds left
		float slow;                // seconds left (boat hit an obstacle)
		float[] obstacles = new float[0];   // track positions of obstacles in this lane
		int nextObstacle;
		float finishedAt = -1;
		int color;
	}

	public RaceSimulation(List<String> players, GameSettings s, Random random, Style style) {
		super(players, s, random);
		this.style = style;
		int[] colors = {0xFFE5574F, 0xFF3CCFE6, 0xFFF5C451, 0xFF35D07F, 0xFFAE86FF, 0xFFFF8A3D, 0xFF5B8CFF, 0xFFFF6B9A};
		int n = actors.size();
		lanes = Math.max(1, Math.min(10, n));
		laneH = (TRACK_BOTTOM - TRACK_TOP) / lanes;
		float fit = Math.min(1f, laneH / 26f);
		// the same obstacle positions for every lane keep the boat race fair
		float[] obstacleTrack = {0.22f + random.nextFloat() * 0.06f, 0.46f + random.nextFloat() * 0.06f, 0.70f + random.nextFloat() * 0.06f};
		for (int i = 0; i < n; i++) {
			Actor a = actors.get(i);
			Racer r = new Racer();
			r.lane = i % lanes;
			int shared = i / lanes;                          // more racers than lanes: share a lane
			r.laneOffset = shared == 0 ? 0 : (shared % 2 == 1 ? -1 : 1) * Math.min(laneH * 0.3f, 4f * ((shared + 1) / 2));
			r.progress = -shared * 0.012f;                   // shared lanes line up behind the line
			r.phase1 = random.nextFloat() * 6.28f;
			r.phase2 = random.nextFloat() * 6.28f;
			r.phase3 = random.nextFloat() * 6.28f;
			r.color = colors[i % colors.length];
			if (style == Style.BOAT) r.obstacles = obstacleTrack.clone();
			racers.put(a, r);
			a.scale *= (style == Style.HORSE ? 0.8f : 0.72f) * Math.max(0.55f, fit);
			a.forceSide = true;
			a.facingLeft = false;
			a.seatedLegAngle = style == Style.HORSE ? 0.45f : 1.45f;
			place(a, r);
		}
		// the leader is planned to cross the finish 4 seconds before the game length ends
		finishAt = Math.max(countdown + 8f, duration - 4f);
		baseSpeed = 1f / (finishAt - countdown);
		banner(name(), Lang.t("race.straight"), accent());
	}

	private String name() {
		return switch (style) {
			case KART -> Lang.t("game.kart");
			case UFO -> Lang.t("game.ufo");
			case HORSE -> Lang.t("game.horse");
			case BOAT -> Lang.t("game.boat");
		};
	}

	private int accent() {
		return switch (style) {
			case KART -> 0xFFFFD54A;
			case UFO -> 0xFF7CF2FF;
			case HORSE -> 0xFFE0B080;
			case BOAT -> 0xFF8FD8FF;
		};
	}

	private float laneY(int lane) { return TRACK_TOP + laneH * (lane + 0.5f) + Math.min(10f, laneH * 0.3f); }

	private float trackX(float progress) { return START_X + (FINISH_X - START_X) * progress; }

	private void place(Actor a, Racer r) {
		float bob = style == Style.BOAT ? (float) Math.sin(raceTime * 3 + r.phase1) * 1.2f : 0f;
		a.teleport(trackX(r.progress), laneY(r.lane) + r.laneOffset + bob);
		a.facingLeft = false;
	}

	@Override
	protected void step(float dt) {
		if (countdown > 0) {
			countdown -= dt;
			int sec = (int) Math.ceil(countdown);
			if (sec != lastCount && sec <= 3) {
				lastCount = sec;
				if (sec > 0) {
					banner(String.valueOf(sec), name(), accent());
					cue(Cue.TICK);
				} else {
					banner(Lang.t("sim.go"), "", 0xFF5CE08A);
					cue(Cue.GO);
				}
			}
			return;
		}
		raceTime += dt;
		// pace controller: compare the leader with the plan and gently speed everybody up / down
		if (finishOrder.isEmpty()) {
			float planned = Math.min(1f, planStart + (1f - planStart) * (time - planFrom) / (finishAt - planFrom));
			float lead = racers.get(leader()).progress;
			float target = Math.max(0.45f, Math.min(2.2f, 1f + (planned - lead) * 6f));
			pace += (target - pace) * Math.min(1f, dt * 1.5f);
		}
		for (Map.Entry<Actor, Racer> e : racers.entrySet()) {
			Actor a = e.getKey();
			Racer r = e.getValue();
			if (r.finishedAt >= 0) {
				// roll out after the finish line
				r.progress = Math.min(1.06f, r.progress + baseSpeed * 0.3f * dt);
				place(a, r);
				continue;
			}
			float t = raceTime;
			float var = 0.11f * (float) Math.sin(t * 0.7f + r.phase1) + 0.07f * (float) Math.sin(t * 1.9f + r.phase2) + 0.05f * (float) Math.sin(t * 3.3f + r.phase3);
			if (r.boost <= 0 && r.slow <= 0 && random.nextFloat() < dt * 0.06f) {
				r.boost = 1.2f;
				fx.dust(a.x - 8, a.y, 6, style == Style.UFO ? 0xFF7CF2FF : style == Style.BOAT ? 0xFFFFFFFF : 0xFFFFE27A);
			}
			float speed = 1f + var + (r.boost > 0 ? 0.35f : 0f);
			if (r.slow > 0) speed *= 0.35f;
			r.boost -= dt;
			r.slow -= dt;
			r.progress += baseSpeed * speed * pace * dt;
			// boat race: every boat meets the same obstacles; dodging is a fair coin flip
			if (r.nextObstacle < r.obstacles.length && r.progress >= r.obstacles[r.nextObstacle]) {
				r.nextObstacle++;
				if (random.nextFloat() < 0.5f) {
					r.slow = 0.9f;
					r.boost = 0;
					fx.burst(a.x + 6, a.y - 4, 8, 0xFFDDF4FF);
					fx.popup(Lang.t("race.splash"), a.x, a.y - 26, 0xFF8FD8FF);
				} else {
					a.jump();
				}
			}
			if (r.progress >= 1f) {
				r.finishedAt = raceTime;
				finishOrder.add(a);
				if (finishOrder.size() == 1) {
					banner(Lang.t("race.finish"), a.name, 0xFFFFD54A);
					fx.confetti(a.x, a.y - 20, 50);
					cue(Cue.WIN);
				} else {
					fx.popup("#" + finishOrder.size(), a.x, a.y - 30, 0xFFFFFFFF);
				}
			}
			place(a, r);
			a.walkPhase += dt * (style == Style.HORSE ? 14f : 10f);
		}
		// progress call-outs for the leader
		Actor lead = leader();
		float lp = racers.get(lead).progress;
		if (finishOrder.isEmpty() && lp >= leaderMark + 0.25f && lp < 1f) {
			leaderMark = (float) Math.floor(lp * 4) / 4f;
			banner(Lang.t("race.percent", Math.round(leaderMark * 100)), Lang.t("race.leads", lead.name), accent());
			cue(Cue.TICK);
		}
		// the first racer across the line wins; others get a few seconds to finish for the ranking
		if (finishOrder.size() == actors.size() || (!finishOrder.isEmpty() && raceTime - racers.get(finishOrder.get(0)).finishedAt > 4f)) {
			endRace();
		}
	}

	@Override
	protected void onTimeAdded(float seconds) {
		if (!finishOrder.isEmpty()) return;
		// same track, new plan: the rest of the race is spread over the longer time
		finishAt += seconds;
		planFrom = Math.max(countdownTotal(), time);
		planStart = Math.max(0f, racers.get(leader()).progress);
		baseSpeed = (1f - planStart) / (finishAt - planFrom);
		pace = 1f;
	}

	private void endRace() {
		over = true;
		Actor winner = finishOrder.get(0);
		for (Actor a : actors) if (a != winner) a.alive = false;
	}

	private Actor leader() { return standings().get(0); }

	/** Live standings: finished racers by finish time, then by distance. */
	private List<Actor> standings() {
		List<Actor> l = new ArrayList<>(actors);
		l.sort(Comparator.comparingDouble((Actor a) -> {
			Racer r = racers.get(a);
			return r.finishedAt >= 0 ? -1e6f + r.finishedAt : -r.progress;
		}));
		return l;
	}

	@Override
	protected boolean done() { return over; }

	@Override
	protected boolean showAliveCounter() { return false; }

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
			racers.get(lead).finishedAt = raceTime;
			finishOrder.add(lead);
		}
		endRace();
	}

	private static float countdownTotal() { return 3.5f; }

	// ------------------------------------------------------------------ drawing

	@Override
	public void renderWorld(Canvas c) {
		switch (style) {
			case KART -> {
				c.tile("grass_block_top", 0, 0, Canvas.W, Canvas.H, 24, 0xFF6FB552);
				c.rect(0, TRACK_TOP - 6, Canvas.W, TRACK_BOTTOM - TRACK_TOP + 12, 0xFF3A3A3F);
				kerb(c, TRACK_TOP - 9);
				kerb(c, TRACK_BOTTOM + 6);
				laneLines(c, 0x60FFFFFF);
			}
			case HORSE -> {
				c.tile("grass_block_top", 0, 0, Canvas.W, Canvas.H, 24, 0xFF7CC25A);
				c.rect(0, TRACK_TOP - 6, Canvas.W, TRACK_BOTTOM - TRACK_TOP + 12, 0xFFB08A5A);
				for (float x = 4; x < Canvas.W; x += 30) {           // white rails
					c.rect(x, TRACK_TOP - 14, 2, 8, 0xFFFFFFFF);
					c.rect(x, TRACK_BOTTOM + 6, 2, 8, 0xFFFFFFFF);
				}
				c.rect(0, TRACK_TOP - 13, Canvas.W, 2, 0xFFFFFFFF);
				c.rect(0, TRACK_BOTTOM + 7, Canvas.W, 2, 0xFFFFFFFF);
				laneLines(c, 0x30FFFFFF);
			}
			case UFO -> {
				c.rect(0, 0, Canvas.W, Canvas.H, 0xFF05060F);
				Random st = new Random(7);
				for (int i = 0; i < 120; i++) {
					float x = st.nextFloat() * Canvas.W, y = st.nextFloat() * Canvas.H;
					int a = (int) (120 + 120 * Math.sin(c.time() * 2 + i));
					c.rect((x - c.time() * 20 * (0.3f + (i % 3) * 0.3f) % Canvas.W + Canvas.W) % Canvas.W, y, 1.2f, 1.2f, (Math.max(20, a) << 24) | 0xFFFFFF);
				}
				c.rect(0, TRACK_TOP - 6, Canvas.W, TRACK_BOTTOM - TRACK_TOP + 12, 0x2230E0FF);
				c.rect(0, TRACK_TOP - 7, Canvas.W, 1.5f, 0xFF30E0FF);
				c.rect(0, TRACK_BOTTOM + 6, Canvas.W, 1.5f, 0xFFB57BFF);
				laneLines(c, 0x3030E0FF);
			}
			case BOAT -> {
				c.rect(0, 0, Canvas.W, Canvas.H, 0xFF6FB552);
				c.rect(0, TRACK_TOP - 8, Canvas.W, TRACK_BOTTOM - TRACK_TOP + 16, 0xFF2F6FB5);
				// moving waves
				for (int i = 0; i < 40; i++) {
					float x = ((i * 53 + c.time() * 18) % (Canvas.W + 20)) - 10;
					float y = TRACK_TOP + (i * 37 % (int) (TRACK_BOTTOM - TRACK_TOP));
					c.rect(x, y, 8, 1, 0x50FFFFFF);
				}
				c.tile("sand", 0, TRACK_TOP - 14, Canvas.W, 6, 6, 0xFFFFFFFF);
				c.tile("sand", 0, TRACK_BOTTOM + 8, Canvas.W, 6, 6, 0xFFFFFFFF);
				laneLines(c, 0x25FFFFFF);
				// obstacles: the same spots in every lane
				float[] obstacles = racers.isEmpty() ? new float[0] : racers.values().iterator().next().obstacles;
				for (float p : obstacles) {
					float ox = trackX(p);
					for (int l = 0; l < lanes; l++) {
						float y = laneY(l) - Math.min(8f, laneH * 0.35f);
						c.rect(ox - 4, y, 8, 5, 0xFF7A7A7A);           // rock
						c.rect(ox - 3, y - 1, 5, 2, 0xFF9A9A9A);
						c.rect(ox + 6, y + 3, 6, 2, 0xFF3F8F3A);       // lily pad
					}
				}
			}
		}
		// start line + finish line (checkered)
		c.rect(START_X - 1, TRACK_TOP - 6, 2, TRACK_BOTTOM - TRACK_TOP + 12, 0xFFFFFFFF);
		c.text(Lang.t("race.start"), START_X, TRACK_TOP - 20, 0xFFFFFFFF, 0.7f, true, true);
		for (float y = TRACK_TOP - 6; y < TRACK_BOTTOM + 6; y += 4) {
			boolean even = ((int) ((y - TRACK_TOP) / 4)) % 2 == 0;
			c.rect(FINISH_X, y, 3, 4, even ? 0xFFFFFFFF : 0xFF111111);
			c.rect(FINISH_X + 3, y, 3, 4, even ? 0xFF111111 : 0xFFFFFFFF);
		}
		c.text(Lang.t("race.finishLine"), FINISH_X + 3, TRACK_TOP - 20, 0xFFFFD54A, 0.7f, true, true);
		// 25 / 50 / 75 % markers
		for (int k = 1; k < 4; k++) {
			float x = trackX(k / 4f);
			c.rect(x, TRACK_TOP - 6, 1, 4, 0x80FFFFFF);
			c.text(k * 25 + "%", x, TRACK_BOTTOM + 15, 0x90FFFFFF, 0.55f, true, false);
		}
	}

	private void kerb(Canvas c, float y) {
		for (float x = 0; x < Canvas.W; x += 12) c.rect(x, y, 6, 3, ((int) (x / 12)) % 2 == 0 ? 0xFFE5574F : 0xFFFFFFFF);
	}

	private void laneLines(Canvas c, int color) {
		for (int l = 1; l < lanes; l++) {
			float y = TRACK_TOP + laneH * l;
			for (float x = START_X; x < FINISH_X; x += 14) c.rect(x, y, 7, 1, color);
		}
	}

	@Override
	protected void drawBehind(Canvas c, Actor a) {
		Racer r = racers.get(a);
		if (r == null) return;
		float s = a.scale;
		switch (style) {
			case HORSE -> {
				float bob = (float) Math.abs(Math.sin(a.walkPhase)) * 2 * s;
				float x = a.x, y = a.y + 4 * s - bob;
				int body = 0xFF7A4A28, dark = 0xFF4E2E18;
				c.rect(x - 11 * s, y - 12 * s, 22 * s, 8 * s, body);
				c.rect(x + 9 * s, y - 19 * s, 6 * s, 9 * s, body);      // neck
				c.rect(x + 13 * s, y - 21 * s, 7 * s, 5 * s, dark);     // head
				c.rect(x - 15 * s, y - 12 * s, 3 * s, 7 * s, dark);     // tail
				for (int i = 0; i < 4; i++) {
					float lx = x - 9 * s + i * 5.5f * s;
					float swing = (float) Math.sin(a.walkPhase + i * 1.6f) * 3 * s;
					c.rect(lx + swing * 0.3f, y - 4 * s, 2.5f * s, 7 * s + Math.abs(swing) * 0.3f, dark);
				}
				c.rect(x - 4 * s, y - 13 * s, 8 * s, 2 * s, r.color); // saddle cloth
			}
			case UFO -> {
				float hover = (float) Math.sin(c.time() * 3 + r.phase1) * 2 * s;
				c.rect(a.x - 3 * s, a.y + 2 * s, 6 * s, 10 * s, 0x2230E0FF); // tractor beam
				a.jumpHeight = 8 * s + hover;
			}
			case BOAT -> {
				if (r.finishedAt < 0 && countdown <= 0) c.rect(a.x - 22 * s, a.y - 2 * s, 8 * s, 1.5f * s, 0x80FFFFFF); // wake
			}
			default -> { }
		}
	}

	@Override
	protected void drawInFront(Canvas c, Actor a) {
		Racer r = racers.get(a);
		if (r == null) return;
		float s = a.scale;
		switch (style) {
			case KART -> {
				float y = a.y - 9 * s;
				c.rect(a.x - 12 * s, y, 24 * s, 8 * s, r.color);
				c.rect(a.x - 12 * s, y, 24 * s, 2 * s, 0x50FFFFFF);
				c.rect(a.x - 11 * s, y + 7 * s, 6 * s, 4 * s, 0xFF151515);
				c.rect(a.x + 5 * s, y + 7 * s, 6 * s, 4 * s, 0xFF151515);
				if (r.boost > 0) c.rect(a.x - 16 * s, y + 2 * s, 4 * s, 3 * s, 0xFFFF9F43);
			}
			case UFO -> {
				float y = a.y - a.jumpHeight - 12 * s;
				c.rect(a.x - 16 * s, y, 32 * s, 6 * s, 0xFF9AA4B5);
				c.rect(a.x - 10 * s, y + 5 * s, 20 * s, 3 * s, 0xFF5E6676);
				for (int i = 0; i < 4; i++) {
					boolean on = ((int) (c.time() * 6) + i) % 2 == 0;
					c.rect(a.x - 13 * s + i * 8 * s, y + 1.5f * s, 3 * s, 2 * s, on ? r.color : 0xFF333333);
				}
				c.rect(a.x - 8 * s, y - 20 * s, 16 * s, 20 * s, 0x3088E0FF); // glass dome
			}
			case BOAT -> {
				// oak boat around the seated rider
				float y = a.y - 8 * s;
				c.rect(a.x - 14 * s, y, 28 * s, 7 * s, 0xFF9C7A4C);
				c.rect(a.x - 14 * s, y, 28 * s, 2 * s, 0xFFB8935F);
				c.rect(a.x + 12 * s, y - 2 * s, 4 * s, 6 * s, 0xFF9C7A4C);  // bow
				c.rect(a.x - 12 * s, y + 7 * s, 24 * s, 1.5f * s, 0x6018407A); // waterline
				float paddle = (float) Math.sin(a.walkPhase) * 4 * s;
				c.line(a.x - 2 * s, y - 2 * s, a.x - 8 * s + paddle, y + 8 * s, 1.2f * s, 0xFF6B4A2B);
				c.rect(a.x - 13 * s, y + 2 * s, 3 * s, 2 * s, r.color);
				if (r.slow > 0) c.text("!", a.x, y - 24 * s, 0xFFFFD54A, 0.8f, true, true);
			}
			default -> { }
		}
		int pos = standings().indexOf(a) + 1;
		if (pos <= 3 && countdown <= 0) c.text("#" + pos, a.x - 18 * s, a.y - 8 * s, pos == 1 ? 0xFFFFD54A : 0xFFE0E0E0, 0.6f, true, true);
	}

	@Override
	protected void renderHud(Canvas c) {
		super.renderHud(c);
		// leader progress bar
		Actor lead = leader();
		float lp = Math.min(1f, Math.max(0f, racers.get(lead).progress));
		c.rect(6, 6, 150, 13, 0xA0000000);
		c.rect(10, 14, 142, 2, 0x40FFFFFF);
		c.rect(10, 14, 142 * lp, 2, accent());
		c.text(Lang.t("race.leader") + ": " + lead.name, 10, 7.5f, 0xFFFFFFFF, 0.6f, false, false);
		// standings panel
		List<Actor> st = standings();
		int rows = Math.min(6, st.size());
		c.rect(Canvas.W - 112, 24, 106, rows * 9 + 13, 0xA0000000);
		c.text(Lang.t("race.positions"), Canvas.W - 108, 27, accent(), 0.7f, false, false);
		for (int i = 0; i < rows; i++) {
			Actor a = st.get(i);
			Racer r = racers.get(a);
			String right = r.finishedAt >= 0 ? "✔" : Math.round(Math.max(0, Math.min(1, r.progress)) * 100) + "%";
			c.text((i + 1) + ". " + a.name, Canvas.W - 108, 36 + i * 9, i == 0 ? 0xFFFFD54A : 0xFFFFFFFF, 0.65f, false, false);
			c.text(right, Canvas.W - 22, 36 + i * 9, 0xFFB0B0B0, 0.65f, false, false);
		}
	}
}
