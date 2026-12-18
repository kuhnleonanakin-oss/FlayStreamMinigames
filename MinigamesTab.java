package dev.flay.streamgames.ui.tab;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.config.ModConfig;
import dev.flay.streamgames.core.ClientBridge;
import dev.flay.streamgames.core.StreamGames;
import dev.flay.streamgames.game.CharacterPool;
import dev.flay.streamgames.game.GameManager;
import dev.flay.streamgames.game.GameSettings;
import dev.flay.streamgames.game.GameType;
import dev.flay.streamgames.game.sim.Simulation;
import dev.flay.streamgames.history.GameHistory;
import dev.flay.streamgames.hud.WinnerPopup;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.lobby.Lobby;
import dev.flay.streamgames.lobby.Participant;
import dev.flay.streamgames.render.CharacterRenderer;
import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.render.GuiCanvas;
import dev.flay.streamgames.render.Icons;
import dev.flay.streamgames.ui.BaseScreen;
import dev.flay.streamgames.ui.Theme;
import dev.flay.streamgames.ui.widget.Button;
import dev.flay.streamgames.ui.widget.TextField;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The one giveaway setup for every minigame:
 * 1 game mode, 2 entry time, 3 game length, 4 prize, 5 winners -> START GIVEAWAY.
 * While a giveaway runs this page shows its live status (timer, +30 SEC, join command, players).
 */
public class MinigamesTab extends Tab {
	private static boolean picker = false;
	private static String search = "";

	private GameManager.State builtState;
	private int builtSize = -1;
	private GameType builtGame;
	private boolean builtPicker, builtTwitch, builtAddTime;

	private int chatsY, statusY, cmdY = -1, playersY, gameY, gridY = -1, cardW;
	private final int[] stepY = new int[6];
	private final List<GameType> grid = new ArrayList<>();
	private final List<Participant> shown = new ArrayList<>();

	private static final int CARD_H = 30, GAP = 5, COLS = 3, ROW = 28;
	private static final int PREVIEW_W = 128, PREVIEW_H = 72;

	@Override public String titleKey() { return "nav.minigames"; }
	@Override public String subtitleKey() { return "sub.minigames"; }
	@Override public String icon() { return "star"; }

	@Override
	public boolean needsRebuild() {
		GameManager gm = StreamGames.manager();
		return gm.state() != builtState || StreamGames.lobby().size() != builtSize || gm.canAddTime() != builtAddTime
				|| ConfigManager.get().selectedGame != builtGame || picker != builtPicker || twitchLive() != builtTwitch;
	}

	private static boolean showsStatus(GameManager gm) { return gm.busy() || gm.state() == GameManager.State.RESULTS; }

	@Override
	protected void build() {
		GameManager gm = StreamGames.manager();
		builtState = gm.state();
		builtSize = StreamGames.lobby().size();
		builtGame = ConfigManager.get().selectedGame;
		builtPicker = picker;
		builtTwitch = twitchLive();
		builtAddTime = gm.canAddTime();
		gridY = -1;
		if (showsStatus(gm)) buildStatus(y);
		else buildSetup(y);
	}

	// =================================================================== live status

