package com.example.antikb;

import net.fabricmc.api.ClientModInitializer;

/** Always-on client entry point. No keybinds or configuration required. */
public final class AntiKbClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // Behavior is attached by the client mixins.
    }
}
