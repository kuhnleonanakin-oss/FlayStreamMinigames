package dev.flay.streamgames.hud;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.config.ModConfig;
import dev.flay.streamgames.core.StreamGames;
import dev.flay.streamgames.game.GameManager;
import dev.flay.streamgames.history.GameHistory;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.render.CharacterRenderer;
import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.render.Icons;
import dev.flay.streamgames.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/**
 * Big winner popup after every finished minigame. It shows the record that is also stored in the
 * Winner History and disappears by itself after the time set in Settings.
 */
public final class WinnerPopup {
	private static final int W = 250, H = 158;

	private WinnerPopup() {}

	public static int platformColor(String p) {
		return p == null ? Theme.faint() : switch (p) {
			case "YouTube" -> 0xFFFF4A4A;
			case "TikTok" -> 0xFF25F4EE;
			default -> 0xFF9B6BFF;
		};
	}

	public static void render(GuiGraphics g, int sw, int sh) {
		GameManager gm = StreamGames.manager();
		GameHistory.Record r = gm.winner();
		if (r == null || r.winners.isEmpty()) return;
		ModConfig c = ConfigManager.get();
		float age = (System.currentTimeMillis() - gm.winnerSince()) / 1000f;
		float life = c.popupSeconds;
		float in = c.popupAnimation ? Math.min(1f, age / 0.45f) : 1f;
		float out = c.popupAnimation ? Math.min(1f, Math.max(0f, (life - age) / 0.35f)) : 1f;
		// overshoot when it pops in, shrink when it leaves
		float k = in - 1f;
		float ease = 1f + 2.2f * k * k * k + 1.2f * k * k;
		float scale = c.popupScale * Math.max(0.05f, ease) * (0.6f + 0.4f * out);
		// always fits, also on small windows and large GUI scales
		float max = Math.min((sw - 8f) / (W * c.popupScale), (sh - 8f) / (H * c.popupScale));
		if (max < 1f) scale *= max;
		float cx = sw / 2f;
		float half = H * c.popupScale * Math.min(1f, max) / 2f;
		float cy = switch (c.popupPosition) {
			case CENTER -> sh / 2f;
			case TOP -> half + 6;
			case BOTTOM -> sh - half - 6;
		};
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().scale(scale, scale);
		g.pose().translate(-W / 2f, -H / 2f);
		draw(g, r, gm.winnerIsPreview(), c.popupAnimation ? age : 0.8f);
		g.pose().popMatrix();
	}

	private static void draw(GuiGraphics g, GameHistory.Record r, boolean preview, float t) {
		boolean moving = ConfigManager.get().popupAnimation && !ConfigManager.get().reduceEffects;
		int gold = Theme.GOLD;
		Draw.shadow(g, 0, 0, W, H, 10);
		Draw.roundV(g, 0, 0, W, H, 8, 0xFA2A0F52, 0xFA05030F);
		// light rays and stars behind the content
		for (int i = 0; i < 12; i++) {
			float a = i * 0.5236f + (moving ? t * 0.25f : 0);
			g.pose().pushMatrix();
			g.pose().translate(W / 2f, 74);
			g.pose().rotate(a);
			g.fill(30, -2, 70, 2, Theme.withAlpha(Theme.primary(), 0x1C));
			g.pose().popMatrix();
		}
		for (int i = 0; i < 26; i++) {
			float px = (i * 97 + 13) % (W - 16) + 8;
			float py = ((i * 61 + 7) % (H - 16) + (moving ? t * (6 + i % 5 * 3) : 0)) % (H - 16) + 8;
			float tw = 0.5f + 0.5f * (float) Math.sin(t * 4 + i * 1.7f);
			Icons.draw(g, i % 3 == 0 ? "star" : "spark", px - 2, py - 2, 3 + i % 3 * 1.5f, Theme.withAlpha(i % 2 == 0 ? gold : Theme.primary(), (int) (40 + 130 * tw)));
		}
		Draw.gradientFrame(g, 0, 0, W, H, 8, Theme.primary(), gold, true);

		float pulse = moving ? 1f + 0.03f * (float) Math.sin(t * 5) : 1f;
		List<GameHistory.Winner> ws = r.winners;
		Draw.scaled(g, Lang.t(ws.size() > 1 ? "popup.winners" : "popup.winner"), W / 2f, 12, 2.6f * pulse, gold, true, true);

		int n = Math.min(5, ws.size());
		if (n == 1) {
			GameHistory.Winner w = ws.get(0);
			head(g, w.ign, W / 2 - 17, 48, 34);
			float ns = Math.min(2f, (W - 24f) / Math.max(1, Draw.font().width(w.ign)));
			Draw.scaled(g, w.ign, W / 2f, 90, ns, 0xFFFFFFFF, true, true);
			if (w.platform != null) platform(g, w.platform, W / 2 + 24, 60);
		} else {
			int cell = (W - 16) / n, size = Math.min(26, cell - 8);
			for (int i = 0; i < n; i++) {
				GameHistory.Winner w = ws.get(i);
				int x = 8 + cell * i + cell / 2;
				head(g, w.ign, x - size / 2, 54, size);
				float ns = Math.min(1f, (cell - 4f) / Math.max(1, Draw.font().width(w.ign)));
				Draw.scaled(g, w.ign, x, 86, ns, 0xFFFFFFFF, true, true);
				if (w.platform != null) Draw.scaled(g, w.platform, x, 97, 0.65f, platformColor(w.platform), true, false);
			}
			if (ws.size() > n) Draw.scaled(g, Lang.t("hud.more", ws.size() - n), W / 2f, 104, 0.7f, 0xFFB9B4E0, true, false);
		}
		String line = Lang.t(ws.size() > 1 ? "popup.winEach" : "popup.wins", r.prizeText());
		float ps = Math.min(1.4f, (W - 24f) / Math.max(1, Draw.font().width(line)));
		Draw.round(g, 12, 112, W - 24, 18, 4, Theme.withAlpha(gold, 0x22));
		Draw.scaled(g, line, W / 2f, 121 - 4 * ps, ps, gold, true, true);
		String sub = r.game.displayName() + "  ·  " + Lang.t("hist.players", r.participants) + (preview ? "  ·  " + Lang.t("status.preview") : "");
		Draw.scaled(g, sub, W / 2f, 138, 0.8f, 0xFFB9B4E0, true, false);
	}

	private static void head(GuiGraphics g, String name, int x, int y, int size) {
		Draw.round(g, x - 2, y - 2, size + 4, size + 4, 3, Theme.GOLD);
		CharacterRenderer.head(g, name, x, y, size);
		Icons.draw(g, "crown", x + size / 2f - size * 0.25f, y - size * 0.42f, size * 0.5f, Theme.GOLD);
	}

	/** Coloured platform chip; returns its width. */
	public static int platform(GuiGraphics g, String name, int x, int y) {
		int c = platformColor(name), w = (int) (Draw.font().width(name) * 0.75f) + 14;
		Draw.panel(g, x, y, w, 11, 3, Theme.withAlpha(c, 0x30), Theme.withAlpha(c, 0xB0));
		Draw.round(g, x + 4, y + 4, 3, 3, 1, c);
		Draw.scaled(g, name, x + 9, y + 3, 0.75f, 0xFFFFFFFF, false, false);
		return w;
	}
}
