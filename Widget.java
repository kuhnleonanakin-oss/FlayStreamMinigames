package dev.flay.streamgames.ui.widget;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Minimal widget base used by all Flay screens. Screens forward raw input to their widgets, which
 * keeps the UI independent of vanilla widget APIs that change between Minecraft versions.
 */
public abstract class Widget {
	public int x, y, w, h;
	public boolean visible = true;
	public boolean enabled = true;
	public boolean focused = false;
	protected float hoverAnim;

	protected Widget(int x, int y, int w, int h) {
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
	}

	public boolean isOver(double mx, double my) {
		return visible && mx >= x && my >= y && mx < x + w && my < y + h;
	}

	public final void render(GuiGraphics g, int mx, int my, float dt) {
		if (!visible) return;
		boolean hover = enabled && isOver(mx, my);
		float sp = dev.flay.streamgames.ui.Theme.animSpeed();
		hoverAnim = sp <= 0 ? (hover ? 1f : 0f) : Math.max(0f, Math.min(1f, hoverAnim + (hover ? dt : -dt) * sp));
		draw(g, mx, my, hover);
	}

	protected abstract void draw(GuiGraphics g, int mx, int my, boolean hover);

	/** @return true if the click was consumed */
	public boolean mouseClicked(double mx, double my, int button) { return false; }

	public void mouseReleased(double mx, double my, int button) {}

	public void mouseDragged(double mx, double my) {}

	public boolean keyPressed(int key, int mods) { return false; }

	public boolean charTyped(int codepoint) { return false; }

	public boolean wantsFocus() { return false; }

	/** Optional pixel icon in front of the label (switches, sliders and selectors). */
	public String pixelIcon;
	public int pixelIconColor;

	public Widget icon(String name, int color) {
		pixelIcon = name;
		pixelIconColor = color;
		return this;
	}

	/** Draws the label icon and returns how far the label moves to the right. */
	protected int labelIcon(GuiGraphics g, int iy) {
		if (pixelIcon == null) return 0;
		dev.flay.streamgames.render.Icons.draw(g, pixelIcon, x, iy, 9, pixelIconColor);
		return 14;
	}

	/** Text used by the settings search. */
	public java.util.function.Supplier<String> searchText;

	public String searchLabel() { return searchText == null ? null : searchText.get(); }

	/** Optional hover tooltip (shown when tooltips are enabled in Settings). */
	public java.util.function.Supplier<String> tooltip;

	public Widget tip(java.util.function.Supplier<String> t) {
		this.tooltip = t;
		return this;
	}
}
