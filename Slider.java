package dev.flay.streamgames.ui.widget;

import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/** Label + value on top, slim track below. Arrow keys / scroll adjust by one step when hovered. */
public class Slider extends Widget {
	private final Supplier<String> label;
	private final double min, max, step;
	private final DoubleSupplier getter;
	private final DoubleConsumer setter;
	private final DoubleFunction<String> format;
	private boolean dragging;

	public Slider(int x, int y, int w, Supplier<String> label, double min, double max, double step,
				  DoubleSupplier getter, DoubleConsumer setter, DoubleFunction<String> format) {
		super(x, y, w, 22);
		this.label = label;
		this.searchText = label;
		this.min = min;
		this.max = max;
		this.step = step;
		this.getter = getter;
		this.setter = setter;
		this.format = format;
	}

	private double t() { return (getter.getAsDouble() - min) / (max - min); }

	@Override
	protected void draw(GuiGraphics g, int mx, int my, boolean hover) {
		String v = format.apply(getter.getAsDouble());
		int vw = Draw.font().width(v);
		int off = labelIcon(g, y - 1);
		Draw.text(g, Draw.fit(label.get(), w - vw - 6 - off), x + off, y, Theme.mix(Theme.text(), Theme.muted(), 0.4f));
		Draw.text(g, v, x + w - vw, y, Theme.accent());
		int ty = y + 14;
		Draw.round(g, x, ty, w, 4, 2, Theme.surface3());
		int fw = (int) (w * Math.max(0, Math.min(1, t())));
		Draw.round(g, x, ty, Math.max(4, fw), 4, 2, Theme.accentA(enabled ? 0xFF : 0x60));
		int kx = x + fw - 4;
		int k = hover || dragging ? 9 : 8;
		Draw.round(g, Math.max(x - 1, Math.min(x + w - k + 1, kx)), ty + 2 - k / 2, k, k, 4, 0xFFF4F7F8);
	}

	private void setFrom(double mx) {
		double t = Math.max(0, Math.min(1, (mx - x) / w));
		set(min + t * (max - min));
	}

	private void set(double v) {
		v = Math.round(v / step) * step;
		v = Math.max(min, Math.min(max, v));
		setter.accept(v);
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (!enabled || button != 0 || !isOver(mx, my)) return false;
		dragging = true;
		setFrom(mx);
		return true;
	}

	@Override
	public void mouseDragged(double mx, double my) {
		if (dragging) setFrom(mx);
	}

	@Override
	public void mouseReleased(double mx, double my, int button) { dragging = false; }

	public boolean scroll(double mx, double my, double amount) {
		if (!enabled || !isOver(mx, my)) return false;
		set(getter.getAsDouble() + Math.signum(amount) * step);
		return true;
	}

	@Override
	public boolean keyPressed(int key, int mods) {
		if (!focused) return false;
		if (key == GLFW.GLFW_KEY_LEFT) { set(getter.getAsDouble() - step); return true; }
		if (key == GLFW.GLFW_KEY_RIGHT) { set(getter.getAsDouble() + step); return true; }
		return false;
	}
}
