package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** 50/50 Doors: everyone picks the top or bottom door; one of them is a trap. */
public class DoorSimulation extends Simulation {
	private enum Phase { INTRO, CHOOSE, RUN, REVEAL, RETURN }

	private static final float DOOR_X = 392;
	private static final float TOP_Y = 92, BOTTOM_Y = 202; // door centres
	private static final float DOOR_H = 62;

	private Phase phase = Phase.INTRO;
	private float phaseTime;
	private float roundTime = 10f;
	private int round = 0;
	private int trapDoor = -1;     // 0 = top, 1 = bottom, -1 = hidden
	private boolean revealed;
	private final Map<Actor, Integer> choice = new HashMap<>();
	private final List<Actor> victims = new ArrayList<>();
	private float pitOpen;         // 0..1 animation of the trap floor
	private int lastCount = -1;

	public DoorSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		lineUp(true);
		banner(Lang.t("game.doors"), Lang.t("sim.getReady"), 0xFF7CF29A);
	}

	private void lineUp(boolean instant) {
		List<Actor> alive = alive();
		int n = alive.size();
		int cols = Math.max(1, (int) Math.ceil(Math.sqrt(n * 0.55)));
		int rows = (int) Math.ceil(n / (double) cols);
		float x0 = 40, x1 = 160, y0 = 86, y1 = 236;
		for (int i = 0; i < n; i++) {
			int c = i % cols, r = i / cols;
			float x = cols == 1 ? (x0 + x1) / 2 : x0 + (x1 - x0) * c / (cols - 1f);
			float y = rows == 1 ? (y0 + y1) / 2 : y0 + (y1 - y0) * r / (rows - 1f);
			x += (r % 2) * 6;
			Actor a = alive.get(i);
			if (instant) a.teleport(x, y);
			else a.moveTo(x, y, 70f * pace());
		}
	}

	private void setPhase(Phase p) {
		phase = p;
		phaseTime = 0;
	}

	@Override
	protected void step(float dt) {
		phaseTime += dt;
		pitOpen = revealed ? Math.min(1f, pitOpen + dt * 3f) : Math.max(0f, pitOpen - dt * 2f);
		float choose = Math.max(1.5f, Math.min(4f, roundTime * 0.28f));
		float run = Math.max(1.4f, Math.min(4f, roundTime * 0.25f));
		float reveal = Math.max(1.4f, Math.min(4f, roundTime * 0.22f));
		float back = Math.max(1.2f, Math.min(4f, roundTime * 0.2f));

		switch (phase) {
			case INTRO -> {
				if (phaseTime > 2.2f) startRound();
			}
			case CHOOSE -> {
				int sec = (int) Math.ceil(choose - phaseTime);
				if (sec != lastCount && sec > 0) {
					lastCount = sec;
					banner(Lang.t("sim.chooseDoor"), Lang.t("sim.round", round) + "  ·  " + sec, 0xFFFFE27A);
					cue(Cue.TICK);
				}
				if (phaseTime > choose) {
					assignChoices();
					runToDoors(run);
					cue(Cue.GO);
					setPhase(Phase.RUN);
				}
			}
			case RUN -> {
				if (phaseTime > run) {
					revealed = true;
					boolean everyoneSafe = victims.isEmpty();
					banner(everyoneSafe ? Lang.t("sim.everyoneSafe") : Lang.t(trapDoor == 0 ? "sim.trapLeft" : "sim.trapRight"),
							everyoneSafe ? "" : eliminatedText(victims.size()), everyoneSafe ? 0xFF7CF29A : 0xFFFF6B5E);
					setPhase(Phase.REVEAL);
				}
			}
			case REVEAL -> {
				if (phaseTime > 0.35f && !victims.isEmpty()) {
					for (Actor v : victims) {
						eliminate(v, 25f);
						fx.dust(v.x, v.y, 6, 0xFF3A2A1A);
					}
					cue(victims.size() > 3 ? Cue.BIG_ELIMINATE : Cue.ELIMINATE);
					victims.clear();
				}
				if (phaseTime > reveal) {
					revealed = false;
					for (Actor a : alive()) a.jump();
					lineUp(false);
					setPhase(Phase.RETURN);
				}
			}
			case RETURN -> {
				if (phaseTime > back) startRound();
			}
		}
	}

	private void startRound() {
		round++;
		trapDoor = -1;
		choice.clear();
		victims.clear();
		roundTime = waveInterval(6f, 24f);
		lastCount = -1;
		setPhase(Phase.CHOOSE);
	}

	private void assignChoices() {
		List<Actor> alive = alive();
		trapDoor = random.nextInt(2);
		double p = settings.doorsTrapPercent > 0 ? settings.doorsTrapPercent / 100.0 : switch (settings.elimination) {
			case GENTLE -> 0.35;
			case NORMAL -> 0.5;
			case BRUTAL -> 0.65;
		};
		boolean finalShowdown = timeLeft() <= roundTime * 0.6f;
		List<Actor> trapped = new ArrayList<>();
		if (finalShowdown) {
			Actor survivor = alive.get(random.nextInt(alive.size()));
			for (Actor a : alive) if (a != survivor) trapped.add(a);
			banner(Lang.t("sim.final"), "", 0xFFFF9F43);
		} else {
			for (Actor a : alive) if (random.nextDouble() < p) trapped.add(a);
			// central schedule: never more players out than the game clock allows
			java.util.Collections.shuffle(trapped, random);
			int max = maxLossesNow();
			while (trapped.size() > max) trapped.remove(trapped.size() - 1);
			if (trapped.size() == alive.size()) {
				// everyone chose the same door -> that door becomes the safe one
				trapDoor = 1 - trapDoor;
				trapped.clear();
			}
		}
		for (Actor a : alive) choice.put(a, trapped.contains(a) ? trapDoor : 1 - trapDoor);
		if (trapped.isEmpty() && !finalShowdown && random.nextBoolean()) {
			// all safe: send everyone to the other door to keep it readable
			for (Actor a : alive) choice.put(a, 1 - trapDoor);
		}
		victims.clear();
		victims.addAll(trapped);
	}

	private void runToDoors(float runTime) {
		Map<Integer, Integer> counter = new HashMap<>();
		Map<Integer, Integer> total = new HashMap<>();
		for (int d : choice.values()) total.merge(d, 1, Integer::sum);
		for (Map.Entry<Actor, Integer> e : choice.entrySet()) {
			int door = e.getValue();
			int idx = counter.merge(door, 1, Integer::sum) - 1;
			int count = total.get(door);
			int perRow = Math.max(1, (int) Math.ceil(count / 3.0));
			int row = idx / perRow, col = idx % perRow;
			float cy = door == 0 ? TOP_Y : BOTTOM_Y;
			float x = DOOR_X - 30 - row * 16 - (perRow > 1 ? 0 : 0);
			float y = cy - 18 + (perRow == 1 ? 18 : col * 36f / (perRow - 1));
			Actor a = e.getKey();
			float dist = (float) Math.hypot(x - a.x, y - a.y);
			a.moveTo(x, y, Math.max(60f, dist / Math.max(0.6f, runTime * 0.85f)));
		}
	}

	@Override
	public void renderWorld(Canvas c) {
		// floor
		c.tile("grass_block_top", 0, 0, Canvas.W, Canvas.H, 24, 0xFF79C05A);
		c.tile("oak_planks", 24, 70, 150, 180, 24, 0xFFFFFFFF);
		c.frame(24, 70, 150, 180, 2, 0x50000000);
		// gravel path to each door
		c.tile("gravel", 174, TOP_Y - 18, 190, 36, 18, 0xFFFFFFFF);
		c.tile("gravel", 174, BOTTOM_Y - 18, 190, 36, 18, 0xFFFFFFFF);
		// wall
		c.tile("stone_bricks", 370, 0, 110, Canvas.H, 20, 0xFFFFFFFF);
		c.rect(368, 0, 2, Canvas.H, 0x60000000);
		drawDoor(c, 0, TOP_Y);
		drawDoor(c, 1, BOTTOM_Y);
		// labels
		c.text("?", DOOR_X + 40, TOP_Y - 6, 0xFFFFFFFF, 2f, true, true);
		c.text("?", DOOR_X + 40, BOTTOM_Y - 6, 0xFFFFFFFF, 2f, true, true);
	}

	private void drawDoor(Canvas c, int door, float cy) {
		boolean isTrap = revealed && door == trapDoor;
		boolean isSafe = revealed && trapDoor >= 0 && door != trapDoor;
		float top = cy - DOOR_H / 2;
		// pit in front of the trap door
		if (isTrap || (pitOpen > 0 && door == trapDoor)) {
			float w = 60 * pitOpen;
			c.rect(DOOR_X - 8 - w, cy - 24, w, 48, 0xFF0B0B12);
			c.frame(DOOR_X - 8 - w, cy - 24, w, 48, 2, 0xFF5A1010);
			c.rect(DOOR_X - 8 - w, cy - 24, w, 48, ((int) (40 + 30 * Math.sin(c.time() * 8)) << 24) | 0xFF3010);
		}
		int glow = isTrap ? 0xFFFF4A3A : isSafe ? 0xFF5CE08A : 0xFFE9D9A6;
		float pulse = revealed ? 3f + (float) Math.sin(c.time() * 10) : 2f;
		c.rect(DOOR_X - 4 - pulse, top - pulse, 30 + pulse * 2, DOOR_H + pulse * 2, (0x70 << 24) | (glow & 0xFFFFFF));
		c.block("oak_door_top", DOOR_X - 4, top, 30, DOOR_H / 2, 0xFFFFFFFF);
		c.block("oak_door_bottom", DOOR_X - 4, top + DOOR_H / 2, 30, DOOR_H / 2, 0xFFFFFFFF);
		if (revealed && trapDoor >= 0) {
			String mark = isTrap ? "X" : "✔";
			c.text(mark, DOOR_X + 11, top - 14, glow, 1.5f, true, true);
		}
	}
}
