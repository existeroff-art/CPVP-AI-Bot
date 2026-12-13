package gg.cpvpbot.client;

import net.minecraft.client.Minecraft;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Lightweight local decision loop. This first build deliberately provides
 * observation/decision scaffolding only; combat actions are gated until
 * they can be validated in a controlled test world.
 */
public final class CombatBrain {
    private final ThreatScanner threatScanner = new ThreatScanner();
    private final AtomicLong ticks = new AtomicLong();
    private boolean enabled;

    public void tick(Minecraft client) {
        long tick = ticks.incrementAndGet();
        if (!enabled || client.player == null || client.level == null) {
            return;
        }
        ThreatSnapshot snapshot = threatScanner.scan(client);
        Decision decision = DecisionEngine.choose(snapshot);
        if (tick % 100 == 0 && decision != Decision.IDLE) {
            CpvpAiBot.LOGGER.debug("Decision candidate: {}", decision);
        }
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void reset() {
        threatScanner.reset();
    }
}
