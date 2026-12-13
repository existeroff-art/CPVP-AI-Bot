# CPVP AI Bot — Fabric 1.21.11

Target: Minecraft 1.21.11, Fabric Loader, Java 21. Lightweight client mod for Android/Pojav-style launchers.

## v0.5.0 changes

- F6 master toggle.
- Target selection, bounded aim adjustment, and cooldown-aware melee attack.
- Crystal detection, placement, breaking, and a two-cycle follow-up attempt.
- Respawn-anchor placement, charging, and detonation outside the Overworld.
- Reworked offhand totem inventory handling:
  - scans hotbar and main inventory for reserve totems;
  - maps player inventory slots to the player-menu slot indices;
  - uses one SWAP click targeting offhand (button 40), rather than a three-click cursor sequence;
  - rate-limits attempts, waits for server/client state confirmation, and retries with backoff;
  - pauses while another container screen is open to avoid mis-targeting slots.

## Safety and limitations

- Intended only for worlds/servers where automated combat is explicitly permitted.
- No anti-cheat bypass, packet spoofing, stealth, or evasion code. Delays are for reliable, paced state transitions, not detection avoidance.
- Explosive safety uses conservative distance gates, not a complete blast-damage simulation.
- Runtime testing in Minecraft 1.21.11 is still required. Build success does not prove behavior on every server or launcher.

## Build

Requires JDK 21 and Gradle:

```bash
gradle build --no-daemon
```

The remapped mod JAR is in `build/libs/`. GitHub Actions uploads the JAR as a workflow artifact.
