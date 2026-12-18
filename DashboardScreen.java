package dev.flay.streamgames.ui;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.config.ModConfig;
import dev.flay.streamgames.core.StreamGames;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.twitch.TwitchChatClient;
import dev.flay.streamgames.ui.tab.*;
import dev.flay.streamgames.ui.widget.Button;
import dev.flay.streamgames.ui.widget.TextField;
import dev.flay.streamgames.ui.widget.Toggle;
import dev.flay.streamgames.ui.widget.Widget;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The main window: navigation, header (search, undo, language) and the active tab. */
public class DashboardScreen extends BaseScreen {
	public static final Identifier LOGO = Identifier.fromNamespaceAndPath("flaystream", "textures/gui/logo.png");

	private static int currentTab = 0;
	private static final int[] scroll = new int[16];

	private final List<Tab> tabs = List.of(new MinigamesTab(), new AccountsTab(), new HudTab(), new WinnerHistoryTab(), new DesignTab(), new SettingsTab());

	private final Set<Widget> content = new HashSet<>();
	private int wx, wy, ww, wh;        // window
	private int cx, cy, cw, ch;        // content area
	private boolean rebuildSoon;
	private String search = "";
	private TextField searchField;
	private final List<Object[]> results = new ArrayList<>(); // {tabIndex, label}

	public DashboardScreen(Screen parent) {
		super(Component.literal("Flay_w Stream Minigames"), parent);
	}

	public void rebuildSoon() { rebuildSoon = true; }

	public void openTab(int index) {
		currentTab = Math.max(0, Math.min(tabs.size() - 1, index));
		search = "";
		rebuildSoon = true;
	}

	public int tabIndex(Class<? extends Tab> type) {
		for (int i = 0; i < tabs.size(); i++) if (type.isInstance(tabs.get(i))) return i;
		return 0;
	}

	/** Whether a block of the scrolled content is visible (lets long pages skip drawing). */
	public boolean inView(int top, int height) { return top + height > cy + scrollY() && top < cy + scrollY() + ch; }

	@Override
	protected void build() {
		content.clear();
		ModConfig cfg = ConfigManager.get();
		ww = Math.max(320, Math.min(width - 12, 620));
		wh = Math.max(200, Math.min(height - 12, 360));
		wx = (width - ww) / 2;
		wy = (height - wh) / 2;
		cx = wx + 12;
		cy = wy + 62;
		cw = ww - 28;
		ch = wh - 62 - 22;

		// navigation
		int gap = 4, bw = (ww - 16 - gap * (tabs.size() - 1)) / tabs.size();
		for (int i = 0; i < tabs.size(); i++) {
			final int idx = i;
			Tab t = tabs.get(i);
			Button b = new Button(wx + 8 + i * (bw + gap), wy + 34, bw, 20, () -> Lang.t(t.titleKey()), Button.Style.TAB, () -> openTab(idx));
			b.icon(t.icon(), t.icon().equals("star") || t.icon().equals("trophy") ? Theme.GOLD : t.icon().equals("gear") ? Theme.accent() : Theme.secondary());
			b.tip(() -> Lang.t(t.subtitleKey()));
			b.active = () -> currentTab == idx && search.isEmpty();
			add(b);
		}

		// header controls (right to left)
		int hx = wx + ww - 8, hy = wy + 9;
		add(new Button(hx - 16, hy, 16, 16, () -> "✕", Button.Style.SECONDARY, this::onClose)).tip(() -> Lang.t("app.close") + " (Esc)");
		hx -= 20;
		Button undo = add(new Button(hx - 18, hy, 18, 16, () -> "↶", Button.Style.SECONDARY, this::undo));
		undo.tip(() -> Lang.t("btn.undo") + " (Ctrl+Z)");
		undo.enabled = ConfigManager.canUndo();
		hx -= 22;
		int sw = Math.min(140, ww / 4);
		searchField = add(new TextField(hx - sw, hy, sw, null, () -> search, v -> {
			search = v;
			updateResults();
		}, () -> Lang.t("search.placeholder")));
		searchField.maxLength = 30;
		searchField.boxIcon = "search";
		searchField.tip(() -> "Ctrl+F");

		if (!search.isEmpty()) {
			updateResults();
			return;
		}
		Tab tab = tabs.get(currentTab);
		for (Widget w : tab.build(this, cx, cy, cw, ch)) {
			widgets.add(w);
			content.add(w);
		}
		clampScroll();
	}

	@Override protected int flagsRight() { return wx + ww - 10; }

	@Override protected int flagsTop() { return wy + wh - 17; }

