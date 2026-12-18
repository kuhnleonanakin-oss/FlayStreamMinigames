package dev.flay.streamgames.ui.tab;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.config.ModConfig;
import dev.flay.streamgames.config.StyleTheme;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.ui.Theme;
import dev.flay.streamgames.ui.widget.Button;
import dev.flay.streamgames.ui.widget.TextField;
import net.minecraft.client.gui.GuiGraphics;

import java.awt.Color;
import java.util.Arrays;

/**
 * DESIGN: ready-made designs and the nine colours of the whole interface. Every change is visible
 * at once in all menus, is saved, and never alters the built-in designs (they are copied first).
 */
public class DesignTab extends Tab {
	private static StyleTheme.Slot slot = StyleTheme.Slot.PRIMARY;
	private static String hexTyping;
	/** Hue and saturation are remembered so that a grey or black colour keeps its position. */
	private static final float[] hsb = new float[3];
	private static int hsbFor = -1;

	private static final int[] PALETTE = {0xB14CFF, 0x7A5CFF, 0x3D8BFF, 0x25C8F4, 0x2EE6A8, 0x3BE05A, 0xC6E03B, 0xFFD54A, 0xFF8A3D, 0xFF4A4A, 0xFF3EC8, 0xF4F2FF, 0x8A8FA8, 0x0E0F26, 0x060616};

	private int stylesY, slotsY, previewY, editY;
	private int builtNames;
	private String builtTheme = "";

	@Override public String titleKey() { return "nav.design"; }
	@Override public String subtitleKey() { return "sub.design"; }
	@Override public String icon() { return "palette"; }

	/** The own design appears in the list as soon as the first colour was changed. */
	@Override
	public boolean needsRebuild() { return names().length != builtNames || !ConfigManager.get().activeTheme.equals(builtTheme); }

	private static String[] names() {
		if (ConfigManager.get().findTheme(ModConfig.CUSTOM) == null) return ModConfig.STYLE_NAMES;
		String[] n = Arrays.copyOf(ModConfig.STYLE_NAMES, ModConfig.STYLE_NAMES.length + 1);
		n[n.length - 1] = ModConfig.CUSTOM;
		return n;
	}

	private static int current() { return slot.get(ConfigManager.get().theme()) & 0xFFFFFF; }

	private static float[] hsb() {
		int c = current();
		if (c != hsbFor) {
			float[] n = Color.RGBtoHSB((c >> 16) & 255, (c >> 8) & 255, c & 255, null);
			if (n[1] > 0.01f && n[2] > 0.01f) hsb[0] = n[0];
			if (n[2] > 0.01f) hsb[1] = n[1];
			hsb[2] = n[2];
			hsbFor = c;
		}
		return hsb;
	}

	private static void setColor(int rgb) {
		slot.set(ConfigManager.get().editableTheme(), rgb);
		ConfigManager.changed();
	}