	private void buildStatus(int yy) {
		GameManager gm = StreamGames.manager();
		Lobby lobby = StreamGames.lobby();
		ModConfig c = ConfigManager.get();
		yy = beginCard(null, null, Tone.GREEN, yy);
		statusY = yy;
		yy += 44;
		cmdY = -1;
		if (gm.state() == GameManager.State.ENTRY) {
			cmdY = yy;
			button(x + w - 56, yy + 4, 50, 14, () -> Lang.t("btn.copyShort"), Button.Style.SECONDARY, () -> {
				ClientBridge.copy(c.joinExample());
				toast(Lang.t("btn.copied"));
			}).tip(() -> Lang.t("games.copyTip"));
			yy += 28;
		}
		int bw = (w - 12) / 4;
		switch (gm.state()) {
			case ENTRY -> button(x, yy, bw * 2, 20, () -> Lang.t("btn.cancelGiveaway"), Button.Style.DANGER,
					() -> screen.confirm(Lang.t("btn.cancelGiveaway"), Lang.t("confirm.cancelGiveaway"), gm::cancelGiveaway));
			case RUNNING -> {
				button(x, yy, bw, 20, () -> Lang.t("btn.watch"), Button.Style.PRIMARY, ClientBridge::openArenaForce).icon("play", 0);
				Button add = button(x + bw + 4, yy, bw, 20, () -> Lang.t("btn.addTime"), Button.Style.SECONDARY, gm::addTime);
				add.icon("clock", Theme.accent()).tip(() -> Lang.t("btn.addTime.tip"));
				add.enabled = gm.canAddTime();
				button(x + (bw + 4) * 2, yy, bw, 20, () -> Lang.t("btn.endGame"), Button.Style.SECONDARY,
						() -> screen.confirm(Lang.t("btn.endGame"), Lang.t("confirm.endGame"), gm::endGame)).tip(() -> Lang.t("btn.endGame.tip"));
				button(x + (bw + 4) * 3, yy, bw, 20, () -> Lang.t("btn.cancelShort"), Button.Style.DANGER,
						() -> screen.confirm(Lang.t("btn.cancelGiveaway"), Lang.t("confirm.cancelGiveaway"), gm::cancelGiveaway));
			}
			default -> button(x, yy, bw * 2, 20, () -> Lang.t("btn.newGiveaway"), Button.Style.PRIMARY, () -> {
				gm.closeGame();
				screen.rebuildSoon();
			});
		}
		yy = endCard(yy + 26);
		if (gm.state() == GameManager.State.RESULTS) return;
		// players (joining: newest first, the host can remove someone)
		yy = beginCard("games.players", "users", Tone.BLUE, yy);
		playersY = yy;
		shown.clear();
		shown.addAll(lobby.participants());
		int hw = half();
		int rows = Math.min(shown.size(), 24);
		if (gm.state() == GameManager.State.ENTRY) {
			for (int i = 0; i < rows; i++) {
				Participant p = shown.get(shown.size() - 1 - i);
				int rx = x + (i % 2) * (hw + 10);
				button(rx + hw - 16, yy + (i / 2) * 14, 14, 12, () -> "✕", Button.Style.DANGER, () -> {
					lobby.remove(p.ign());
					screen.rebuildSoon();
				}).tip(() -> Lang.t("btn.remove") + " " + p.ign());
			}
		}
		yy += Math.max(14, ((rows + 1) / 2) * 14) + (shown.size() > rows ? 14 : 0);
		endCard(yy + 4);
	}

	// =================================================================== setup

