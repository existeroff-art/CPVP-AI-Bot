package gg.cpvpbot.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

public final class ThreatScanner {
    private int nearbyPlayers;

    public ThreatSnapshot scan(Minecraft client) {
        nearbyPlayers = 0;
        if (client.player == null || client.level == null) {
            return new ThreatSnapshot(0, 0.0, false);
        }

        for (Player player : client.level.players()) {
            if (player == client.player || player.isSpectator()) {
                continue;
            }
            if (player.distanceToSqr(client.player) <= 24.0 * 24.0) {
                nearbyPlayers++;
            }
        }

        double health = client.player.getHealth() + client.player.getAbsorptionAmount();
        boolean lowHealth = health <= 8.0;
        return new ThreatSnapshot(nearbyPlayers, health, lowHealth);
    }

    public void reset() {
        nearbyPlayers = 0;
    }
}
