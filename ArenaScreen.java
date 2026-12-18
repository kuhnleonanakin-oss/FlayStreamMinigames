package dev.flay.streamgames.ui;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.core.StreamGames;
import dev.flay.streamgames.game.GameManager;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.render.GuiCanvas;
import dev.flay.streamgames.ui.widget.Button;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Fullscreen game view. Esc switches to the compact HUD view; the game keeps running. */
public class ArenaScreen extends BaseScreen {
	public ArenaScreen(Screen parent) {
		super(Component.literal("Arena"), parent);
	}

	private Button addTime;

	@Override
	protected void build() {
		GameManager gm = StreamGames.manager();
		int y = 6;
		int x = width - 6;
		Button more = add(new Button(x - 266, y, 66, 16, () -> Lang.t("btn.addTime"), Button.Style.SECONDARY, gm::addTime));
		more.icon("clock", Theme.accent()).tip(() -> Lang.t("btn.addTime.tip"));
		addTime = more;
		add(new Button(x - 60, y, 60, 16, () -> Lang.t("btn.cancelShort"), Button.Style.DANGER,
				() -> confirm(Lang.t("btn.cancelGiveaway"), Lang.t("confirm.cancelGiveaway"), () -> {
					gm.cancelGiveaway();
					minecraft.setScreen(parent);
				})));
		add(new Button(x - 126, y, 62, 16, () -> Lang.t("btn.endGame"), Button.Style.SECONDARY,
				() -> confirm(Lang.t("btn.endGame"), Lang.t("confirm.endGame"), gm::endGame))).tip(() -> Lang.t("btn.endGame.tip"));
		add(new Button(x - 196, y, 66, 16, () -> Lang.t("btn.compact"), Button.Style.SECONDARY, () -> {
			ConfigManager.get().fullscreenGames = false;
			ConfigManager.changed();
			minecraft.setScreen(null);
		})).tip(() -> Lang.t("btn.compact.tip"));
	}

	@Override
	public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
		g.fill(0, 0, width, height, 0xFF06090C);
	}

	@Override
	protected void draw(GuiGraphics g, int mx, int my) {
		GameManager gm = StreamGames.manager();
		if (gm.state() != GameManager.State.RUNNING || gm.simulation() == null) {
			minecraft.setScreen(null);
			return;
		}
		int top = 28;
		GuiCanvas.renderSimulation(g, gm.simulation(), 6, top, width - 12, height - top - 6);
		// header
		Draw.round(g, 6, 6, 5, 16, 2, Theme.accent());
		Draw.heading(g, gm.runningType().displayName(), 16, 7, Theme.text());
		String sub = (gm.isPreview() ? Lang.t("status.preview") + " · " : "") + Lang.t("hud.prize") + ": " + gm.prizeFor(0);
		Draw.scaled(g, Draw.fit(sub, (int) ((width - 300) / 0.75f)), 16, 17, 0.75f, Theme.GOLD, false, false);
		addTime.enabled = gm.canAddTime();
		renderWidgets(g, widgets, mx, my);
	}

	@Override
	protected boolean shortcut(int key, int mods) {
		if (key == GLFW.GLFW_KEY_ESCAPE) {
			minecraft.setScreen(null); // compact view on the HUD, game continues
			return true;
		}
		return false;
	}

	@Override
	public void onClose() {
		minecraft.setScreen(null);
	}
}