	private static void setHsb(int i, double v) {
		hsb()[i] = (float) v;
		int rgb = Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]) & 0xFFFFFF;
		hsbFor = rgb;
		setColor(rgb);
	}

	@Override
	protected void build() {
		ModConfig c = ConfigManager.get();
		String[] names = names();
		builtNames = names.length;
		builtTheme = c.activeTheme;

		// ---- designs
		int yy = beginCard("design.presets", "star", Tone.VIOLET, y);
		stylesY = yy;
		int sw = (w - 15) / 4;
		for (int i = 0; i < names.length; i++) {
			String n = names[i];
			Button b = button(x + (i % 4) * (sw + 5), yy + (i / 4) * 29, sw, 25, () -> "", Button.Style.SECONDARY, () -> {
				Theme.switchTo(n);
				screen.rebuildSoon();
			});
			b.active = () -> ConfigManager.get().activeTheme.equals(n);
			b.tip(() -> Lang.t(n.equals(ModConfig.CUSTOM) ? "design.custom.tip" : "style.desc." + n.replace(" ", "")));
		}
		yy = endCard(yy + (names.length + 3) / 4 * 29);

		// ---- colours
		yy = beginCard("design.colors", "palette", Tone.BLUE, yy);
		slotsY = yy;
		StyleTheme.Slot[] all = StyleTheme.Slot.values();
		int cw = (w - 10) / 3;
		for (int i = 0; i < all.length; i++) {
			StyleTheme.Slot s = all[i];
			Button b = button(x + (i % 3) * (cw + 5), yy + (i / 3) * 21, cw, 18, () -> "", Button.Style.SECONDARY, () -> {
				slot = s;
				hexTyping = null;
			});
			b.active = () -> slot == s;
			b.tip(() -> Lang.t("design.slot." + s.name() + ".tip"));
		}
		yy += 68;
		editY = yy;
		int hw = half();
		yy += 13;
		slider(x, yy, hw, "design.hue", 0, 0.995, 0.005, () -> hsb()[0], v -> setHsb(0, v), v -> Math.round(v * 360) + "°");
		slider(x, yy + 25, hw, "design.sat", 0, 1, 0.01, () -> hsb()[1], v -> setHsb(1, v), Tab::pct);
		slider(x, yy + 50, hw, "design.bright", 0, 1, 0.01, () -> hsb()[2], v -> setHsb(2, v), Tab::pct);
		TextField hex = add(new TextField(col2(), yy, 90, null, () -> hexTyping != null ? hexTyping : String.format("#%06X", current()), v -> {
			hexTyping = v;
			String h = v.replace("#", "");
			if (h.length() == 6) {
				setColor(Integer.parseInt(h, 16));
				hexTyping = null;
			}
		}, () -> "#RRGGBB"));
		hex.maxLength = 7;
		hex.filter = ch -> ch == '#' || Character.digit(ch, 16) >= 0;
		int pw = hw / 5;
		for (int i = 0; i < PALETTE.length; i++) {
			int col = PALETTE[i];
			button(col2() + (i % 5) * pw, yy + 21 + (i / 5) * 17, pw - 3, 14, () -> "", Button.Style.GHOST, () -> {
				hexTyping = null;
				setColor(col);
			}).active = () -> current() == col;
		}
		yy = endCard(yy + 76);

		// ---- shape and effects
		yy = beginCard("design.shape", "gear", Tone.GREEN, yy);
		slider(x, yy, hw, "design.radius", 0, 8, 1, () -> c.theme().radius, v -> c.editableTheme().radius = (int) v, v -> (int) v + " px");
		slider(col2(), yy, hw, "design.opacity", 0.5, 1, 0.01, () -> c.theme().panelOpacity, v -> c.editableTheme().panelOpacity = (float) v, Tab::pct);
		yy += 28;
		cycle(x, yy, hw, "design.buttons", Arrays.asList(StyleTheme.ButtonStyle.values()), () -> c.theme().buttons, v -> c.editableTheme().buttons = v, v -> Lang.t("design.buttons." + v.name()));
		toggle(col2(), yy + 12, hw, "design.glow", () -> c.glowEffects, v -> c.glowEffects = v);
		yy += 30;
		toggle(x, yy, hw, "design.animBg", () -> c.animatedBackground, v -> c.animatedBackground = v);
		yy += 20;
		previewY = yy;
		yy += 30;
		button(x, yy, hw, 18, () -> Lang.t("design.reset"), Button.Style.SECONDARY, () -> {
			Theme.switchTo("Cloud");
			c.themes.removeIf(q -> q.name.equals(ModConfig.CUSTOM));
			ConfigManager.changed();
			screen.rebuildSoon();
		}).icon("reset", Theme.secondary()).tip(() -> Lang.t("design.reset.tip"));
		endCard(yy + 22);
	}

	@Override
	protected void draw(GuiGraphics g, int mx, int my) {
		int ix = x + 8, iw = w - 16;
		Draw.text(g, Lang.t("design.editing", Lang.t("design.slot." + slot.name())), ix, editY, Theme.text());
		// sample of the most important parts
		Draw.panel(g, ix, previewY, iw, 24, Theme.radius(), Theme.surface2(), Theme.border());
		Draw.text(g, Lang.t("design.sample"), ix + 8, previewY + 8, Theme.text());
		int px = ix + iw / 3;
		px += Draw.pill(g, Lang.t("status.entry"), px, previewY + 7, Theme.primary()) + 6;
		Draw.pill(g, Lang.t("status.running"), px, previewY + 7, Theme.accent());
		Draw.progress(g, ix + iw - 92, previewY + 11, 84, 3, 0.6f, Theme.accent());
	}

	@Override
	public void drawOver(GuiGraphics g, int mx, int my) {
		int ix = x + 8, iw = w - 16;
		String[] names = names();
		int sw = (iw - 15) / 4;
		for (int i = 0; i < names.length; i++) {
			StyleTheme t = ConfigManager.get().findTheme(names[i]);
			if (t == null) continue;
			int bx = ix + (i % 4) * (sw + 5), by = stylesY + (i / 4) * 29;
			Draw.round(g, bx + 5, by + 4, 17, 17, 3, t.borderColor);
			Draw.round(g, bx + 6, by + 5, 15, 15, 2, t.background);
			Draw.round(g, bx + 8, by + 7, 11, 3, 1, t.primary);
			Draw.round(g, bx + 8, by + 11, 11, 3, 1, t.secondary);
			Draw.round(g, bx + 8, by + 15, 11, 3, 1, t.accent);
			String label = names[i].equals(ModConfig.CUSTOM) ? Lang.t("design.custom") : names[i];
			Draw.text(g, Draw.fit(label, sw - 30), bx + 27, by + 9, ConfigManager.get().activeTheme.equals(names[i]) ? Theme.accent() : Theme.text());
		}
		StyleTheme.Slot[] all = StyleTheme.Slot.values();
		int cw = (iw - 10) / 3;
		for (int i = 0; i < all.length; i++) {
			int bx = ix + (i % 3) * (cw + 5), by = slotsY + (i / 3) * 21;
			Draw.panel(g, bx + 4, by + 3, 18, 12, 2, all[i].get(ConfigManager.get().theme()), 0x70FFFFFF);
			Draw.text(g, Draw.fit(Lang.t("design.slot." + all[i].name()), cw - 32), bx + 27, by + 5, slot == all[i] ? Theme.accent() : Theme.text());
		}
		int hw = (iw - 10) / 2, c2 = ix + hw + 10, pw = hw / 5;
		for (int i = 0; i < PALETTE.length; i++)
			Draw.panel(g, c2 + (i % 5) * pw + 2, editY + 36 + (i / 5) * 17, pw - 7, 10, 2, 0xFF000000 | PALETTE[i], 0x50FFFFFF);
		Draw.round(g, c2 + 96, editY + 14, hw - 99, 14, 3, 0xFF000000 | current());
	}
}
