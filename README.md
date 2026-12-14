# CPVP AI Bot — Fabric 1.21.11

Target: Minecraft 1.21.11, Fabric Loader, Java 21. Kept intentionally lightweight for Android/Pojav-style launchers.

## v0.10.0 controller update

- F6 master toggle retained.
- Totem refill now visibly opens the vanilla inventory, swaps a reserve totem into the offhand using the normal inventory SWAP action, verifies the result, then closes the inventory it opened.
- Totem retries run on the next eligible client tick with no added retry cooldown; each swap is still verified before another request.
- Keeps a selected main-hand reserve totem when another reserve stack is available.
- Melee selects a hotbar sword, attempts a normal sprint-hit for vanilla knockback, and respects vanilla attack cooldown and reach.
- Crystal routine can select an existing obsidian/bedrock base or attempt to place obsidian before placing a crystal.
- Crystal and anchor interactions are staged across ticks.
- Anchor routine places an anchor, charges it once, then attempts detonation in the Overworld/End; anchors are not detonated in the Nether.
- Anchor action delay remains one controller tick between actions where the game state permits.
- Adds capped approach/strafe movement assist and target locking.
- Uses ordinary client game-mode interactions and vanilla interaction distances.

## Known limits

- Automatic pearl has two guarded modes: low-health disengage away from the target, and a mid-range engage throw toward the current target. It waits for observed teleport response and adapts its retry window to measured client-visible latency. Custom server combat-tag delays cannot be known in advance, and a denied pearl cannot be guaranteed to work.
- Sprint hits provide ordinary vanilla knockback; a Knockback-enchanted sword adds more knockback, but the controller does not yet score/select swords by enchantment.
- A totem swap is retried on the next eligible client tick, but server inventory synchronization still determines when the offhand actually changes.
- The inventory screen is opened briefly for the refill. Other screens are not overridden.
- Pearl landing safety, movement, and explosive safety need live testing on the target server/launcher. No reach extension, packet spoofing, anti-cheat bypass, stealth, or evasion.
- Some servers prohibit automated combat. Use only where permitted.
- CI compilation/package success is not proof of correct live-game behavior. Test in a private practice world/server first, especially explosive self-damage and inventory behavior.

## Build

Requires JDK 21 and Gradle:

```bash
gradle build --no-daemon
```

The remapped mod JAR is in `build/libs/`. GitHub Actions uploads the JAR as a workflow artifact.


## v0.11.0 combat brain upgrade

- Threat-aware target scoring considers distance, visible line of sight, target health, armor, and dangerous held items.
- Predictive aim leads moving targets using their observed velocity, with a faster but bounded rotation response.
- Low-health / low-totem reserve mode stops explosive aggression and prioritizes retreat movement.
- Totem refill uses the vanilla player inventory menu SWAP action without opening the inventory screen, then verifies the offhand before retrying.
- Pearl policy now treats low reserves as part of its escape decision and suppresses offensive pearls during survival mode.

## Still requires live validation

- Crystal placement, crystal break timing, anchor stages, and D-tap behavior require controlled in-game testing. The current controller does not claim a complete blast-damage simulator or reliable server-side totem-pop detection.
- Server-specific combat-tag pearl delays cannot be predicted from the client alone.
- Use only on servers where combat automation is permitted. No anti-cheat bypass, reach extension, packet spoofing, or stealth behavior is included.


## v0.12.0 combat refinement

- Defensive mode activates under pressure when reserve totems are down to one or two; healthy players remain aggressive.
- Defensive mode uses hysteresis: it does not flip rapidly back to aggression until health and reserve supply recover and the offhand totem is ready.
- Movement uses longer orbit phases, lower lateral acceleration, stronger velocity damping, and a capped horizontal speed for smoother approach/strafe behavior.
- Adds a lightweight eight-particle totem-pop-style feedback effect and a short action-bar alert when the selected target's observed health transitions to one HP while alive. This is a heuristic visual cue, not authoritative server event detection.
- Auto-mend remains intentionally out of scope for this release.

All visuals use a small fixed particle count; no shaders, animated textures, or expensive screen effects are added. Live testing is still required for combat behavior, inventory synchronization, and target feedback.


## v0.13.0 tactical refinement

- Target locking now has score hysteresis so small distance/visibility fluctuations do not constantly switch opponents.
- Aim correction is more gradual and bounded to reduce abrupt camera snaps.
- Melee waits for the vanilla attack cooldown before selecting a sword, reducing hotbar contention with crystal/anchor actions.
- Escape pearls now aim slightly upward; the previous downward pitch could drop the pearl close to the player.
- Pearl throws are suppressed while using an item or riding.
- These are client-side heuristics. Pearl landing, server inventory sync, explosive damage and combat timing still require live testing.


## v0.14.0 analysis and action arbitration

- Target ranking now considers distance, health, armor, relative closing speed, line of sight, held explosive items and offhand totem state.
- Crystal and anchor placement use a conservative relative-distance preference so candidate explosive positions are closer to the target than to the local player.
- Melee and explosive actions are serialized: when a melee hit is issued, the controller does not also switch items and issue an explosive action in that same tick.
- The explosive-position check is only a distance heuristic. It is not a complete Minecraft explosion exposure/damage simulator.
- Live server testing is still required for inventory synchronization, damage, latency and actual combat outcomes.
