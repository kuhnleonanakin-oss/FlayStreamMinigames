package dev.flay.streamgames.ui.tab;

import dev.flay.streamgames.FlayStreamClient;
import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.config.ModConfig;
import dev.flay.streamgames.core.ClientBridge;
import dev.flay.streamgames.core.StreamGames;
import dev.flay.streamgames.game.CharacterPool;
import dev.flay.streamgames.history.GameHistory;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.ui.Theme;
import dev.flay.streamgames.ui.widget.Button;
import net.minecraft.client.gui.GuiGraphics;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/** Settings: general, sound, game look, winner popup, shortcuts, privacy, backup. */
public class SettingsTab extends Tab {
	private int keysY;

	@Override public String titleKey() { return "nav.settings"; }
	@Override public String subtitleKey() { return "sub.settings"; }
	@Override public String icon() { return "gear"; }

	@Override
	protected void build() {
		ModConfig c = ConfigManager.get();
		int blue = Theme.secondary(), green = Theme.accent();

		int yy = beginCard("set.general", "gear", Tone.VIOLET, y);
		int hw = half();
		cycle(x, yy, hw, "set.language", Arrays.asList(Lang.Language.values()), () -> c.language, v -> c.language = v,
				v -> v == Lang.Language.EN ? "English" : "Deutsch").icon("globe", blue);
		toggle(col2(), yy + 11, hw, "set.tooltips", () -> c.tooltips, v -> c.tooltips = v).icon("info", blue);
		yy = endCard(yy + 31);

		yy = beginCard("set.soundSection", "speaker", Tone.BLUE, yy);
		toggle(x, yy, hw, "set.sound", () -> c.sounds, v -> c.sounds = v).icon("note", blue);
		toggle(x, yy + 17, hw, "set.notifySound", () -> c.notificationSound, v -> c.notificationSound = v).icon("bell", blue);
		slider(col2(), yy + 3, hw, "set.volume", 0, 1, 0.05, () -> c.soundVolume, v -> c.soundVolume = (float) v, Tab::pct).icon("speaker", blue);
		yy = endCard(yy + 35);

		yy = beginCard("set.gameLook", "pad", Tone.GREEN, yy);
		toggle(x, yy, hw, "set.particles", () -> c.particles, v -> c.particles = v).icon("spark", green);
		toggle(col2(), yy, hw, "set.nameTags", () -> c.nameTags, v -> c.nameTags = v).icon("tag", blue);
		toggle(x, yy + 17, hw, "set.randomCharacters", () -> c.randomCharacters, v -> c.randomCharacters = v).icon("shuffle", green);
		toggle(col2(), yy + 17, hw, "set.reduceEffects", () -> c.reduceEffects, v -> c.reduceEffects = v).icon("eyeoff", blue);
		cycle(x, yy + 36, hw, "set.charSize", Arrays.asList(ModConfig.CharSize.values()), () -> c.charSize, v -> c.charSize = v, v -> Lang.t("size." + v.name())).icon("person", green);
		toggle(col2(), yy + 47, hw, "set.fullscreen", () -> c.fullscreenGames, v -> c.fullscreenGames = v).icon("box", blue);
		yy = endCard(yy + 67);

		yy = beginCard("set.popup", "trophy", Tone.VIOLET, yy);
		slider(x, yy, hw, "set.popupTime", 3, 30, 1, () -> c.popupSeconds, v -> c.popupSeconds = (int) v, v -> (int) v + " s").icon("clock", blue);
		slider(col2(), yy, hw, "set.popupSize", 0.6, 1.5, 0.05, () -> c.popupScale, v -> c.popupScale = (float) v, Tab::pct).icon("move", blue);
		yy += 27;
		cycle(x, yy, hw, "set.popupPos", Arrays.asList(ModConfig.PopupPosition.values()), () -> c.popupPosition, v -> c.popupPosition = v, v -> Lang.t("set.popupPos." + v.name())).icon("box", blue);
		toggle(col2(), yy, hw, "set.popupAnim", () -> c.popupAnimation, v -> c.popupAnimation = v).icon("spark", green);
		button(col2(), yy + 16, hw, 15, () -> Lang.t("set.popupTest"), Button.Style.SECONDARY, SettingsTab::testPopup).icon("play", green);
		yy = endCard(yy + 35);

		yy = beginCard("set.keys", "keys", Tone.BLUE, yy);
		keysY = yy;
		yy += 48;
		button(x, yy, hw, 16, () -> Lang.t("set.openControls"), Button.Style.SECONDARY, FlayStreamClient::openControls).icon("keys", blue);
		yy = endCard(yy + 20);

		yy = beginCard("set.privacy", "shield", Tone.VIOLET, yy);
		toggle(x, yy, w, "set.streamerMode", () -> c.streamerMode, v -> c.streamerMode = v).icon("eyeoff", blue);
		yy = noteWrapped(() -> Lang.t("set.legal"), x, yy + 18, w);
		yy = endCard(yy + 2);

		yy = beginCard("set.backup", "db", Tone.BLUE, yy);
		int bw = (w - 8) / 3;
		button(x, yy, bw, 18, () -> Lang.t("set.backupNow"), Button.Style.SECONDARY, () -> {
			Path p = ConfigManager.backup();
			toast(Lang.t("set.backupDone", p.getFileName()));
			screen.rebuildSoon();
		}).icon("save", Theme.primary());
		button(x + bw + 4, yy, bw, 18, () -> Lang.t("set.openFolder"), Button.Style.SECONDARY, () -> ClientBridge.openFolder(ConfigManager.dir())).icon("folder", blue);
		button(x + (bw + 4) * 2, yy, bw, 18, () -> Lang.t("set.reset"), Button.Style.DANGER, () -> screen.confirm(Lang.t("set.reset"), Lang.t("confirm.reset"), () -> {
			ConfigManager.backup();
			ConfigManager.resetToDefaults();
			toast(Lang.t("set.resetDone"));
			screen.rebuildSoon();
		})).icon("reset", 0);
		yy += 23;
		List<Path> backups = ConfigManager.backups();
		if (backups.isEmpty()) {
			note(() -> Lang.t("set.noBackups"), x, yy + 1);
			yy += 12;
		}
		for (int i = 0; i < Math.min(5, backups.size()); i++) {
			Path p = backups.get(i);
			button(x, yy, w, 15, () -> Lang.t("set.restore", p.getFileName().toString()), Button.Style.SECONDARY,
					() -> screen.confirm(Lang.t("set.restoreTitle"), Lang.t("confirm.restore", p.getFileName()), () -> {
						toast(Lang.t(ConfigManager.restore(p) ? "set.restored" : "set.restoreFailed"));
						screen.rebuildSoon();
					}));
			yy += 18;
		}
		endCard(yy);
	}

