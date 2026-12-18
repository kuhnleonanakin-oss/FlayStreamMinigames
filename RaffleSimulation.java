package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Raffle: every player has one ticket on the board. Tickets are taken off one after another at
 * random until only the winning tickets are left. Entering is free and every ticket has the same
 * chance; there are no stakes and no slot-machine style reels.
 */
public class RaffleSimulation extends Simulation {
	private final List<Actor> board;      // fixed ticket order on the board
	private float next = -1f;
	private float lastRemoved = -10f;
	private Actor removed;
	private boolean over;

	public RaffleSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		board = new ArrayList<>(actors);
		for (Actor a : actors) a.teleport(-200, -200); // characters appear when the winners are known
		banner(Lang.t("game.raffle"), Lang.t("raffle.entries", actors.size()), 0xFFFFD54A);
	}

	private int winnersWanted() { return Math.max(1, Math.min(settings.winners, actors.size())); }

	@Override
	protected void step(float dt) {
		int toRemove = aliveCount() - winnersWanted();
		if (toRemove <= 0) {
			// fewer players than prizes: everybody wins, shown at the end of the game length
			if (timeLeft() <= 1.5f || lastRemoved > 0 && time - lastRemoved > 1.2f) reveal();
			return;
		}
		if (next < 0) next = timeToNext(toRemove);
		next -= dt;
		if (next > 0) return;
		List<Actor> alive = alive();
		float left = timeLeft() - 2.5f;
		// evenly spread; several tickets at once only when there are more tickets than time
		int batch = Math.max(1, (int) Math.ceil(toRemove / Math.max(1f, left / 0.25f)));
		for (int i = 0; i < Math.min(batch, toRemove); i++) {
			removed = alive.remove(random.nextInt(alive.size()));
			eliminateQuietly(removed);
		}
		lastRemoved = time;
		cue(toRemove - batch <= 3 ? Cue.FOUND : Cue.TICK);
		int rest = aliveCount() - winnersWanted();
		next = rest <= 0 ? 0 : timeToNext(rest);
	}

	@Override
	protected void onTimeAdded(float seconds) {
		int rest = aliveCount() - winnersWanted();
		if (rest > 0) next = timeToNext(rest);
	}

	/** Evenly spread so that the last ticket falls just before the end of the game length. */
	private float timeToNext(int rest) { return Math.max(0.2f, (timeLeft() - 2.5f) / rest); }

	private void reveal() {
		if (over) return;
		over = true;
		List<Actor> w = alive();
		for (int i = 0; i < w.size(); i++) w.get(i).teleport(Canvas.W / 2f + (i - (w.size() - 1) / 2f) * Math.min(60f, 400f / w.size()), 190);
	}

	@Override protected boolean done() { return over; }

	@Override
	public void forceFinish() {
		List<Actor> alive = alive();
		while (alive.size() > winnersWanted()) eliminateQuietly(alive.remove(random.nextInt(alive.size())));
		reveal();
		finish();
	}

	@Override
	public void renderWorld(Canvas c) {
		c.rect(0, 0, Canvas.W, Canvas.H, 0xFF0B0A1E);
		for (int i = 0; i < 12; i++) c.rect(0, i * 24, Canvas.W, 12, 0x06FFFFFF);
		if (over) return;
		int n = board.size();
		int cols = Math.max(1, Math.min(n, (int) Math.ceil(Math.sqrt(n * 1.1))));
		int rows = (n + cols - 1) / cols;
		float top = 70, w = 452f / cols, h = Math.min(34f, 176f / rows);
		for (int i = 0; i < n; i++) {
			Actor a = board.get(i);
			float x = 14 + (i % cols) * w, y = top + (i / cols) * h;
			float tw = w - 3, th = h - 3;
			boolean fresh = a == removed && time - lastRemoved < 0.6f;
			if (!a.alive && !fresh) {
				c.rect(x, y, tw, th, 0x18FFFFFF);
				continue;
			}
			c.rect(x, y, tw, th, fresh ? 0xFF8C3A3A : 0xFF6A35C8);
			c.rect(x + 1, y + 1, tw - 2, th - 2, fresh ? 0xFF5A2020 : 0xFF24164A);
			c.rect(x + 1, y + 1, Math.min(4, tw * 0.1f), th - 2, fresh ? 0xFFB04A4A : 0xFFFFD54A);   // ticket stub
			float s = Math.min(1f, Math.min((tw - 10) / Math.max(1, c.textWidth(a.name)), (th - 2) / 9f));
			if (s > 0.25f) c.text(a.name, x + tw / 2 + 2, y + (th - 8 * s) / 2, fresh ? 0xFFFFB0B0 : 0xFFFFFFFF, s, true, false);
		}
		c.text(Lang.t("raffle.left", aliveCount(), winnersWanted()), Canvas.W / 2f, 254, 0xFFB9B4E0, 1f, true, false);
	}
}
