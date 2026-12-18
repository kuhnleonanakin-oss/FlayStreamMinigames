package dev.flay.streamgames.game.sim;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Lightweight particle / popup-text / lightning system drawn on top of the arena. */
public class Effects {
	/** Toggled from the settings (Particles & confetti). */
	public static volatile boolean enabled = true;

	private static final int[] CONFETTI = {0xFF5CE08A, 0xFFFFD54A, 0xFF55C8FF, 0xFFFF6B9A, 0xFFB57BFF, 0xFFFFFFFF};

	private static final class P {
		float x, y, vx, vy, life, max, size, gravity;
		int color;
		boolean square;
	}

	private record Popup(String text, float x, float y, int color, float[] t) {}

	private record Bolt(float x, float yTop, float yBottom, float[] t, long seed) {}

	private final List<P> particles = new ArrayList<>();
	private final List<Popup> popups = new ArrayList<>();
	private final List<Bolt> bolts = new ArrayList<>();
	private float flash;

	private static float r(float lo, float hi) { return lo + ThreadLocalRandom.current().nextFloat() * (hi - lo); }

	public void burst(float x, float y, int count, int color) {
		if (!enabled) return;
		for (int i = 0; i < count; i++) add(x, y, r(-50, 50), r(-80, -10), r(0.4f, 0.9f), r(1.5f, 3f), 200f, color, true);
	}

	public void dust(float x, float y, int count, int color) {
		if (!enabled) return;
		for (int i = 0; i < count; i++) add(x + r(-6, 6), y, r(-20, 20), r(-25, -5), r(0.3f, 0.7f), r(1.5f, 2.5f), 40f, color, true);
	}

	public void confetti(float x, float y, int count) {
		if (!enabled) return;
		for (int i = 0; i < count; i++) {
			int c = CONFETTI[ThreadLocalRandom.current().nextInt(CONFETTI.length)];
			add(x + r(-20, 20), y, r(-110, 110), r(-170, -40), r(1.5f, 3f), r(1.5f, 3f), 120f, c, true);
		}
	}

	public void explosion(float x, float y) {
		flash = Math.max(flash, 0.35f);
		if (!enabled) return;
		for (int i = 0; i < 40; i++) {
			int c = i % 3 == 0 ? 0xFFFFFFFF : (i % 3 == 1 ? 0xFFFFB347 : 0xFF777777);
			add(x, y, r(-130, 130), r(-130, 60), r(0.4f, 1.1f), r(2f, 5f), 60f, c, true);
		}
	}

	public void lightning(float x, float yBottom) {
		bolts.add(new Bolt(x, 0, yBottom, new float[]{0}, ThreadLocalRandom.current().nextLong()));
		flash = Math.max(flash, 0.5f);
	}

	public void popup(String text, float x, float y, int color) {
		popups.add(new Popup(text, x, y, color, new float[]{0}));
	}

	private void add(float x, float y, float vx, float vy, float life, float size, float g, int color, boolean square) {
		if (particles.size() > 900) return;
		P p = new P();
		p.x = x; p.y = y; p.vx = vx; p.vy = vy; p.life = p.max = life; p.size = size; p.gravity = g; p.color = color; p.square = square;
		particles.add(p);
	}

	public void update(float dt) {
		flash = Math.max(0, flash - dt);
		for (Iterator<P> it = particles.iterator(); it.hasNext(); ) {
			P p = it.next();
			p.life -= dt;
			if (p.life <= 0) { it.remove(); continue; }
			p.vy += p.gravity * dt;
			p.vx *= (1f - 0.8f * dt);
			p.x += p.vx * dt;
			p.y += p.vy * dt;
		}
		popups.removeIf(p -> (p.t()[0] += dt) > 1.4f);
		bolts.removeIf(b -> (b.t()[0] += dt) > 0.45f);
	}

	public void render(Canvas c) {
		for (Bolt b : bolts) {
			java.util.Random rnd = new java.util.Random(b.seed());
			float x = b.x();
			float y = b.yTop();
			float seg = (b.yBottom() - b.yTop()) / 8f;
			int alpha = (int) (255 * Math.max(0, 1 - b.t()[0] / 0.45f));
			for (int i = 0; i < 8; i++) {
				float nx = i == 7 ? b.x() : x + (rnd.nextFloat() - 0.5f) * 26f;
				float ny = y + seg;
				c.line(x, y, nx, ny, 4f, (alpha / 2) << 24 | 0x9FD8FF);
				c.line(x, y, nx, ny, 1.6f, alpha << 24 | 0xFFFFFF);
				x = nx;
				y = ny;
			}
		}
		for (P p : particles) {
			float a = Math.min(1f, p.life / p.max * 1.5f);
			int col = ((int) (a * ((p.color >>> 24) & 0xFF)) << 24) | (p.color & 0xFFFFFF);
			c.rect(p.x - p.size / 2, p.y - p.size / 2, p.size, p.size, col);
		}
		for (Popup p : popups) {
			float t = p.t()[0];
			float a = Math.max(0f, Math.min(1f, (1.4f - t) * 2f));
			int col = ((int) (a * 255) << 24) | (p.color() & 0xFFFFFF);
			c.text(p.text(), p.x(), p.y() - t * 14f, col, 1f, true, true);
		}
		if (flash > 0) c.rect(0, 0, Canvas.W, Canvas.H, ((int) (Math.min(1f, flash) * 150) << 24) | 0xFFFFFF);
	}
}
