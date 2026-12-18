package dev.flay.streamgames.ui;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.config.StyleTheme;

/**
 * Colour access for every screen and the HUD. All values are derived live from the active
 * {@link StyleTheme} in the central config, so a change in the DESIGN tab updates everything at once.
 */
public final class Theme {
	private Theme() {}

	public static final int DANGER = 0xFFE5574F;
	public static final int WARN = 0xFFF2B544;
	public static final int GOLD = 0xFFFFD54A;
	public static final int TWITCH = 0xFF9B6BFF;

	public static StyleTheme t() { return ConfigManager.get().theme(); }

	// ---- smooth style transitions: colours blend from the previous style for ~350 ms
	private static StyleTheme from;
	private static long switchedAt;

	/** Switch the active style with a short colour cross-fade. */
	public static void switchTo(String name) {
		from = t().copy("_from");
		switchedAt = System.currentTimeMillis();
		ConfigManager.get().activeTheme = name;
		ConfigManager.changed();
	}

	private static int blend(int target, java.util.function.ToIntFunction<StyleTheme> get) {
		if (from == null) return target;
		float k = (System.currentTimeMillis() - switchedAt) / 350f;
		if (k >= 1f) { from = null; return target; }
		k = 1f - (1f - k) * (1f - k);
		return mix(get.applyAsInt(from), target, k);
	}

	public static boolean light() { return t().light; }
	public static int accent() { return blend(t().accent, x -> x.accent); }
	private static int bg() { return blend(t().background, x -> x.background); }
	private static int sf() { return blend(t().surface, x -> x.surface); }
	public static int radius() { return t().radius; }

	private static int opa(int c) {
		return withAlpha(c, (int) (255 * t().panelOpacity));
	}

	public static int window() { return opa(bg()); }
	public static int sidebar() { return mix(bg(), light() ? 0xFFFFFFFF : 0xFF000000, light() ? 0.6f : 0.25f); }
	/** Cards let a little of the moving background through. */
	public static int surface() { return withAlpha(sf(), (int) (255 * t().panelOpacity * (backgroundOn() ? 0.72f : 1f))); }
	public static int surface2() { return mix(sf(), light() ? 0xFF000000 : 0xFFFFFFFF, light() ? 0.04f : 0.04f); }
	public static int surface3() { return mix(sf(), light() ? 0xFF000000 : 0xFFFFFFFF, light() ? 0.09f : 0.09f); }
	public static int border() {
		return t().border == StyleTheme.Border.NONE ? 0 : withAlpha(blend(t().borderColor, x -> x.borderColor), 0xB0);
	}
	public static int primary() { return blend(t().primary, x -> x.primary); }
	public static int secondary() { return blend(t().secondary, x -> x.secondary); }
	public static int hover() { return blend(t().hover, x -> x.hover); }
	public static int glow() { return blend(t().glow, x -> x.glow); }
	public static boolean backgroundOn() { return ConfigManager.get().animatedBackground && !ConfigManager.get().reduceEffects; }
	public static boolean glowOn() { return ConfigManager.get().glowEffects && !ConfigManager.get().reduceEffects; }
	public static int text() { return blend(t().text, x -> x.text); }
	public static int muted() { return mix(t().text, t().background, 0.42f); }
	public static int faint() { return mix(t().text, t().background, 0.62f); }
	/** Text drawn on top of the accent colour. */
	public static int onAccent() {
		int a = accent();
		int lum = ((a >> 16) & 255) * 3 + ((a >> 8) & 255) * 6 + (a & 255);
		return lum > 1400 ? 0xFF0B1410 : 0xFFFFFFFF;
	}
	public static boolean shadowText() { return t().typography == StyleTheme.TextStyle.SHADOW; }
	public static boolean boldHeadings() { return t().typography == StyleTheme.TextStyle.BOLD_HEADINGS; }

	/** Animation speed factor for UI transitions (0 = instant). */
	public static float animSpeed() {
		float base = switch (t().animation) {
			case NONE -> 0f;
			case SMOOTH -> 8f;
			case SNAPPY -> 18f;
		};
		return base * Math.max(0.2f, ConfigManager.get().animationIntensity);
	}

	public static int accentA(int alpha) { return withAlpha(accent(), alpha); }

	public static int withAlpha(int color, int alpha) { return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0xFFFFFF); }

	public static int mix(int a, int b, float t) {
		int aa = a >>> 24, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
		int ba = b >>> 24, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
		return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
	}
}
