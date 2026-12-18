package dev.flay.streamgames.game.sim;

/**
 * Drawing surface used by simulations. Coordinates are in a virtual 480x270 arena; the render
 * layer scales them to whatever space is available (HUD panel or fullscreen).
 * Keeps all game logic independent of Minecraft rendering classes.
 */
public interface Canvas {
	int W = 480;
	int H = 270;

	void rect(float x, float y, float w, float h, int argb);

	/** Draw a vanilla block texture, e.g. "stone", "grass_block_top", tinted with argb. */
	default void block(String texture, float x, float y, float w, float h, int argb) {
		blockUV(texture, x, y, w, h, 0f, 0f, 1f, 1f, argb);
	}

	/** Draw part of a vanilla block texture; u/v are 0..1 fractions of the 16x16 texture. */
	void blockUV(String texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int argb);

	void text(String s, float x, float y, int argb, float scale, boolean centered, boolean shadow);

	int textWidth(String s);

	void line(float x1, float y1, float x2, float y2, float thickness, int argb);

	void character(Actor actor, float height);

	/** Seconds since the render layer started, for idle animations. */
	float time();

	default void frame(float x, float y, float w, float h, float t, int argb) {
		rect(x, y, w, t, argb);
		rect(x, y + h - t, w, t, argb);
		rect(x, y + t, t, h - 2 * t, argb);
		rect(x + w - t, y + t, t, h - 2 * t, argb);
	}

	/** Tile a block texture over an area. */
	default void tile(String texture, float x, float y, float w, float h, float size, int argb) {
		for (float yy = y; yy < y + h; yy += size)
			for (float xx = x; xx < x + w; xx += size)
			{
				float bw = Math.min(size, x + w - xx), bh = Math.min(size, y + h - yy);
				blockUV(texture, xx, yy, bw, bh, 0f, 0f, bw / size, bh / size, argb);
			}
	}
}
