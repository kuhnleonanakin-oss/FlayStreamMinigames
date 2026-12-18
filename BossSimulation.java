package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Kill the Boss: everyone shoots arrows at a big boss. Damage numbers and a boss bar show the
 * progress; the player who lands the FINAL hit wins (not the one with the most damage).
 */
public class BossSimulation extends Simulation {
	private float bossMax, bossHp;
	private float bossX = Canvas.W / 2f, bossDir = 1;
	private float hurt;
	private final Map<Actor, Float> cooldown = new HashMap<>();
	private final Map<Actor, Float> damage = new HashMap<>();
	private final List<float[]> arrows = new ArrayList<>(); // x, y, tx, ty, dmg, shooterIndex, hit(1/0)
	private float countdown = 3.5f;
	private int lastCount = -1;
	private Actor killer;
	private boolean over;

	public BossSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		int n = actors.size();
		for (int i = 0; i < n; i++) {
			Actor a = actors.get(i);
			a.teleport(30 + (Canvas.W - 60) * (n == 1 ? 0.5f : i / (float) (n - 1)), 240 - (i % 2) * 10);
			cooldown.put(a, rnd(0.3f, 1.5f));
			damage.put(a, 0f);
		}
		// HP sized so the boss falls close to the configured duration
		float shotsPerSec = n / 1.1f * 0.65f;
		bossMax = bossHp = Math.max(40f, shotsPerSec * 4.2f * Math.max(10f, duration - 8f));
		banner(Lang.t("game.boss"), Lang.t("boss.lastHit"), 0xFFAE86FF);
	}

	@Override
	protected void step(float dt) {
		if (over) return;
		if (countdown > 0) {
			countdown -= dt;
			int sec = (int) Math.ceil(countdown);
			if (sec != lastCount) {
				lastCount = sec;
				if (sec > 0) { banner(String.valueOf(sec), Lang.t("boss.lastHit"), 0xFFAE86FF); cue(Cue.TICK); }
				else { banner(Lang.t("boss.shoot"), "", 0xFFFF5555); cue(Cue.GO); }
			}
			return;
		}
		hurt = Math.max(0, hurt - dt * 4);
		bossX += bossDir * 40 * dt;
		if (bossX > Canvas.W - 90 || bossX < 90) bossDir = -bossDir;
		// central pace: the boss' health follows the game clock (shield when ahead, weak when behind)
		float plan = planHp * (1f - Math.min(1f, Math.max(0f, (time - planFrom) / Math.max(2.5f, duration - 2.5f - planFrom))));
		float frac = bossHp / bossMax;
		float ctrl = frac < plan - 0.03f ? 0.2f : frac > plan + 0.03f ? 1.8f : 1f;
		float boost = 1f;
		for (int i = 0; i < actors.size(); i++) {
			Actor a = actors.get(i);
			float cd = cooldown.get(a) - dt * boost;
			if (cd <= 0) {
				cd = rnd(0.8f, 1.4f);
				a.jump();
				a.facingLeft = bossX < a.x;
				boolean hit = random.nextFloat() < 0.65f;
				boolean crit = random.nextFloat() < 0.15f;
				float dmg = hit ? (crit ? rnd(7, 10) : rnd(2, 6)) * ctrl * power : 0;
				float tx = bossX + rnd(-26, 26), ty = 110 + rnd(-24, 20);
				if (!hit) tx += (random.nextBoolean() ? 1 : -1) * rnd(40, 70);
				arrows.add(new float[]{a.x, a.y - 20, tx, ty, dmg, i, hit ? 1 : 0, crit ? 1 : 0});
			}
			cooldown.put(a, cd);
		}
		for (int k = arrows.size() - 1; k >= 0; k--) {
			float[] ar = arrows.get(k);
			float dx = ar[2] - ar[0], dy = ar[3] - ar[1];
			float d = (float) Math.hypot(dx, dy);
			float step = 360 * dt;
			if (d <= step) {
				arrows.remove(k);
				if (ar[6] == 1 && !over) {
					Actor shooter = actors.get((int) ar[5]);
					bossHp -= ar[4];
					hurt = 1f;
					damage.merge(shooter, ar[4], Float::sum);
					fx.popup((ar[7] == 1 ? "✦" : "") + Math.round(ar[4]), ar[2], ar[3] - 10, ar[7] == 1 ? 0xFFFFE27A : 0xFFFFFFFF);
					fx.burst(ar[2], ar[3], 4, 0xFFFF5555);
					if (bossHp <= 0) {
						bossHp = 0;
						killer = shooter;
						over = true;
						fx.explosion(bossX, 110);
						fx.confetti(shooter.x, shooter.y - 20, 60);
						banner(Lang.t("boss.slain"), Lang.t("boss.finalHit", shooter.name), 0xFFFFD54A);
						cue(Cue.EXPLODE);
						for (Actor a : actors) a.alive = a == killer;
					}
				}
			} else {
				ar[0] += dx / d * step;
				ar[1] += dy / d * step;
			}
		}
	}

	@Override
	protected boolean done() { return over; }

	@Override
	protected boolean showAliveCounter() { return false; }

	@Override
	public List<String> ranking() {
		List<Actor> l = new ArrayList<>(actors);
		l.sort((a, b) -> {
			if (a == killer) return -1;
			if (b == killer) return 1;
			return Float.compare(damage.getOrDefault(b, 0f), damage.getOrDefault(a, 0f));
		});
		List<String> r = new ArrayList<>();
		for (Actor a : l) r.add(a.name);
		return r;
	}

	@Override
	protected void onTimeAdded(float seconds) {
		float from = Math.max(3.5f, time);
		// same arrows, weaker hits: the rest of the health has to last for the longer time
		power *= Math.max(1f, duration - seconds - 2.5f - from) / Math.max(1f, duration - 2.5f - from);
		planFrom = from;
		planHp = bossHp / bossMax;
	}

	private float power = 1f;
	private float planFrom = 3.5f, planHp = 1f;   // health plan: planHp at planFrom, 0 just before the end

	@Override
	public void forceFinish() {
		if (killer == null) {
			killer = actors.get(random.nextInt(actors.size()));
			bossHp = 0;
		}
		over = true;
		for (Actor a : actors) a.alive = a == killer;
	}

	@Override
	public void renderWorld(Canvas c) {
		c.rect(0, 0, Canvas.W, Canvas.H, 0xFF1A1024);
		c.tile("blackstone", 0, 210, Canvas.W, 60, 20, 0xFFFFFFFF);
		c.tile("soul_sand", 0, 205, Canvas.W, 6, 6, 0xFFFFFFFF);
		if (bossHp > 0 || !over) drawBoss(c);
		for (float[] ar : arrows) {
			float dx = ar[2] - ar[0], dy = ar[3] - ar[1];
			float d = (float) Math.max(1, Math.hypot(dx, dy));
			c.line(ar[0], ar[1], ar[0] + dx / d * 9, ar[1] + dy / d * 9, 1.2f, 0xFFE0C08A);
		}
	}

	private void drawBoss(Canvas c) {
		float bob = (float) Math.sin(c.time() * 2) * 4;
		int body = hurt > 0 ? 0xFFFF6B6B : 0xFF2A2A2E;
		float x = bossX, y = 110 + bob;
		c.rect(x - 8, y - 10, 16, 40, body);              // spine
		c.rect(x - 30, y - 6, 60, 6, body);               // shoulders
		for (int i = 0; i < 3; i++) c.rect(x - 16, y + 6 + i * 7, 32, 3, body); // ribs
		float[] heads = {-30, 0, 30};
		for (float hx : heads) {
			float s = hx == 0 ? 18 : 13;
			c.rect(x + hx - s / 2, y - 10 - s, s, s, hurt > 0 ? 0xFFFF8A8A : 0xFF1C1C1F);
			c.rect(x + hx - s / 4 - 1, y - 10 - s * 0.6f, 3, 3, 0xFFB0F0FF);
			c.rect(x + hx + s / 4 - 2, y - 10 - s * 0.6f, 3, 3, 0xFFB0F0FF);
		}
	}

	@Override
	protected void renderHud(Canvas c) {
		// boss bar
		float w = 260;
		c.rect(Canvas.W / 2f - w / 2 - 1, 61, w + 2, 7, 0xC0000000);
		c.rect(Canvas.W / 2f - w / 2, 62, w * bossHp / bossMax, 5, 0xFFB57BFF);
		c.text(Lang.t("boss.name") + "  " + Math.round(bossHp) + " / " + Math.round(bossMax), Canvas.W / 2f, 70, 0xFFE0D0FF, 0.75f, true, true);
		super.renderHud(c);
	}
}