	/** Shows the popup with a sample winner so size, position and time can be judged; nothing is saved. */
	private static void testPopup() {
		ModConfig c = ConfigManager.get();
		GameHistory.Record r = new GameHistory.Record();
		r.time = System.currentTimeMillis();
		r.game = c.selectedGame;
		r.participants = 24;
		List<String> names = CharacterPool.sampleNames(c.settings.winners);
		for (int i = 0; i < names.size(); i++) r.winners.add(new GameHistory.Winner(i + 1, names.get(i), c.prize(), "Twitch", 60));
		StreamGames.manager().showWinner(r, true);
	}

	@Override
	protected void draw(GuiGraphics g, int mx, int my) {
		int ix = x + 8, iw = w - 16;
		String[][] keys = {
				{FlayStreamClient.keyName(0), "key.desc.open"}, {FlayStreamClient.keyName(1), "key.desc.lobby"},
				{FlayStreamClient.keyName(2), "key.desc.start"}, {FlayStreamClient.keyName(3), "key.desc.hud"},
				{FlayStreamClient.keyName(4), "key.desc.editHud"}, {FlayStreamClient.keyName(5), "key.desc.addTime"},
				{"Ctrl+Z / Ctrl+F", "key.desc.menu"}, {"Ctrl+1 … 6", "key.desc.tabs"}};
		for (int i = 0; i < keys.length; i++) {
			int cx = ix + (i % 2) * (iw / 2), cy = keysY + (i / 2) * 11;
			int kw = Math.max(16, (int) (Draw.font().width(keys[i][0]) * 0.85f) + 8);
			Draw.panel(g, cx, cy - 1, kw, 10, 2, Theme.surface3(), Theme.border());
			Draw.scaled(g, keys[i][0], cx + kw / 2f, cy + 1, 0.85f, Theme.accent(), true, false);
			Draw.scaled(g, Draw.fit(Lang.t(keys[i][1]), (int) ((iw / 2 - kw - 10) / 0.85f)), cx + kw + 5, cy + 1, 0.85f, Theme.muted(), false, false);
		}
	}
}
