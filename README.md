# CPVP AI Bot — Fabric 1.21.11

Target: Minecraft 1.21.11, Fabric Loader, Java 21. Kept intentionally lightweight for Android/Pojav-style launchers.

## v0.8.0 controller work

- F6 master toggle retained.
- Totem refill is independent of target selection and uses the player inventory's offhand SWAP action, with a one-tick verification/retry loop.
- Keeps a selected main-hand reserve totem when another reserve stack is available.
- Melee selects a hotbar sword automatically, aims at a valid target, and respects vanilla attack cooldown and reach.
- Crystal routine can select an existing obsidian/bedrock base or attempt to place obsidian before placing a crystal.
- Crystal and anchor routines are staged across ticks instead of assuming the world changed immediately.
- Anchor routine places an anchor, charges it once, and then attempts detonation in the Overworld/End; anchors are not detonated in the Nether.
- Adds a capped approach/strafe movement assist and target lock.
- Uses ordinary client game-mode interactions and vanilla interaction distances.

## Known limits

- This is not a guaranteed HT1-level combat agent. It does not implement a complete blast-damage simulator, reliable server-side totem-pop event tracking, pearl tech, full double-tap timing, advanced anchor variants, or weapon-enchantment scoring.
- The movement assist is deliberately conservative and may need tuning for a specific server, ping, or launcher.
- A 0–1 tick client-side swap request cannot guarantee server confirmation in 0–1 ticks. The controller verifies the offhand state and retries; inventory/container state and server latency still apply.
- Some servers disable or restrict automated interactions. Use only where permitted.
- No reach extension, packet spoofing, anti-cheat bypass, stealth, or evasion.
- CI compilation/package success is not proof of correct live-game behavior. Test in a private practice world/server first, especially explosive self-damage and inventory behavior.

## Build

Requires JDK 21 and Gradle:

```bash
gradle build --no-daemon
```

The remapped mod JAR is in `build/libs/`. GitHub Actions uploads the JAR as a workflow artifact.
