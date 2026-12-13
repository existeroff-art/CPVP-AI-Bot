# CPVP AI Bot — Fabric 1.21.11

Target: Minecraft 1.21.11, Fabric Loader, Java 21. Lightweight client mod for Android/Pojav-style launchers.

## v0.7.0 controller corrections

- F6 master toggle retained.
- Totem reserve swapping runs independently of target selection, so losing a target no longer clears a pending inventory swap.
- Totem swaps use the player inventory menu's offhand SWAP button, then wait for the offhand state to update with bounded retries/backoff.
- Melee attacks are capped at 3.0 blocks and still require line of sight and vanilla attack cooldown.
- Crystal breaking is restricted to nearby crystals inside a conservative 3.0-block entity-interaction limit.
- Crystal and anchor placement/interaction candidates must be within a conservative 4.5-block block-interaction limit.
- Respawn-anchor dimension handling is corrected: anchors are safe to charge in the Nether and explosive in the Overworld/End.
- Explosive placement uses conservative player/target distance filters and ordinary client game-mode interactions.

## Important limits

- No reach extension, packet spoofing, anti-cheat bypass, stealth, or evasion.
- The explosive distance checks are not a complete Minecraft blast-damage simulation. They cannot guarantee survival or optimal damage.
- Server protection, latency, inventory synchronization, Pojav input behavior, and exact server rules can still affect results.
- This branch has not yet passed a live in-game test. A successful compile is not proof that every combat sequence works.

## Build

Requires JDK 21 and Gradle:

```bash
gradle build --no-daemon
```

The remapped mod JAR is in `build/libs/`. GitHub Actions uploads the JAR as a workflow artifact.
