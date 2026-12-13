package gg.cpvpbot.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CpvpAiBot implements ClientModInitializer {
    public static final String MOD_ID = "cpvp_ai_bot";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private final CombatBrain brain = new CombatBrain();

    private KeyMapping master, crystal, anchor, totem, aim, movement;

    @Override
    public void onInitializeClient() {
        master = register("toggle", GLFW.GLFW_KEY_F6);
        crystal = register("crystal", GLFW.GLFW_KEY_F7);
        anchor = register("anchor", GLFW.GLFW_KEY_F8);
        totem = register("totem", GLFW.GLFW_KEY_F9);
        aim = register("aim", GLFW.GLFW_KEY_F10);
        movement = register("movement", GLFW.GLFW_KEY_F11);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (master.consumeClick()) brain.toggle();
            if (crystal.consumeClick()) brain.toggleCrystal();
            if (anchor.consumeClick()) brain.toggleAnchor();
            if (totem.consumeClick()) brain.toggleTotem();
            if (aim.consumeClick()) brain.toggleAim();
            if (movement.consumeClick()) brain.toggleMovement();
            brain.tick(client);
        });
        LOGGER.info("CPVP AI Bot loaded. F6 master, F7 crystal, F8 anchor, F9 totem, F10 aim, F11 movement.");
    }

    private KeyMapping register(String name, int key) {
        return KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key." + MOD_ID + "." + name,
            InputConstants.Type.KEYSYM,
            key,
            "category." + MOD_ID
        ));
    }
}
