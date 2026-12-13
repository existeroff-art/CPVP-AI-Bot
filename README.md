# CPVP AI Bot — Fabric 1.21.11

Target: Minecraft 1.21.11, Fabric Loader, Java 21. Kept intentionally lightweight for Android/Pojav-style launchers.

## v0.9.0 controller update

- F6 master toggle retained.
- Totem refill now visibly opens the vanilla inventory, swaps a reserve totem into the offhand using the normal inventory SWAP action, verifies the result, then closes the inventory it opened.
- Refill retries are bounded; it does not assume the swap succeeded before checking the offhand.
- Keeps a selected main-hand reserve totem when another reserve stack is available.
- Melee selects a hotbar sword, attempts a normal sprint-hit for vanilla knockback, and respects vanilla attack cooldown and reach.
- Crystal routine can select an existing obsidian/bedrock base or attempt to place obsidian before placing a crystal.
- Crystal and anchor interactions are staged across ticks.
- Anchor routine places an anchor, charges it once, then attempts detonation in the Overworld/End; anchors are not detonated in the Nether.
- Anchor action delay reduced to one controller tick between actions where the game state permits.
- Adds capped approach/strafe movement assist and target locking.
- Uses ordinary client game-mode interactions and vanilla interaction distances.

## Known limits

- Not a complete HT1-level combat agent. Full blast-damage simulation, reliable server-side totem-pop detection, true double-tap timing, pearl-flash automation, auto-pearl escape, advanced anchor variants, and Knockback-enchantment-aware weapon scoring are not implemented.
- Sprint hits provide ordinary vanilla knockback; a Knockback-enchanted sword adds more knockback, but the controller does not yet score/select swords by enchantment.
- A one-tick totem swap request cannot guarantee server confirmation in one tick. The client verifies the offhand and retries; server latency and inventory state still apply.
- The inventory screen is opened briefly for the refill. Other screens are not overridden.
- Movement and explosive safety need live testing on the target server/launcher. No reach extension, packet spoofing, anti-cheat bypass, stealth, or evasion.
- Some servers prohibit automated combat. Use only where permitted.
- CI compilation/package success is not proof of correct live-game behavior. Test in a private practice world/server first, especially explosive self-damage and inventory behavior.

## Build

Requires JDK 21 and Gradle:

```bash
gradle build --no-daemon
```

The remapped mod JAR is in `build/libs/`. GitHub Actions uploads the JAR as a workflow artifact.
