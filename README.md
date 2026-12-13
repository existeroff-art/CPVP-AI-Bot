# CPVP AI Bot — Fabric 1.21.11

Target: Minecraft 1.21.11, Fabric Loader, Java 21. Client-side mod intended to remain lightweight on PojavLauncher.

## Current implementation status

This is the first source scaffold, not a finished autonomous Crystal PvP combat bot.

Implemented:
- Fabric client entrypoint and end-tick loop
- Nearby-player and effective-health observation
- Deterministic decision policy (`IDLE`, `DISENGAGE`, `ENGAGE`)
- GitHub Actions build workflow

Not implemented yet:
- Crystal placement/break execution
- Anchor combat
- Totem swapping
- Movement/aim control
- GUI/configuration
- Learning/training persistence

Combat execution is intentionally not activated in this first scaffold. The next pass must implement and test each action in a private test world before calling it a working bot.

## Build

Requires JDK 21 and Gradle. Run:

```bash
gradle build
```

The remapped mod JAR will be in `build/libs/`.

## GitHub Actions

Push this project to a GitHub repository. The workflow in `.github/workflows/build.yml` builds it and uploads `build/libs/*.jar` as an Actions artifact.

## Scope

No anti-cheat bypass, server exploitation, or evasion features.
