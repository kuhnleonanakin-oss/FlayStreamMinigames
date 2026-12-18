package dev.flay.streamgames.ui.widget;

import dev.flay.streamgames.core.ClientBridge;
import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.render.Icons;
import dev.flay.streamgames.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;

import java.util.function.Supplier;

public class Button extends Widget {
	/** TAB = navigation, BRAND = filled with {@link #brand}. */
	public enum Style { PRIMARY, SECONDARY, DANGER, GHOST, TAB, BRAND }

	private final Supplier<String> label;
	private final Runnable action;
	public Style style;
	public Supplier<Boolean> active = () -> false; // highlighted state (e.g. selected tab)

	public Button(int x, int y, int w, int h, Supplier<String> label, Style style, Runnable action) {
		super(x, y, w, h);
		this.label = label;
		this.searchText = label;
		this.style = style;
		this.action = action;
	}

	/** Colour of BRAND buttons. */
	public int brand = 0xFF9B6BFF;

	public Button brand(int color) {
		brand = color;
		return this;
	}

	@Override
	public Button icon(String name, int color) {
		super.icon(name, color);
		return this;
	}

	private long pressedAt;

	private static int onColor(int c) {
		int lum = ((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6 + (c & 255);
		return lum > 1350 ? 0xFF0B0F14 : 0xFFFFFFFF;
	}

	@Override
	protected void draw(GuiGraphics g, int mx, int my, boolean hover) {
		boolean on = active.get();
		int r = Theme.radius();
		int fill = style == Style.BRAND ? brand : Theme.accent();
		boolean filled = enabled && (style == Style.BRAND || style == Style.PRIMARY && Theme.t().buttons == dev.flay.streamgames.config.StyleTheme.ButtonStyle.FILLED);
		// short press animation: the button dips by one pixel
		int dip = System.currentTimeMillis() - pressedAt < 110 ? 1 : 0;
		int y = this.y + dip;
		int fg;
		if (filled) {
			int top = Theme.mix(fill, 0xFFFFFFFF, 0.12f + 0.16f * hoverAnim), bottom = Theme.mix(fill, 0xFF000000, 0.18f);
			Draw.roundV(g, x, y, w, h, r, top, bottom);
			if (Theme.glowOn() && h >= 16) Draw.gradientFrame(g, x, y, w, h, r, Theme.mix(fill, 0xFFFFFFFF, 0.35f), Theme.mix(fill, 0xFFFFFFFF, 0.35f), true);
			fg = onColor(Theme.mix(top, bottom, 0.5f));
		} else {
			int bg, border;
			switch (style) {
				case PRIMARY -> {
					boolean soft = Theme.t().buttons == dev.flay.streamgames.config.StyleTheme.ButtonStyle.SOFT;
					bg = Theme.accentA(soft ? 0x2A : 0x10); fg = Theme.accent(); border = soft ? Theme.accentA(0x60) : Theme.accent();
				}
				case DANGER -> { bg = Theme.mix(Theme.surface2(), Theme.DANGER, 0.28f); fg = 0xFFFFD9D5; border = Theme.withAlpha(Theme.DANGER, 0xA0); }
				case GHOST -> { bg = on ? Theme.withAlpha(Theme.primary(), 0x26) : 0; fg = on ? Theme.primary() : Theme.muted(); border = 0; }
				case TAB -> {
					bg = on ? Theme.mix(Theme.surface2(), Theme.accent(), 0.22f) : Theme.surface2();
					fg = Theme.text();
					border = on ? Theme.accent() : Theme.withAlpha(Theme.secondary(), 0x90);
				}
				default -> {
					bg = on ? Theme.mix(Theme.surface2(), Theme.accent(), 0.25f) : Theme.surface2();
					fg = on ? Theme.accent() : Theme.text();
					border = on ? Theme.accent() : Theme.border();
				}
			}
			if (!enabled) {
				bg = Theme.surface(); fg = Theme.faint(); border = Theme.withAlpha(Theme.border(), 0x50);
			} else if (hoverAnim > 0) {
				bg = (bg >>> 24) == 0 ? Theme.withAlpha(Theme.hover(), (int) (0x30 * hoverAnim)) : Theme.mix(bg, Theme.hover(), 0.22f * hoverAnim);
				if (style == Style.GHOST && !on) fg = Theme.mix(fg, Theme.text(), hoverAnim);
				if (!on && (border >>> 24) != 0) border = Theme.mix(border, Theme.hover(), hoverAnim);
			}
			Draw.panel(g, x, y, w, h, r, bg, border);
			if (on && style == Style.TAB && Theme.glowOn()) Draw.gradientFrame(g, x, y, w, h, r, border, border, true);
		}
		int ic = pixelIcon != null ? (h >= 20 ? 11 : 9) : 0;
		// long labels shrink first and are only cut off when they would become unreadable
		String full = label.get();
		int room = w - (ic > 0 ? ic + 11 : Math.min(8, w / 5));
		float k = Math.max(0.7f, Math.min(1f, room / (float) Math.max(1, Draw.font().width(full))));
		String s = Draw.fit(full, (int) Math.ceil(room / k));
		int textW = Math.round(Draw.font().width(s) * k);
		int total = textW + (ic > 0 ? ic + (s.isEmpty() ? 0 : 5) : 0);
		int tx = x + (w - total) / 2;
		if (ic > 0) {
			Icons.draw(g, pixelIcon, tx, y + (h - ic) / 2f, ic, !enabled ? Theme.faint() : pixelIconColor == 0 || filled ? fg : pixelIconColor);
			tx += ic + 5;
		}
		if (k < 1f) Draw.scaled(g, s, tx, y + (h - 8 * k) / 2f, k, fg, false, false);
		else Draw.text(g, s, tx, y + (h - 8) / 2, fg);
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (!enabled || button != 0 || !isOver(mx, my)) return false;
		ClientBridge.sound(ClientBridge.Sfx.CLICK);
		pressedAt = System.currentTimeMillis();
		action.run();
		return true;
	}
}
