package dev.flay.streamgames.ui.widget;

import dev.flay.streamgames.core.ClientBridge;
import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** "‹ value ›" selector: left half goes back, right half forward. */
public class Cycle<T> extends Widget {
	private final Supplier<String> label;
	private final List<T> values;
	private final Supplier<T> getter;
	private final Consumer<T> setter;
	private final Function<T, String> names;
	public Function<T, Integer> swatch; // optional colour square

	public Cycle(int x, int y, int w, Supplier<String> label, List<T> values, Supplier<T> getter, Consumer<T> setter, Function<T, String> names) {
		super(x, y, w, 26);
		this.label = label;
		this.searchText = label;
		this.values = values;
		this.getter = getter;
		this.setter = setter;
		this.names = names;
	}

	@Override
	protected void draw(GuiGraphics g, int mx, int my, boolean hover) {
		int off = labelIcon(g, y - 1);
		Draw.text(g, Draw.fit(label.get(), w - off), x + off, y, Theme.mix(Theme.text(), Theme.muted(), 0.4f));
		int by = y + 11;
		int bh = h - 11;
		Draw.panel(g, x, by, w, bh, Theme.radius(), hover ? Theme.surface3() : Theme.surface2(), Theme.border());
		boolean leftHover = hover && mx < x + w / 2;
		Draw.text(g, "‹", x + 6, by + (bh - 8) / 2, hover && leftHover ? Theme.accent() : Theme.muted());
		Draw.right(g, "›", x + w - 6, by + (bh - 8) / 2, hover && !leftHover ? Theme.accent() : Theme.muted());
		T v = getter.get();
		String s = Draw.fit(names.apply(v), w - 30);
		int sw = Draw.font().width(s);
		int cx = x + w / 2;
		if (swatch != null) {
			Draw.round(g, cx - sw / 2 - 6, by + (bh - 6) / 2, 6, 6, 2, swatch.apply(v));
			Draw.text(g, s, cx - sw / 2 + 4, by + (bh - 8) / 2, Theme.text());
		} else {
			Draw.center(g, s, cx, by + (bh - 8) / 2, Theme.text());
		}
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (!enabled || !isOver(mx, my) || my < y + 11) return false;
		int i = values.indexOf(getter.get());
		int dir = (mx < x + w / 2.0) ^ (button == 1) ? -1 : 1;
		int n = values.size();
		setter.accept(values.get(((i + dir) % n + n) % n));
		ClientBridge.sound(ClientBridge.Sfx.CLICK);
		return true;
	}
}
