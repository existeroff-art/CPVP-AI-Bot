package gg.cpvpbot.client;

/** Deterministic baseline policy; later iterations can add combat scoring. */
public final class DecisionEngine {
    private DecisionEngine() {
    }

    public static Decision choose(ThreatSnapshot state) {
        if (state.lowHealth()) {
            return Decision.DISENGAGE;
        }
        if (state.nearbyPlayers() > 0) {
            return Decision.ENGAGE;
        }
        return Decision.IDLE;
    }
}
