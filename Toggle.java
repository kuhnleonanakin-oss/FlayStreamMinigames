package dev.flay.streamgames.ui.widget;

import dev.flay.streamgames.core.ClientBridge;
import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Label on the left, animated switch on the right. */
public class Toggle extends Widget {
	private final Supplier<String> label;
	private final BooleanSupplier getter;
	private final Consumer<Boolean> setter;
	private float knob = -1;

	public Toggle(int x, int y, int w, Supplier<String> label, BooleanSupplier getter, Consumer<Boolean> setter) {
		super(x, y, w, 14);
		this.label = label;
		this.searchText = label;
		this.getter = getter;
		this.setter = setter;
	}

	@Override
	protected void draw(GuiGraphics g, int mx, int my, boolean hover) {
		boolean on = getter.getAsBoolean();
		if (knob < 0) knob = on ? 1 : 0;
		knob += ((on ? 1 : 0) - knob) * 0.35f;
		int sw = 22, sh = 11;
		int sx = x + w - sw, sy = y + (h - sh) / 2;
		int off = labelIcon(g, y + 2);
		Draw.text(g, Draw.fit(label.get(), w - sw - 6 - off), x + off, y + 3, hover ? Theme.text() : Theme.mix(Theme.text(), Theme.muted(), 0.3f));
		Draw.round(g, sx, sy, sw, sh, 5, Theme.mix(Theme.surface3(), Theme.accent(), knob));
		int kx = (int) (sx + 1 + knob * (sw - sh));
		Draw.round(g, kx, sy + 1, sh - 2, sh - 2, 4, enabled ? 0xFFF4F7F8 : Theme.faint());
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (!enabled || button != 0 || !isOver(mx, my)) return false;
		ClientBridge.sound(ClientBridge.Sfx.CLICK);
		setter.accept(!getter.getAsBoolean());
		return true;
	}
}
