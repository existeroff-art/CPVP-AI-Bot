# CPVP AI Bot — Fabric 1.21.11

Target: Minecraft 1.21.11, Fabric Loader, Java 21. Designed to stay lightweight on Android/Pojav-style launchers.

## v0.4.0 implementation

- F6 master toggle.
- Nearest-player target selection (18-block scan; excludes spectators and creative players).
- Bounded aim adjustment and cooldown-aware melee attack at close range.
- End-crystal detection, placement from the hotbar, and breaking when conservative distance checks pass.
- Two-cycle crystal place/break follow-up sequence (D-tap-style attempt).
- Respawn-anchor placement, glowstone charging, and detonation outside the Overworld.
- Automatic totem swap into the offhand.

## Safety and limitations

- Intended only for worlds/servers where automated combat is explicitly permitted.
- No anti-cheat bypass, packet spoofing, stealth, or evasion code.
- Explosive safety uses conservative distance gates, not a complete Minecraft blast-damage simulation. Do not treat it as a guarantee against self-damage.
- This is a source/build iteration, not proof of correct behavior on every server. Server latency, protection plugins, inventory state, and combat rules can affect interactions.
- Runtime testing in Minecraft 1.21.11 is still required, especially for anchor interaction and the crystal follow-up sequence.

## Build

Requires JDK 21 and Gradle:

```bash
gradle build --no-daemon
```

The remapped mod JAR is in `build/libs/`. GitHub Actions uploads the JAR as a workflow artifact.
