package dev.flay.streamgames.game;

import dev.flay.streamgames.game.sim.DoorSimulation;
import dev.flay.streamgames.game.sim.HideSeekSimulation;
import dev.flay.streamgames.game.sim.LastStandingSimulation;
import dev.flay.streamgames.game.sim.Simulation;
import dev.flay.streamgames.game.sim.SpleefSimulation;
import dev.flay.streamgames.i18n.Lang;

import java.util.List;
import java.util.Random;

public enum GameType {
	RAFFLE("raffle", 0xFFFFD54A, dev.flay.streamgames.game.sim.RaffleSimulation::new),
	HORSE_RACE("horse", 0xFF8B5A2B, (p, s, r) -> new dev.flay.streamgames.game.sim.RaceSimulation(p, s, r, dev.flay.streamgames.game.sim.RaceSimulation.Style.HORSE)),
	UFO_RACE("ufo", 0xFF7CF2FF, dev.flay.streamgames.game.sim.UfoRaceSimulation::new),
	PVP_TOURNAMENT("pvp", 0xFFE5574F, dev.flay.streamgames.game.sim.PvpTournamentSimulation::new),
	KART_RACE("kart", 0xFFF5C451, (p, s, r) -> new dev.flay.streamgames.game.sim.RaceSimulation(p, s, r, dev.flay.streamgames.game.sim.RaceSimulation.Style.KART)),
	HIDE_SEEK("hideseek", 0xFF3E8E41, HideSeekSimulation::new),
	DOORS("doors", 0xFF8B5A2B, DoorSimulation::new),
	SPLEEF("spleef", 0xFFDDEFF5, SpleefSimulation::new),
	LAST_STANDING("lms", 0xFFD9472B, LastStandingSimulation::new),
	RED_LIGHT("rlgl", 0xFF5CE08A, dev.flay.streamgames.game.sim.RedLightSimulation::new),
	MUSICAL_CHAIRS("chairs", 0xFFB57BFF, dev.flay.streamgames.game.sim.MusicalChairsSimulation::new),
	HOT_POTATO("potato", 0xFFFF5E4A, dev.flay.streamgames.game.sim.HotPotatoSimulation::new),
	GLASS_BRIDGE("glass", 0xFF9FE6FF, dev.flay.streamgames.game.sim.GlassBridgeSimulation::new),
	HUNT("hunt", 0xFFE5574F, dev.flay.streamgames.game.sim.HuntSimulation::new),
	LATE_GAME("lategame", 0xFFAE86FF, dev.flay.streamgames.game.sim.LateGameSimulation::new),
	PARKOUR("parkour", 0xFF5CE08A, dev.flay.streamgames.game.sim.ParkourSimulation::new),
	SUMO("sumo", 0xFFF5C451, dev.flay.streamgames.game.sim.SumoSimulation::new),
	BOSS("boss", 0xFFB57BFF, dev.flay.streamgames.game.sim.BossSimulation::new),
	TNT_RUN("tntrun", 0xFFFF5E4A, dev.flay.streamgames.game.sim.TntRunSimulation::new),
	BLOCK_PARTY("blockparty", 0xFFFF6BD6, dev.flay.streamgames.game.sim.BlockPartySimulation::new),
	BOAT_RACE("boat", 0xFF3CA7E6, (p, s, r) -> new dev.flay.streamgames.game.sim.RaceSimulation(p, s, r, dev.flay.streamgames.game.sim.RaceSimulation.Style.BOAT)),
	ELYTRA_RACE("elytra", 0xFFAE86FF, dev.flay.streamgames.game.sim.ElytraRaceSimulation::new),
	KNOCKBACK("knockback", 0xFF5CE08A, dev.flay.streamgames.game.sim.KnockbackSimulation::new),
	ZOMBIE("zombie", 0xFF7CD65A, dev.flay.streamgames.game.sim.ZombieSimulation::new),
	POLICE("police", 0xFF5B8CFF, dev.flay.streamgames.game.sim.PoliceSimulation::new);

	public interface Factory { Simulation create(List<String> players, GameSettings s, Random random); }

	private final String key;
	public final int iconColor;
	private final Factory factory;

	GameType(String key, int iconColor, Factory factory) {
		this.key = key;
		this.iconColor = iconColor;
		this.factory = factory;
	}

	public String displayName() { return Lang.t("game." + key); }
	public String description() { return Lang.t("game." + key + ".desc"); }
	/** One or two sentences: how the game is played and who wins. */
	public String rules() { return Lang.t("game." + key + ".rules"); }
	/** Fewest players this game needs to make sense (a raffle works with one entry). */
	public int minPlayers() { return this == RAFFLE ? 1 : 2; }

	public boolean isRace() { return this == HORSE_RACE || this == KART_RACE || this == UFO_RACE || this == BOAT_RACE || this == ELYTRA_RACE; }

	public Simulation create(List<String> players, GameSettings s, Random random) { return factory.create(players, s, random); }
}
