package dev.flay.streamgames.render;

import dev.flay.streamgames.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Small drawing toolkit: rounded panels, pills, scaled text, progress bars. */
public final class Draw {
	private Draw() {}

	public static Font font() { return Minecraft.getInstance().font; }

	/** Filled rounded rectangle (radius 0-6 px), drawn as horizontal spans. */
	public static void round(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
		if (w <= 0 || h <= 0) return;
		r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
		if (r == 0) {
			g.fill(x, y, x + w, y + h, color);
			return;
		}
		g.fill(x, y + r, x + w, y + h - r, color);
		for (int i = 0; i < r; i++) {
			double dy = r - i - 0.5;
			int inset = (int) Math.round(r - Math.sqrt(r * r - dy * dy));
			g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
			g.fill(x + inset, y + h - i - 1, x + w - inset, y + h - i, color);
		}
	}

	/** Rounded panel with a 1px border. */
	public static void panel(GuiGraphics g, int x, int y, int w, int h, int r, int fill, int border) {
		if ((border >>> 24) == 0) {
			round(g, x, y, w, h, r, fill);
			return;
		}
		if ((fill >>> 24) < 0xC0) { // see-through: the border must not shine through the inside
			round(g, x, y, w, h, r, fill);
			gradientFrame(g, x, y, w, h, r, border, border, false);
			return;
		}
		round(g, x, y, w, h, r, border);
		round(g, x + 1, y + 1, w - 2, h - 2, Math.max(0, r - 1), fill);
	}

	/** Rounded rectangle with a vertical gradient. */
	public static void roundV(GuiGraphics g, int x, int y, int w, int h, int r, int top, int bottom) {
		r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
		for (int i = 0; i < h; i++) {
			int d = Math.min(i, h - 1 - i);
			int inset = 0;
			if (d < r) {
				double dy = r - d - 0.5;
				inset = (int) Math.round(r - Math.sqrt(r * r - dy * dy));
			}
			g.fill(x + inset, y + i, x + w - inset, y + i + 1, Theme.mix(top, bottom, h <= 1 ? 0 : i / (float) (h - 1)));
		}
	}

	/** 1px frame whose colour runs from left to right, with an optional soft glow around it. */
	public static void gradientFrame(GuiGraphics g, int x, int y, int w, int h, int r, int left, int right, boolean glow) {
		if (glow) for (int i = 1; i <= 3; i++) frameAt(g, x - i, y - i, w + i * 2, h + i * 2, r + i, Theme.withAlpha(left, 0x2C / i), Theme.withAlpha(right, 0x2C / i));
		frameAt(g, x, y, w, h, r, left, right);
	}

	private static void frameAt(GuiGraphics g, int x, int y, int w, int h, int r, int left, int right) {
		int inset = Math.max(1, r / 2 + (r > 2 ? 1 : 0));
		int seg = Math.max(4, w / 24);
		for (int i = inset; i < w - inset; i += seg) {
			int c = Theme.mix(left, right, i / (float) w), e = Math.min(w - inset, i + seg);
			g.fill(x + i, y, x + e, y + 1, c);
			g.fill(x + i, y + h - 1, x + e, y + h, c);
		}
		for (int i = 1; i < inset; i++) { // corners
			g.fill(x + i, y + inset - i, x + i + 1, y + inset - i + 1, left);
			g.fill(x + i, y + h - 1 - inset + i, x + i + 1, y + h - inset + i, left);
			g.fill(x + w - 1 - i, y + inset - i, x + w - i, y + inset - i + 1, right);
			g.fill(x + w - 1 - i, y + h - 1 - inset + i, x + w - i, y + h - inset + i, right);
		}
		g.fill(x, y + inset, x + 1, y + h - inset, left);
		g.fill(x + w - 1, y + inset, x + w, y + h - inset, right);
	}

	/** Soft drop shadow under a panel. */
	public static void shadow(GuiGraphics g, int x, int y, int w, int h, int r) {
		for (int i = 4; i >= 1; i--) round(g, x - i, y - i + 2, w + i * 2, h + i * 2, r + i, (0x07 * (5 - i)) << 24);
	}

	public static void text(GuiGraphics g, String s, int x, int y, int color) {
		g.drawString(font(), s, x, y, color, Theme.shadowText());
	}

	public static void textShadow(GuiGraphics g, String s, int x, int y, int color) {
		g.drawString(font(), s, x, y, color, true);
	}

	public static void center(GuiGraphics g, String s, int cx, int y, int color) {
		g.drawString(font(), s, cx - font().width(s) / 2, y, color, Theme.shadowText());
	}

	public static void right(GuiGraphics g, String s, int rx, int y, int color) {
		g.drawString(font(), s, rx - font().width(s), y, color, Theme.shadowText());
	}

	public static void scaled(GuiGraphics g, String s, float x, float y, float scale, int color, boolean centered, boolean shadow) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		int dx = centered ? -font().width(s) / 2 : 0;
		g.drawString(font(), s, dx, 0, color, shadow);
		g.pose().popMatrix();
	}

	/** Cuts a string to fit a width, adding "…". */
	public static String fit(String s, int maxWidth) {
		Font f = font();
		if (f.width(s) <= maxWidth) return s;
		String dots = "…";
		int w = maxWidth - f.width(dots);
		StringBuilder b = new StringBuilder();
		for (char c : s.toCharArray()) {
			if (f.width(b.toString() + c) > w) break;
			b.append(c);
		}
		return b + dots;
	}

	/** Small rounded status pill; returns its width. */
	public static int pill(GuiGraphics g, String s, int x, int y, int color) {
		int w = font().width(s) + 12;
		round(g, x, y, w, 11, 5, Theme.withAlpha(color, 0x1E));
		round(g, x + 3, y + 4, 3, 3, 1, color);
		text(g, s, x + 8, y + 2, color);
		return w;
	}

	/** Section heading (bold when the theme's typography asks for it). */
	public static void heading(GuiGraphics g, String s, int x, int y, int color) {
		if (Theme.boldHeadings()) g.drawString(font(), net.minecraft.network.chat.Component.literal(s).withStyle(net.minecraft.ChatFormatting.BOLD), x, y, color, false);
		else text(g, s, x, y, color);
	}

	public static int pillWidth(String s) { return font().width(s) + 12; }

	public static void progress(GuiGraphics g, int x, int y, int w, int h, float t, int color) {
		round(g, x, y, w, h, h / 2, Theme.surface3());
		int fw = (int) (w * Math.max(0f, Math.min(1f, t)));
		if (fw > 0) round(g, x, y, Math.max(h, fw), h, h / 2, color);
	}

	public static void hline(GuiGraphics g, int x, int y, int w, int color) { g.fill(x, y, x + w, y + 1, color); }

	public static String time(long seconds) {
		if (seconds < 0) return "–:––";
		long h = seconds / 3600, m = (seconds % 3600) / 60, s = seconds % 60;
		return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%d:%02d", m, s);
	}
}
