package dev.flay.streamgames.core;

import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.game.sim.Simulation;
import dev.flay.streamgames.i18n.Lang;
import dev.flay.streamgames.ui.ArenaScreen;
import dev.flay.streamgames.util.Log;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/** Every call from the game logic into Minecraft goes through here (sounds, chat, screens). */
public final class ClientBridge {
	public enum Sfx { CLICK, OPEN, START, JOIN, TICK, ERROR, NOTIFY }

	private ClientBridge() {}

	public static void runOnClient(Runnable r) { Minecraft.getInstance().execute(r); }

	public static void sound(Sfx s) {
		if (!ConfigManager.get().sounds) return;
		switch (s) {
			case CLICK -> play(SoundEvents.UI_BUTTON_CLICK, 1f, 0.6f);
			case OPEN -> play(SoundEvents.NOTE_BLOCK_CHIME, 1.2f, 0.7f);
			case START -> play(SoundEvents.NOTE_BLOCK_PLING, 1.5f, 0.8f);
			case JOIN -> play(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.4f, 0.35f);
			case NOTIFY -> { if (ConfigManager.get().notificationSound) play(SoundEvents.NOTE_BLOCK_BELL, 1.8f, 0.4f); }
			case TICK -> play(SoundEvents.NOTE_BLOCK_HAT, 1.6f, 0.6f);
			case ERROR -> play(SoundEvents.NOTE_BLOCK_BASS, 0.6f, 0.8f);
		}
	}

	public static void cue(Simulation.Cue c) {
		if (!ConfigManager.get().sounds) return;
		switch (c) {
			case TICK -> play(SoundEvents.NOTE_BLOCK_HAT, 1.5f, 0.5f);
			case GO -> play(SoundEvents.NOTE_BLOCK_PLING, 2f, 0.6f);
			case ELIMINATE -> play(SoundEvents.PLAYER_HURT, 1f, 0.5f);
			case BIG_ELIMINATE -> play(SoundEvents.PLAYER_BIG_FALL, 0.9f, 0.7f);
			case FOUND -> play(SoundEvents.NOTE_BLOCK_BELL, 1.3f, 0.6f);
			case BREAK -> play(SoundEvents.SNOW_BREAK, 1f, 0.8f);
			case LIGHTNING -> play(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.4f, 0.35f);
			case EXPLODE -> play(SoundEvents.GENERIC_EXPLODE, 1.2f, 0.4f);
			case WIN -> play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 0.7f);
		}
	}

	private static void play(SoundEvent e, float pitch, float volume) {
		try {
			float v = volume * ConfigManager.get().soundVolume;
			if (v <= 0.01f) return;
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, v));
		} catch (Exception ex) {
			Log.debug("sound failed " + ex);
		}
	}

	private static void play(Holder<SoundEvent> e, float pitch, float volume) {
		play(e.value(), pitch, volume);
	}

	/** Local chat message: only you see it. The mod never writes into the server chat. */
	public static void announce(List<String> lines) {
		Minecraft mc = Minecraft.getInstance();
		for (String line : lines) {
			String prefix = Lang.t("chat.prefix");
			String body = line.startsWith(prefix) ? line.substring(prefix.length()).trim() : line;
			Component msg = Component.literal(prefix + " ").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
					.append(Component.literal(body).withStyle(ChatFormatting.WHITE).withStyle(s -> s.withBold(false)));
			mc.gui.getChat().addMessage(msg);
		}
		mc.gui.getChat().addMessage(Component.literal(Lang.t("chat.payReminder")).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
	}

	public static void newCharacters() { dev.flay.streamgames.render.SkinCache.shuffleCharacters(); }

	public static void copy(String text) {
		Minecraft.getInstance().keyboardHandler.setClipboard(text);
	}

	public static void openArena() {
		Minecraft mc = Minecraft.getInstance();
		if (ConfigManager.get().fullscreenGames) mc.setScreen(new ArenaScreen(mc.screen instanceof ArenaScreen a ? a.parent() : mc.screen));
		else if (mc.screen != null && !(mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen)) mc.setScreen(null);
	}

	/** Opens the fullscreen game view regardless of the fullscreen setting. */
	public static void openArenaForce() {
		Minecraft mc = Minecraft.getInstance();
		mc.setScreen(new ArenaScreen(mc.screen));
	}

	/** Leaves the fullscreen game view after a game; the winner popup is shown on top of the world. */
	public static void closeArena() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.screen instanceof ArenaScreen) mc.setScreen(null);
	}

	public static void openFolder(java.nio.file.Path dir) {
		try {
			java.nio.file.Files.createDirectories(dir);
			net.minecraft.util.Util.getPlatform().openPath(dir);
		} catch (Exception e) {
			Log.warn("Could not open folder: " + e.getMessage());
		}
	}

	public static void openUrl(String url) {
		try {
			net.minecraft.util.Util.getPlatform().openUri(url);
		} catch (Exception e) {
			Log.warn("Could not open browser: " + e.getMessage());
		}
	}
}
