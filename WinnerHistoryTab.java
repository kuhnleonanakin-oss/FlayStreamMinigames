package dev.flay.streamgames.ui.tab;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.game.GameType;
import dev.flay.streamgames.history.GameHistory;
import dev.flay.streamgames.hud.WinnerPopup;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.render.CharacterRenderer;
import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.render.Icons;
import dev.flay.streamgames.ui.Theme;
import dev.flay.streamgames.ui.widget.Button;
import dev.flay.streamgames.ui.widget.TextField;
import net.minecraft.client.gui.GuiGraphics;

import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Winner History: one card per win, newest first. No rankings or points, only what happened: who
 * won which game, what, when and from which platform. Same records as the winner popup.
 */
public class WinnerHistoryTab extends Tab {
	private static final int CARD_H = 52, GAP = 6;
	private static String query = "";

	private record Win(GameHistory.Record game, GameHistory.Winner winner) {}

	private final List<Win> wins = new ArrayList<>();
	private final List<Float> hover = new ArrayList<>();
	private int gridY, builtRecords = -1;
	private Object newest;

	@Override public String titleKey() { return "nav.winners"; }
	@Override public String subtitleKey() { return "sub.winners"; }
	@Override public String icon() { return "trophy"; }

	/** Updates by itself after every finished minigame. */
	@Override
	public boolean needsRebuild() {
		List<GameHistory.Record> all = GameHistory.all();
		return all.size() != builtRecords || !all.isEmpty() && all.get(0) != newest;
	}

	@Override
	protected void build() {
		List<GameHistory.Record> all = GameHistory.all();
		builtRecords = all.size();
		newest = all.isEmpty() ? null : all.get(0);
		int bw = 92;
		TextField f = add(new TextField(x, y, w - (bw + 4) * 2, null, () -> query, v -> { query = v; filter(); screen.rebuildSoon(); }, () -> Lang.t("win.search")));
		f.maxLength = 30;
		f.boxIcon = "search";
		button(x + w - bw * 2 - 4, y, bw, 16, () -> Lang.t("win.export"), Button.Style.SECONDARY, () -> {
			Path p = ConfigManager.export("winners", "csv", csv());
			toast(Lang.t("hist.exported", p.getFileName()));
		}).icon("save", Theme.secondary()).enabled = !all.isEmpty();
		button(x + w - bw, y, bw, 16, () -> Lang.t("win.clear"), Button.Style.DANGER, () -> screen.confirm(Lang.t("win.clear"), Lang.t("confirm.clearHistory"), () -> {
			GameHistory.clear();
			screen.rebuildSoon();
		})).enabled = !all.isEmpty();
		gridY = y + 24;
		filter();
		int rows = (wins.size() + 1) / 2;
		labels.add(new Object[]{(java.util.function.Supplier<String>) () -> "", x, gridY + Math.max(40, rows * (CARD_H + GAP)) - 8, 2, false});
	}

	private void filter() {
		String q = query.trim().toLowerCase(Locale.ROOT);
		wins.clear();
		List<GameHistory.Record> all = new ArrayList<>(GameHistory.all());
		all.sort((a, b) -> Long.compare(b.time, a.time));
		for (GameHistory.Record r : all)
			for (GameHistory.Winner w : r.winners) {
				String text = (w.ign + " " + w.prize + " " + r.game.displayName() + " " + w.platform).toLowerCase(Locale.ROOT);
				if (q.isEmpty() || text.contains(q)) wins.add(new Win(r, w));
			}
		hover.clear();
		for (int i = 0; i < wins.size(); i++) hover.add(0f);
	}

	private static String csv() {
		SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm");
		StringBuilder sb = new StringBuilder("date;game;winner;platform;prize;participants;seconds\n");
		for (GameHistory.Record r : GameHistory.all())
			for (GameHistory.Winner w : r.winners)
				sb.append(fmt.format(new Date(r.time))).append(';').append(r.game.displayName()).append(';').append(w.ign).append(';')
						.append(w.platform == null ? "" : w.platform).append(';').append(w.prize == null ? "" : w.prize.replace(";", ",")).append(';')
						.append(r.participants).append(';').append(r.seconds).append('\n');
		return sb.toString();
	}

