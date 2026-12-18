package dev.flay.streamgames.config;

/** A complete, saveable visual theme. Every screen and the HUD read their colours from the active one. */
public class StyleTheme {
	public enum Border { NONE, SUBTLE, ACCENT }
	public enum ButtonStyle { FILLED, SOFT, OUTLINE }
	public enum TextStyle { CLEAN, SHADOW, BOLD_HEADINGS }
	public enum Animation { NONE, SMOOTH, SNAPPY }

	public String name = "Emerald Dark";
	public boolean light = false;
	/** Switches, sliders, values and the start button. */
	public int accent = 0xFF35D07F;
	/** Selected items and headings. 0 = derived from the accent (older configs). */
	public int primary;
	/** Second colour of frames and quiet buttons. */
	public int secondary;
	public int borderColor;
	public int hover;
	public int glow;
	public int background = 0xFF0E1216;
	public int surface = 0xFF151A20;
	public int text = 0xFFE7EEF2;
	public int radius = 4;
	public Border border = Border.SUBTLE;
	public ButtonStyle buttons = ButtonStyle.SOFT;
	public TextStyle typography = TextStyle.CLEAN;
	public Animation animation = Animation.SMOOTH;
	public float panelOpacity = 0.95f;
	/** Blur the game behind the window (Glass style). */
	public boolean blur = false;

	public StyleTheme copy(String newName) {
		StyleTheme t = new StyleTheme();
		t.name = newName; t.light = light; t.accent = accent; t.background = background; t.surface = surface;
		t.primary = primary; t.secondary = secondary; t.borderColor = borderColor; t.hover = hover; t.glow = glow;
		t.text = text; t.radius = radius; t.border = border; t.buttons = buttons; t.typography = typography;
		t.animation = animation; t.panelOpacity = panelOpacity; t.blur = blur;
		return t;
	}

	public static StyleTheme preset(String name, int accent, boolean light) {
		StyleTheme t = new StyleTheme();
		t.name = name;
		t.accent = accent;
		t.light = light;
		if (light) {
			t.background = 0xFFF1F4F2;
			t.surface = 0xFFFFFFFF;
			t.text = 0xFF14201A;
		}
		return t;
	}

	void sanitize() {
		if (name == null || name.isBlank()) name = "Theme";
		radius = Math.max(0, Math.min(8, radius));
		panelOpacity = HudLayout.clampF(panelOpacity, 0.5f, 1f);
		if (border == null) border = Border.SUBTLE;
		if (buttons == null) buttons = ButtonStyle.FILLED;
		if (typography == null) typography = TextStyle.CLEAN;
		if (animation == null) animation = Animation.SMOOTH;
		accent |= 0xFF000000;
		background |= 0xFF000000;
		surface |= 0xFF000000;
		text |= 0xFF000000;
		if (primary == 0) primary = accent;
		if (secondary == 0) secondary = accent;
		if (borderColor == 0) borderColor = border == Border.ACCENT ? accent : mix(surface, light ? 0xFF000000 : 0xFFFFFFFF, 0.12f);
		if (hover == 0) hover = primary;
		if (glow == 0) glow = primary;
		primary |= 0xFF000000; secondary |= 0xFF000000; borderColor |= 0xFF000000; hover |= 0xFF000000; glow |= 0xFF000000;
	}

	/** The nine colours of the DESIGN tab. */
	public enum Slot {
		PRIMARY, SECONDARY, ACCENT, BACKGROUND, PANEL, BORDER, TEXT, HOVER, GLOW;

		public int get(StyleTheme t) {
			return switch (this) {
				case PRIMARY -> t.primary; case SECONDARY -> t.secondary; case ACCENT -> t.accent;
				case BACKGROUND -> t.background; case PANEL -> t.surface; case BORDER -> t.borderColor;
				case TEXT -> t.text; case HOVER -> t.hover; case GLOW -> t.glow;
			};
		}

		public void set(StyleTheme t, int rgb) {
			int c = rgb | 0xFF000000;
			switch (this) {
				case PRIMARY -> t.primary = c; case SECONDARY -> t.secondary = c; case ACCENT -> t.accent = c;
				case BACKGROUND -> t.background = c; case PANEL -> t.surface = c; case BORDER -> t.borderColor = c;
				case TEXT -> t.text = c; case HOVER -> t.hover = c; case GLOW -> t.glow = c;
			}
		}
	}

	static int mix(int a, int b, float k) {
		int r = 0xFF;
		for (int s = 16; s >= 0; s -= 8) r = r << 8 | Math.round(((a >> s) & 255) * (1 - k) + ((b >> s) & 255) * k);
		return r;
	}
}
