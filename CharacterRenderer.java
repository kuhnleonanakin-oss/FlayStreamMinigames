package dev.flay.streamgames.render;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.game.sim.Actor;
import dev.flay.streamgames.game.sim.HideSeekSimulation;
import dev.flay.streamgames.i18n.Lang;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Draws a flat, animated mini Minecraft character from the player's real 64x64 skin.
 * Moving characters are drawn in side view with swinging limbs, standing ones from the front.
 * All drawing happens in "skin pixel" units: the character is 32 px tall before scaling.
 */
public final class CharacterRenderer {
	private CharacterRenderer() {}

	public static String displayName(String name) {
		if (name.equalsIgnoreCase(ConfigManager.get().fixedSeeker)) return ConfigManager.get().fixedSeeker;
		return name.equals(HideSeekSimulation.NPC_SEEKER) ? Lang.t("sim.seekerNpc") : name;
	}

	/** Draw an actor with its feet at (x, y) in the current pose space. */
	public static void draw(GuiGraphics g, Actor a, float height) {
		SkinCache.Skin skin = SkinCache.get(a.name);
		float px = height / 32f;
		int alpha = (int) (Math.max(0f, Math.min(1f, a.alpha)) * 255);
		int color = (alpha << 24) | (a.tint & 0xFFFFFF);

		// shadow
		if (a.state != Actor.State.FALL) {
			float sw = 12 * px;
			g.pose().pushMatrix();
			g.pose().translate(a.x - sw / 2, a.y - px);
			g.pose().scale(sw, 2.2f * px);
			g.fill(0, 0, 1, 1, (alpha / 3) << 24);
			g.pose().popMatrix();
		}
		if (a.outline && alpha > 40) {
			// soft glow behind the character
			g.pose().pushMatrix();
			g.pose().translate(a.x - 7 * px, a.y - height - 2 * px - a.jumpHeight);
			g.pose().scale(14 * px, height + 3 * px);
			g.fill(0, 0, 1, 1, ((alpha / 4) << 24) | (a.outlineColor & 0xFFFFFF));
			g.pose().popMatrix();
		}

		g.pose().pushMatrix();
		g.pose().translate(a.x, a.y - a.jumpHeight);
		if (a.rotation != 0) {
			g.pose().translate(0, -height / 2);
			g.pose().rotate(a.rotation);
			g.pose().translate(0, height / 2);
		}
		g.pose().scale(px, px);
		boolean moving = a.forceSide || (a.state == Actor.State.WALK || a.state == Actor.State.RUN || a.state == Actor.State.HIDDEN) && !a.arrived();
		if (moving) drawSide(g, skin, a, color);
		else drawFront(g, skin, a, color);
		g.pose().popMatrix();

		if (ConfigManager.get().nameTags && a.visible() && a.state != Actor.State.FALL) {
			String n = displayName(a.name);
			float s = Math.max(0.45f, Math.min(0.75f, height / 48f));
			int w = Draw.font().width(n);
			float tx = a.x, ty = a.y - height - 9 * s - a.jumpHeight - 2;
			g.pose().pushMatrix();
			g.pose().translate(tx, ty);
			g.pose().scale(s, s);
			int bg = a.outline ? ((Math.min(alpha, 200) << 24) | (darken(a.outlineColor) & 0xFFFFFF)) : (Math.min(alpha, 150) << 24);
			g.fill(-w / 2 - 2, -1, w / 2 + 2, 9, bg);
			g.drawString(Draw.font(), n, -w / 2, 0, (alpha << 24) | 0xFFFFFF, false);
			g.pose().popMatrix();
		}
	}

	private static int darken(int c) { return ((c >> 1) & 0x7F7F7F) | 0xFF000000; }