	private void buildSetup(int yy) {
		ModConfig c = ConfigManager.get();
		GameSettings s = c.settings;

		// live chat: type the Twitch name and connect; the rest is on the Accounts page
		yy = beginCard(null, null, Tone.VIOLET, yy);
		TextField tw = field(x + 66, yy, w - 66 - 168, null, () -> c.twitchChannel,
				v -> c.twitchChannel = v.replace("#", "").replace("@", "").trim().toLowerCase(Locale.ROOT), "tw.channelSimple");
		tw.filter = ch -> Character.isLetterOrDigit(ch) || ch == '_';
		tw.maxLength = 25;
		tw.masked = () -> c.streamerMode;
		tw.onEnter = AccountsTab::connectTwitch;
		chatsY = yy;
		button(x + w - 164, yy, 80, 16, () -> twitchLive() ? Lang.t("btn.disconnect") : Lang.t("btn.connectNow"), twitchLive() ? Button.Style.SECONDARY : Button.Style.BRAND, () -> {
			if (twitchLive()) {
				c.twitchEnabled = false;
				ConfigManager.changed();
				StreamGames.twitch().disconnect();
			} else AccountsTab.connectTwitch();
		}).tip(() -> Lang.t("tw.simpleHelp"));
		button(x + w - 80, yy, 80, 16, () -> Lang.t("chats.setup") + " ›", Button.Style.SECONDARY, () -> screen.openTab(screen.tabIndex(AccountsTab.class)))
				.tip(() -> Lang.t("chats.setupTip"));
		yy = endCard(yy + 21);

		// 1 game mode with a running preview, rules and facts
		yy = beginCard(null, null, Tone.GREEN, yy);
		stepY[1] = yy;
		gameY = yy + 20;
		int gx = x + PREVIEW_W + 8, gw = w - PREVIEW_W - 8;
		button(gx, gameY, 18, 18, () -> "‹", Button.Style.SECONDARY, () -> cycleGame(-1)).tip(() -> Lang.t("setup.prevGame"));
		button(gx + 21, gameY, gw - 42, 18, () -> ConfigManager.get().selectedGame.displayName() + (picker ? "  ▲" : "  ▼"), Button.Style.SECONDARY, () -> {
			picker = !picker;
			screen.rebuildSoon();
		}).tip(() -> Lang.t(picker ? "setup.closePicker" : "setup.changeGame"));
		button(gx + gw - 18, gameY, 18, 18, () -> "›", Button.Style.SECONDARY, () -> cycleGame(1)).tip(() -> Lang.t("setup.nextGame"));
		yy = gameY + PREVIEW_H + 6;
		if (picker) yy = buildPicker(yy);
		if (c.selectedGame == GameType.HIDE_SEEK || c.selectedGame == GameType.HUNT) {
			field(x, yy, half(), "cfg.fixedSeeker", () -> c.fixedSeeker, v -> c.fixedSeeker = v.trim(), null).maxLength = 16;
			yy += 32;
		}
		yy = endCard(yy);

		// 2 entry time, 3 game length
		yy = beginCard(null, null, Tone.GREEN, yy);
		stepY[2] = yy;
		chips(yy, GameSettings.ENTRY_CHOICES, () -> s.entrySeconds, v -> s.entrySeconds = v);
		yy += ROW;
		stepY[3] = yy;
		chips(yy, GameSettings.LENGTH_CHOICES, () -> s.durationSeconds, v -> s.durationSeconds = v);
		yy += ROW;
		// 4 prize
		stepY[4] = yy;
		int cx = chipsX(), cw = x + w - cx;
		TextField prize = field(cx, yy + 2, cw - 118, null, () -> s.prize, v -> s.prize = v, "cfg.prizePh");
		prize.maxLength = 80;
		prize.boxIcon = "gift";
		String[] quick = {"100M", "500M", "1B"};
		for (int i = 0; i < quick.length; i++) {
			String q = quick[i];
			button(cx + cw - 114 + i * 39, yy + 2, 36, 16, () -> q, Button.Style.SECONDARY, () -> {
				s.prize = q;
				ConfigManager.changed();
			}).active = () -> q.equalsIgnoreCase(s.prize.trim());
		}
		yy += ROW;
		// 5 winners + minimum players
		stepY[5] = yy;
		int sw = (cw - 10) / 2;
		slider(cx, yy - 1, sw, "setup.winners", 1, 10, 1, () -> s.winners, v -> s.winners = (int) v, v -> String.valueOf((int) v));
		slider(cx + sw + 10, yy - 1, sw, "cfg.minPlayers", 1, 50, 1, () -> s.minPlayers, v -> s.minPlayers = (int) v, v -> String.valueOf((int) v));
		yy = endCard(yy + ROW - 2);

		// the one button
		int side = 88;
		Button start = button(x, yy - 2, w - (side + 4) * 2, 26, () -> Lang.t("btn.startGiveaway"), Button.Style.PRIMARY, () -> {
			if (StreamGames.manager().startGiveaway()) screen.rebuildSoon();
		});
		start.icon("play", 0).tip(() -> Lang.t("btn.startGiveaway.tip", secs(s.entrySeconds)));
		button(x + w - side * 2 - 4, yy - 2, side, 26, () -> Lang.t("btn.preview"), Button.Style.SECONDARY, StreamGames.manager()::startPreview)
				.icon("pad", Theme.secondary()).tip(() -> Lang.t("tip.preview"));
		button(x + w - side, yy - 2, side, 26, () -> Lang.t("setup.reset"), Button.Style.SECONDARY, () -> {
			c.settings = new GameSettings();
			ConfigManager.changed();
			screen.rebuildSoon();
		}).icon("reset", Theme.muted()).tip(() -> Lang.t("setup.reset.tip"));
		yy += 30;
		if (!GameHistory.all().isEmpty()) {
			button(x, yy, 150, 16, () -> Lang.t("btn.lastWinner"), Button.Style.GHOST, () -> StreamGames.manager().showWinner(GameHistory.all().get(0), false))
					.icon("trophy", Theme.GOLD);
			yy += 20;
		}
		noteWrapped(() -> Lang.t("setup.flow", c.joinExample()), x, yy, w);
	}

