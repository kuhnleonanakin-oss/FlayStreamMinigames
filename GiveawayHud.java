package dev.flay.streamgames.hud;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.config.HudLayout;
import dev.flay.streamgames.config.ModConfig;
import dev.flay.streamgames.core.StreamGames;
import dev.flay.streamgames.game.GameManager;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.lobby.Lobby;
import dev.flay.streamgames.lobby.Participant;
import dev.flay.streamgames.render.CharacterRenderer;
import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.render.GuiCanvas;
import dev.flay.streamgames.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/**
 * In-game overlay: participant box (default top right), compact arena, notifications and the
 * winner popup. Everything is positioned and styled from {@link HudLayout} in the central config.
 */
public final class GiveawayHud {
	private GiveawayHud() {}

	/** Screen rectangles of the last frame, used by the HUD editor for drag and drop. */
	public static final int[] BOX = new int[4], ARENA = new int[4], TOAST = new int[4];

	/** Called from the HUD layer every frame (and from the HUD editor with preview = true). */
	public static void render(GuiGraphics g, boolean preview) {
		ModConfig cfg = ConfigManager.get();
		GameManager gm = StreamGames.manager();
		if (!preview) gm.frame();
		if (!cfg.hudVisible && !preview) return;

		HudLayout l = cfg.hud;
		boolean running = gm.state() == GameManager.State.RUNNING;
		boolean showBox = preview || gm.busy();
		if (showBox && !boxWasShown) boxShownAt = System.currentTimeMillis();
		boxWasShown = showBox;
		if (showBox) drawBox(g, l, preview);
		else BOX[2] = 0;

		boolean arenaVisible = running && gm.simulation() != null && !(net.minecraft.client.Minecraft.getInstance().screen instanceof dev.flay.streamgames.ui.ArenaScreen);
		if (arenaVisible || preview) drawArena(g, l, preview && !arenaVisible);
		else ARENA[2] = 0;

		// an open Cloud menu draws notifications and the winner popup itself, on top of the window
		boolean menu = net.minecraft.client.Minecraft.getInstance().screen instanceof dev.flay.streamgames.ui.BaseScreen;
		if (preview) drawToasts(g, l, true);
		else if (!menu) {
			renderToasts(g);
			WinnerPopup.render(g, g.guiWidth(), g.guiHeight());
		}
	}

	public static void renderToasts(GuiGraphics g) {
		if (ConfigManager.get().hud.toasts) drawToasts(g, ConfigManager.get().hud, false);
	}

	// ------------------------------------------------------------------ participant box

	private static long boxShownAt;
	private static boolean boxWasShown;

	/** Draws the giveaway box with the HUD style at a fixed position (live preview in the HUD tab). */
	public static void drawBoxAt(GuiGraphics g, HudLayout l, int x, int y) {
		drawBox(g, l, true, x, y);
	}

	private static void drawBox(GuiGraphics g, HudLayout l, boolean preview) {
		drawBox(g, l, preview, -1, -1);
	}

	private static int fadeA(int color, float a) {
		return Theme.withAlpha(color, Math.max(8, (int) (((color >>> 24) & 255) * a)));
	}

