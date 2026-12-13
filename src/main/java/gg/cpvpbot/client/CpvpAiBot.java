package gg.cpvpbot.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CpvpAiBot implements ClientModInitializer {
    public static final String MOD_ID = "cpvp_ai_bot";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private final CombatBrain brain = new CombatBrain();
    private KeyMapping masterToggle;

    @Override
    public void onInitializeClient() {
        masterToggle = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key." + MOD_ID + ".toggle",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F6,
            KeyMapping.Category.MISC
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (masterToggle.consumeClick()) brain.toggle(client);
            brain.tick(client);
        });

        LOGGER.info("CPVP AI Bot loaded. Press F6 to toggle all combat and survival modules.");
    }
}
