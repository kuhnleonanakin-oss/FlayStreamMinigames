package dev.flay.streamgames.ui.tab;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.config.HudLayout;
import dev.flay.streamgames.config.ModConfig;
import dev.flay.streamgames.hud.GiveawayHud;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.ui.HudEditorScreen;
import dev.flay.streamgames.ui.Theme;
import dev.flay.streamgames.ui.widget.Button;
import dev.flay.streamgames.ui.widget.TextField;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * HUD settings: move the HUD (drag and drop editor), the HUD style with presets and a live preview
 * (changes are applied with "Apply"), the streamer's own presets, box layout, elements and
 * notifications. Everything here is read live by the real HUD.
 */
public class HudTab extends Tab {
	private static final int[] PALETTE = {0x0C1826, 0x000000, 0x16181B, 0xF4F6F8, 0x2EE6F0, 0x35D07F, 0xFFD54A, 0xFF3EC8, 0xAE86FF, 0xE5574F};
	private static HudLayout draft;
	private static String presetName = "";
	private static boolean showPreview = true;

	private int presetsY, swatchY, previewX, previewY;
	private final List<int[]> swatches = new ArrayList<>(); // {x, y, color}

	@Override public String titleKey() { return "nav.hud"; }
	@Override public String subtitleKey() { return "sub.hud"; }
	@Override public String icon() { return "bars"; }

	private static HudLayout draft() {
		if (draft == null) draft = ConfigManager.get().hud.copy();
		return draft;
	}

	private boolean builtDirty;

	@Override
	public boolean needsRebuild() { return dirty() != builtDirty; }

	private boolean dirty() {
		HudLayout a = draft(), b = ConfigManager.get().hud;
		return a.bgColor != b.bgColor || a.accentColor != b.accentColor || a.textColor != b.textColor || a.borderColor != b.borderColor
				|| a.borderWidth != b.borderWidth || a.radius != b.radius || a.shadow != b.shadow || a.glow != b.glow || a.anim != b.anim
				|| Math.abs(a.opacity - b.opacity) > 0.001f || Math.abs(a.textScale - b.textScale) > 0.001f;
	}