	private static void drawBox(GuiGraphics g, HudLayout l, boolean preview, int fixedX, int fixedY) {
		ModConfig cfg = ConfigManager.get();
		GameManager gm = StreamGames.manager();
		Lobby lobby = StreamGames.lobby();
		List<Participant> people = new ArrayList<>(lobby.participants());
		if (preview && people.isEmpty()) {
			long t = System.currentTimeMillis();
			int i = 0;
			for (String n : dev.flay.streamgames.game.CharacterPool.SAMPLE_NAMES.subList(0, 9)) people.add(new Participant(n, null, t - (i++) * 4000L, true));
		}
		boolean running = gm.state() == GameManager.State.RUNNING && gm.simulation() != null;
		java.util.Set<String> aliveNames = new java.util.HashSet<>();
		if (running) for (dev.flay.streamgames.game.sim.Actor a : gm.simulation().actors()) if (a.alive) aliveNames.add(a.name);
		float s = l.scale;
		float ts = l.textScale;
		int w = l.boxWidth;
		int lh = (int) (10 * ts) + l.spacing;

		// style colours
		float in = fixedX >= 0 || l.anim == HudLayout.Anim.NONE ? 1f : Math.min(1f, (System.currentTimeMillis() - boxShownAt) / 350f);
		float ease = 1f - (1f - in) * (1f - in) * (1f - in);
		float fa = l.anim == HudLayout.Anim.FADE ? ease : 1f;
		int acc = fadeA(0xFF000000 | l.accentColor, fa);
		int txt = fadeA(0xFF000000 | l.textColor, fa);
		int muted = fadeA(Theme.withAlpha(0xFF000000 | l.textColor, 0xA8), fa);
		int faint = fadeA(Theme.withAlpha(0xFF000000 | l.textColor, 0x70), fa);
		int gold = fadeA(Theme.GOLD, fa);

		// measure height
		int h = 6;
		h += 14; // header
		boolean hint = l.showJoinHint && (gm.entryOpen() || preview && !running);
		if (l.showTimer || hint) h += (int) (24 * ts);
		h += (int) (11 * ts); // game + winners line
		if (running) h += (int) (12 * ts); // live player statistics
		if (l.showPrize) h += (int) (11 * ts);
		if (l.showProgress) h += 7;
		int rows = 0;
		if (l.showList) {
			rows = Math.min(l.maxRows, people.size());
			h += 4 + rows * lh + (people.size() > rows ? lh : 0);
			if (people.isEmpty()) h += lh;
		}
		h += 4;

		int gw = g.guiWidth(), gh = g.guiHeight();
		int px = fixedX >= 0 ? fixedX : (int) (l.boxX * Math.max(0, gw - w * s - 8)) + 4;
		int py = fixedY >= 0 ? fixedY : (int) (l.boxY * Math.max(0, gh - h * s - 8)) + 4;
		if (fixedX < 0) { BOX[0] = px; BOX[1] = py; BOX[2] = (int) (w * s); BOX[3] = (int) (h * s); }

		g.pose().pushMatrix();
		float slide = l.anim == HudLayout.Anim.SLIDE ? (1f - ease) * 40f * (l.boxX >= 0.5f ? 1f : -1f) : 0f;
		g.pose().translate(px + slide, py);
		float pop = l.anim == HudLayout.Anim.POP ? 0.85f + 0.15f * ease : 1f;
		g.pose().scale(s * pop, s * pop);
		int alpha = (int) (255 * l.opacity * fa);
		int bg = Theme.withAlpha(0xFF000000 | l.bgColor, alpha);
		int r = l.radius;
		if (l.glow) for (int i = 3; i >= 1; i--) Draw.round(g, -i * 2, -i * 2, w + i * 4, h + i * 4, r + i * 2, Theme.withAlpha(acc, (int) ((12 + (3 - i) * 10) * fa)));
		if (l.shadow) Draw.shadow(g, 0, 0, w, h, r);
		if (l.borderWidth > 0) {
			int bw = l.borderWidth;
			Draw.round(g, 0, 0, w, h, r, Theme.withAlpha(0xFF000000 | l.borderColor, Math.min(alpha, 230)));
			Draw.round(g, bw, bw, w - bw * 2, h - bw * 2, Math.max(0, r - bw), bg);
		} else {
			Draw.round(g, 0, 0, w, h, r, bg);
		}
		Draw.round(g, l.borderWidth, 4, 1, h - 8, 0, Theme.withAlpha(acc, Math.min(alpha, 200)));

		int pad = 8;
		int y = 6;
		// header
		Draw.round(g, pad, y + 2, 5, 5, 2, acc);
		String title = cfg.giveawayTitle.isBlank() ? Lang.t("hud.title") : cfg.giveawayTitle.toUpperCase(java.util.Locale.ROOT);
		Draw.heading(g, Draw.fit(title, w / 2), pad + 9, y, txt);
		if (l.showStatus) {
			String st = preview && !gm.busy() ? Lang.t("status.entry") : gm.statusText();
			int color = running ? 0xFF5CE08A : acc;
			Draw.pill(g, st, w - pad - Draw.pillWidth(st), y - 1, color);
		}
		y += 14;
		if (l.showTimer || hint) {
			int timerW = 0;
			if (l.showTimer) {
				long ms = gm.entryOpen() ? gm.entryRemainingMs()
						: running ? (long) (Math.max(0, gm.gameRemainingSeconds()) * 1000) : -1;
				String timer = ms >= 0 ? Draw.time((ms + 999) / 1000) : (preview ? "0:44" : "–:––");
				float sc = 2.0f * ts;
				if (ms >= 0 && ms < 5000 && Theme.animSpeed() > 0) sc *= 1f + 0.06f * (float) Math.max(0, Math.sin((ms % 1000) / 1000.0 * Math.PI));
				Draw.scaled(g, timer, pad, y, sc, ms >= 0 && ms < 5000 ? gold : txt, false, Theme.shadowText());
				timerW = (int) (Draw.font().width(timer) * 2.0f * ts) + 10;
			}
			if (hint) {
				int hx = pad + timerW;
				int avail = w - pad - hx;
				Draw.scaled(g, Draw.fit(Lang.t("hud.typeJoin"), (int) (avail / (0.75f * ts))), hx, y + 1, 0.75f * ts, muted, false, false);
				Draw.scaled(g, Draw.fit(cfg.joinExample(), (int) (avail / ts)), hx, y + 10 * ts, ts, acc, false, Theme.shadowText());
			} else if (l.showTimer) {
				String phase = Lang.t(running ? "hud.gameTime" : "hud.entryTime");
				Draw.scaled(g, phase, pad + timerW, y + 8 * ts, 0.75f * ts, muted, false, false);
			}
			y += (int) (24 * ts);
		}
		{
			String game = gm.runningType().displayName() + "  ·  " + Lang.n("setup.winnersShort", gm.runningSettings().winners);
			Draw.scaled(g, Draw.fit(game, (int) ((w - pad * 2) / (0.75f * ts))), pad, y, 0.75f * ts, txt, false, false);
			y += (int) (11 * ts);
		}
		if (running) {
			// live statistics; games without eliminations (races, raffle) just show the number of players
			dev.flay.streamgames.game.sim.Simulation sim = gm.simulation();
			int joined = sim.joinedCount(), alive = sim.aliveCount();
			float sx = pad;
			if (sim.hasEliminations()) {
				String a1 = Lang.t("stat.joined", joined), a2 = Lang.t("stat.alive", alive), a3 = Lang.t("stat.out", joined - alive);
				Draw.scaled(g, a1, sx, y, 0.8f * ts, txt, false, false);
				sx += Draw.font().width(a1) * 0.8f * ts + 8;
				Draw.scaled(g, a2, sx, y, 0.8f * ts, 0xFF5CE08A, false, false);
				sx += Draw.font().width(a2) * 0.8f * ts + 8;
				Draw.scaled(g, a3, sx, y, 0.8f * ts, 0xFFFF7A70, false, false);
			} else {
				Draw.scaled(g, Lang.t("stat.racers", joined), sx, y, 0.8f * ts, txt, false, false);
			}
			y += (int) (12 * ts);
		}
		if (l.showPrize) {
			String prize = Lang.t("hud.prize") + ": ";
			Draw.scaled(g, prize, pad, y, 0.75f * ts, muted, false, false);
			int pw = (int) (Draw.font().width(prize) * 0.75f * ts);
			Draw.scaled(g, Draw.fit(cfg.prize(), (int) ((w - pad * 2 - pw) / (0.75f * ts))), pad + pw, y, 0.75f * ts, gold, false, false);
			y += (int) (11 * ts);
		}
		if (l.showProgress) {
			float p = preview && !gm.busy() ? 0.6f : gm.entryOpen() ? gm.entryProgress() : gm.gameProgress();
			Draw.progress(g, pad, y, w - pad * 2, 3, p, running ? 0xFF5CE08A : acc);
			y += 7;
		}
		if (l.showList) {
			Draw.hline(g, pad, y, w - pad * 2, Theme.withAlpha(txt, 0x18));
			y += 4;
			if (people.isEmpty()) {
				int need = Math.max(0, gm.requiredPlayers() - lobby.size());
				String m = need > 0 ? Lang.t("hud.needMore", need) : Lang.t("hud.waiting");
				Draw.scaled(g, m, pad, y + 1, 0.75f * ts, faint, false, false);
			}
			long now = System.currentTimeMillis();
			for (int i = 0; i < rows; i++) {
				Participant p = people.get(people.size() - 1 - i); // newest first
				boolean out = running && !aliveNames.contains(p.ign());
				float age = (now - p.joinedAt()) / 1000f;
				float sl = Theme.animSpeed() <= 0 ? 0f : Math.max(0f, 1f - age / 0.35f);
				int ox = (int) (sl * sl * 40);
				int rowA = (int) (255 * (1f - sl) * fa);
				int ry = y + i * lh;
				if (age < 1.2f && !running) Draw.round(g, pad - 3 + ox, ry - 1, w - pad * 2 + 6, lh, 2, Theme.withAlpha(acc, (int) (60 * (1 - age / 1.2f))));
				int tx = pad + ox;
				if (l.showHeads) {
					int hs = (int) (8 * ts);
					CharacterRenderer.head(g, p.ign(), tx, ry, hs);
					tx += hs + 4;
				} else {
					int dot = out ? 0xFF666666 : DOTS[Math.floorMod(p.ign().hashCode(), DOTS.length)];
					Draw.round(g, tx, ry + (int) (3 * ts), 4, 4, 2, dot);
					tx += 8;
				}
				int nameColor = out ? faint : Theme.withAlpha(txt, Math.max(8, rowA));
				Draw.scaled(g, p.ign(), tx, ry + 0.5f, ts * 0.9f, nameColor, false, Theme.shadowText() && !out);
				if (out) {
					int nw = (int) (Draw.font().width(p.ign()) * ts * 0.9f);
					g.fill(tx, (int) (ry + 4.5f * ts), tx + nw, (int) (ry + 4.5f * ts) + 1, faint);
				}
				String right = running ? (out ? "✖" : "❤") : age < 5 ? Lang.t("hud.now") : (int) age < 60 ? (int) age + "s" : (int) (age / 60) + "m";
				Draw.scaled(g, right, w - pad - Draw.font().width(right) * 0.7f * ts, ry + 1.5f, 0.7f * ts, out ? 0xFFFF7A70 : running ? 0xFF5CE08A : faint, false, false);
			}
			if (people.size() > rows) {
				Draw.scaled(g, Lang.t("hud.more", people.size() - rows), pad, y + rows * lh + 1, 0.75f * ts, muted, false, false);
			}
		}
		g.pose().popMatrix();
	}

