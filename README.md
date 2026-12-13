# CPVP AI Bot — Fabric 1.21.11

Target: Minecraft 1.21.11, Fabric Loader, Java 21. Lightweight client mod for Android/Pojav-style launchers.

## v0.6.0 system upgrade

- F6 master toggle.
- Sticky target lock to reduce target switching when nearby players cross paths.
- Target/health/offhand-totem status line, refreshed once per second.
- Melee attack gated by range, line of sight and vanilla attack-strength cooldown.
- Crystal placement/break sequence and anchor interaction retained from the previous iteration.
- Offhand reserve-totem controller:
  - scans hotbar first, then main inventory;
  - maps player inventory slots to the player-menu slots;
  - sends a single offhand SWAP click;
  - waits for the offhand state to update before considering the action confirmed;
  - bounded retries and backoff;
  - no inventory clicks while another container screen is open.

## Safety and known limitations

- Use only where combat automation is explicitly permitted.
- No anti-cheat bypass, packet spoofing, stealth, or evasion. Delays are for reliable state transitions.
- Explosive checks are conservative distance filters, not a complete blast-damage model.
- The HUD reports client-observed state; it is not server confirmation.
- Build success is not gameplay validation. Test in a controlled world first; anchor/crystal timing, server inventory sync, and Pojav input behavior still need runtime verification.

## Build

Requires JDK 21 and Gradle:

```bash
gradle build --no-daemon
```

The remapped mod JAR is in `build/libs/`. GitHub Actions uploads the JAR as a workflow artifact.
