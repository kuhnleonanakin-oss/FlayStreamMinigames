package dev.flay.streamgames.ui;

import net.minecraft.client.gui.GuiGraphics;

import java.util.Random;

/**
 * Living night sky inside the Cloud window: soft northern lights in the theme colours, twinkling
 * stars, slowly drifting block clouds and now and then a shooting star. Everything is calculated
 * from the clock, so there is no state to update and the speed does not depend on the frame rate.
 */
final class AnimatedBackground {
	private static final int STARS = 70, COLUMN = 5;
	private static final float[] SX = new float[STARS], SY = new float[STARS], PHASE = new float[STARS];
	/** Block clouds as rectangles (x, y, width, height) in cloud cells. */
	private static final int[][] CLOUDS = {
			{2, 0, 5, 1, 1, 1, 9, 1, 0, 2, 12, 1},
			{3, 0, 3, 1, 8, 0, 4, 1, 1, 1, 13, 1, 0, 2, 15, 1},
			{1, 0, 4, 1, 0, 1, 8, 1},
	};

	static {
		Random r = new Random(7);
		for (int i = 0; i < STARS; i++) {
			SX[i] = r.nextFloat();
			SY[i] = r.nextFloat();
			PHASE[i] = r.nextFloat() * 6.28f;
		}
	}

	private AnimatedBackground() {}

	static void render(GuiGraphics g, int x, int y, int w, int h) {
		double t = System.currentTimeMillis() % 86_400_000L / 1000.0;
		g.enableScissor(x + 2, y + 2, x + w - 2, y + h - 2);
		aurora(g, x, y, w, h, t, 0.16f, 0.30f, 0.11, Theme.primary(), Theme.secondary());
		aurora(g, x, y, w, h, t + 40, 0.62f, 0.34f, -0.08, Theme.secondary(), Theme.accent());
		stars(g, x, y, w, h, t);
		for (int i = 0; i < 5; i++) cloud(g, x, y, w, h, t, i);
		shootingStar(g, x, y, w, h, t);
		g.disableScissor();
	}

	/** A waving curtain of light: brightest in the middle, fading out to the top and bottom. */
	private static void aurora(GuiGraphics g, int x, int y, int w, int h, double t, float at, float size, double speed, int left, int right) {
		for (int cx = 0; cx < w; cx += COLUMN) {
			double p = cx / (double) w;
			double wave = Math.sin(p * 5 + t * speed * 4) * 0.5 + Math.sin(p * 11 - t * speed * 6) * 0.22;
			double light = 0.55 + 0.45 * Math.sin(p * 7 + t * speed * 9);
			int color = Theme.mix(left, right, (float) (0.5 + 0.5 * Math.sin(p * 3 + t * speed * 3)));
			int mid = y + (int) (h * (at + wave * 0.09)), half = (int) (h * size / 2 * (0.7 + 0.3 * light));
			for (int i = 3; i >= 1; i--) {
				int hh = half * i / 3;
				g.fill(x + cx, mid - hh, x + Math.min(w, cx + COLUMN), mid + hh, Theme.withAlpha(color, (int) (13 + 24 * light)));
			}
		}
	}

	private static void stars(GuiGraphics g, int x, int y, int w, int h, double t) {
		for (int i = 0; i < STARS; i++) {
			boolean near = i % 5 == 0;
			double drift = t * (near ? 0.0022 : 0.0009);
			float sx = (float) ((SX[i] + drift) % 1.0) * w, sy = SY[i] * h;
			double tw = 0.5 + 0.5 * Math.sin(t * (0.8 + i % 4 * 0.35) + PHASE[i]);
			int c = Theme.mix(Theme.text(), i % 3 == 0 ? Theme.primary() : i % 3 == 1 ? Theme.secondary() : Theme.text(), 0.45f);
			g.pose().pushMatrix();
			g.pose().translate(x + sx, y + sy);
			g.fill(0, 0, 1, 1, Theme.withAlpha(c, (int) (45 + 190 * tw)));
			if (near) { // bigger stars get a small cross that grows while twinkling
				int a = (int) (110 * tw * tw);
				g.fill(-1, 0, 0, 1, Theme.withAlpha(c, a));
				g.fill(1, 0, 2, 1, Theme.withAlpha(c, a));
				g.fill(0, -1, 1, 0, Theme.withAlpha(c, a));
				g.fill(0, 1, 1, 2, Theme.withAlpha(c, a));
			}
			g.pose().popMatrix();
		}
	}

	private static void cloud(GuiGraphics g, int x, int y, int w, int h, double t, int i) {
		int[] shape = CLOUDS[i % CLOUDS.length];
		int cell = 5 + i % 3 * 2;
		int span = w + cell * 16;
		double px = (t * (3.2 + i * 1.1) + i * span * 0.37) % span - cell * 16;
		double py = h * (0.08 + i * 0.19) + Math.sin(t * 0.35 + i * 2) * 3;
		int c = Theme.withAlpha(Theme.mix(0xFFFFFFFF, Theme.primary(), 0.35f), 30 + i % 3 * 7);
		g.pose().pushMatrix();
		g.pose().translate((float) (x + px), (float) (y + py));
		for (int k = 0; k < shape.length; k += 4)
			g.fill(shape[k] * cell, shape[k + 1] * cell, (shape[k] + shape[k + 2]) * cell, (shape[k + 1] + shape[k + 3]) * cell, c);
		g.pose().popMatrix();
	}

	/** One every nine seconds, always on another path. */
	private static void shootingStar(GuiGraphics g, int x, int y, int w, int h, double t) {
		double cycle = t % 9.0, life = 1.1;
		if (cycle > life) return;
		long n = (long) (t / 9.0);
		double k = cycle / life, sx = w * (0.1 + (n * 37 % 60) / 100.0), sy = h * (0.02 + (n * 53 % 45) / 100.0);
		for (int i = 0; i < 22; i++) {
			double d = k * 190 - i * 2;
			if (d < 0) break;
			int a = (int) (230 * (1 - i / 22.0) * Math.sin(k * Math.PI));
			int px = x + (int) (sx + d), py = y + (int) (sy + d * 0.42);
			g.fill(px, py, px + 2, py + 1, Theme.withAlpha(Theme.mix(Theme.glow(), 0xFFFFFFFF, 1f - i / 22f), a));
		}
	}
}