	/** Left edge of the value column in the numbered rows. */
	private int chipsX() { return x + Math.max(170, w * 2 / 5); }

	static boolean twitchLive() {
		return StreamGames.twitch().status() == dev.flay.streamgames.twitch.TwitchChatClient.Status.CONNECTED
				&& StreamGames.twitch().channel().equalsIgnoreCase(ConfigManager.get().twitchChannel);
	}

	private void cycleGame(int dir) {
		ModConfig c = ConfigManager.get();
		GameType[] all = GameType.values();
		c.selectedGame = all[Math.floorMod(c.selectedGame.ordinal() + dir, all.length)];
		ConfigManager.changed();
		screen.rebuildSoon();
	}

	private void chips(int yy, int[] values, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
		int cx = chipsX(), cw = (x + w - cx - (values.length - 1) * 5) / values.length;
		for (int i = 0; i < values.length; i++) {
			int v = values[i];
			button(cx + i * (cw + 5), yy + 1, cw, 18, () -> secs(v), get.getAsInt() == v ? Button.Style.PRIMARY : Button.Style.SECONDARY, () -> {
				set.accept(v);
				ConfigManager.changed();
				screen.rebuildSoon();
			});
		}
	}

	private int buildPicker(int yy) {
		ModConfig c = ConfigManager.get();
		TextField sf = add(new TextField(x, yy, w - 100, null, () -> search, v -> { search = v; screen.rebuildSoon(); }, () -> Lang.t("games.search")));
		sf.maxLength = 24;
		sf.boxIcon = "search";
		button(x + w - 94, yy, 94, 16, () -> Lang.t("games.random"), Button.Style.SECONDARY, () -> {
			GameType[] all = GameType.values();
			c.selectedGame = all[new Random().nextInt(all.length)];
			picker = false;
			ConfigManager.changed();
			screen.rebuildSoon();
		}).icon("shuffle", Theme.accent()).tip(() -> Lang.t("games.randomTip"));
		yy += 22;
		grid.clear();
		String q = search.trim().toLowerCase(Locale.ROOT);
		for (GameType t : GameType.values())
			if (q.isEmpty() || t.displayName().toLowerCase(Locale.ROOT).contains(q) || t.description().toLowerCase(Locale.ROOT).contains(q))
				grid.add(t);
		gridY = yy;
		cardW = (w - GAP * (COLS - 1)) / COLS;
		for (int i = 0; i < grid.size(); i++) {
			GameType t = grid.get(i);
			Button card = button(x + (i % COLS) * (cardW + GAP), yy + (i / COLS) * (CARD_H + GAP), cardW, CARD_H, () -> "", Button.Style.SECONDARY, () -> {
				c.selectedGame = t;
				picker = false;
				ConfigManager.changed();
				screen.rebuildSoon();
			});
			card.tip(t::description);
			card.active = () -> c.selectedGame == t;
		}
		return yy + Math.max(16, (grid.size() + COLS - 1) / COLS * (CARD_H + GAP)) + 4;
	}

	// =================================================================== running preview

	private static Simulation demo;
	private static GameType demoType;
	private static long demoFrame;

