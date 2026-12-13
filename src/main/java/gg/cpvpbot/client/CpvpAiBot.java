package gg.cpvpbot.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CpvpAiBot implements ClientModInitializer {
    public static final String MOD_ID = "cpvp_ai_bot";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private final CombatBrain brain = new CombatBrain();

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null) {
                brain.reset();
                return;
            }
            brain.tick(client);
        });
        LOGGER.info("CPVP AI Bot initialized. Press the configured toggle in a future settings build to enable automation.");
    }
}
