package dev.flay.streamgames.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Random choice from a pool without quick repeats: everything is used once before anything comes
 * back, and the last pick is never drawn again right away. Used for the built-in characters and the
 * sample names in previews. Add entries to extend the pool.
 */
public class CharacterPool<T> {
	/** Names for sample characters (previews only, never real players). */
	public static final List<String> SAMPLE_NAMES = List.of("Pixel_Pia", "BlockBert", "EnderEmil", "LavaLena", "SnowSam", "OreOskar",
			"NetherNina", "CactusKai", "SlimeSven", "GolemGreta", "TorchTom", "BeaconBea", "AnvilAnn", "PickaxePaul", "RedstoneRay",
			"DiamondDan", "CreeperCleo", "MossyMia", "CopperCarl", "AmethystAmy", "KelpKevin", "HoneyHanna", "BambooBen", "FoxyFinn");

	private final List<T> pool;
	private final List<T> bag = new ArrayList<>();
	private final Random random;
	private T last;

	public CharacterPool(List<T> pool, Random random) {
		this.pool = List.copyOf(pool);
		this.random = random;
	}

	public boolean isEmpty() { return pool.isEmpty(); }

	/** @return a random entry, or null when the pool is empty */
	public T next() {
		if (pool.isEmpty()) return null;
		if (bag.isEmpty()) {
			bag.addAll(pool);
			Collections.shuffle(bag, random);
			if (bag.size() > 1 && bag.get(bag.size() - 1).equals(last)) Collections.swap(bag, 0, bag.size() - 1);
		}
		return last = bag.remove(bag.size() - 1);
	}

	private static final CharacterPool<String> NAMES = new CharacterPool<>(SAMPLE_NAMES, new Random());

	/** Distinct sample names for a preview. */
	public static List<String> sampleNames(int count) {
		List<String> out = new ArrayList<>();
		for (int guard = 0; out.size() < Math.min(count, SAMPLE_NAMES.size()) && guard < 200; guard++) {
			String n = NAMES.next();
			if (!out.contains(n)) out.add(n);
		}
		return out;
	}
}
