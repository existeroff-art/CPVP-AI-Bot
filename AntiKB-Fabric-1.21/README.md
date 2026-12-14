# AntiKB — Fabric 1.21

Client-only Fabric mod. Always enabled; no keybinds or config are provided.

## Behavior
- Watches for the local player's entity-velocity update.
- Reverses the received horizontal X/Z velocity while preserving vertical velocity.
- Briefly snaps the camera by 120 degrees, then restores its yaw after the next render pass.
- Runs in the client packet callback without waiting for another game tick.

## Multiplayer note
This modifies client-side movement only. The multiplayer server remains authoritative and may correct the movement or flag it under its server rules/anti-cheat. It is not a server-side knockback override and does not bypass server protections. Use only where client-side movement modifications are permitted.

## Build
Requires JDK 21. From this directory:
```sh
gradle --no-daemon clean build
```
The remapped mod JAR is expected at `build/libs/anti-kb-1.0.0.jar`.

CI: GitHub Actions builds this project from the `antikb-fabric-1.21-build` branch and uploads the JAR as the `AntiKB-Fabric-1.21` artifact.