	private void updateResults() {
		results.clear();
		String q = search.trim().toLowerCase(Locale.ROOT);
		if (q.isEmpty()) {
			rebuildSoon = true;
			return;
		}
		for (int i = 0; i < tabs.size(); i++) {
			Tab t = tabs.get(i);
			if (Lang.t(t.titleKey()).toLowerCase(Locale.ROOT).contains(q)) results.add(new Object[]{i, Lang.t(t.titleKey())});
			for (Widget w : t.build(this, cx, cy, cw, ch)) {
				String label = labelOf(w);
				if (label != null && label.toLowerCase(Locale.ROOT).contains(q)) results.add(new Object[]{i, label, w.y - cy});
			}
		}
		// result buttons
		widgets.removeIf(content::contains);
		content.clear();
		int y = cy + 16;
		for (int i = 0; i < Math.min(results.size(), (ch - 20) / 18); i++) {
			Object[] r = results.get(i);
			int tabIdx = (int) r[0];
			int target = r.length > 2 ? (int) r[2] : 0;
			Button b = new Button(cx, y, cw, 16, () -> Lang.t(tabs.get(tabIdx).titleKey()) + "  ›  " + r[1], Button.Style.SECONDARY, () -> {
				openTab(tabIdx);
				scroll[tabIdx] = Math.max(0, target - 20);
			});
			widgets.add(b);
			content.add(b);
			y += 18;
		}
	}

	private static String labelOf(Widget w) {
		if (w instanceof Toggle || w instanceof dev.flay.streamgames.ui.widget.Slider || w instanceof dev.flay.streamgames.ui.widget.Cycle || w instanceof TextField) {
			return w.searchLabel();
		}
		if (w instanceof Button b) return b.searchLabel();
		return null;
	}

	private void undo() {
		if (ConfigManager.undo()) {
			StreamGames.manager().toast(Lang.t("toast.undone"));
			rebuildSoon = true;
		}
	}

	private void clampScroll() {
		int max = Math.max(0, tabs.get(currentTab).contentHeight - ch);
		scroll[currentTab] = Math.max(0, Math.min(max, scroll[currentTab]));
	}

	private int scrollY() { return search.isEmpty() ? scroll[currentTab] : 0; }

	@Override
	protected double contentMouseY(Widget w, double my) {
		return content.contains(w) ? my + scrollY() : my;
	}

	@Override
	protected boolean isInContent(Widget w) { return content.contains(w); }

	@Override
	protected boolean inContentArea(double mx, double my) {
		return mx >= cx - 4 && mx < cx + cw + 4 && my >= cy && my < cy + ch;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		for (Widget w : widgets) {
			if (w instanceof dev.flay.streamgames.ui.widget.Slider s && content.contains(w) && s.scroll(mx, my + scrollY(), sy)) return true;
		}
		if (inContentArea(mx, my) && search.isEmpty()) {
			scroll[currentTab] -= (int) (sy * 18);
			clampScroll();
			return true;
		}
		return false;
	}

	@Override
	protected boolean shortcut(int key, int mods) {
		boolean ctrl = (mods & GLFW.GLFW_MOD_CONTROL) != 0;
		if (ctrl && key == GLFW.GLFW_KEY_Z) { undo(); return true; }
		if (ctrl && key == GLFW.GLFW_KEY_S) { ConfigManager.save(); StreamGames.manager().toast(Lang.t("toast.saved")); return true; }
		if (ctrl && key == GLFW.GLFW_KEY_F) { searchField.focused = true; return true; }
		if (ctrl && key >= GLFW.GLFW_KEY_0 && key <= GLFW.GLFW_KEY_9) {
			if (key != GLFW.GLFW_KEY_0) openTab(key - GLFW.GLFW_KEY_1);
			return true;
		}
		if (!anyFieldFocused() && key == GLFW.GLFW_KEY_PAGE_DOWN) { scroll[currentTab] += ch - 20; clampScroll(); return true; }
		if (!anyFieldFocused() && key == GLFW.GLFW_KEY_PAGE_UP) { scroll[currentTab] -= ch - 20; clampScroll(); return true; }
		return false;
	}

