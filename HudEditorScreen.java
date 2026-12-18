package dev.flay.streamgames.ui;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.config.HudLayout;
import dev.flay.streamgames.hud.GiveawayHud;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.ui.widget.Button;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Drag-and-drop HUD editor on top of the live game view. The real HUD is drawn in preview mode
 * (with sample data if nobody has joined) and every drag writes straight into the central config.
 */
public class HudEditorScreen extends BaseScreen {
	private enum Target { NONE, BOX, ARENA, TOAST }

	private Target dragging = Target.NONE;
	private double grabX, grabY;

	public HudEditorScreen(Screen parent) {
		super(Component.literal("HUD"), parent);
	}

	@Override
	protected void build() {
		int bw = 90;
		int x = width / 2 - (bw * 4 + 12) / 2, y = height - 26;
		HudLayout lay = ConfigManager.get().hud;
		Button lock = add(new Button(x + (bw + 4) * 3, y, bw, 18, () -> Lang.t(lay.locked ? "hud.locked" : "hud.unlocked"),
				Button.Style.SECONDARY, () -> {
			lay.locked = !lay.locked;
			ConfigManager.changed();
		}));
		lock.tip(() -> Lang.t("hud.lock.tip"));
		add(new Button(x, y, bw, 18, () -> Lang.t("hud.resetAll"), Button.Style.SECONDARY, () -> {
			HudLayout l = ConfigManager.get().hud;
			HudLayout look = l.copy();
			l.resetBox();
			l.copyStyleFrom(look); // only positions and sizes, not the colours
			l.resetArena();
			l.resetToasts();
			ConfigManager.changed();
		}));
		add(new Button(x + bw + 4, y, bw, 18, () -> Lang.t("btn.undo"), Button.Style.SECONDARY, ConfigManager::undo));
		add(new Button(x + (bw + 4) * 2, y, bw, 18, () -> Lang.t("btn.done"), Button.Style.PRIMARY, this::onClose));
	}

	@Override
	public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
		g.fill(0, 0, width, height, 0x30000000);
	}

	@Override
	protected void draw(GuiGraphics g, int mx, int my) {
		// grid
		for (int gx = 0; gx < width; gx += 20) g.fill(gx, 0, gx + 1, height, 0x10FFFFFF);
		for (int gy = 0; gy < height; gy += 20) g.fill(0, gy, width, gy + 1, 0x10FFFFFF);
		GiveawayHud.render(g, true);
		outline(g, GiveawayHud.BOX, Lang.t("hud.box"), mx, my);
		outline(g, GiveawayHud.ARENA, Lang.t("hud.arena"), mx, my);
		outline(g, GiveawayHud.TOAST, Lang.t("hud.notifications"), mx, my);
		Draw.center(g, Lang.t(ConfigManager.get().hud.locked ? "hud.lockedHint" : "hud.editorHint"), width / 2, height - 40, 0xFFFFFFFF);
		if (dragging != Target.NONE) {
			// centre guides + position while moving
			g.fill(width / 2, 0, width / 2 + 1, height, 0x40FFFFFF);
			g.fill(0, height / 2, width, height / 2 + 1, 0x40FFFFFF);
			int[] r = dragging == Target.BOX ? GiveawayHud.BOX : dragging == Target.ARENA ? GiveawayHud.ARENA : GiveawayHud.TOAST;
			Draw.textShadow(g, r[0] + ", " + r[1], r[0], r[1] + r[3] + 3, Theme.accent());
		}
		renderWidgets(g, widgets, mx, my);
	}

	private void outline(GuiGraphics g, int[] r, String label, int mx, int my) {
		if (r[2] <= 0) return;
		boolean hover = mx >= r[0] && my >= r[1] && mx < r[0] + r[2] && my < r[1] + r[3];
		int c = hover ? Theme.accent() : Theme.accentA(0x80);
		g.fill(r[0] - 1, r[1] - 1, r[0] + r[2] + 1, r[1], c);
		g.fill(r[0] - 1, r[1] + r[3], r[0] + r[2] + 1, r[1] + r[3] + 1, c);
		g.fill(r[0] - 1, r[1], r[0], r[1] + r[3], c);
		g.fill(r[0] + r[2], r[1], r[0] + r[2] + 1, r[1] + r[3], c);
		if (hover) Draw.textShadow(g, label, r[0], Math.max(0, r[1] - 10), c);
	}

	private static boolean in(int[] r, double mx, double my) {
		return r[2] > 0 && mx >= r[0] && my >= r[1] && mx < r[0] + r[2] && my < r[1] + r[3];
	}

	@Override
	protected boolean onBackgroundClick(double mx, double my, int button) {
		if (ConfigManager.get().hud.locked) return false;
		if (in(GiveawayHud.TOAST, mx, my)) start(Target.TOAST, GiveawayHud.TOAST, mx, my);
		else if (in(GiveawayHud.BOX, mx, my)) start(Target.BOX, GiveawayHud.BOX, mx, my);
		else if (in(GiveawayHud.ARENA, mx, my)) start(Target.ARENA, GiveawayHud.ARENA, mx, my);
		return dragging != Target.NONE;
	}

	private void start(Target t, int[] r, double mx, double my) {
		dragging = t;
		grabX = mx - r[0];
		grabY = my - r[1];
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (dragging == Target.NONE) return super.mouseDragged(e, dx, dy);
		HudLayout l = ConfigManager.get().hud;
		double nx = e.x() - grabX, ny = e.y() - grabY;
		switch (dragging) {
			case BOX -> {
				l.boxX = frac(nx - 4, width - GiveawayHud.BOX[2] - 8);
				l.boxY = frac(ny - 4, height - GiveawayHud.BOX[3] - 8);
			}
			case ARENA -> {
				l.arenaX = frac(nx - 4, width - GiveawayHud.ARENA[2] - 8);
				l.arenaY = frac(ny - 4, height - GiveawayHud.ARENA[3] - 8);
			}
			case TOAST -> {
				l.toastX = frac(nx, width - GiveawayHud.TOAST[2]);
				l.toastY = frac(ny - 2, height - GiveawayHud.TOAST[3]);
			}
			default -> { }
		}
		return true;
	}

	/** Position as a fraction of the free space (always inside the screen), snapping to edges and centre. */
	private static float frac(double v, double range) {
		if (range <= 0) return 0;
		float f = (float) Math.max(0, Math.min(1, v / range));
		if (Math.abs(f - 0.5f) < 0.02f) return 0.5f;
		if (f < 0.015f) return 0f;
		if (f > 0.985f) return 1f;
		return f;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (dragging != Target.NONE) {
			dragging = Target.NONE;
			ConfigManager.changed();
		}
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		HudLayout l = ConfigManager.get().hud;
		if (in(GiveawayHud.BOX, mx, my)) l.scale = Math.max(0.4f, Math.min(2f, l.scale + (float) sy * 0.05f));
		else if (in(GiveawayHud.ARENA, mx, my)) l.arenaWidth = Math.max(160, Math.min(480, l.arenaWidth + (int) sy * 10));
		else return false;
		ConfigManager.changed();
		return true;
	}
}
