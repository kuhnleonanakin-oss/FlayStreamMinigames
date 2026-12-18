package dev.flay.streamgames.game.sim;

/** One little Minecraft character inside a simulation. Position = feet, in virtual arena pixels. */
public class Actor {
	/** Global animation speed from the settings (movement and limb swing). */
	public static volatile float speedMul = 1f;

	public enum State { IDLE, WALK, RUN, JUMP, FALL, ELIMINATED, CELEBRATE, HIDDEN }

	public final String name;
	public float x, y;
	public float tx, ty;
	public float speed = 60f;
	public State state = State.IDLE;
	public boolean alive = true;
	public boolean facingLeft = false;

	/** Animation clocks. */
	public float walkPhase;
	public float stateTime;
	public float jumpHeight;
	public float rotation;      // radians, used when falling / knocked back
	public float alpha = 1f;
	public float scale = 1f;
	/** ARGB multiplier applied to the skin (e.g. red for seekers). 0xFFFFFFFF = none. */
	public int tint = 0xFFFFFFFF;
	public boolean outline = false;
	/** Always draw in side view with running limbs (riders, karts). */
	public boolean forceSide = false;
	/** Seated pose (kart / UFO / horse): legs angled forward, no walking. 0 = standing. */
	public float seatedLegAngle = 0f;
	public int outlineColor = 0xFFFF5555;

	private float vy;          // fall velocity
	private float vx;
	private float jumpT = -1;

	public Actor(String name, float x, float y) {
		this.name = name;
		this.x = this.tx = x;
		this.y = this.ty = y;
	}

	public void moveTo(float x, float y, float speed) {
		this.tx = x;
		this.ty = y;
		this.speed = speed;
		if (state != State.FALL && state != State.ELIMINATED && state != State.HIDDEN) setState(speed > 75 ? State.RUN : State.WALK);
	}

	public void teleport(float x, float y) {
		this.x = this.tx = x;
		this.y = this.ty = y;
	}

	public void jump() {
		if (jumpT < 0) jumpT = 0;
	}

	public void setState(State s) {
		if (state != s) {
			state = s;
			stateTime = 0;
		}
	}

	/** Start the falling / knock-out animation. */
	public void fall(float pushX) {
		alive = false;
		vy = -40f;
		vx = pushX;
		setState(State.FALL);
	}

	public void celebrate() { setState(State.CELEBRATE); }

	public boolean arrived() { return Math.abs(tx - x) < 0.5f && Math.abs(ty - y) < 0.5f; }

	public void update(float dt) {
		stateTime += dt;
		switch (state) {
			case FALL -> {
				vy += 260f * dt;
				y += vy * dt;
				x += vx * dt;
				rotation += (vx >= 0 ? 4f : -4f) * dt;
				scale = Math.max(0.2f, scale - 0.35f * dt);
				alpha = Math.max(0f, alpha - 0.7f * dt);
				if (alpha <= 0f) setState(State.ELIMINATED);
				return;
			}
			case ELIMINATED -> { return; }
			case CELEBRATE -> {
				jumpHeight = Math.abs((float) Math.sin(stateTime * 7f)) * 9f;
				walkPhase += dt * 9f;
				return;
			}
			default -> { }
		}
		float dx = tx - x, dy = ty - y;
		float dist = (float) Math.sqrt(dx * dx + dy * dy);
		if (dist > 0.5f) {
			float step = Math.min(dist, speed * speedMul * dt);
			x += dx / dist * step;
			y += dy / dist * step;
			walkPhase += step * 0.22f;
			if (Math.abs(dx) > 0.3f) facingLeft = dx < 0;
			if (state == State.IDLE) setState(speed > 75 ? State.RUN : State.WALK);
		} else if (state == State.WALK || state == State.RUN) {
			x = tx;
			y = ty;
			setState(State.IDLE);
		}
		if (state == State.IDLE && !forceSide) walkPhase *= Math.max(0f, 1f - dt * 10f);
		if (jumpT >= 0) {
			jumpT += dt;
			float j = jumpT / 0.45f;
			jumpHeight = j >= 1 ? 0 : (float) Math.sin(j * Math.PI) * 12f;
			if (j >= 1) jumpT = -1;
		} else if (state != State.CELEBRATE) {
			jumpHeight = 0;
		}
	}

	public boolean visible() { return state != State.ELIMINATED && alpha > 0.02f; }
}