	private static final int[] DOTS = {0xFFF5C451, 0xFF3CCFE6, 0xFFAE86FF, 0xFFFF8A3D, 0xFF35D07F, 0xFFFF6B9A, 0xFF5B8CFF};

	// ------------------------------------------------------------------ compact arena

	private static void drawArena(GuiGraphics g, HudLayout l, boolean placeholder) {
		GameManager gm = StreamGames.manager();
		int w = Math.round(l.arenaWidth * l.scale);
		int h = w * 9 / 16 + 14;
		int gw = g.guiWidth(), gh = g.guiHeight();
		int x = (int) (l.arenaX * Math.max(0, gw - w - 8)) + 4;
		int y = (int) (l.arenaY * Math.max(0, gh - h - 8)) + 4;
		ARENA[0] = x; ARENA[1] = y; ARENA[2] = w; ARENA[3] = h;
		Draw.panel(g, x, y, w, h, Theme.radius() + 2, Theme.withAlpha(Theme.t().background, 235), Theme.accentA(0x90));
		String title = gm.runningType().displayName() + (gm.isPreview() ? "  ·  " + Lang.t("status.preview") : "");
		Draw.text(g, Draw.fit(title, w - 12), x + 6, y + 3, Theme.accent());
		if (placeholder || gm.simulation() == null) {
			Draw.center(g, Lang.t("hud.arenaPreview"), x + w / 2, y + h / 2, Theme.muted());
			return;
		}
		GuiCanvas.renderSimulation(g, gm.simulation(), x + 2, y + 13, w - 4, h - 15);
	}