	@Override
	protected void build() {
		ModConfig c = ConfigManager.get();
		HudLayout l = c.hud;
		HudLayout d = draft();
		builtDirty = dirty();
		int yy = y;
		swatches.clear();

		// move the HUD and choose its size (box, small game view and notifications together)
		yy = beginCard("hud.position", "move", Tone.GREEN, yy);
		int bw3 = (w - 8) / 3;
		button(x, yy, bw3, 22, () -> Lang.t("hud.openEditor"), Button.Style.PRIMARY,
				() -> Minecraft.getInstance().setScreen(new HudEditorScreen(screen))).icon("move", 0).tip(() -> Lang.t("hud.openEditor.tip"));
		toggle(x + bw3 + 4, yy + 4, bw3, "set.hudVisible", () -> c.hudVisible, v -> c.hudVisible = v);
		toggle(x + (bw3 + 4) * 2, yy + 4, bw3, "hud.lock", () -> l.locked, v -> l.locked = v);
		yy += 28;
		String[] sizes = {"hud.size.normal", "hud.size.small", "hud.size.tiny"};
		float[] scales = {1f, 0.75f, 0.55f};
		for (int i = 0; i < 3; i++) {
			float f = scales[i];
			String k = sizes[i];
			button(x + i * 74, yy + 1, 70, 18, () -> Lang.t(k), Button.Style.SECONDARY, () -> {
				l.scale = f;
				ConfigManager.changed();
			}).active = () -> Math.abs(l.scale - f) < 0.01f;
		}
		slider(x + 230, yy, w - 230, "hud.scale", 0.4, 2, 0.05, () -> l.scale, v -> l.scale = (float) v, Tab::pct);
		yy = endCard(yy + 25);

		// ---- HUD style: presets, colours, effects (on a draft, with live preview)
		yy = beginCard("hud.style", "palette", Tone.VIOLET, yy);
		int hw = half();
		presetsY = yy;
		int pw = (hw - 8) / 3;
		for (int i = 0; i < HudLayout.PRESETS.length; i++) {
			String p = HudLayout.PRESETS[i];
			Button b = button(x + (i % 3) * (pw + 4), yy + (i / 3) * 22, pw, 18, () -> "", Button.Style.SECONDARY, () -> {
				draft().applyPreset(p);
				screen.rebuildSoon();
			});
			b.active = () -> p.equals(draft().preset);
			b.tip(() -> Lang.t("hud.preset." + p));
		}
		yy += 48;
		swatchY = yy;
		String[] rows = {"hud.col.bg", "hud.col.accent", "hud.col.text", "hud.col.border"};
		for (int r = 0; r < rows.length; r++) {
			final int row = r;
			for (int i = 0; i < PALETTE.length; i++) {
				int col = PALETTE[i];
				int sx = x + 56 + i * ((hw - 56) / PALETTE.length);
				int sy = yy + r * 18;
				Button b = button(sx, sy, (hw - 56) / PALETTE.length - 2, 14, () -> "", Button.Style.GHOST, () -> {
					HudLayout dd = draft();
					switch (row) {
						case 0 -> dd.bgColor = col;
						case 1 -> dd.accentColor = col;
						case 2 -> dd.textColor = col;
						default -> dd.borderColor = col;
					}
					dd.preset = "Custom";
				});
				b.active = () -> colorOf(draft(), row) == col;
				swatches.add(new int[]{sx, sy, col, (hw - 56) / PALETTE.length - 2});
			}
		}
		yy += 76;
		slider(x, yy, hw, "hud.opacity", 0.2, 1, 0.05, () -> d.opacity, v -> { d.opacity = (float) v; d.preset = "Custom"; }, Tab::pct);
		yy += 26;
		slider(x, yy, hw, "hud.textSize", 0.75, 1.5, 0.05, () -> d.textScale, v -> d.textScale = (float) v, Tab::pct);
		yy += 26;
		slider(x, yy, (hw - 6) / 2, "hud.borderWidth", 0, 3, 1, () -> d.borderWidth, v -> { d.borderWidth = (int) v; d.preset = "Custom"; }, v -> (int) v + "px");
		slider(x + (hw - 6) / 2 + 6, yy, (hw - 6) / 2, "hud.radius", 0, 10, 1, () -> d.radius, v -> { d.radius = (int) v; d.preset = "Custom"; }, v -> (int) v + "px");
		yy += 26;
		toggle(x, yy, (hw - 6) / 2, "hud.shadow", () -> d.shadow, v -> { d.shadow = v; d.preset = "Custom"; });
		toggle(x + (hw - 6) / 2 + 6, yy, (hw - 6) / 2, "hud.glow", () -> d.glow, v -> { d.glow = v; d.preset = "Custom"; });
		yy += 18;
		cycle(x, yy, hw, "hud.anim", Arrays.asList(HudLayout.Anim.values()), () -> d.anim, v -> d.anim = v, v -> Lang.t("hud.anim." + v.name()));
		yy += 32;
		previewX = col2();
		previewY = presetsY;
		// apply / discard
		int ab = (hw - 4) / 2;
		Button apply = button(col2(), yy - 20, ab, 18, () -> Lang.t("hud.apply"), Button.Style.PRIMARY, () -> {
			c.hud.copyStyleFrom(draft());
			ConfigManager.changed();
			toast(Lang.t("hud.applied"));
			screen.rebuildSoon();
		});
		apply.enabled = dirty();
		button(col2() + ab + 4, yy - 20, ab, 18, () -> Lang.t("hud.discard"), Button.Style.SECONDARY, () -> {
			draft = c.hud.copy();
			screen.rebuildSoon();
		}).enabled = dirty();
		yy = endCard(yy);

		// ---- own presets (look + position)
		yy = beginCard("hud.myPresets", "save", Tone.BLUE, yy);
		TextField name = add(new TextField(x, yy, hw, null, () -> presetName, v -> presetName = v, () -> Lang.t("hud.presetName")));
		name.maxLength = 24;
		button(col2(), yy, hw, 16, () -> Lang.t("hud.savePreset"), Button.Style.SECONDARY, () -> {
			String n = presetName.isBlank() ? "HUD " + (c.hudPresets.size() + 1) : presetName.trim();
			c.hudPresets.put(n, c.hud.copy());
			presetName = "";
			ConfigManager.changed();
			toast(Lang.t("hud.presetSaved", n));
			screen.rebuildSoon();
		});
		yy += 22;
		if (c.hudPresets.isEmpty()) {
			note(() -> Lang.t("hud.noPresets"), x, yy + 2);
			yy += 13;
		}
		for (Map.Entry<String, HudLayout> e : new ArrayList<>(c.hudPresets.entrySet())) {
			String n = e.getKey();
			button(x, yy, hw, 16, () -> n, Button.Style.SECONDARY, () -> {
				boolean locked = c.hud.locked;
				c.hud = c.hudPresets.get(n).copy();
				c.hud.locked = locked;
				draft = c.hud.copy();
				ConfigManager.changed();
				toast(Lang.t("hud.presetLoaded", n));
				screen.rebuildSoon();
			}).tip(() -> Lang.t("hud.loadPreset"));
			button(col2(), yy, hw, 16, () -> Lang.t("btn.remove"), Button.Style.DANGER, () -> screen.confirm(Lang.t("btn.remove"), Lang.t("confirm.deletePreset", n), () -> {
				c.hudPresets.remove(n);
				ConfigManager.changed();
				screen.rebuildSoon();
			}));
			yy += 19;
		}
		yy = endCard(yy);

		// ---- giveaway box layout
		yy = beginCard("hud.box", "box", Tone.BLUE, yy);
		slider(x, yy, hw, "hud.width", 110, 260, 5, () -> l.boxWidth, v -> l.boxWidth = (int) v, v -> (int) v + "px");
		slider(col2(), yy, hw, "hud.spacing", 0, 8, 1, () -> l.spacing, v -> l.spacing = (int) v, v -> (int) v + "px");
		yy += 26;
		slider(x, yy, hw, "hud.rows", 0, 15, 1, () -> l.maxRows, v -> l.maxRows = (int) v, v -> String.valueOf((int) v));
		int cw = (hw - 4) / 2;
		button(col2(), yy + 4, cw, 16, () -> Lang.t("hud.corner.tr"), Button.Style.SECONDARY, () -> { l.boxX = 1; l.boxY = 0; ConfigManager.changed(); });
		button(col2() + cw + 4, yy + 4, cw, 16, () -> Lang.t("hud.corner.tl"), Button.Style.SECONDARY, () -> { l.boxX = 0; l.boxY = 0; ConfigManager.changed(); });
		yy += 26;
		button(x, yy, hw, 16, () -> Lang.t("hud.resetBox"), Button.Style.SECONDARY, () -> {
			HudLayout keep = l.copy();
			l.resetBox();
			l.copyStyleFrom(keep);
			ConfigManager.changed();
		});
		yy = endCard(yy + 19);
		yy = beginCard("hud.elements", "gear", Tone.VIOLET, yy);
		toggle(x, yy, hw, "hud.showStatus", () -> l.showStatus, v -> l.showStatus = v);
		toggle(col2(), yy, hw, "hud.showTimer", () -> l.showTimer, v -> l.showTimer = v);
		toggle(x, yy + 16, hw, "hud.showJoinHint", () -> l.showJoinHint, v -> l.showJoinHint = v);
		toggle(col2(), yy + 16, hw, "hud.showPrize", () -> l.showPrize, v -> l.showPrize = v);
		toggle(x, yy + 32, hw, "hud.showProgress", () -> l.showProgress, v -> l.showProgress = v);
		toggle(col2(), yy + 32, hw, "hud.showList", () -> l.showList, v -> l.showList = v);
		toggle(x, yy + 48, hw, "hud.showHeads", () -> l.showHeads, v -> l.showHeads = v);
		toggle(col2(), yy + 48, hw, "hud.preview", () -> showPreview, v -> { showPreview = v; screen.rebuildSoon(); });
		yy = endCard(yy + 64);

		// ---- notifications and game view (the winner popup is set up in Settings)
		yy = beginCard("hud.notifications", "bell", Tone.GREEN, yy);
		toggle(x, yy, hw, "hud.toasts", () -> l.toasts, v -> l.toasts = v);
		slider(col2(), yy - 2, hw, "hud.toastSeconds", 2, 12, 1, () -> l.toastSeconds, v -> l.toastSeconds = (int) v, v -> (int) v + "s");
		yy += 26;
		toggle(x, yy, hw, "set.fullscreen", () -> c.fullscreenGames, v -> c.fullscreenGames = v);
		slider(col2(), yy - 2, hw, "hud.arenaWidth", 160, 480, 10, () -> l.arenaWidth, v -> l.arenaWidth = (int) v, v -> (int) v + "px");
		yy = noteWrapped(() -> Lang.t("hud.simpleNote"), x, yy + 24, w);
		endCard(yy);
	}

