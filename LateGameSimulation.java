package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Late Game: free-for-all PvP in an obsidian arena with late-game gear (diamond / netherite armour,
 * one totem each). Fighters pick the nearest enemy, close in and trade hits; armour reduces damage,
 * a totem saves you once. Last one alive wins.
 */
public class LateGameSimulation extends Simulation {
	private static final float CX = Canvas.W / 2f, CY = 168f, RX = 200f, RY = 84f;

	private static final class Kit {
		float hp = 20;
		float armor;          // 0..1 damage reduction
		boolean netherite;
		boolean totem = true;
		float cooldown;
		Actor target;
	}

	private final Map<Actor, Kit> kits = new HashMap<>();
	private float countdown = 3.5f;
	private int lastCount = -1;

	public LateGameSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		for (int i = 0; i < actors.size(); i++) {
			Actor a = actors.get(i);
			double ang = i * Math.PI * 2 / actors.size();
			a.teleport(CX + (float) Math.cos(ang) * RX * 0.8f, CY + (float) Math.sin(ang) * RY * 0.8f);
			Kit k = new Kit();
			k.netherite = random.nextFloat() < 0.4f;
			k.armor = k.netherite ? 0.68f : 0.6f;
			k.cooldown = rnd(0.2f, 0.8f);
			kits.put(a, k);
		}
		banner(Lang.t("game.lategame"), Lang.t("late.kit"), 0xFFAE86FF);
	}

	/**
	 * Damage multiplier: keeps the number of knocked-out players on schedule so the fight fills the
	 * configured game length (slower when ahead, faster when behind, all-out when time is up).
	 */
	private float intensity() {
		float p = Math.min(1f, time / Math.max(10f, duration));
		int n = actors.size();
		int out = n - aliveCount();
		float expected = (n - 1) * (float) Math.pow(p, 1.1);
		float ctrl = out > expected + 1 ? 0.3f : out < expected - 1 ? 1.6f : 1f;
		return (0.6f + 1.2f * p) * ctrl * (timeLeft() <= 0 ? 4f : 1f);
	}

	@Override
	protected void step(float dt) {
		if (countdown > 0) {
			countdown -= dt;
			int sec = (int) Math.ceil(countdown);
			if (sec != lastCount) {
				lastCount = sec;
				if (sec > 0) { banner(String.valueOf(sec), Lang.t("game.lategame"), 0xFFAE86FF); cue(Cue.TICK); }
				else { banner(Lang.t("late.fight"), "", 0xFFFF5555); cue(Cue.GO); }
			}
			return;
		}
		List<Actor> alive = alive();
		for (Actor a : alive) {
			Kit k = kits.get(a);
			if (k.target == null || !k.target.alive || random.nextFloat() < dt * 0.15f) k.target = nearest(a, alive);
			if (k.target == null) continue;
			Actor t = k.target;
			float d = (float) Math.hypot(t.x - a.x, (t.y - a.y) * 1.6f);
			if (d > 16) {
				a.moveTo(t.x + (a.x < t.x ? -12 : 12), t.y + rnd(-3, 3), 75f * pace());
			} else {
				a.facingLeft = t.x < a.x;
				k.cooldown -= dt;
				if (k.cooldown <= 0) {
					k.cooldown = rnd(0.55f, 0.9f);
					a.jump();
					if (random.nextFloat() < 0.75f) {
						boolean crit = random.nextFloat() < 0.3f;
						float dmg = (crit ? 12f : 8f) * (1f - kits.get(t).armor) * intensity();
						hit(a, t, dmg, crit);
					}
				}
			}
		}
	}

	private void hit(Actor attacker, Actor victim, float dmg, boolean crit) {
		Kit k = kits.get(victim);
		k.hp -= dmg;
		fx.burst(victim.x, victim.y - 14, crit ? 10 : 5, crit ? 0xFFFFE27A : 0xFFFF5555);
		fx.popup((crit ? "✦" : "") + String.format("-%.1f❤", dmg / 2f), victim.x, victim.y - 36, crit ? 0xFFFFE27A : 0xFFFF6B6B);
		// knockback
		victim.moveTo(victim.x + (victim.x - attacker.x) * 0.6f, victim.y, 120f);
		if (k.hp <= 0) {
			if (k.totem || !canLose()) {
				k.totem = false;
				k.hp = 6;
				fx.popup(Lang.t("late.totem"), victim.x, victim.y - 48, 0xFFFFD54A);
				fx.confetti(victim.x, victim.y - 20, 18);
				cue(Cue.FOUND);
			} else {
				eliminate(victim, (victim.x - attacker.x) * 3f);
				fx.popup(Lang.t("late.killed", attacker.name), victim.x, victim.y - 48, 0xFFFF6B6B);
				cue(Cue.ELIMINATE);
			}
		}
	}

	private Actor nearest(Actor from, List<Actor> alive) {
		Actor best = null;
		float bd = Float.MAX_VALUE;
		for (Actor o : alive) {
			if (o == from) continue;
			float d = (float) Math.hypot(o.x - from.x, o.y - from.y) + rnd(0, 30);
			if (d < bd) { bd = d; best = o; }
		}
		return best;
	}

	@Override
	protected void drawInFront(Canvas c, Actor a) {
		Kit k = kits.get(a);
		if (k == null || !a.alive) return;
		float s = a.scale, h = baseCharacterHeight * s;
		// armour tint over the body
		c.rect(a.x - 4 * s, a.y - h * 0.75f, 8 * s, h * 0.55f, k.netherite ? 0x50443A3B : 0x5055E6E6);
		// sword
		float dir = a.facingLeft ? -1 : 1;
		c.line(a.x + dir * 6 * s, a.y - h * 0.45f, a.x + dir * 13 * s, a.y - h * 0.75f, 1.6f, k.netherite ? 0xFF4A4142 : 0xFF6FE8E8);
		// health + armour bars
		float w = 26 * s, y = a.y - h - 16 * s;
		c.rect(a.x - w / 2, y, w, 3, 0xA0000000);
		c.rect(a.x - w / 2, y, w * Math.max(0, k.hp) / 20f, 3, k.hp > 8 ? 0xFFFF4A4A : 0xFFFF9F43);
		c.rect(a.x - w / 2, y + 3.5f, w * k.armor / 0.8f, 1.5f, k.netherite ? 0xFF8A7F80 : 0xFF6FE8E8);
		if (k.totem) c.rect(a.x + w / 2 + 1, y, 3, 4, 0xFFFFD54A);
	}

	@Override
	public void renderWorld(Canvas c) {
		c.rect(0, 0, Canvas.W, Canvas.H, 0xFF14081F);
		c.tile("end_stone", 0, 0, Canvas.W, 70, 20, 0xFF5A4A6A);
		for (float y = -RY; y < RY; y += 6) {
			float yy = y + 3;
			float half = RX * (float) Math.sqrt(Math.max(0, 1 - yy * yy / (RY * RY)));
			c.tile("obsidian", CX - half, CY + y, half * 2, 6, 16, 0xFFFFFFFF);
		}
		// lava ring and pillars with crystals
		for (int i = 0; i < 64; i++) {
			double a0 = i * Math.PI * 2 / 64, a1 = (i + 1) * Math.PI * 2 / 64;
			c.line(CX + (float) Math.cos(a0) * (RX + 4), CY + (float) Math.sin(a0) * (RY + 3), CX + (float) Math.cos(a1) * (RX + 4), CY + (float) Math.sin(a1) * (RY + 3), 3f, 0xFFFF7A1A);
		}
		float[][] pillars = {{60, 100}, {420, 100}, {60, 240}, {420, 240}};
		for (float[] p : pillars) {
			c.block("obsidian", p[0] - 6, p[1] - 30, 12, 30, 0xFFFFFFFF);
			float glow = 0.5f + 0.5f * (float) Math.sin(c.time() * 3 + p[0]);
			c.rect(p[0] - 5, p[1] - 42, 10, 10, ((int) (150 + 100 * glow) << 24) | 0xFF8AE8);
		}
	}
}