	@Override
	protected void draw(GuiGraphics g, int mx, int my) {
		if (search.isEmpty() && tabs.get(currentTab).needsRebuild() && !anyFieldFocused()) rebuildSoon = true;
		if (rebuildSoon) {
			rebuildSoon = false;
			rebuild();
		}
		float ease = 1f - (1f - openAnim) * (1f - openAnim);
		g.pose().pushMatrix();
		float s = 0.96f + 0.04f * ease;
		g.pose().translate(wx + ww / 2f, wy + wh / 2f + (1 - ease) * 6);
		g.pose().scale(s, s);
		g.pose().translate(-(wx + ww / 2f), -(wy + wh / 2f));

		Draw.shadow(g, wx, wy, ww, wh, Theme.radius() + 4);
		Draw.roundV(g, wx, wy, ww, wh, Theme.radius() + 4, Theme.mix(Theme.window(), Theme.withAlpha(Theme.primary(), Theme.window() >>> 24), 0.10f), Theme.window());
		if (Theme.backgroundOn()) AnimatedBackground.render(g, wx, wy, ww, wh);
		Draw.gradientFrame(g, wx, wy, ww, wh, Theme.radius() + 4, Theme.primary(), Theme.secondary(), Theme.glowOn());

		// brand
		g.pose().pushMatrix();
		g.pose().translate(wx + 9, wy + 5);
		g.pose().scale(24 / 128f, 24 / 128f);
		g.blit(RenderPipelines.GUI_TEXTURED, LOGO, 0, 0, 0f, 0f, 128, 128, 128, 128);
		g.pose().popMatrix();
		Draw.text(g, Lang.t("app.by"), wx + 39, wy + 13, Theme.muted());
		String a = "FLAY_W ", b = "STREAM GAMES";
		float ts = 1.35f;
		int tw = (int) ((Draw.font().width(a) + Draw.font().width(b)) * ts);
		int left = wx + 46 + Draw.font().width(Lang.t("app.by")), right = searchField.x - 6;
		if (right - left > tw) {
			float tx = left + (right - left - tw) / 2f;
			Draw.scaled(g, a, tx, wy + 11, ts, Theme.primary(), false, true);
			Draw.scaled(g, b, tx + Draw.font().width(a) * ts, wy + 11, ts, Theme.text(), false, true);
		}

		List<Widget> chrome = new ArrayList<>();
		List<Widget> body = new ArrayList<>();
		for (Widget w : widgets) (content.contains(w) ? body : chrome).add(w);
		renderWidgets(g, chrome, mx, my);

		// content
		Tab tab = tabs.get(currentTab);
		g.enableScissor(cx - 5, cy - 4, cx + cw + 5, cy + ch);
		g.pose().pushMatrix();
		g.pose().translate(0, -scrollY());
		int cmy = inContentArea(mx, my) ? my + scrollY() : -10000;
		if (search.isEmpty()) tab.render(g, mx, cmy);
		else if (results.isEmpty()) Draw.text(g, Lang.t("search.none"), cx, cy + 16, Theme.muted());
		else Draw.text(g, Lang.t("search.hint"), cx, cy + 2, Theme.faint());
		renderWidgets(g, body, mx, cmy);
		if (search.isEmpty()) tab.drawOver(g, mx, cmy);
		g.pose().popMatrix();
		g.disableScissor();

		// scrollbar
		int total = search.isEmpty() ? tab.contentHeight : 0;
		if (total > ch) {
			int barH = Math.max(16, ch * ch / total);
			int barY = cy + (ch - barH) * scrollY() / Math.max(1, total - ch);
			Draw.round(g, cx + cw + 8, cy, 3, ch, 1, Theme.withAlpha(Theme.text(), 0x10));
			Draw.roundV(g, cx + cw + 8, barY, 3, barH, 1, Theme.primary(), Theme.secondary());
		}

		// footer: which chats are connected (the language flags are on the right)
		int fy = wy + wh - 16, fx = wx + 12;
		boolean tw1 = StreamGames.twitch().status() == TwitchChatClient.Status.CONNECTED;
		boolean yt = StreamGames.youtube().status() == dev.flay.streamgames.youtube.YouTubeClient.Status.CONNECTED;
		boolean tt = StreamGames.tiktok().status() == dev.flay.streamgames.tiktok.TikTokChat.Status.CONNECTED;
		fx += chatDot(g, "Twitch", tw1, fx, fy);
		fx += chatDot(g, "YouTube", yt, fx, fy);
		chatDot(g, "TikTok", tt, fx, fy);
		g.pose().popMatrix();
	}

	private static int chatDot(GuiGraphics g, String name, boolean on, int x, int y) {
		Draw.round(g, x, y + 3, 4, 4, 2, on ? 0xFF5CE08A : Theme.faint());
		String s = name + " " + Lang.t(on ? "chats.on" : "chats.off");
		Draw.scaled(g, s, x + 7, y + 2, 0.8f, on ? Theme.text() : Theme.faint(), false, false);
		return (int) (Draw.font().width(s) * 0.8f) + 18;
	}
}