	@Override
	protected void draw(GuiGraphics g, int mx, int my) {
		if (wins.isEmpty()) {
			Icons.draw(g, "trophy", x + w / 2f - 12, gridY + 12, 24, Theme.withAlpha(Theme.GOLD, 0x80));
			Draw.center(g, Lang.t(GameHistory.all().isEmpty() ? "win.empty" : "board.noMatch"), x + w / 2, gridY + 44, Theme.muted());
			return;
		}
		SimpleDateFormat day = new SimpleDateFormat(Lang.get() == Lang.Language.DE ? "dd.MM.yyyy" : "MMM d, yyyy", Lang.get() == Lang.Language.DE ? Locale.GERMAN : Locale.ENGLISH);
		SimpleDateFormat clock = new SimpleDateFormat("HH:mm");
		int cw = (w - GAP) / 2;
		for (int i = 0; i < wins.size(); i++) {
			int cx = x + (i % 2) * (cw + GAP), cy = gridY + (i / 2) * (CARD_H + GAP);
			if (!screen.inView(cy, CARD_H)) continue; // long histories stay cheap
			Win win = wins.get(i);
			GameHistory.Winner p = win.winner();
			GameType t = win.game().game;
			boolean over = mx >= cx && mx < cx + cw && my >= cy && my < cy + CARD_H;
			float a = hover.get(i) + ((over ? 1f : 0f) - hover.get(i)) * 0.25f;
			hover.set(i, a);
			cy -= Math.round(2 * a);
			Draw.roundV(g, cx, cy, cw, CARD_H, 4, Theme.mix(Theme.surface(), Theme.withAlpha(Theme.GOLD, Theme.surface() >>> 24), 0.05f + 0.07f * a), Theme.surface());
			Draw.gradientFrame(g, cx, cy, cw, CARD_H, 4, Theme.mix(Theme.withAlpha(Theme.GOLD, 0xB0), Theme.GOLD, a), Theme.primary(), a > 0.3f && Theme.glowOn());
			// head with golden frame and crown
			Draw.round(g, cx + 7, cy + 13, 30, 30, 3, Theme.GOLD);
			CharacterRenderer.head(g, p.ign, cx + 9, cy + 15, 26);
			Icons.draw(g, "crown", cx + 15, cy + 2, 13, Theme.GOLD);
			int tx = cx + 44, right = cx + cw - 7;
			String date = day.format(new Date(win.game().time)), time = clock.format(new Date(win.game().time));
			int dw = (int) (Draw.font().width(date) * 0.75f);
			Draw.scaled(g, date, right - dw, cy + 7, 0.75f, Theme.muted(), false, false);
			Draw.scaled(g, time, right - Draw.font().width(time) * 0.75f, cy + 16, 0.75f, Theme.faint(), false, false);
			Draw.scaled(g, Draw.fit(p.ign, (int) ((right - dw - tx - 6) / 1.15f)), tx, cy + 7, 1.15f, Theme.text(), false, true);
			Draw.round(g, tx, cy + 22, 4, 4, 1, 0xFF000000 | t.iconColor);
			Draw.scaled(g, Draw.fit(t.displayName(), (int) ((right - tx - 12) / 0.8f)), tx + 8, cy + 21, 0.8f, Theme.muted(), false, false);
			Icons.draw(g, "gift", tx, cy + 34, 9, Theme.GOLD);
			int chip = p.platform == null ? 0 : (int) (Draw.font().width(p.platform) * 0.75f) + 14;
			Draw.text(g, Draw.fit(p.prize == null ? "" : p.prize, right - tx - 18 - chip), tx + 13, cy + 35, Theme.GOLD);
			if (p.platform != null) WinnerPopup.platform(g, p.platform, right - chip, cy + 33);
		}
	}
}