	/** A real, muted round of the selected game with sample characters, played in the small window. */
	private static void drawPreview(GuiGraphics g, GameType t, int px, int py) {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - demoFrame) / 1e9f);
		demoFrame = now;
		if (demo == null || demoType != t || demo.finishedFor() > 3f) {
			GameSettings s = new GameSettings();
			s.durationSeconds = 40;
			demo = t.create(CharacterPool.sampleNames(8), s, new Random());
			demoType = t;
		}
		demo.tick(dt);
		demo.drainCues();
		Draw.round(g, px - 1, py - 1, PREVIEW_W + 2, PREVIEW_H + 2, 2, Theme.withAlpha(t.iconColor, 0xC0));
		GuiCanvas.renderSimulation(g, demo, px, py, PREVIEW_W, PREVIEW_H);
	}

	// =================================================================== drawing

	@Override
	protected void draw(GuiGraphics g, int mx, int my) {
		GameManager gm = StreamGames.manager();
		if (builtState != gm.state()) return; // rebuilt on the next frame
		if (showsStatus(gm)) {
			drawStatus(g);
			return;
		}
		int ix = x + 8, iw = w - 16; // inside the cards
		ModConfig c = ConfigManager.get();
		GameSettings s = c.settings;
		Icons.draw(g, "link", ix, chatsY + 3, 10, 0xFF9B6BFF);
		Draw.text(g, "Twitch", ix + 16, chatsY + 4, Theme.text());
		GameType t = c.selectedGame;
		step(g, 1, null, "setup.game", null);
		drawPreview(g, t, ix, gameY);
		int tx = ix + PREVIEW_W + 8, tw = iw - PREVIEW_W - 8, ty = gameY + 23;
		for (String l : BaseScreen.wrap(t.description(), (int) (tw / 0.85f))) {
			Draw.scaled(g, l, tx, ty, 0.85f, Theme.text(), false, false);
			ty += 9;
		}
		for (String l : BaseScreen.wrap(Lang.t("setup.rules") + " " + t.rules(), (int) (tw / 0.75f))) {
			Draw.scaled(g, l, tx, ty, 0.75f, Theme.muted(), false, false);
			ty += 8;
		}
		Draw.scaled(g, Lang.t("setup.facts", t.minPlayers(), secs(s.durationSeconds)), tx, gameY + PREVIEW_H - 7, 0.75f, Theme.accent(), false, false);
		step(g, 2, "clock", "setup.entry", "setup.entryHint");
		step(g, 3, "hourglass", "setup.length", "setup.lengthHint");
		step(g, 4, "gift", "setup.prize", "setup.prizeHint");
		step(g, 5, "users", "setup.winners", "setup.winnersHint");
		if (picker && gridY >= 0 && grid.isEmpty()) Draw.text(g, Lang.t("board.noMatch"), ix, gridY + 4, Theme.faint());
	}

	/** Numbered circle, icon, title and a short explanation below it. */
	private void step(GuiGraphics g, int n, String icon, String key, String hintKey) {
		int yy = stepY[n], ix = x + 8;
		Draw.roundV(g, ix, yy + 1, 15, 15, 7, Theme.mix(Theme.accent(), 0xFFFFFFFF, 0.15f), Theme.mix(Theme.accent(), 0xFF000000, 0.25f));
		Draw.scaled(g, String.valueOf(n), ix + 8, yy + 5, 1f, 0xFF08110B, true, false);
		int tx = ix + 22;
		if (icon != null) {
			Icons.draw(g, icon, tx, yy + 3, 12, Theme.accent());
			tx += 18;
		}
		int max = x + 8 + Math.max(170, (w - 16) * 2 / 5) - tx - 4;
		Draw.heading(g, Draw.fit(Lang.t(key), max), tx, hintKey == null ? yy + 5 : yy + 1, Theme.text());
		if (hintKey != null) Draw.scaled(g, Draw.fit(Lang.t(hintKey), (int) (max / 0.75f)), tx, yy + 11, 0.75f, Theme.muted(), false, false);
	}

	private void drawStatus(GuiGraphics g) {
		GameManager gm = StreamGames.manager();
		Lobby lobby = StreamGames.lobby();
		ModConfig c = ConfigManager.get();
		GameType t = gm.runningType();
		int ix = x + 8, iw = w - 16;
		Icons.draw(g, "pad", ix, statusY, 18, 0xFF000000 | t.iconColor);
		Draw.scaled(g, t.displayName(), ix + 25, statusY, 1.2f, Theme.text(), false, Theme.shadowText());
		int color = switch (gm.state()) {
			case ENTRY -> Theme.primary();
			case RUNNING -> Theme.accent();
			default -> Theme.GOLD;
		};
		Draw.pill(g, gm.statusText(), ix + 32 + (int) (Draw.font().width(t.displayName()) * 1.2f), statusY, color);
		Draw.scaled(g, Draw.fit(gm.startInfo() + "  ·  " + Lang.t("hud.prize") + ": " + c.prize() + "  ·  " + Lang.n("setup.winnersShort", gm.runningSettings().winners),
				(int) ((iw - 110) / 0.8f)), ix + 25, statusY + 13, 0.8f, Theme.muted(), false, false);
		if (gm.state() == GameManager.State.RUNNING && gm.simulation() != null && gm.simulation().hasEliminations()) {
			int j = gm.simulation().joinedCount(), a = gm.simulation().aliveCount();
			Draw.scaled(g, Lang.t("stat.joined", j) + "  ·  " + Lang.t("stat.alive", a) + "  ·  " + Lang.t("stat.out", j - a), ix + 25, statusY + 23, 0.8f, Theme.accent(), false, false);
		}
		String timer = null;
		float progress = 0;
		if (gm.state() == GameManager.State.ENTRY) {
			timer = Draw.time((gm.entryRemainingMs() + 999) / 1000);
			progress = gm.entryProgress();
		} else if (gm.state() == GameManager.State.RUNNING) {
			timer = Draw.time((long) Math.ceil(Math.max(0, gm.gameRemainingSeconds())));
			progress = gm.gameProgress();
		}
		if (timer != null) {
			Draw.scaled(g, timer, ix + iw - Draw.font().width(timer) * 2.2f, statusY + 2, 2.2f, Theme.text(), false, Theme.shadowText());
			Draw.progress(g, ix, statusY + 34, iw, 3, progress, color);
		} else if (!gm.winners().isEmpty()) {
			Draw.right(g, Draw.fit(String.join(", ", gm.winners()), iw / 2), ix + iw, statusY + 6, Theme.GOLD);
		}
		if (cmdY >= 0) {
			Draw.panel(g, ix, cmdY, iw, 22, Theme.radius(), Theme.withAlpha(Theme.primary(), 0x24), Theme.withAlpha(Theme.primary(), 0xB0));
			String type = Lang.t("hud.typeJoin");
			Draw.text(g, type, ix + 7, cmdY + 7, Theme.muted());
			Draw.text(g, c.joinExample(), ix + 13 + Draw.font().width(type), cmdY + 7, Theme.accent());
		}
		if (gm.state() == GameManager.State.RESULTS) return;
		Draw.right(g, Lang.t("part.countSimple", lobby.size()), ix + iw, playersY - 18, Theme.muted());
		if (shown.isEmpty()) Draw.text(g, Lang.t(gm.isPreview() ? "games.previewPlayers" : "part.empty", c.joinExample()), ix, playersY + 2, Theme.faint());
		int hw = (iw - 10) / 2;
		long now = System.currentTimeMillis();
		int rows = Math.min(shown.size(), 24);
		for (int i = 0; i < rows; i++) {
			Participant p = shown.get(shown.size() - 1 - i);
			int rx = ix + (i % 2) * (hw + 10), ry = playersY + (i / 2) * 14;
			float age = (now - p.joinedAt()) / 1000f;
			if (age < 1.5f) Draw.round(g, rx - 2, ry - 1, hw, 13, 2, Theme.accentA((int) (70 * (1 - age / 1.5f))));
			CharacterRenderer.head(g, p.ign(), rx, ry + 1, 10);
			Draw.text(g, Draw.fit(p.ign(), hw - 80), rx + 14, ry + 2, Theme.text());
			String src = p.platform() == null ? Lang.t("part.manual") : p.platform();
			Draw.right(g, src, rx + hw - 20, ry + 2, WinnerPopup.platformColor(p.platform()));
		}
		if (shown.size() > rows) Draw.text(g, Lang.t("hud.more", shown.size() - rows), ix, playersY + ((rows + 1) / 2) * 14 + 2, Theme.muted());
	}

	@Override
	public void drawOver(GuiGraphics g, int mx, int my) {
		if (!picker || gridY < 0 || showsStatus(StreamGames.manager())) return;
		int ix = x + 8;
		for (int i = 0; i < grid.size(); i++) {
			GameType t = grid.get(i);
			int bx = ix + (i % COLS) * (cardW + GAP), by = gridY + (i / COLS) * (CARD_H + GAP);
			if (!screen.inView(by, CARD_H)) continue;
			Draw.round(g, bx + 4, by + 5, 3, CARD_H - 10, 1, 0xFF000000 | t.iconColor);
			Draw.text(g, Draw.fit(t.displayName(), cardW - 18), bx + 12, by + 6, ConfigManager.get().selectedGame == t ? Theme.accent() : Theme.text());
			Draw.scaled(g, Draw.fit(t.description(), (int) ((cardW - 18) / 0.7f)), bx + 12, by + 18, 0.7f, Theme.muted(), false, false);
		}
	}
}
