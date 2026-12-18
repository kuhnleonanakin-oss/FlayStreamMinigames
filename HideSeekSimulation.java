package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Hide and Seek (infection rules): seekers hunt the hiders, every found hider becomes a seeker.
 * The last hider standing wins. With fewer than 5 players an NPC seeker is added instead.
 */
public class HideSeekSimulation extends Simulation {
	public static final String NPC_SEEKER = "#seeker";

	private enum Phase { INTRO, HIDE, SEEK }
	private enum Kind { TREE, BUSH, HAY, HOUSE, ROCK }

	private record Spot(float x, float y, Kind kind) {}
	private record Hunt(Actor seeker, Actor victim) {}

	private final List<Spot> spots = new ArrayList<>();
	private final Map<Actor, Spot> hideSpot = new HashMap<>();
	private final Set<Actor> seekers = new HashSet<>();
	private final List<Hunt> hunts = new ArrayList<>();
	private final Set<Actor> targeted = new HashSet<>();
	private Phase phase = Phase.INTRO;
	private float phaseTime;
	private float hideTime;
	private float nextWave;
	private int lastCount = -1;

	public HideSeekSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		float[][] layout = {
				{70, 90}, {150, 210}, {230, 80}, {330, 205}, {410, 95}, {95, 175}, {300, 120},
				{420, 220}, {190, 140}, {360, 160}, {60, 240}, {250, 240}
		};
		Kind[] kinds = Kind.values();
		for (int i = 0; i < layout.length; i++) spots.add(new Spot(layout[i][0], layout[i][1], kinds[i % kinds.length]));

