package dev.flay.streamgames.ui.tab;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.render.Icons;
import dev.flay.streamgames.ui.DashboardScreen;
import dev.flay.streamgames.ui.Theme;
import dev.flay.streamgames.ui.widget.Button;
import dev.flay.streamgames.ui.widget.Cycle;
import dev.flay.streamgames.ui.widget.Slider;
import dev.flay.streamgames.ui.widget.TextField;
import dev.flay.streamgames.ui.widget.Toggle;
import dev.flay.streamgames.ui.widget.Widget;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * One page of the dashboard. Builds its widgets into a scrollable content area and gets helper
 * factories that automatically persist through {@link ConfigManager#changed()}.
 */
public abstract class Tab {
	protected DashboardScreen screen;
	protected int x, y, w, h;
	/** Total height of the content (for scrolling). */
	public int contentHeight;
	protected final List<Widget> widgets = new ArrayList<>();
	protected final List<Object[]> labels = new ArrayList<>(); // {Supplier<String>, x, y, color, heading}

	public abstract String titleKey();

	public abstract String subtitleKey();

	/** Name of the pixel icon in the navigation. */
	public abstract String icon();

	protected abstract void build();

	/** Extra drawing in content coordinates (already scrolled), behind the widgets. */
	protected void draw(GuiGraphics g, int mx, int my) {}

	/** Return true when live data changed and the widgets must be rebuilt (checked every frame). */
	public boolean needsRebuild() { return false; }

	/** Drawing on top of the widgets. */
	public void drawOver(GuiGraphics g, int mx, int my) {}

	public final List<Widget> build(DashboardScreen s, int x, int y, int w, int h) {
		this.screen = s;
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		widgets.clear();
		labels.clear();
		cards.clear();
		contentHeight = 0;
		build();
		for (Widget wd : widgets) contentHeight = Math.max(contentHeight, wd.y + wd.h - y + 6);
		for (Card c : cards) contentHeight = Math.max(contentHeight, c.y + c.h - y + 6);
		for (Object[] l : labels) contentHeight = Math.max(contentHeight, (int) l[2] + 14 - y);
		return widgets;
	}

	public final void render(GuiGraphics g, int mx, int my) {
		for (Card c : cards) c.draw(g);
		for (Object[] l : labels) {
			@SuppressWarnings("unchecked") String s = ((Supplier<String>) l[0]).get();
			int c = (int) l[3] == 1 ? Theme.accent() : (int) l[3] == 2 ? Theme.muted() : (int) l[3];
			if ((boolean) l[4]) {
				Draw.heading(g, s, (int) l[1], (int) l[2], c);
				Draw.hline(g, (int) l[1] + Draw.font().width(s) + 6, (int) l[2] + 4, Math.max(0, x + w - ((int) l[1] + Draw.font().width(s) + 6)), Theme.withAlpha(Theme.text(), 0x14));
			} else {
				Draw.text(g, s, (int) l[1], (int) l[2], c);
			}
		}
		draw(g, mx, my);
	}

	// ------------------------------------------------------------------ cards

	/** Which theme colours a card frame runs between. */
	protected enum Tone { VIOLET, BLUE, GREEN }

	protected static int tone(Tone t) {
		return switch (t) {
			case VIOLET -> Theme.primary();
			case BLUE -> Theme.secondary();
			case GREEN -> Theme.accent();
		};
	}

	private static final class Card {
		int x, y, w, h;
		String key, icon;
		Tone tone;

		void draw(GuiGraphics g) {
			int c = tone(tone), end = tone == Tone.VIOLET ? Theme.secondary() : tone == Tone.BLUE ? Theme.accent() : Theme.mix(Theme.accent(), Theme.secondary(), 0.5f);
			int r = Theme.radius() + 1;
			Draw.round(g, x, y, w, h, r, Theme.mix(Theme.surface(), Theme.withAlpha(c, Theme.surface() >>> 24), 0.05f));
			if (Theme.t().border != dev.flay.streamgames.config.StyleTheme.Border.NONE) Draw.gradientFrame(g, x, y, w, h, r, c, end, Theme.glowOn() && Theme.t().border == dev.flay.streamgames.config.StyleTheme.Border.ACCENT);
			if (key == null) return;
			Icons.draw(g, icon, x + 8, y + 6, 11, c);
			Draw.heading(g, Lang.t(key), x + 24, y + 8, c);
			Draw.hline(g, x + 8, y + 20, w - 16, Theme.withAlpha(c, 0x40));
		}
	}

	private final List<Card> cards = new ArrayList<>();
	private Card open;

	/** Starts a framed card; until {@link #endCard} all layout helpers work inside its padding. */
	protected int beginCard(String key, String icon, Tone tone, int yy) {
		open = new Card();
		open.x = x;
		open.y = yy;
		open.w = w;
		open.key = key;
		open.icon = icon;
		open.tone = tone;
		x += 8;
		w -= 16;
		return yy + (key == null ? 7 : 26);
	}

	/** @param yy first free line inside the card; returns the y for the next card */
	protected int endCard(int yy) {
		x -= 8;
		w += 16;
		open.h = yy - open.y + 2;
		cards.add(open);
		return yy + 10;
	}

	// ------------------------------------------------------------------ layout helpers

	protected int half() { return (w - 10) / 2; }

	protected int col2() { return x + half() + 10; }

	protected <T extends Widget> T add(T wd) {
		widgets.add(wd);
		return wd;
	}

	protected int section(String key, int yy) {
		labels.add(new Object[]{(Supplier<String>) () -> Lang.t(key), x, yy, 1, true});
		return yy + 14;
	}

	protected int section(String key, int xx, int yy) {
		labels.add(new Object[]{(Supplier<String>) () -> Lang.t(key), xx, yy, 1, true});
		return yy + 14;
	}

	protected void note(Supplier<String> text, int xx, int yy) {
		labels.add(new Object[]{text, xx, yy, 2, false});
	}

	/** Wrapped muted note; returns the y below it. */
	protected int noteWrapped(Supplier<String> text, int xx, int yy, int width) {
		List<String> lines = dev.flay.streamgames.ui.BaseScreen.wrap(text.get(), width);
		for (int i = 0; i < lines.size(); i++) {
			final int idx = i;
			labels.add(new Object[]{(Supplier<String>) () -> {
				List<String> l = dev.flay.streamgames.ui.BaseScreen.wrap(text.get(), width);
				return idx < l.size() ? l.get(idx) : "";
			}, xx, yy + i * 10, 2, false});
		}
		return yy + lines.size() * 10 + 2;
	}

	protected Toggle toggle(int xx, int yy, int ww, String key, BooleanSupplier get, Consumer<Boolean> set) {
		Toggle t = add(new Toggle(xx, yy, ww, () -> Lang.t(key), get, v -> {
			set.accept(v);
			ConfigManager.changed();
		}));
		tip(t, key);
		return t;
	}

	protected Slider slider(int xx, int yy, int ww, String key, double min, double max, double step, DoubleSupplier get, DoubleConsumer set, DoubleFunction<String> fmt) {
		Slider s = add(new Slider(xx, yy, ww, () -> Lang.t(key), min, max, step, get, v -> {
			set.accept(v);
			ConfigManager.changed();
		}, fmt));
		tip(s, key);
		return s;
	}

	protected <T> Cycle<T> cycle(int xx, int yy, int ww, String key, List<T> values, Supplier<T> get, Consumer<T> set, Function<T, String> names) {
		Cycle<T> c = add(new Cycle<>(xx, yy, ww, () -> Lang.t(key), values, get, v -> {
			set.accept(v);
			ConfigManager.changed();
			screen.rebuildSoon();
		}, names));
		tip(c, key);
		return c;
	}

	protected TextField field(int xx, int yy, int ww, String key, Supplier<String> get, Consumer<String> set, String placeholderKey) {
		TextField f = add(new TextField(xx, yy, ww, key == null ? null : () -> Lang.t(key), get, v -> {
			set.accept(v);
			ConfigManager.changed();
		}, () -> placeholderKey == null ? "" : Lang.t(placeholderKey)));
		if (key != null) tip(f, key);
		return f;
	}

	protected Button button(int xx, int yy, int ww, int hh, Supplier<String> label, Button.Style style, Runnable action) {
		return add(new Button(xx, yy, ww, hh, label, style, action));
	}

	protected Button button(int xx, int yy, int ww, String key, Button.Style style, Runnable action) {
		return add(new Button(xx, yy, ww, 18, () -> Lang.t(key), style, action));
	}

	private void tip(Widget wd, String key) {
		String tk = key + ".tip";
		wd.tip(() -> {
			String t = Lang.t(tk);
			return t.equals(tk) ? null : t;
		});
	}

	public static String pct(double v) { return Math.round(v * 100) + "%"; }

	public static String secs(double v) {
		int s = (int) Math.round(v);
		return s >= 60 ? (s / 60) + "m " + (s % 60 > 0 ? (s % 60) + "s" : "") : s + "s";
	}

	/** Helper card background in content space. */
	protected static void card(GuiGraphics g, int x, int y, int w, int h) {
		Draw.panel(g, x, y, w, h, Theme.radius() + 1, Theme.surface(), Theme.border());
	}

	protected static void toast(String s) { dev.flay.streamgames.core.StreamGames.manager().toast(s); }
}