	// ------------------------------------------------------------------ toasts / winner banner

	private static int kindColor(GameManager.ToastKind k) {
		return switch (k) {
			case INFO -> Theme.accent();
			case JOIN -> 0xFF5CE08A;
			case SUCCESS -> Theme.GOLD;
			case WARN -> 0xFFFF8A5C;
		};
	}

	private static String kindIcon(GameManager.ToastKind k) {
		return switch (k) {
			case INFO -> "i";
			case JOIN -> "+";
			case SUCCESS -> "✔";
			case WARN -> "!";
		};
	}

	/**
	 * Notifications: compact cards with an icon, a colour per kind, a slide + fade entrance and exit
	 * and a thin bar that shows how long the card stays. Position and duration come from the HUD settings.
	 */
	private static void drawToasts(GuiGraphics g, HudLayout l, boolean preview) {
		List<GameManager.Toast> list = new ArrayList<>(StreamGames.manager().toasts());
		if (preview && list.isEmpty()) {
			long now = System.currentTimeMillis();
			list.add(new GameManager.Toast(Lang.t("hud.toastPreview"), now, GameManager.ToastKind.JOIN));
			list.add(new GameManager.Toast(Lang.t("toast.joinClosed", 12), now, GameManager.ToastKind.SUCCESS));
		}
		// drawn in a scaled space, so text, icon and bar all follow the HUD size
		boolean menu = !preview && net.minecraft.client.Minecraft.getInstance().screen instanceof dev.flay.streamgames.ui.DashboardScreen;
		if (menu) list.removeIf(t -> t.kind() == GameManager.ToastKind.JOIN);
		float toastY = menu ? 0.94f : l.toastY;
		float sc = l.scale;
		g.pose().pushMatrix();
		g.pose().scale(sc, sc);
		int gw = (int) (g.guiWidth() / sc), gh = (int) (g.guiHeight() / sc);
		int cardH = 20, gap = 4;
		int y0 = (int) (toastY * Math.max(0, gh - (cardH + gap) * Math.max(1, list.size()))) + 2;
		int maxW = 0;
		long now = System.currentTimeMillis();
		float life = l.toastSeconds;
		float row = 0;
		for (GameManager.Toast t : list) {
			float age = (now - t.time()) / 1000f;
			float in = preview ? 1f : Math.min(1f, age / 0.25f);
			float out = preview ? 1f : Math.min(1f, Math.max(0f, (life - age) / 0.3f));
			if (in <= 0 || out <= 0) continue;
			float easeIn = 1f - (1f - in) * (1f - in) * (1f - in);
			float a = Math.min(easeIn, out);
			String s = t.text();
			int color = kindColor(t.kind());
			int w = Math.min(gw - 8, Math.max(110, Draw.font().width(s) + 34));
			maxW = Math.max(maxW, w);
			int x = (int) (l.toastX * Math.max(0, gw - w)) + (int) ((1f - easeIn) * 24);
			int y = y0 + (int) (row * (cardH + gap)) - (int) ((1f - out) * 6);
			int alpha = (int) (a * 235);
			boolean strong = t.kind() == GameManager.ToastKind.SUCCESS || t.kind() == GameManager.ToastKind.WARN;
			Draw.panel(g, x, y, w, cardH, Theme.radius() + 3, Theme.withAlpha(Theme.t().background, alpha),
					Theme.withAlpha(strong ? color : Theme.border() == 0 ? Theme.text() : Theme.border(), (int) (a * (strong ? 170 : 50))));
			// icon
			Draw.round(g, x + 5, y + 4, 12, 12, 6, Theme.withAlpha(color, (int) (a * 255)));
			Draw.center(g, kindIcon(t.kind()), x + 11, y + 6, Theme.withAlpha(0xFF101010, Math.max(8, (int) (a * 255))));
			g.drawString(Draw.font(), Draw.fit(s, w - 30), x + 22, y + 6, Theme.withAlpha(Theme.text(), Math.max(8, (int) (a * 255))), false);
			// remaining time bar
			if (!preview) {
				float left = Math.max(0f, 1f - age / life);
				g.fill(x + 6, y + cardH - 2, x + 6 + (int) ((w - 12) * left), y + cardH - 1, Theme.withAlpha(color, (int) (a * 140)));
			}
			row += Math.min(1f, a + 0.2f);
		}
		g.pose().popMatrix();
		TOAST[0] = (int) (l.toastX * Math.max(0, gw - Math.max(maxW, 110)) * sc);
		TOAST[1] = (int) (y0 * sc); TOAST[2] = (int) (Math.max(maxW, 110) * sc); TOAST[3] = (int) (Math.max(cardH, list.size() * (cardH + gap)) * sc);
	}
}