		// The seeker is always the streamer's account (settings: fixed seeker, default play_flay_w).
		// If that name also joined, it is taken out of the hiders and does not compete for prizes.
		String seekerName = dev.flay.streamgames.config.ConfigManager.get().fixedSeeker;
		Actor seeker = null;
		for (Actor a : actors) if (a.name.equalsIgnoreCase(seekerName)) seeker = a;
		if (seeker != null) actors.remove(seeker);
		seeker = new Actor(seekerName, Canvas.W / 2f, Canvas.H / 2f);
		seeker.alive = false;          // not a hider, never ranked
		seeker.scale = characterAutoScale(actors.size()) * 1.1f;
		actors.add(seeker);
		makeSeeker(seeker);
		// everyone starts in the middle
		int i = 0;
		for (Actor a : actors) {
			double ang = i++ * 2.399;
			float r = 8 + 3.2f * (float) Math.sqrt(i) * 3;
			a.teleport(Canvas.W / 2f + (float) Math.cos(ang) * r, Canvas.H / 2f + 20 + (float) Math.sin(ang) * r * 0.6f);
		}
		hideTime = settings.hideSeconds > 0 ? settings.hideSeconds : Math.max(4f, Math.min(12f, duration * 0.12f));
		banner(Lang.t("game.hideseek"), Lang.t("sim.getReady"), 0xFF7CF29A);
	}

	private void makeSeeker(Actor a) {
		seekers.add(a);
		a.tint = 0xFFFF9C9C;
		a.outline = true;
		a.outlineColor = 0xFFFF4A4A;
		a.alpha = 1f;
		if (a.state == Actor.State.HIDDEN) a.setState(Actor.State.IDLE);
	}

	@Override
	protected void step(float dt) {
		phaseTime += dt;
		switch (phase) {
			case INTRO -> {
				if (phaseTime > 2f) {
					phase = Phase.HIDE;
					phaseTime = 0;
					for (Actor a : actors) {
						if (seekers.contains(a)) continue;
						Spot s = spots.get(random.nextInt(spots.size()));
						hideSpot.put(a, s);
						a.moveTo(s.x + rnd(-10, 10), s.y + rnd(-4, 6), rnd(80, 110) * pace());
					}
					for (Actor s : seekers) s.tint = 0xFF7A4A4A; // eyes closed
					cue(Cue.GO);
				}
			}
			case HIDE -> {
				int sec = (int) Math.ceil(hideTime - phaseTime);
				if (sec != lastCount && sec > 0) {
					lastCount = sec;
					banner(Lang.t("sim.hide", sec), "", 0xFF9FE6FF);
					cue(Cue.TICK);
				}
				for (Actor a : actors) {
					if (!seekers.contains(a) && a.alive && a.arrived() && a.state != Actor.State.HIDDEN) {
						a.setState(Actor.State.HIDDEN);
						a.alpha = 0.45f;
					}
				}
				if (phaseTime > hideTime) {
					phase = Phase.SEEK;
					phaseTime = 0;
					for (Actor s : seekers) s.tint = 0xFFFF9C9C;
					banner(Lang.t("sim.seek"), "", 0xFFFF6B5E);
					cue(Cue.GO);
					nextWave = 1.5f;
				}
			}
			case SEEK -> seek(dt);
		}
	}

	private void seek(float dt) {
		nextWave -= dt;
		if (nextWave <= 0 && hunts.isEmpty()) {
			int k = victimsForWave();
			List<Actor> candidates = new ArrayList<>();
			for (Actor a : alive()) if (!targeted.contains(a)) candidates.add(a);
			java.util.Collections.shuffle(candidates, random);
			k = Math.min(Math.min(k, 3), Math.min(candidates.size(), aliveCount() - 1));
			List<Actor> free = new ArrayList<>(seekers);
			for (int i = 0; i < k; i++) {
				Actor victim = candidates.get(i);
				Actor seeker = nearest(free, victim);
				if (seeker == null) seeker = nearest(new ArrayList<>(seekers), victim);
				free.remove(seeker);
				targeted.add(victim);
				hunts.add(new Hunt(seeker, victim));
			}
			if (!hunts.isEmpty()) hunts.get(0).seeker.moveTo(hunts.get(0).victim.x - 8, hunts.get(0).victim.y + 2, 95f * pace());
			nextWave = waveInterval(2.5f, 20f);
		}
		// resolve hunts one after another (one seeker walks from hiding spot to hiding spot)
		if (!hunts.isEmpty()) {
			Hunt h = hunts.get(0);
			float d = (float) Math.hypot(h.seeker.x - h.victim.x, h.seeker.y - h.victim.y);
			if (d < 14 || h.seeker.arrived()) {
				hunts.remove(0);
				if (!hunts.isEmpty()) {
					Hunt next = hunts.get(0);
					next.seeker.moveTo(next.victim.x - 8, next.victim.y + 2, 95f * pace());
				}
				Actor v = h.victim;
				if (v.alive) {
				v.alpha = 1f;
				v.setState(Actor.State.IDLE);
				fx.popup(Lang.t("sim.found"), v.x, v.y - 42, 0xFFFF6B5E);
				fx.burst(v.x, v.y - 12, 12, 0xFFFF6B5E);
				eliminate(v, (v.x - h.seeker.x) * 2f);
				cue(Cue.FOUND);
				}
			}
		}
		// idle seekers wander
		for (Actor s : seekers) {
			boolean hunting = false;
			for (Hunt h : hunts) if (h.seeker == s) { hunting = true; break; }
			if (!hunting && s.arrived() && random.nextFloat() < dt * 0.8f)
				s.moveTo(rnd(30, Canvas.W - 30), rnd(80, Canvas.H - 20), 55f * pace());
		}
		// a hider sometimes peeks and relocates
		if (random.nextFloat() < dt * 0.25f) {
			List<Actor> alive = alive();
			Actor a = alive.get(random.nextInt(alive.size()));
			if (!targeted.contains(a)) {
				Spot s = spots.get(random.nextInt(spots.size()));
				hideSpot.put(a, s);
				a.alpha = 1f;
				a.setState(Actor.State.IDLE);
				a.moveTo(s.x + rnd(-10, 10), s.y + rnd(-4, 6), 110f * pace());
			}
		}
		for (Actor a : alive()) {
			if (a.arrived() && a.state != Actor.State.HIDDEN) {
				a.setState(Actor.State.HIDDEN);
				a.alpha = 0.45f;
			}
		}
	}

	private Actor nearest(List<Actor> list, Actor to) {
		Actor best = null;
		float bd = Float.MAX_VALUE;
		for (Actor a : list) {
			float d = (float) Math.hypot(a.x - to.x, a.y - to.y);
			if (d < bd) { bd = d; best = a; }
		}
		return best;
	}

	@Override
	public void renderWorld(Canvas c) {
		c.tile("grass_block_top", 0, 0, Canvas.W, Canvas.H, 24, 0xFF6FB552);
		// path cross
		c.tile("dirt_path_top", 0, Canvas.H / 2f + 8, Canvas.W, 22, 22, 0xFFFFFFFF);
		c.tile("dirt_path_top", Canvas.W / 2f - 11, 0, 22, Canvas.H, 22, 0xFFFFFFFF);
		for (Spot s : spots) drawSpot(c, s);
		// legend
		int seekersN = seekers.size();
		String legend = Lang.t("sim.seekers") + ": " + seekersN + "   " + Lang.t("sim.hiders") + ": " + aliveCount();
		float w = c.textWidth(legend) + 10;
		c.rect(Canvas.W / 2f - w / 2, Canvas.H - 17, w, 13, 0xA0000000);
		c.text(legend, Canvas.W / 2f, Canvas.H - 14, 0xFFFFFFFF, 1f, true, false);
	}

	private void drawSpot(Canvas c, Spot s) {
		float x = s.x, y = s.y;
		switch (s.kind) {
			case TREE -> {
				c.block("oak_log", x - 5, y - 34, 10, 34, 0xFFFFFFFF);
				c.block("oak_leaves", x - 22, y - 62, 44, 32, 0xFF4E9A35);
				c.block("oak_leaves", x - 14, y - 74, 28, 14, 0xFF5BAA3E);
			}
			case BUSH -> {
				c.block("azalea_leaves", x - 20, y - 22, 40, 24, 0xFFFFFFFF);
				c.block("azalea_leaves", x - 12, y - 32, 24, 12, 0xFFFFFFFF);
			}
			case HAY -> {
				c.block("hay_block_side", x - 18, y - 18, 18, 18, 0xFFFFFFFF);
				c.block("hay_block_side", x, y - 18, 18, 18, 0xFFFFFFFF);
				c.block("hay_block_top", x - 9, y - 34, 18, 16, 0xFFFFFFFF);
			}
			case HOUSE -> {
				c.block("oak_planks", x - 24, y - 30, 48, 30, 0xFFFFFFFF);
				c.block("spruce_planks", x - 28, y - 44, 56, 14, 0xFFB08050);
				c.block("oak_door_bottom", x - 6, y - 18, 12, 18, 0xFFFFFFFF);
			}
			case ROCK -> {
				c.block("cobblestone", x - 20, y - 16, 22, 16, 0xFFFFFFFF);
				c.block("mossy_cobblestone", x, y - 22, 20, 22, 0xFFFFFFFF);
			}
		}
	}
}
