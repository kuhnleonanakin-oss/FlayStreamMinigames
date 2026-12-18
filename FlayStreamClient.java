package dev.flay.streamgames;

import com.mojang.blaze3d.platform.InputConstants;
import dev.flay.streamgames.config.ConfigManager;
import dev.flay.streamgames.config.ModConfig;
import dev.flay.streamgames.core.StreamGames;
import dev.flay.streamgames.game.sim.Effects;
import dev.flay.streamgames.game.sim.Simulation;
import dev.flay.streamgames.hud.GiveawayHud;
import dev.flay.streamgames.ui.DashboardScreen;
import dev.flay.streamgames.ui.HudEditorScreen;
import dev.flay.streamgames.util.Log;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * Client entry point. The mod is 100% client-side: it reads Twitch chat, draws its own screens and
 * HUD and never sends gameplay packets. Nothing here automates or changes gameplay on a server.
 */
public class FlayStreamClient implements ClientModInitializer {
	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("flaystream", "main"));
	private static final KeyMapping[] KEYS = new KeyMapping[6];

	@Override
	public void onInitializeClient() {
		StreamGames.init();
		KEYS[0] = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.flaystream.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY));
		KEYS[1] = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.flaystream.lobby", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
		KEYS[2] = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.flaystream.start", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
		KEYS[3] = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.flaystream.hud", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
		KEYS[4] = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.flaystream.edithud", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
		KEYS[5] = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.flaystream.addtime", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			ModConfig c = ConfigManager.get();
			Effects.enabled = c.particles && !c.reduceEffects;
			Simulation.maxDrawn = c.reduceEffects ? Math.min(30, c.maxDrawnCharacters) : c.maxDrawnCharacters;
			StreamGames.tick();
			StreamGames.manager().frame(); // keeps games running even with F1 / hidden HUD
			while (KEYS[0].consumeClick()) openMenu();
			while (KEYS[1].consumeClick()) {
				StreamGames.manager().startGiveaway();
			}
			while (KEYS[2].consumeClick()) {
				StreamGames.manager().cancelGiveaway();
			}
			while (KEYS[5].consumeClick()) StreamGames.manager().addTime();
			while (KEYS[4].consumeClick()) mc.setScreen(new HudEditorScreen(mc.screen));
			while (KEYS[3].consumeClick()) {
				c.hudVisible = !c.hudVisible;
				ConfigManager.changed();
			}
		});

		HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("flaystream", "giveaway"), (g, tickCounter) -> {
			if (Minecraft.getInstance().screen instanceof HudEditorScreen) return;
			try {
				GiveawayHud.render(g, false);
			} catch (Exception e) {
				Log.error("HUD render failed", e);
			}
		});

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
				dispatcher.register(ClientCommandManager.literal("streamgames").executes(ctx -> {
					// open after the chat screen closes
					Minecraft.getInstance().execute(FlayStreamClient::openMenu);
					return 1;
				})));

		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> StreamGames.shutdown());
		Log.info("Flay_w Stream Minigames loaded (client-side only)");
	}

	public static void openMenu() {
		Minecraft mc = Minecraft.getInstance();
		mc.setScreen(new DashboardScreen(mc.screen));
	}

	public static void openControls() {
		Minecraft mc = Minecraft.getInstance();
		mc.setScreen(new KeyBindsScreen(mc.screen, mc.options));
	}

	public static String keyName(int i) {
		KeyMapping k = KEYS[i];
		if (k == null || k.isUnbound()) return "–";
		return k.getTranslatedKeyMessage().getString();
	}
}
