package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Parkour: everyone runs the same course (side view) with different jumps, ladders and slime pads.
 * Each jump can fail; a fall sends you back to your last checkpoint. First to the finish wins.
 * Finishing times are saved as personal bests.
 */
public class ParkourSimulation extends Simulation {
	private enum Kind { BLOCK, GAP, LADDER, SLIME, NEO }

	private record Seg(float x, float y, Kind kind, boolean checkpoint) {}

	private static final class Runner {
		int seg = 0;              // index of the platform currently stood on
		int checkpoint = 0;
		float wait;               // until the next jump
		float jumpT = -1;         // 0..1 while jumping
		float fromX, fromY, toX, toY;
		boolean failing;
		float finishedAt = -1;
		float lane;
	}

	private final List<Seg> course = new ArrayList<>();
	private final Map<Actor, Runner> runners = new HashMap<>();
	private final List<Actor> finishOrder = new ArrayList<>();
	private float countdown = 3.5f, raceTime;
	private int lastCount = -1;
	private boolean over;
	private float jumpBase;

	public ParkourSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		int segs = 22;
		float y = 200;
		for (int i = 0; i < segs; i++) {
			Kind k = i == 0 || i == segs - 1 ? Kind.BLOCK : Kind.values()[random.nextInt(Kind.values().length)];
			if (i > 0) y = Math.max(110, Math.min(225, y + (k == Kind.LADDER ? -26 : k == Kind.SLIME ? -18 : rnd(-10, 14))));
			course.add(new Seg(30 + i * (420f / (segs - 1)), y, k, i % 6 == 0));
		}
		int n = actors.size();
		for (int i = 0; i < n; i++) {
			Actor a = actors.get(i);
			Runner r = new Runner();
			r.lane = (i % 5) * 2.5f - 5f;
			r.wait = rnd(0.1f, 0.6f);
			runners.put(a, r);
			a.forceSide = true;
			a.scale *= 0.75f;
			a.teleport(course.get(0).x + r.lane, course.get(0).y);
		}
		// pace: an average runner (with some falls) finishes near the end of the game
		jumpBase = Math.max(0.35f, (Math.max(15f, duration - 8f)) / (segs * 1.45f));
		banner(Lang.t("game.parkour"), Lang.t("parkour.course", segs), 0xFF5CE08A);
	}

	private float failChance(Kind k) {
		float base = switch (k) {
			case BLOCK -> 0.04f;
			case GAP -> 0.14f;
			case LADDER -> 0.08f;
			case SLIME -> 0.1f;
			case NEO -> 0.2f;
		};
		return base * switch (settings.elimination) { case GENTLE -> 0.7f; case NORMAL -> 1f; case BRUTAL -> 1.4f; };
	}

	@Override
	protected void step(float dt) {
		if (countdown > 0) {
			countdown -= dt;
			int sec = (int) Math.ceil(countdown);
			if (sec != lastCount) {
				lastCount = sec;
				if (sec > 0) { banner(String.valueOf(sec), Lang.t("game.parkour"), 0xFF5CE08A); cue(Cue.TICK); }
				else { banner(Lang.t("sim.go"), "", 0xFF5CE08A); cue(Cue.GO); }
			}
			return;
		}
		raceTime += dt;
		// central pace: the leading runner follows the plan, so the course fills the game length
		int best = 0;
		for (Runner r : runners.values()) best = Math.max(best, r.finishedAt >= 0 ? course.size() - 1 : r.seg);
		float planned = Math.min(1f, planStart + (1f - planStart) * (time - planFrom) / Math.max(5f, duration - 4f - planFrom));
		float lead = best / (float) Math.max(1, course.size() - 1);
		float hurry = Math.max(0.5f, Math.min(2.5f, 1f + (planned - lead) * 4f)) / slow;
		for (Map.Entry<Actor, Runner> e : runners.entrySet()) {
			Actor a = e.getKey();
			Runner r = e.getValue();
			if (r.finishedAt >= 0) continue;
			if (r.jumpT >= 0) {
				r.jumpT += dt / (jumpBase * 0.55f) * hurry;
				float t = Math.min(1f, r.jumpT);
				float arc = (float) Math.sin(t * Math.PI) * 18;
				float x = r.fromX + (r.toX - r.fromX) * t;
				float y = r.fromY + (r.toY - r.fromY) * t - arc;
				if (r.failing && t > 0.6f) y += (t - 0.6f) * 160; // missed – drops into the void
				a.facingLeft = false;
				a.walkPhase += dt * 10;
				a.teleport(x + r.lane, y);
				if (r.jumpT >= 1f) {
					r.jumpT = -1;
					if (r.failing) {
						r.failing = false;
						r.seg = r.checkpoint;
						Seg cp = course.get(r.seg);
						a.teleport(cp.x + r.lane, cp.y);
						fx.popup(Lang.t("parkour.fell"), cp.x, cp.y - 34, 0xFFFF6B6B);
						r.wait = jumpBase * 1.2f;
					} else {
						r.seg++;
						Seg s = course.get(r.seg);
						if (s.checkpoint) r.checkpoint = r.seg;
						if (s.kind == Kind.SLIME) fx.dust(a.x, a.y, 4, 0xFF7CF29A);
						if (r.seg == course.size() - 1) finish(a, r);
						else r.wait = jumpBase * rnd(0.3f, 0.7f);
					}
				}
				continue;
			}
			r.wait -= dt * hurry;
			if (r.wait <= 0 && r.seg < course.size() - 1) {
				Seg from = course.get(r.seg), to = course.get(r.seg + 1);
				r.fromX = from.x; r.fromY = from.y; r.toX = to.x; r.toY = to.y;
				r.failing = random.nextFloat() < failChance(to.kind);
				r.jumpT = 0;
			}
		}
		if (!finishOrder.isEmpty() && (finishOrder.size() == actors.size() || raceTime - runners.get(finishOrder.get(0)).finishedAt > 8f)) {
			over = true;
			for (Actor a : actors) a.alive = a == finishOrder.get(0);
		}
	}

	private void finish(Actor a, Runner r) {
		r.finishedAt = raceTime;
		finishOrder.add(a);
		a.celebrate();
		String time = String.format("%.2fs", raceTime);
		float pb = ConfigManager.get().personalBests.getOrDefault("parkour:" + a.name.toLowerCase(), Float.MAX_VALUE);
		if (raceTime < pb) {
			ConfigManager.get().personalBests.put("parkour:" + a.name.toLowerCase(), raceTime);
			fx.popup(Lang.t("parkour.pb", time), a.x, a.y - 44, 0xFFFFD54A);
		} else {
			fx.popup(time, a.x, a.y - 44, 0xFFFFFFFF);
		}
		if (finishOrder.size() == 1) {
			banner(Lang.t("race.finish"), a.name + "  " + time, 0xFFFFD54A);
			fx.confetti(a.x, a.y - 20, 60);
			cue(Cue.WIN);
		}
	}

	@Override
	protected boolean done() { return over; }

	@Override
	protected boolean showAliveCounter() { return false; }

	@Override
	public List<String> ranking() {
		List<Actor> l = new ArrayList<>(actors);
		l.sort((x, y) -> {
			Runner a = runners.get(x), b = runners.get(y);
			if (a.finishedAt >= 0 && b.finishedAt >= 0) return Float.compare(a.finishedAt, b.finishedAt);
			if (a.finishedAt >= 0) return -1;
			if (b.finishedAt >= 0) return 1;
			return Integer.compare(b.seg, a.seg);
		});
		List<String> r = new ArrayList<>();
		for (Actor a : l) r.add(a.name);
		return r;
	}

	@Override
	protected void onTimeAdded(float seconds) {
		int best = 0;
		for (Runner r : runners.values()) best = Math.max(best, r.seg);
		planFrom = Math.max(3.5f, time);
		planStart = best / (float) Math.max(1, course.size() - 1);
		slow *= Math.max(1f, (duration - 4f - planFrom) / Math.max(5f, duration - seconds - 4f - planFrom));
	}

	private float planFrom = 3.5f, planStart, slow = 1f;

	@Override
	public void forceFinish() {
		List<String> rank = ranking();
		Actor lead = null;
		for (Actor a : actors) if (a.name.equals(rank.get(0))) lead = a;
		if (finishOrder.isEmpty() && lead != null) {
			runners.get(lead).finishedAt = raceTime;
			finishOrder.add(lead);
		}
		over = true;
		for (Actor a : actors) a.alive = a == finishOrder.get(0);
	}

	@Override
	public void renderWorld(Canvas c) {
		c.rect(0, 0, Canvas.W, Canvas.H, 0xFF87C5EA);
		for (int i = 0; i < 5; i++) c.rect(40 + i * 95, 80 + (i % 2) * 14, 50, 10, 0x60FFFFFF);
		c.rect(0, 245, Canvas.W, 25, 0xFF0B0B12);
		for (int i = 0; i < course.size(); i++) {
			Seg s = course.get(i);
			String tex = switch (s.kind) {
				case BLOCK -> "stone_bricks";
				case GAP -> "quartz_block_side";
				case LADDER -> "oak_planks";
				case SLIME -> "slime_block";
				case NEO -> "iron_bars";
			};
			float w = s.kind == Kind.NEO ? 4 : 12;
			c.block(tex, s.x - w / 2, s.y, w, 10, 0xFFFFFFFF);
			if (s.kind == Kind.LADDER) c.block("ladder", s.x + 6, s.y - 20, 8, 20, 0xFFFFFFFF);
			if (s.checkpoint && i > 0) {
				c.rect(s.x - 1, s.y - 18, 2, 18, 0xFFDDDDDD);
				c.rect(s.x + 1, s.y - 18, 8, 5, 0xFF5CE08A);
			}
			if (i == course.size() - 1) {
				for (int k = 0; k < 4; k++) c.rect(s.x - 8 + k * 4, s.y - 28, 4, 4, k % 2 == 0 ? 0xFFFFFFFF : 0xFF111111);
				c.rect(s.x - 9, s.y - 28, 1, 28, 0xFFDDDDDD);
			}
		}
	}

	@Override
	protected void renderHud(Canvas c) {
		super.renderHud(c);
		String t = String.format("%d:%04.1f", (int) (raceTime / 60), raceTime % 60);
		c.rect(6, 6, c.textWidth(t) + 10, 13, 0xA0000000);
		c.text(t, 11, 9, 0xFFFFFFFF, 1f, false, false);
		List<String> rank = ranking();
		int rows = Math.min(6, rank.size());
		c.rect(Canvas.W - 112, 24, 106, rows * 10 + 14, 0xA0000000);
		c.text(Lang.t("race.positions"), Canvas.W - 108, 27, 0xFF5CE08A, 0.75f, false, false);
		for (int i = 0; i < rows; i++) {
			String name = rank.get(i);
			Runner r = null;
			for (Actor a : actors) if (a.name.equals(name)) r = runners.get(a);
			String right = r != null && r.finishedAt >= 0 ? "✔" : r == null ? "" : (r.seg * 100 / (course.size() - 1)) + "%";
			c.text((i + 1) + ". " + name, Canvas.W - 108, 37 + i * 10, i == 0 ? 0xFFFFD54A : 0xFFFFFFFF, 0.7f, false, false);
			c.text(right, Canvas.W - 22, 37 + i * 10, 0xFFB0B0B0, 0.7f, false, false);
		}
	}
}
