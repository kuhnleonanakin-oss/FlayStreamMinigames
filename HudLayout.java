package dev.flay.streamgames.config;

/** Position, size and content of the in-game HUD. Positions are fractions of the screen (0..1). */
public class HudLayout {
	public enum Align { LEFT, RIGHT }
	public enum Anim { NONE, SLIDE, FADE, POP }

	/** Built-in HUD looks. */
	public static final String[] PRESETS = {"Modern", "Minimal", "Neon", "Dark", "Clean", "Premium"};

	// ---- HUD style (independent from the menu style)
	public String preset = "Modern";
	public int bgColor = 0x0C1826;
	public int accentColor = 0x2EE6F0;
	public int textColor = 0xE6F7FF;
	public int borderColor = 0x2EE6F0;
	public int borderWidth = 1;
	public int radius = 5;
	public boolean shadow = true;
	public boolean glow = false;
	public Anim anim = Anim.SLIDE;
	/** Locked HUD elements cannot be dragged in the editor. */
	public boolean locked = false;

	// participant box (default: top right)
	public float boxX = 1f;          // fraction of free horizontal space (1 = right edge)
	public float boxY = 0f;
	public int boxWidth = 175;
	public float scale = 1f;
	public float opacity = 0.92f;
	public float textScale = 1f;
	public int spacing = 2;
	public Align align = Align.LEFT;
	public int maxRows = 8;
	public boolean showTimer = true;
	public boolean showPrize = true;
	public boolean showJoinHint = true;
	public boolean showProgress = true;
	public boolean showList = true;
	public boolean showHeads = false;
	public boolean showStatus = true;

	// compact arena (when games are not fullscreen)
	public float arenaX = 1f;
	public float arenaY = 1f;
	public int arenaWidth = 260;

	// notifications (toasts)
	public boolean toasts = true;
	public float toastX = 0.5f;
	public float toastY = 0.08f;
	public int toastSeconds = 4;

	public HudLayout copy() {
		HudLayout c = new HudLayout();
		c.boxX = boxX; c.boxY = boxY; c.boxWidth = boxWidth; c.scale = scale; c.opacity = opacity;
		c.textScale = textScale; c.spacing = spacing; c.align = align; c.maxRows = maxRows;
		c.showTimer = showTimer; c.showPrize = showPrize; c.showJoinHint = showJoinHint; c.showProgress = showProgress;
		c.showList = showList; c.showHeads = showHeads; c.showStatus = showStatus;
		c.arenaX = arenaX; c.arenaY = arenaY; c.arenaWidth = arenaWidth;
		c.toasts = toasts; c.toastX = toastX; c.toastY = toastY; c.toastSeconds = toastSeconds;
		c.copyStyleFrom(this);
		c.locked = locked;
		return c;
	}

	/** Copies only the look (colours, border, corners, effects, animation, transparency, font size). */
	public void copyStyleFrom(HudLayout o) {
		preset = o.preset; bgColor = o.bgColor; accentColor = o.accentColor; textColor = o.textColor;
		borderColor = o.borderColor; borderWidth = o.borderWidth; radius = o.radius; shadow = o.shadow;
		glow = o.glow; anim = o.anim; opacity = o.opacity; textScale = o.textScale;
	}

	/** Applies one of the built-in looks. */
	public void applyPreset(String name) {
		preset = name;
		textScale = 1f;
		switch (name) {
			case "Minimal" -> set(0x101214, 0xE6E8EB, 0xF2F4F6, 0x000000, 0, 2, false, false, Anim.FADE, 0.78f);
			case "Neon" -> set(0x0A0614, 0xFF3EC8, 0xF6E9FF, 0xFF3EC8, 2, 4, false, true, Anim.POP, 0.92f);
			case "Dark" -> set(0x000000, 0x35D07F, 0xFFFFFF, 0x1E1E1E, 1, 3, true, false, Anim.SLIDE, 0.95f);
			case "Clean" -> set(0xF4F6F8, 0x2F6FED, 0x1A1F26, 0xD8DEE6, 1, 8, true, false, Anim.FADE, 0.96f);
			case "Premium" -> set(0x14110A, 0xFFD54A, 0xFFF6DC, 0xC9A23A, 2, 6, true, true, Anim.SLIDE, 0.94f);
			default -> { preset = "Modern"; set(0x0C1826, 0x2EE6F0, 0xE6F7FF, 0x2EE6F0, 1, 5, true, false, Anim.SLIDE, 0.92f); }
		}
	}

	private void set(int bg, int accent, int text, int border, int bw, int r, boolean sh, boolean gl, Anim a, float op) {
		bgColor = bg; accentColor = accent; textColor = text; borderColor = border; borderWidth = bw; radius = r;
		shadow = sh; glow = gl; anim = a; opacity = op;
	}

	public void resetBox() {
		HudLayout d = new HudLayout();
		boxX = d.boxX; boxY = d.boxY; boxWidth = d.boxWidth; scale = d.scale; opacity = d.opacity;
		textScale = d.textScale; spacing = d.spacing; align = d.align; maxRows = d.maxRows;
	}

	public void resetArena() {
		HudLayout d = new HudLayout();
		arenaX = d.arenaX; arenaY = d.arenaY; arenaWidth = d.arenaWidth;
	}

	public void resetToasts() {
		HudLayout d = new HudLayout();
		toasts = d.toasts; toastX = d.toastX; toastY = d.toastY; toastSeconds = d.toastSeconds;
	}

	void sanitize() {
		boxX = clampF(boxX, 0, 1); boxY = clampF(boxY, 0, 1);
		arenaX = clampF(arenaX, 0, 1); arenaY = clampF(arenaY, 0, 1);
		toastX = clampF(toastX, 0, 1); toastY = clampF(toastY, 0, 1);
		boxWidth = Math.max(110, Math.min(260, boxWidth));
		arenaWidth = Math.max(160, Math.min(480, arenaWidth));
		scale = clampF(scale, 0.4f, 2f);
		opacity = clampF(opacity, 0.2f, 1f);
		textScale = clampF(textScale, 0.75f, 1.5f);
		spacing = Math.max(0, Math.min(8, spacing));
		maxRows = Math.max(0, Math.min(15, maxRows));
		toastSeconds = Math.max(1, Math.min(15, toastSeconds));
		if (align == null) align = Align.LEFT;
		if (anim == null) anim = Anim.SLIDE;
		if (preset == null) preset = "Custom";
		borderWidth = Math.max(0, Math.min(3, borderWidth));
		radius = Math.max(0, Math.min(10, radius));
		bgColor &= 0xFFFFFF; accentColor &= 0xFFFFFF; textColor &= 0xFFFFFF; borderColor &= 0xFFFFFF;
	}

	static float clampF(float v, float lo, float hi) { return Float.isNaN(v) ? lo : Math.max(lo, Math.min(hi, v)); }
}
