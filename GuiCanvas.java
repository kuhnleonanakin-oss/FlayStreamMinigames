package dev.flay.streamgames.render;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.game.sim.Actor;
import dev.flay.streamgames.game.sim.Canvas;
import dev.flay.streamgames.game.sim.Simulation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/** {@link Canvas} implementation on top of Minecraft's GuiGraphics. */
public class GuiCanvas implements Canvas {
	private static final long START = System.nanoTime();
	private static final Map<String, Identifier> BLOCKS = new HashMap<>();

	private final GuiGraphics g;

	private GuiCanvas(GuiGraphics g) { this.g = g; }

	/** Render a simulation into the screen rectangle (x, y, w, h), letterboxed to 16:9. */
	public static void renderSimulation(GuiGraphics g, Simulation sim, int x, int y, int w, int h) {
		float scale = Math.min(w / (float) W, h / (float) H);
		float ox = x + (w - W * scale) / 2f, oy = y + (h - H * scale) / 2f;
		g.enableScissor((int) ox, (int) oy, (int) Math.ceil(ox + W * scale), (int) Math.ceil(oy + H * scale));
		g.pose().pushMatrix();
		g.pose().translate(ox, oy);
		g.pose().scale(scale, scale);
		sim.baseCharacterHeight = switch (ConfigManager.get().charSize) {
			case SMALL -> 24f;
			case MEDIUM -> 30f;
			case LARGE -> 38f;
		};
		sim.render(new GuiCanvas(g));
		g.pose().popMatrix();
		g.disableScissor();
	}

	private static Identifier block(String name) {
		return BLOCKS.computeIfAbsent(name, n -> Identifier.withDefaultNamespace("textures/block/" + n + ".png"));
	}

	@Override
	public void rect(float x, float y, float w, float h, int argb) {
		if ((argb >>> 24) == 0 || w <= 0 || h <= 0) return;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(w, h);
		g.fill(0, 0, 1, 1, argb);
		g.pose().popMatrix();
	}

	@Override
	public void blockUV(String texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int argb) {
		int rw = Math.max(1, Math.round((u1 - u0) * 16));
		int rh = Math.max(1, Math.round((v1 - v0) * 16));
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(w / rw, h / rh);
		g.blit(RenderPipelines.GUI_TEXTURED, block(texture), 0, 0, u0 * 16, v0 * 16, rw, rh, 16, 16, argb);
		g.pose().popMatrix();
	}

	@Override
	public void text(String s, float x, float y, int argb, float scale, boolean centered, boolean shadow) {
		if ((argb >>> 24) < 8) return;
		Draw.scaled(g, s, x, y, scale, argb, centered, shadow);
	}

	@Override
	public int textWidth(String s) { return Draw.font().width(s); }

	@Override
	public void line(float x1, float y1, float x2, float y2, float thickness, int argb) {
		float dx = x2 - x1, dy = y2 - y1;
		float len = (float) Math.sqrt(dx * dx + dy * dy);
		if (len < 0.01f) return;
		g.pose().pushMatrix();
		g.pose().translate(x1, y1);
		g.pose().rotate((float) Math.atan2(dy, dx));
		g.pose().translate(0, -thickness / 2);
		g.pose().scale(len, thickness);
		g.fill(0, 0, 1, 1, argb);
		g.pose().popMatrix();
	}

	@Override
	public void character(Actor actor, float height) {
		CharacterRenderer.draw(g, actor, height);
	}

	@Override
	public float time() { return (System.nanoTime() - START) / 1e9f; }
}
