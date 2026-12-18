package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.List;
import java.util.Random;

/**
 * Escape Police: a city block. Police officers chase the players on foot, patrol cars with flashing
 * lights cut across the streets and the force grows with every wave. Caught players are arrested
 * and out; the last free player wins.
 */
public class PoliceSimulation extends ChaseSimulation {
	private static final int OFFICER = 0, CAR = 1;

	public PoliceSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		setup();
		banner(Lang.t("game.police"), Lang.t("police.rule"), accent());
	}

	@Override protected String name() { return Lang.t("game.police"); }
	@Override protected int accent() { return 0xFF5B8CFF; }
	@Override protected String caughtText() { return Lang.t("police.arrested"); }

	@Override
	protected void buildMap() {
		// four city blocks with streets between them
		blocks.add(new Block(40, 60, 120, 60, 0));
		blocks.add(new Block(320, 60, 120, 60, 0));
		blocks.add(new Block(40, 182, 120, 62, 0));
		blocks.add(new Block(320, 182, 120, 62, 0));
		blocks.add(new Block(222, 130, 36, 18, 1)); // fountain
	}

	@Override
	protected Hunter newHunter(int wave) {
		Hunter h = new Hunter();
		h.kind = wave >= 3 && random.nextInt(3) == 0 ? CAR : OFFICER;
		if (h.kind == CAR) { h.speed = 62f; h.reach = 13f; }
		else { h.speed = 40f + Math.min(10f, wave * 1.5f); h.reach = 10f; }
		return h;
	}

	@Override
	protected void onCatch(Hunter h, Actor a) {
		fx.burst(a.x, a.y - 12, 10, 0xFF5B8CFF);
		fx.burst(a.x, a.y - 12, 10, 0xFFFF4040);
	}

	@Override
	protected void drawHunter(Canvas c, Hunter h) {
		boolean flash = ((int) (c.time() * 6 + h.phase)) % 2 == 0;
		if (h.kind == CAR) {
			float w = 30, hh = 13;
			c.rect(h.x - w / 2, h.y - 2, w, 3, 0x50000000);
			c.rect(h.x - w / 2, h.y - hh, w, hh - 2, 0xFFF2F2F2);
			c.rect(h.x - w / 2, h.y - hh + 4, w, 3, 0xFF1E2A55);
			c.rect(h.x - 8, h.y - hh - 4, 16, 5, 0xFF2A2A2A);
			c.rect(h.x - 7, h.y - hh - 6, 6, 2.5f, flash ? 0xFFFF3030 : 0xFF551010);
			c.rect(h.x + 1, h.y - hh - 6, 6, 2.5f, flash ? 0xFF103055 : 0xFF3060FF);
			c.rect(h.x - w / 2 + 3, h.y - 3, 6, 4, 0xFF111111);
			c.rect(h.x + w / 2 - 9, h.y - 3, 6, 4, 0xFF111111);
			if (flash) c.rect(h.x - 20, h.y - 30, 40, 26, 0x10FF3030);
			return;
		}
		float size = 30f;
		float bob = (float) Math.abs(Math.sin(h.phase)) * 1.2f;
		c.rect(h.x - 6, h.y - 1, 12, 2.5f, 0x50000000);
		humanoid(c, h.x, h.y - bob, size, h.left, h.phase, 0xFFC69C6D, 0xFF2B4C9B, 0xFF1C2440, 0xFF2B4C9B, false, h.spawn);
		float u = size / 32f;
		c.rect(h.x - 4.5f * u, h.y - bob - 33 * u, 9 * u, 3 * u, 0xFF111833);        // cap
		c.rect(h.x + (h.left ? -6.5f : 3.5f) * u, h.y - bob - 31 * u, 3 * u, 1 * u, 0xFF111833); // cap brim
		c.rect(h.x - 0.8f * u, h.y - bob - 21 * u, 1.6f * u, 1.6f * u, 0xFFFFD54A);     // badge
		c.rect(h.x + (h.left ? -5 : 3) * u, h.y - bob - 16 * u, 2 * u, 8 * u, 0xFF101010); // baton
	}

	@Override
	protected void drawMap(Canvas c) {
		c.rect(0, 0, Canvas.W, TOP, 0xFF16203A);
		for (int i = 0; i < 12; i++) c.rect(i * 42 + 6, 8 + (i % 3) * 6, 26, TOP - 8 - (i % 3) * 6, 0xFF222D4A);
		// streets with markings
		c.tile("stone", 0, TOP, Canvas.W, Canvas.H - TOP, 20, 0xFF5A5A5E);
		for (float x = 0; x < Canvas.W; x += 24) c.rect(x, 150, 12, 2, 0xFFE8D26A);
		for (float y = TOP; y < Canvas.H; y += 20) c.rect(238, y, 2, 10, 0xFFE8D26A);
		for (Block b : blocks) {
			if (b.kind == 0) {
				c.rect(b.x - 4, b.y - 4, b.w + 8, b.h + 8, 0xFF9A9A9A);   // sidewalk
				c.tile("stone_bricks", b.x, b.y, b.w, b.h, 12, 0xFFB08A70);
				for (float wx = b.x + 8; wx < b.x + b.w - 8; wx += 16)
					for (float wy = b.y + 8; wy < b.y + b.h - 10; wy += 16) c.rect(wx, wy, 7, 6, 0xFFFFE9A8);
			} else {
				c.rect(b.x, b.y, b.w, b.h, 0xFF8A8A8A);
				c.rect(b.x + 4, b.y + 3, b.w - 8, b.h - 6, 0xFF4F8FD8);
			}
		}
	}
}
