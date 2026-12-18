package dev.flay.streamgames.ui;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.core.StreamGames;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.ui.widget.Button;
import dev.flay.streamgames.ui.widget.Widget;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Base for all Flay screens: own widget list, focus, tooltips, toasts and a modal confirmation
 * dialog. Subclasses add widgets in {@link #build()} and draw in {@link #draw}.
 */
public abstract class BaseScreen extends Screen {
	protected final Screen parent;
	protected final List<Widget> widgets = new ArrayList<>();
	private long lastFrame = System.nanoTime();
	protected float dt;
	protected float openAnim;

	// confirmation dialog
	private String confirmTitle;
	private String confirmText;
	private Runnable confirmYes;
	private final List<Widget> dialogWidgets = new ArrayList<>();

	protected BaseScreen(Component title, Screen parent) {
		super(title);
		this.parent = parent;
	}

	public Screen parent() { return parent; }

	@Override
	protected void init() {
		rebuild();
	}

	public void rebuild() {
		widgets.clear();
		build();
		if (confirmYes != null) buildDialog();
	}

	protected abstract void build();

	protected <T extends Widget> T add(T w) {
		widgets.add(w);
		return w;
	}

	protected abstract void draw(GuiGraphics g, int mx, int my);

	/** Mouse y adjustment for scrolled content (overridden by tab containers). */
	protected double contentMouseY(Widget w, double my) { return my; }

	protected boolean isInContent(Widget w) { return false; }

	@Override
	public void render(GuiGraphics g, int mx, int my, float partial) {
		long now = System.nanoTime();
		dt = Math.min(0.1f, (now - lastFrame) / 1e9f);
		lastFrame = now;
		float sp = Theme.animSpeed();
		openAnim = sp <= 0 ? 1f : Math.min(1f, openAnim + dt * sp * 0.8f);
		StreamGames.manager().frame();
		boolean modal = confirmYes != null;
		draw(g, modal ? -1 : mx, modal ? -1 : my);
		dev.flay.streamgames.hud.GiveawayHud.renderToasts(g);
		drawFlags(g, mx, my);
		dev.flay.streamgames.hud.WinnerPopup.render(g, width, height);
		if (modal) drawDialog(g, mx, my);
		else drawTooltip(g, mx, my);
	}

	@Override
	public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
		if (Theme.t().blur) {
			super.renderBackground(g, mx, my, partial);
			return;
		}
		switch (ConfigManager.get().backdrop) {
			case BLUR -> super.renderBackground(g, mx, my, partial);
			case DIM -> g.fill(0, 0, width, height, Theme.withAlpha(0xFF05080A, (int) (255 * ConfigManager.get().backdropOpacity)));
			case NONE -> { }
		}
	}

	protected void renderWidgets(GuiGraphics g, List<Widget> list, int mx, int my) {
		for (Widget w : list) w.render(g, mx, my, dt);
	}

	private Widget hovered(double mx, double my) {
		for (int i = widgets.size() - 1; i >= 0; i--) {
			Widget w = widgets.get(i);
			if (w.visible && w.isOver(mx, contentMouseY(w, my))) return w;
		}
		return null;
	}

	private void drawTooltip(GuiGraphics g, int mx, int my) {
		if (!ConfigManager.get().tooltips) return;
		Widget w = hovered(mx, my);
		if (w == null || w.tooltip == null) return;
		String tip = w.tooltip.get();
		if (tip == null || tip.isEmpty()) return;
		List<String> lines = wrap(tip, 180);
		int tw = 0;
		for (String l : lines) tw = Math.max(tw, Draw.font().width(l));
		int x = Math.min(mx + 10, width - tw - 12), y = Math.min(my + 10, height - lines.size() * 10 - 10);
		Draw.panel(g, x, y, tw + 10, lines.size() * 10 + 6, 3, Theme.withAlpha(Theme.t().background, 245), Theme.withAlpha(Theme.primary(), 0xC0));
		for (int i = 0; i < lines.size(); i++) Draw.text(g, lines.get(i), x + 5, y + 4 + i * 10, Theme.text());
	}

	public static List<String> wrap(String text, int width) {
		List<String> out = new ArrayList<>();
		for (String para : text.split("\n")) {
			StringBuilder line = new StringBuilder();
			for (String word : para.split(" ")) {
				String test = line.isEmpty() ? word : line + " " + word;
				if (Draw.font().width(test) > width && !line.isEmpty()) {
					out.add(line.toString());
					line = new StringBuilder(word);
				} else {
					line = new StringBuilder(test);
				}
			}
			out.add(line.toString());
		}
		return out;
	}

	// ------------------------------------------------------------------ language flags (bottom right of every menu)

	private static final int FLAG_W = 18, FLAG_H = 12;
	private final float[] flagAnim = new float[2];

	/** Right edge and top of the two language buttons; windows move them into their own corner. */
	protected int flagsRight() { return width - 6; }

	protected int flagsTop() { return height - FLAG_H - 6; }

	private int flagX(int i) { return flagsRight() - (2 - i) * (FLAG_W + 6) + 6; }

	private int flagAt(double mx, double my) {
		for (int i = 0; i < 2; i++)
			if (mx >= flagX(i) - 2 && mx < flagX(i) + FLAG_W + 2 && my >= flagsTop() - 2 && my < flagsTop() + FLAG_H + 2) return i;
		return -1;
	}

	private void drawFlags(GuiGraphics g, int mx, int my) {
		int over = flagAt(mx, my);
		for (int i = 0; i < 2; i++) {
			Lang.Language l = i == 0 ? Lang.Language.DE : Lang.Language.EN;
			boolean on = ConfigManager.get().language == l;
			float goal = on ? 1f : over == i ? 0.45f : 0f;
			flagAnim[i] += (goal - flagAnim[i]) * Math.min(1f, dt * 12f);
			int x = flagX(i), y = flagsTop() - (over == i ? 1 : 0);
			Draw.round(g, x - 2, y - 2, FLAG_W + 4, FLAG_H + 4, 3, Theme.withAlpha(Theme.accent(), (int) (255 * flagAnim[i])));
			Draw.round(g, x - 1, y - 1, FLAG_W + 2, FLAG_H + 2, 2, 0xFF0A0A14);
			if (i == 0) {
				g.fill(x, y, x + FLAG_W, y + 4, 0xFF1A1A1A);
				g.fill(x, y + 4, x + FLAG_W, y + 8, 0xFFDD1A1A);
				g.fill(x, y + 8, x + FLAG_W, y + 12, 0xFFFFCE1A);
			} else {
				g.fill(x, y, x + FLAG_W, y + FLAG_H, 0xFF1F3A86);
				for (int d = 0; d < FLAG_H; d++) { // white and red diagonals
					int a = d * (FLAG_W - 3) / (FLAG_H - 1);
					g.fill(x + a, y + d, x + a + 3, y + d + 1, 0xFFFFFFFF);
					g.fill(x + FLAG_W - 3 - a, y + d, x + FLAG_W - a, y + d + 1, 0xFFFFFFFF);
					g.fill(x + a + 1, y + d, x + a + 2, y + d + 1, 0xFFCF2030);
					g.fill(x + FLAG_W - 2 - a, y + d, x + FLAG_W - 1 - a, y + d + 1, 0xFFCF2030);
				}
				g.fill(x + 6, y, x + 12, y + FLAG_H, 0xFFFFFFFF);
				g.fill(x, y + 3, x + FLAG_W, y + 9, 0xFFFFFFFF);
				g.fill(x + 8, y, x + 10, y + FLAG_H, 0xFFCF2030);
				g.fill(x, y + 5, x + FLAG_W, y + 7, 0xFFCF2030);
			}
			if (!on && over != i) g.fill(x, y, x + FLAG_W, y + FLAG_H, 0x70000000);
			if (over == i) Draw.right(g, i == 0 ? "Deutsch" : "English", flagX(0) - 8, flagsTop() + 2, Theme.text());
		}
	}

	private boolean clickFlag(double mx, double my) {
		int i = flagAt(mx, my);
		if (i < 0) return false;
		dev.flay.streamgames.core.ClientBridge.sound(dev.flay.streamgames.core.ClientBridge.Sfx.CLICK);
		ConfigManager.get().language = i == 0 ? Lang.Language.DE : Lang.Language.EN;
		ConfigManager.changed();
		rebuild(); // texts may need different line breaks
		return true;
	}

	// ------------------------------------------------------------------ confirmation dialog

	public void confirm(String title, String text, Runnable yes) {
		confirmTitle = title;
		confirmText = text;
		confirmYes = yes;
		buildDialog();
	}

	private void buildDialog() {
		dialogWidgets.clear();
		int w = 220, h = 90;
		int x = (width - w) / 2, y = (height - h) / 2;
		dialogWidgets.add(new Button(x + 10, y + h - 26, 96, 18, () -> Lang.t("btn.cancel"), Button.Style.SECONDARY, this::closeDialog));
		dialogWidgets.add(new Button(x + w - 106, y + h - 26, 96, 18, () -> Lang.t("btn.yes"), Button.Style.DANGER, () -> {
			Runnable r = confirmYes;
			closeDialog();
			if (r != null) r.run();
		}));
	}

	private void closeDialog() {
		confirmYes = null;
		dialogWidgets.clear();
	}

	private void drawDialog(GuiGraphics g, int mx, int my) {
		g.fill(0, 0, width, height, 0x90000000);
		int w = 220, h = 90;
		int x = (width - w) / 2, y = (height - h) / 2;
		Draw.shadow(g, x, y, w, h, 6);
		Draw.round(g, x, y, w, h, Theme.radius() + 3, Theme.withAlpha(Theme.t().surface, 252));
		Draw.gradientFrame(g, x, y, w, h, Theme.radius() + 3, Theme.primary(), Theme.DANGER, Theme.glowOn());
		Draw.heading(g, confirmTitle, x + 10, y + 9, Theme.text());
		List<String> lines = wrap(confirmText, w - 20);
		for (int i = 0; i < Math.min(3, lines.size()); i++) Draw.text(g, lines.get(i), x + 10, y + 24 + i * 10, Theme.muted());
		renderWidgets(g, dialogWidgets, mx, my);
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		double mx = e.x(), my = e.y();
		if (e.button() == 0 && clickFlag(mx, my)) return true;
		if (confirmYes != null) {
			for (Widget w : new ArrayList<>(dialogWidgets)) if (w.mouseClicked(mx, my, e.button())) return true;
			return true;
		}
		boolean handled = false;
		for (Widget w : widgets) {
			if (w.wantsFocus()) w.focused = false;
		}
		for (int i = widgets.size() - 1; i >= 0 && !handled; i--) {
			Widget w = widgets.get(i);
			if (!w.visible) continue;
			if (isInContent(w) && !inContentArea(mx, my)) continue;
			if (w.mouseClicked(mx, contentMouseY(w, my), e.button())) handled = true;
		}
		return handled || onBackgroundClick(mx, my, e.button());
	}

	protected boolean inContentArea(double mx, double my) { return true; }

	protected boolean onBackgroundClick(double mx, double my, int button) { return false; }

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		for (Widget w : widgets) w.mouseReleased(e.x(), contentMouseY(w, e.y()), e.button());
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		for (Widget w : widgets) w.mouseDragged(e.x(), contentMouseY(w, e.y()));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		int key = e.key();
		int mods = e.modifiers();
		if (confirmYes != null) {
			if (key == GLFW.GLFW_KEY_ESCAPE) closeDialog();
			if (key == GLFW.GLFW_KEY_ENTER) {
				Runnable r = confirmYes;
				closeDialog();
				r.run();
			}
			return true;
		}
		for (Widget w : widgets) if (w.focused && w.keyPressed(key, mods)) return true;
		if (shortcut(key, mods)) return true;
		return super.keyPressed(e);
	}

	/** Screen-specific keyboard shortcuts. */
	protected boolean shortcut(int key, int mods) { return false; }

	@Override
	public boolean charTyped(CharacterEvent e) {
		for (Widget w : widgets) if (w.focused && w.charTyped(e.codepoint())) return true;
		return super.charTyped(e);
	}

	protected boolean anyFieldFocused() {
		for (Widget w : widgets) if (w.focused && w.wantsFocus()) return true;
		return false;
	}

	@Override
	public void onClose() {
		ConfigManager.save();
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() { return false; }
}
