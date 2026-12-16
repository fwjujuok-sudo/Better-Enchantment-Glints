package com.glintforge;

import com.glintforge.config.GlintConfig;
import com.glintforge.gui.GlintMenuScreen;
import com.glintforge.render.GlintTextures;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class GlintForgeClient implements ClientModInitializer {
	public static final String MOD_ID = "glintforge";

	/** The saved config. The menu edits a copy and swaps this on Save. */
	public static GlintConfig CONFIG = new GlintConfig();

	private static KeyBinding openMenuKey;

	@Override
	public void onInitializeClient() {
		CONFIG = GlintConfig.load();
		GlintTextures.setActive(CONFIG);

		KeyBinding.Category category = KeyBinding.Category.create(Identifier.of(MOD_ID, "main"));
		openMenuKey = KeyBindingHelper.registerKeyBinding(
			new KeyBinding("key.glintforge.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Z, category));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			GlintTextures.tick(client);
			while (openMenuKey.wasPressed()) {
				if (client.currentScreen == null && client.player != null) {
					client.setScreen(new GlintMenuScreen());
				}
			}
		});
	}
}