	private static void part(GuiGraphics g, Identifier tex, float x, float y, int u, int v, int w, int h, int color) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, u, v, w, h, 64, 64, color);
		g.pose().popMatrix();
	}

	/** Limb with its pivot at the top centre, rotated by angle. */
	private static void limb(GuiGraphics g, Identifier tex, float pivotX, float pivotY, float angle, int u, int v, int w, int h, int ou, int ov, int color) {
		g.pose().pushMatrix();
		g.pose().translate(pivotX, pivotY);
		g.pose().rotate(angle);
		g.blit(RenderPipelines.GUI_TEXTURED, tex, -w / 2, 0, u, v, w, h, 64, 64, color);
		if (ou >= 0) g.blit(RenderPipelines.GUI_TEXTURED, tex, -w / 2, 0, ou, ov, w, h, 64, 64, color);
		g.pose().popMatrix();
	}

	private static void drawFront(GuiGraphics g, SkinCache.Skin skin, Actor a, int color) {
		Identifier t = skin.texture();
		int aw = skin.slim() ? 3 : 4;
		float swing = 0f;
		float armUp = 0f;
		if (a.state == Actor.State.CELEBRATE) armUp = (float) (Math.PI * 0.85 + Math.sin(a.walkPhase) * 0.25);
		else if (a.state == Actor.State.FALL) armUp = (float) (Math.PI * 0.6);
		else swing = (float) Math.sin(a.stateTime * 2.2f) * 0.05f;

		// legs (feet at y=0)
		limb(g, t, -2, -12, 0, 4, 20, 4, 12, 4, 36, color);
		limb(g, t, 2, -12, 0, 20, 52, 4, 12, 4, 52, color);
		// body
		part(g, t, -4, -24, 20, 20, 8, 12, color);
		part(g, t, -4, -24, 20, 36, 8, 12, color);
		// arms (pivot at the shoulder)
		limb(g, t, -4 - aw / 2f, -24, armUp + swing, 44, 20, aw, 12, 44, 36, color);
		limb(g, t, 4 + aw / 2f, -24, -armUp - swing, 36, 52, aw, 12, 52, 52, color);
		// head + hat layer
		part(g, t, -4, -32, 8, 8, 8, 8, color);
		part(g, t, -4.5f, -32.5f, 40, 8, 8, 8, color);
	}

	private static void drawSide(GuiGraphics g, SkinCache.Skin skin, Actor a, int color) {
		Identifier t = skin.texture();
		if (a.facingLeft) g.pose().scale(-1, 1);
		float amp = a.state == Actor.State.RUN || a.speed > 75 ? 0.9f : 0.6f;
		float sw = (float) Math.sin(a.walkPhase) * amp;
		if (a.seatedLegAngle != 0f) {
			drawSeated(g, t, a, color);
			return;
		}
		// far limbs (darker)
		int far = mul(color, 0.7f);
		limb(g, t, 0, -24, sw, 40, 20, 4, 12, -1, -1, far);   // far arm
		limb(g, t, 0, -12, -sw, 0, 20, 4, 12, -1, -1, far);    // far leg
		// near leg, body, near arm, head (right side faces +x)
		limb(g, t, 0, -12, sw, 0, 20, 4, 12, 0, 36, color);
		part(g, t, -2, -24, 16, 20, 4, 12, color);
		part(g, t, -2, -24, 16, 36, 4, 12, color);
		limb(g, t, 0, -24, -sw, 40, 20, 4, 12, 40, 36, color);
		part(g, t, -4, -32, 0, 8, 8, 8, color);
		part(g, t, -4.5f, -32.5f, 32, 8, 8, 8, color);
	}

	/** Side view, sitting: hips at the feet position, legs forward, arms reaching to the wheel/reins. */
	private static void drawSeated(GuiGraphics g, Identifier t, Actor a, int color) {
		float leg = -Math.abs(a.seatedLegAngle);
		float arm = -0.9f + (float) Math.sin(a.walkPhase * 0.5f) * 0.05f;
		int far = mul(color, 0.7f);
		g.pose().translate(0, Math.abs(a.seatedLegAngle) > 1f ? 10 : 3); // kart seat is low, saddle is high
		limb(g, t, 0, -24, arm, 40, 20, 4, 12, -1, -1, far);
		limb(g, t, 0, -12, leg, 0, 20, 4, 12, -1, -1, far);
		limb(g, t, 0, -12, leg + 0.08f, 0, 20, 4, 12, 0, 36, color);
		part(g, t, -2, -24, 16, 20, 4, 12, color);
		part(g, t, -2, -24, 16, 36, 4, 12, color);
		limb(g, t, 0, -24, arm + 0.1f, 40, 20, 4, 12, 40, 36, color);
		part(g, t, -4, -32, 0, 8, 8, 8, color);
		part(g, t, -4.5f, -32.5f, 32, 8, 8, 8, color);
	}

	private static int mul(int c, float f) {
		int r = (int) (((c >> 16) & 255) * f), gg = (int) (((c >> 8) & 255) * f), b = (int) ((c & 255) * f);
		return (c & 0xFF000000) | (r << 16) | (gg << 8) | b;
	}

	/** 2D face (with hat layer) for lists and the HUD. */
	public static void head(GuiGraphics g, String name, int x, int y, int size) {
		SkinCache.Skin skin = SkinCache.get(name);
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size / 8f, size / 8f);
		g.blit(RenderPipelines.GUI_TEXTURED, skin.texture(), 0, 0, 8, 8, 8, 8, 64, 64, 0xFFFFFFFF);
		g.blit(RenderPipelines.GUI_TEXTURED, skin.texture(), 0, 0, 40, 8, 8, 8, 64, 64, 0xFFFFFFFF);
		g.pose().popMatrix();
	}
}
