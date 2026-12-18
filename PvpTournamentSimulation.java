package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Knock-out PvP tournament: random bracket, up to four 1v1 matches at the same time, health bars,
 * byes for odd counts. Losers are eliminated, winners advance until one champion remains.
 */
public class PvpTournamentSimulation extends Simulation {
	private static final float[][] RINGS4 = {{130, 125}, {350, 125}, {130, 220}, {350, 220}};

	private static final class Match {
		Actor a, b;
		int hpA, hpB;
		float next = 1.2f;
		int ring;
		boolean aTurn;
		float lunge;          // >0 while the attacker lunges
		boolean over;
		float overFor;
	}

	private final List<Actor[]> pending = new ArrayList<>();
	private final List<Match> active = new ArrayList<>();
	private final Map<Actor, Match> matchOf = new HashMap<>();
	private final List<Actor> advanced = new ArrayList<>();
	private int round = 0;
	private int totalRounds;
	private float pause = 2f;
	private float swingInterval = 0.8f;
	private int matchHp = 10;

	public PvpTournamentSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		totalRounds = (int) Math.ceil(Math.log(Math.max(2, actors.size())) / Math.log(2));
		lineUp();
		banner(Lang.t("game.pvp"), Lang.t("pvp.bracket", actors.size()), 0xFFFF6B5E);
	}

	private void lineUp() {
		List<Actor> idle = new ArrayList<>();
		for (Actor a : alive()) if (!matchOf.containsKey(a)) idle.add(a);
		int n = idle.size();
		for (int i = 0; i < n; i++) {
			float x = 20 + (Canvas.W - 40) * (n == 1 ? 0.5f : i / (float) (n - 1));
			idle.get(i).moveTo(x, 62 + (i % 2) * 6, 70f * pace());
		}
	}

	private void startRound() {
		round++;
		advanced.clear();
		List<Actor> alive = alive();
		Collections.shuffle(alive, random);
		pending.clear();
		for (int i = 0; i + 1 < alive.size(); i += 2) pending.add(new Actor[]{alive.get(i), alive.get(i + 1)});
		if (alive.size() % 2 == 1) {
			Actor bye = alive.get(alive.size() - 1);
			advanced.add(bye);
			fx.popup(Lang.t("pvp.bye"), bye.x, bye.y - 40, 0xFF9FE6FF);
		}
		boolean isFinal = alive.size() == 2;
		banner(isFinal ? Lang.t("pvp.final") : Lang.t("sim.round", round), Lang.t("pvp.matches", pending.size()), isFinal ? 0xFFFFD54A : 0xFFFF9F43);
		cue(Cue.GO);
		// timing: spread the remaining time over the remaining matches
		int remainingMatches = Math.max(1, aliveCount() - 1);
		int batches = 0;
		for (int r = aliveCount(); r > 1; r = (r + 1) / 2) batches += (int) Math.ceil((r / 2) / 4.0);
		float perBatch = Math.max(3f, Math.min(90f, (timeLeft() - 2f) / Math.max(1, batches)));
		float expectedSwings = settings.pvpHealth / 2f * 2f / 0.7f;
		swingInterval = Math.max(0.25f, Math.min(1.4f, perBatch / Math.max(4f, expectedSwings)));
		// long games: tougher fighters (more hearts) instead of slow motion
		matchHp = Math.max(settings.pvpHealth, Math.min(400, Math.round(settings.pvpHealth * perBatch / Math.max(1f, expectedSwings * swingInterval))));
		if (remainingMatches <= 0) swingInterval = 0.5f;
	}

	private void fillRings() {
		while (active.size() < (pending.size() + active.size() == 1 ? 1 : 4) && !pending.isEmpty()) {
			Actor[] p = pending.remove(0);
			Match m = new Match();
			m.a = p[0];
			m.b = p[1];
			m.hpA = m.hpB = matchHp;
			m.aTurn = random.nextBoolean();
			m.ring = freeRing();
			active.add(m);
			matchOf.put(m.a, m);
			matchOf.put(m.b, m);
			float[] c = ringCenter(m);
			m.a.moveTo(c[0] - 22, c[1], 90f * pace());
			m.b.moveTo(c[0] + 22, c[1], 90f * pace());
		}
		lineUp();
	}

	private int freeRing() {
		for (int r = 0; r < 4; r++) {
			boolean used = false;
			for (Match m : active) if (m.ring == r) used = true;
			if (!used) return r;
		}
		return 0;
	}

	private float[] ringCenter(Match m) {
		if (active.size() <= 1 && pending.isEmpty() && aliveCount() == 2) return new float[]{Canvas.W / 2f, 170};
		return RINGS4[m.ring];
	}

	@Override
	protected void step(float dt) {
		if (pause > 0) {
			pause -= dt;
			if (pause <= 0) {
				if (pending.isEmpty() && active.isEmpty()) startRound();
				fillRings();
			}
			return;
		}
		for (int i = active.size() - 1; i >= 0; i--) {
			Match m = active.get(i);
			if (m.over) {
				m.overFor += dt;
				if (m.overFor > 1.2f) {
					active.remove(i);
					matchOf.remove(m.a);
					matchOf.remove(m.b);
					fillRings();
				}
				continue;
			}
			if (!m.a.arrived() || !m.b.arrived()) continue;
			m.next -= dt;
			Actor att = m.aTurn ? m.a : m.b, def = m.aTurn ? m.b : m.a;
			att.facingLeft = att.x > def.x;
			def.facingLeft = def.x > att.x;
			if (m.next <= 0) {
				m.next = swingInterval * (0.8f + random.nextFloat() * 0.4f);
				att.jump();
				if (random.nextFloat() < 0.7f) {
					int dmg = 1 + random.nextInt(3);
					if (m.aTurn) m.hpB -= dmg; else m.hpA -= dmg;
					fx.burst(def.x, def.y - 14, 6, 0xFFFF5555);
					fx.popup("-" + dmg + "❤", def.x, def.y - 36, 0xFFFF6B6B);
					cue(Cue.TICK);
				} else {
					fx.popup(Lang.t("pvp.miss"), def.x, def.y - 36, 0xFFDDDDDD);
				}
				m.aTurn = !m.aTurn;
				if ((m.hpA <= 0 || m.hpB <= 0) && !canLose()) {
					// golden apple: the duel goes on so the tournament fills the game clock
					Actor l = m.hpA <= 0 ? m.a : m.b;
					if (m.hpA <= 0) m.hpA = Math.max(2, matchHp / 3); else m.hpB = Math.max(2, matchHp / 3);
					fx.popup(Lang.t("pvp.apple"), l.x, l.y - 46, 0xFFFFD54A);
				}
				if (m.hpA <= 0 || m.hpB <= 0) {
					Actor loser = m.hpA <= 0 ? m.a : m.b, winner = loser == m.a ? m.b : m.a;
					eliminate(loser, (loser.x - winner.x) * 3f);
					winner.jump();
					fx.popup(Lang.t("pvp.wins", winner.name), winner.x, winner.y - 48, 0xFFFFD54A);
					advanced.add(winner);
					m.over = true;
					cue(Cue.ELIMINATE);
				}
			}
		}
		if (active.isEmpty() && pending.isEmpty() && aliveCount() > 1) {
			pause = 2f;
			lineUp();
		}
	}

	@Override
	protected void drawInFront(Canvas c, Actor a) {
		Match m = matchOf.get(a);
		if (m == null || !a.alive) return;
		int hp = a == m.a ? m.hpA : m.hpB;
		int max = matchHp;
		float w = 26 * a.scale, y = a.y - baseCharacterHeight * a.scale - 18 * a.scale;
		c.rect(a.x - w / 2, y, w, 3, 0xA0000000);
		c.rect(a.x - w / 2, y, w * Math.max(0, hp) / (float) max, 3, hp > max / 3 ? 0xFF5CE08A : 0xFFFF5555);
	}

	@Override
	public void renderWorld(Canvas c) {
		c.tile("stone_bricks", 0, 0, Canvas.W, Canvas.H, 24, 0xFF8A8A8A);
		c.rect(0, 0, Canvas.W, 80, 0x50000000);
		c.tile("dark_oak_planks", 0, 74, Canvas.W, 6, 6, 0xFFFFFFFF);
		boolean single = aliveCount() == 2 && pending.isEmpty() && active.size() <= 1;
		if (single) drawRing(c, Canvas.W / 2f, 170, 90, true);
		else for (float[] r : RINGS4) drawRing(c, r[0], r[1], 70, false);
		// bracket progress
		String info = Lang.t("pvp.progress", Math.max(1, round), Math.max(1, totalRounds));
		c.rect(Canvas.W / 2f - c.textWidth(info) / 2f - 5, Canvas.H - 16, c.textWidth(info) + 10, 12, 0xA0000000);
		c.text(info, Canvas.W / 2f, Canvas.H - 14, 0xFFFFFFFF, 1f, true, false);
	}

	private void drawRing(Canvas c, float cx, float cy, float w, boolean big) {
		float h = w * 0.42f;
		c.tile("sand", cx - w / 2, cy - h / 2, w, h, 16, 0xFFE8D9A8);
		c.frame(cx - w / 2, cy - h / 2, w, h, 2, big ? 0xFFFFD54A : 0xFF8B5A2B);
		c.rect(cx - w / 2 - 2, cy - h / 2 - 8, 3, 10, 0xFF6B4423);
		c.rect(cx + w / 2 - 1, cy - h / 2 - 8, 3, 10, 0xFF6B4423);
	}
}
