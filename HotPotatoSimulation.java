package dev.flay.streamgames.game.sim;

import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.i18n.Lang;

import java.util.List;
import java.util.Random;

/** Hot Potato (pass the bomb): the TNT jumps between players; whoever holds it when it explodes is out. */
public class HotPotatoSimulation extends Simulation {
	private static final float CX = Canvas.W / 2f, CY = 165f;
	private Actor holder;
	private float fuse, fuseTotal;
	private float passIn;
	private float bombX, bombY, fromX, fromY, flight = 1f;
	private float pause = 2f;

	public HotPotatoSimulation(List<String> players, GameSettings s, Random random) {
		super(players, s, random);
		arrange();
		banner(Lang.t("game.potato"), Lang.t("sim.getReady"), 0xFFFF5E4A);
	}

	private void arrange() {
		List<Actor> a = alive();
		float rx = 60 + Math.min(150, a.size() * 8), ry = rx * 0.42f;
		for (int i = 0; i < a.size(); i++) {
			double ang = i * Math.PI * 2 / a.size();
			a.get(i).moveTo(CX + (float) Math.cos(ang) * rx, CY + (float) Math.sin(ang) * ry, 80f * pace());
		}
	}

	private void newRound() {
		List<Actor> a = alive();
		holder = a.get(random.nextInt(a.size()));
		fuseTotal = fuse = Math.max(3f, waveInterval(3.5f, 18f) - 1.5f);
		passIn = 0.4f;
		bombX = holder.x;
		bombY = holder.y - 30;
		flight = 1f;
		banner(Lang.t("potato.lit"), "", 0xFFFF9F43);
		cue(Cue.GO);
	}

	@Override
	protected void step(float dt) {
		if (pause > 0) {
			pause -= dt;
			if (pause <= 0) newRound();
			return;
		}
		fuse -= dt;
		flight = Math.min(1f, flight + dt * 4f);
		float tx = holder.x, ty = holder.y - 30;
		bombX = fromX + (tx - fromX) * flight;
		bombY = fromY + (ty - fromY) * flight - (float) Math.sin(flight * Math.PI) * 18;
		passIn -= dt;
		if (passIn <= 0 && flight >= 1f) {
			// pass faster as the fuse burns down
			passIn = 0.25f + 0.6f * (fuse / fuseTotal) * random.nextFloat();
			List<Actor> a = alive();
			Actor next = a.get(random.nextInt(a.size()));
			if (next != holder) {
				fromX = bombX;
				fromY = bombY;
				flight = 0f;
				holder = next;
				cue(Cue.TICK);
			}
		}
		if (fuse <= 0 && flight >= 1f && !canLose()) {
			// dud: the potato fizzles and the fuse is relit
			fx.dust(holder.x, holder.y - 14, 6, 0xFF999999);
			fx.popup(Lang.t("potato.dud"), holder.x, holder.y - 40, 0xFFDDDDDD);
			fuseTotal = fuse = Math.max(3f, waveInterval(3.5f, 18f) - 1.5f);
		}
		if (fuse <= 0 && flight >= 1f) {
			fx.explosion(holder.x, holder.y - 14);
			eliminate(holder, rnd(-60, 60));
			cue(Cue.EXPLODE);
			holder = null;
			pause = 1.6f;
			arrange();
			if (aliveCount() > 1) banner(Lang.t("potato.boom"), Lang.t("sim.alive", aliveCount()), 0xFFFF5E4A);
		}
	}

	@Override
	protected void drawInFront(Canvas c, Actor a) {
		if (a == holder && fuse > 0) c.text("!", a.x, a.y - baseCharacterHeight * a.scale - 20, 0xFFFF5555, 1.2f, true, true);
	}

	@Override
	public void renderWorld(Canvas c) {
		c.tile("grass_block_top", 0, 0, Canvas.W, Canvas.H, 24, 0xFF79C05A);
		c.tile("stone_bricks", CX - 40, CY - 14, 80, 28, 14, 0xFFFFFFFF);
	}

	@Override
	protected void renderHud(Canvas c) {
		if (holder != null) {
			boolean blink = ((int) (c.time() * (fuse < 2 ? 12 : 5))) % 2 == 0;
			c.block("tnt_side", bombX - 7, bombY - 7, 14, 14, 0xFFFFFFFF);
			if (blink) c.rect(bombX - 7, bombY - 7, 14, 14, 0x70FFFFFF);
		}
		super.renderHud(c);
	}
}
