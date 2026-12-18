package dev.flay.streamgames.ui.widget;

import dev.flay.streamgames.render.Draw;
import dev.flay.streamgames.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Single-line text input with caret, selection-free editing, paste, and optional masking. */
public class TextField extends Widget {
	private final Supplier<String> label;
	private final Supplier<String> getter;
	private final Consumer<String> setter;
	private final Supplier<String> placeholder;
	public int maxLength = 64;
	public Predicate<Character> filter = c -> c >= 32 && c != 127;
	public Supplier<Boolean> masked = () -> false;
	public Runnable onEnter;
	/** Small icon at the right end of the box. */
	public String boxIcon;
	private int caret = -1;
	private long focusTime;
	private int scroll;

	/** @param label null for no label line */
	public TextField(int x, int y, int w, Supplier<String> label, Supplier<String> getter, Consumer<String> setter, Supplier<String> placeholder) {
		super(x, y, w, label == null ? 16 : 27);
		this.label = label;
		this.searchText = label;
		this.getter = getter;
		this.setter = setter;
		this.placeholder = placeholder;
	}

	private int boxY() { return label == null ? y : y + 11; }

	@Override
	protected void draw(GuiGraphics g, int mx, int my, boolean hover) {
		if (label != null) Draw.text(g, Draw.fit(label.get(), w), x, y, Theme.muted());
		int by = boxY(), bh = 16;
		Draw.panel(g, x, by, w, bh, Theme.radius(), focused ? Theme.surface3() : Theme.surface2(), focused ? Theme.accentA(0xC0) : (hover ? Theme.accentA(0x50) : Theme.border()));
		if (boxIcon != null) dev.flay.streamgames.render.Icons.draw(g, boxIcon, x + w - 13, by + 4, 8, Theme.muted());
		String value = getter.get();
		if (caret < 0 || caret > value.length()) caret = value.length();
		String shown = masked.get() && !focused ? "•".repeat(Math.min(24, value.length())) : value;
		int inner = w - 10;
		if (value.isEmpty() && !focused) {
			Draw.text(g, Draw.fit(placeholder.get(), inner), x + 5, by + 4, Theme.faint());
			return;
		}
		// keep caret visible
		int caretPx = Draw.font().width(shown.substring(0, Math.min(caret, shown.length())));
		if (caretPx - scroll > inner) scroll = caretPx - inner;
		if (caretPx - scroll < 0) scroll = caretPx;
		g.enableScissor(x + 4, by, x + w - 4, by + bh);
		Draw.text(g, shown, x + 5 - scroll, by + 4, enabled ? Theme.text() : Theme.faint());
		if (focused && ((System.currentTimeMillis() - focusTime) / 500) % 2 == 0)
			g.fill(x + 5 - scroll + caretPx, by + 3, x + 6 - scroll + caretPx, by + 13, Theme.accent());
		g.disableScissor();
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (!enabled || !isOver(mx, my) || my < boxY()) return false;
		focused = true;
		focusTime = System.currentTimeMillis();
		String v = getter.get();
		int rel = (int) mx - x - 5 + scroll;
		caret = v.length();
		for (int i = 0; i <= v.length(); i++) {
			if (Draw.font().width(v.substring(0, i)) >= rel) { caret = i; break; }
		}
		if (button == 1) {
			setter.accept("");
			caret = 0;
		}
		return true;
	}

	@Override
	public boolean wantsFocus() { return true; }

	private void insert(String s) {
		String v = getter.get();
		StringBuilder clean = new StringBuilder();
		for (char c : s.toCharArray()) if (filter.test(c)) clean.append(c);
		if (clean.isEmpty()) return;
		int room = maxLength - v.length();
		if (room <= 0) return;
		String add = clean.length() > room ? clean.substring(0, room) : clean.toString();
		caret = Math.min(caret, v.length());
		setter.accept(v.substring(0, caret) + add + v.substring(caret));
		caret += add.length();
	}

	@Override
	public boolean keyPressed(int key, int mods) {
		if (!focused) return false;
		focusTime = System.currentTimeMillis();
		String v = getter.get();
		caret = Math.max(0, Math.min(caret, v.length()));
		boolean ctrl = (mods & GLFW.GLFW_MOD_CONTROL) != 0;
		switch (key) {
			case GLFW.GLFW_KEY_BACKSPACE -> {
				if (caret > 0) {
					int from = ctrl ? 0 : caret - 1;
					setter.accept(v.substring(0, from) + v.substring(caret));
					caret = from;
				}
				return true;
			}
			case GLFW.GLFW_KEY_DELETE -> {
				if (caret < v.length()) setter.accept(v.substring(0, caret) + v.substring(caret + 1));
				return true;
			}
			case GLFW.GLFW_KEY_LEFT -> { caret = Math.max(0, caret - 1); return true; }
			case GLFW.GLFW_KEY_RIGHT -> { caret = Math.min(v.length(), caret + 1); return true; }
			case GLFW.GLFW_KEY_HOME -> { caret = 0; return true; }
			case GLFW.GLFW_KEY_END -> { caret = v.length(); return true; }
			case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
				if (onEnter != null) onEnter.run();
				focused = false;
				return true;
			}
			case GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_TAB -> {
				focused = false;
				return key == GLFW.GLFW_KEY_TAB;
			}
			default -> { }
		}
		if (ctrl && key == GLFW.GLFW_KEY_V) {
			insert(Minecraft.getInstance().keyboardHandler.getClipboard().replace("\n", " ").replace("\r", ""));
			return true;
		}
		if (ctrl && key == GLFW.GLFW_KEY_C) {
			Minecraft.getInstance().keyboardHandler.setClipboard(v);
			return true;
		}
		if (ctrl && key == GLFW.GLFW_KEY_A) {
			caret = v.length();
			return true;
		}
		return true; // swallow other keys while typing (e.g. inventory key)
	}

	@Override
	public boolean charTyped(int codepoint) {
		if (!focused) return false;
		insert(new String(Character.toChars(codepoint)));
		return true;
	}
}
