package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.List;
import java.util.Random;

/**
 * Zombie Apocalypse: night in a ruined village. Zombies shamble in from the edges and hunt the
 * players: walkers (steady), runners (small and fast) and tanks (big, slow, long reach). Every
 * wave brings more of them. Bitten players are out; the last survivor wins.
 */
public class ZombieSimulation extends ChaseSimulation {
	private static final int WALKER = 0, RUNNER = 1, TANK = 2;

	public ZombieSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		setup();
		banner(Lang.t("game.zombie"), Lang.t("zombie.rule"), accent());
	}

	@Override protected String name() { return Lang.t("game.zombie"); }
	@Override protected int accent() { return 0xFF7CD65A; }
	@Override protected String caughtText() { return Lang.t("zombie.bitten"); }

	@Override
	protected void buildMap() {
		// ruined houses and gravestones as obstacles
		blocks.add(new Block(60, 70, 46, 30, 0));
		blocks.add(new Block(370, 64, 50, 34, 0));
		blocks.add(new Block(90, 200, 40, 26, 0));
		blocks.add(new Block(356, 196, 48, 28, 0));
		for (int i = 0; i < 5; i++) blocks.add(new Block(190 + i * 22, 120 + (i % 2) * 34, 6, 8, 1));
	}

	@Override
	protected Hunter newHunter(int wave) {
		Hunter h = new Hunter();
		int r = random.nextInt(10);
		h.kind = wave >= 3 && r < 2 ? TANK : wave >= 2 && r < 5 ? RUNNER : WALKER;
		switch (h.kind) {
			case RUNNER -> { h.speed = 50f; h.reach = 9f; }
			case TANK -> { h.speed = 26f; h.reach = 15f; }
			default -> { h.speed = 36f; h.reach = 11f; }
		}
		return h;
	}

	@Override
	protected void onCatch(Hunter h, Actor a) {
		fx.burst(a.x, a.y - 12, 14, 0xFF5FB84A);
	}

	@Override
	protected void drawHunter(Canvas c, Hunter h) {
		float size = h.kind == TANK ? 38f : h.kind == RUNNER ? 20f : 29f;
		float bob = (float) Math.abs(Math.sin(h.phase)) * 1.2f;
		c.rect(h.x - size * 0.22f, h.y - 1, size * 0.44f, 2.5f, 0x50000000); // shadow
		humanoid(c, h.x, h.y - bob, size, h.left, h.phase, 0xFF4E8B3A, 0xFF2E8B8B, 0xFF3B3B8F, 0xFF4E8B3A, true, h.spawn);
		if (h.kind == TANK) c.rect(h.x - 5, h.y - size - 4, 10, 2, 0xFFB03030); // tank health bar look
	}

	@Override
	protected void drawMap(Canvas c) {
		// night sky gradient + moon
		for (int i = 0; i < 6; i++) c.rect(0, i * 7, Canvas.W, 7, 0xFF0B1020 + i * 0x020306);
		c.rect(420, 6, 18, 18, 0xFFE8E6C8);
		// ground
		c.tile("grass_block_top", 0, TOP, Canvas.W, Canvas.H - TOP, 20, 0xFF3F6B34);
		c.tile("dirt_path_top", 0, 146, Canvas.W, 16, 16, 0xFF8A7650);
		for (Block b : blocks) {
			if (b.kind == 0) {
				c.tile("cobblestone", b.x, b.y, b.w, b.h, 10, 0xFF8A8A8A);
				c.tile("oak_planks", b.x - 3, b.y - 8, b.w + 6, 9, 9, 0xFF6E5A3A);
				c.rect(b.x + b.w / 2f - 4, b.y + b.h - 12, 8, 12, 0xFF2A1E12);
			} else {
				c.block("stone", b.x, b.y - 4, b.w, b.h + 4, 0xFF9A9A9A);
			}
		}
		// moonlight vignette
		c.rect(0, TOP, Canvas.W, Canvas.H - TOP, 0x30000820);
	}
}
