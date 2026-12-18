package dev.flay.streamgames.game;

/**
 * The giveaway setup: entry time, game length, prize, number of winners and minimum players.
 * All times in seconds. Game specific values have fixed, fair defaults (no extra settings).
 */
public class GameSettings {
	public enum Elimination {
		GENTLE(0.20), NORMAL(0.34), BRUTAL(0.50);
		public final double fraction;
		Elimination(double f) { this.fraction = f; }
	}

	/** Entry time choices (seconds) shown in the setup. */
	public static final int[] ENTRY_CHOICES = {30, 60, 120, 300};
	/** Game length choices (seconds) shown in the setup. */
	public static final int[] LENGTH_CHOICES = {60, 180, 300, 600};

	/** How long viewers can join after "Start Giveaway". */
	public int entrySeconds = 60;
	/** How long the minigame may last; it ends earlier when its winning condition is reached. */
	public int durationSeconds = 180;
	public int minPlayers = 2;
	public int winners = 1;
	public String prize = "500M";

	// fixed game values (no settings in the UI)
	public Elimination elimination = Elimination.NORMAL;
	public int doorsTrapPercent = 0;
	public int seekerPercent = 15;
	public int hideSeconds = 0;
	public int spleefColumns = 14;
	public int pvpHealth = 10;
	public boolean lmsLightning = true, lmsTnt = true, lmsArrows = true, lmsBorder = true;
	public long seed = 0;

	public void sanitize() {
		entrySeconds = clamp(entrySeconds, 10, 900);
		durationSeconds = clamp(durationSeconds, 30, 900);
		minPlayers = clamp(minPlayers, 1, 100);
		winners = clamp(winners, 1, 10);
		if (prize == null) prize = "";
		if (elimination == null) elimination = Elimination.NORMAL;
		doorsTrapPercent = clamp(doorsTrapPercent, 0, 80);
		seekerPercent = clamp(seekerPercent, 5, 40);
		hideSeconds = clamp(hideSeconds, 0, 30);
		spleefColumns = clamp(spleefColumns, 6, 16);
		pvpHealth = clamp(pvpHealth, 3, 20);
		if (!lmsLightning && !lmsTnt && !lmsArrows && !lmsBorder) lmsLightning = true;
	}

	public GameSettings copy() {
		GameSettings c = new GameSettings();
		c.entrySeconds = entrySeconds; c.durationSeconds = durationSeconds; c.minPlayers = minPlayers;
		c.winners = winners; c.prize = prize; c.elimination = elimination;
		c.doorsTrapPercent = doorsTrapPercent; c.seekerPercent = seekerPercent; c.hideSeconds = hideSeconds;
		c.spleefColumns = spleefColumns; c.lmsLightning = lmsLightning; c.lmsTnt = lmsTnt; c.lmsArrows = lmsArrows;
		c.lmsBorder = lmsBorder; c.seed = seed; c.pvpHealth = pvpHealth;
		return c;
	}

	public static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}