	private static int colorOf(HudLayout d, int row) {
		return switch (row) {
			case 0 -> d.bgColor;
			case 1 -> d.accentColor;
			case 2 -> d.textColor;
			default -> d.borderColor;
		};
	}

	@Override
	protected void draw(GuiGraphics g, int mx, int my) {
		String[] rows = {"hud.col.bg", "hud.col.accent", "hud.col.text", "hud.col.border"};
		for (int r = 0; r < rows.length; r++) Draw.scaled(g, Draw.fit(Lang.t(rows[r]), 60), x + 8, swatchY + r * 18 + 4, 0.85f, Theme.muted(), false, false);
		if (!showPreview) return;
		// live preview of the draft style
		Draw.scaled(g, Lang.t("hud.preview") + (dirty() ? "  ·  " + Lang.t("hud.notApplied") : ""), previewX, previewY - 23, 0.75f,
				dirty() ? Theme.GOLD : Theme.faint(), false, false);
	}

	@Override
	public void drawOver(GuiGraphics g, int mx, int my) {
		// preset tiles: name + three colour dots of that preset
		int hw = (w - 16 - 10) / 2;
		int pw = (hw - 8) / 3;
		for (int i = 0; i < HudLayout.PRESETS.length; i++) {
			HudLayout p = new HudLayout();
			p.applyPreset(HudLayout.PRESETS[i]);
			int bx = x + 8 + (i % 3) * (pw + 4), by = presetsY + (i / 3) * 22;
			Draw.round(g, bx + 4, by + 4, 10, 10, 3, 0xFF000000 | p.bgColor);
			Draw.round(g, bx + 7, by + 7, 4, 4, 2, 0xFF000000 | p.accentColor);
			Draw.text(g, Draw.fit(HudLayout.PRESETS[i], pw - 22), bx + 18, by + 5, HudLayout.PRESETS[i].equals(draft().preset) ? Theme.accent() : Theme.text());
		}
		for (int[] s : swatches) {
			Draw.round(g, s[0] + 1, s[1] + 1, s[3] - 2, 12, 2, 0xFF000000 | s[2]);
		}
		if (!showPreview) return;
		// the real HUD box, drawn with the draft style
		HudLayout pv = draft().copy();
		pv.scale = 1f;
		pv.maxRows = 4;
		pv.boxWidth = Math.min(hw, 175);
		pv.anim = HudLayout.Anim.NONE;
		GiveawayHud.drawBoxAt(g, pv, previewX + (hw - pv.boxWidth) / 2, previewY);
	}
}
