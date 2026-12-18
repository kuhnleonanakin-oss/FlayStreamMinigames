package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Glass Bridge: two panes per step, one of them breaks. Players cross one after another; broken
 * panes stay visible for the next player. The first player to reach the other side wins.
 */
public class GlassBridgeSimulation extends Simulation {
	private static final float X0 = 70, STEP_W = 26, TOP_Y = 128, BOT_Y = 182;

	private final int steps;
	private final boolean[] safeTop;
	private final boolean[] revealed;
	private final List<Actor> queue = new ArrayList<>();
	private final List<Actor> crossed = new ArrayList<>();
	private Actor current;
	private int pos = -1;
	private float wait = 2f;
	private boolean over;

	public GlassBridgeSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		steps = Math.max(4, Math.min(13, actors.size() + 1));
		safeTop = new boolean[steps];
		revealed = new boolean[steps];
		for (int i = 0; i < steps; i++) safeTop[i] = random.nextBoolean();
		queue.addAll(actors);
		for (int i = 0; i < queue.size(); i++) queue.get(i).teleport(30 - (i % 3) * 8, 100 + (i * 13) % 110);
		banner(Lang.t("game.glass"), Lang.t("glass.steps", steps), 0xFF9FE6FF);
	}

	private float stepX(int i) { return X0 + i * STEP_W + STEP_W / 2f; }

	@Override
	protected void step(float dt) {
		if (over) return;
		wait -= dt;
		if (wait > 0) return;
		if (current == null || !current.alive) {
			if (queue.isEmpty()) {
				over = true;
				return;
			}
			current = queue.remove(0);
			pos = -1;
			current.moveTo(X0 - 10, (TOP_Y + BOT_Y) / 2f, 90f);
			wait = 0.9f;
			return;
		}
		// next jump; pace the whole bridge across the game time
		// central pace: the player on the bridge reaches the far side right at the end of the game clock
		if (pos == steps - 1 && timeLeft() > 2.5f) {
			wait = Math.min(1f, timeLeft() - 2.5f);   // hesitates on the last pane
			current.facingLeft = random.nextFloat() < 0.3f;
			return;
		}
		float stepTime = Math.max(0.35f, Math.min(120f, (timeLeft() - 3f) / Math.max(1, steps - pos)));
		wait = stepTime;
		pos++;
		if (pos >= steps) {
			crossed.add(current);
			current.moveTo(X0 + steps * STEP_W + 30 + crossed.size() * 10, (TOP_Y + BOT_Y) / 2f, 90f);
			current.jump();
			fx.confetti(current.x, current.y - 20, 30);
			banner(Lang.t("glass.crossed"), current.name, 0xFFFFD54A);
			cue(Cue.WIN);
			over = true; // first across wins
			for (Actor a : actors) if (a != current) a.alive = false;
			return;
		}
		boolean top = revealed[pos] ? safeTop[pos] : random.nextBoolean();
		current.moveTo(stepX(pos), top ? TOP_Y : BOT_Y, 120f);
		current.jump();
		if (top != safeTop[pos] && !canLose()) {
			// the glass cracks, but they jump over to the safe pane just in time
			revealed[pos] = true;
			fx.burst(stepX(pos), top ? TOP_Y : BOT_Y, 10, 0xFFBFEFFF);
			current.moveTo(stepX(pos), safeTop[pos] ? TOP_Y : BOT_Y, 140f);
			saved(current);
			cue(Cue.BREAK);
		} else if (top != safeTop[pos]) {
			revealed[pos] = true;
			fx.burst(stepX(pos), top ? TOP_Y : BOT_Y, 16, 0xFFBFEFFF);
			fx.popup(Lang.t("glass.crack"), stepX(pos), (top ? TOP_Y : BOT_Y) - 40, 0xFFFF6B6B);
			eliminate(current, 0);
			cue(Cue.BREAK);
			current = null;
			wait = 1.2f;
		} else {
			cue(Cue.TICK);
		}
	}

	@Override
	protected boolean done() { return over; }

	@Override
	public List<String> ranking() {
		List<String> r = new ArrayList<>();
		for (Actor a : crossed) if (!r.contains(a.name)) r.add(a.name);
		if (current != null && !r.contains(current.name)) r.add(current.name);
		for (Actor a : queue) if (!r.contains(a.name)) r.add(a.name);
		List<String> base = super.ranking();
		for (String n : base) if (!r.contains(n)) r.add(n);
		return r;
	}

	@Override
	public void forceFinish() {
		if (crossed.isEmpty()) {
			Actor best = current != null && current.alive ? current : (queue.isEmpty() ? alive().get(0) : queue.get(0));
			crossed.add(best);
		}
		over = true;
		for (Actor a : actors) a.alive = crossed.contains(a);
	}

	@Override
	public void renderWorld(Canvas c) {
		c.rect(0, 0, Canvas.W, Canvas.H, 0xFF0A0E1A);
		for (int i = 0; i < 6; i++) c.rect(0, 210 + i * 10, Canvas.W, 10, (0x30 + i * 0x18) << 24 | 0xFF4A10);
		c.tile("stone_bricks", 0, 90, X0 - 4, 120, 20, 0xFFFFFFFF);
		c.tile("stone_bricks", X0 + steps * STEP_W + 4, 90, Canvas.W - (X0 + steps * STEP_W + 4), 120, 20, 0xFFFFFFFF);
		for (int i = 0; i < steps; i++) {
			for (int row = 0; row < 2; row++) {
				boolean top = row == 0;
				float y = top ? TOP_Y : BOT_Y;
				boolean broken = revealed[i] && safeTop[i] != top;
				if (broken) continue;
				int tint = revealed[i] ? 0xFFB8FFC8 : 0xFFFFFFFF;
				c.block("glass", stepX(i) - 11, y - 6, 22, 12, tint);
			}
		}
	}
}
