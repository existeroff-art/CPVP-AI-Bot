package gg.cpvpbot.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.UUID;

/**
 * Tick-driven CPvP controller. All actions use ordinary client game-mode
 * interactions and remain within vanilla interaction reach.
 */
public final class CombatBrain {
    private static final double TARGET_RANGE = 18.0;
    private static final double MELEE_RANGE = 3.0;
    private static final double BLOCK_REACH = 4.5;
    private static final double ENTITY_REACH = 3.0;
    private static final double CRYSTAL_SELF_MIN = 4.5;
    private static final double EXPLOSIVE_TARGET_MAX = 5.0;

    private boolean enabled;
    private int meleeCooldown;
    private int explosiveCooldown;
    private int totemCooldown;
    private int totemVerifyTicks;
    private int totemRetryCount;
    private boolean totemSwapPending;
    private boolean totemInventoryOpened;
    private UUID lockedTargetId;
    private int targetLockTicks;
    private int hudTicks;
    private int strafeTicks;
    private int crystalWaitTicks;
    private int crystalComboRemaining;
    private boolean awaitingCrystal;
    private BlockPos pendingCrystalBase;
    private BlockPos pendingAnchor;
    private int anchorStage;
    private boolean pearlPending;
    private int pearlPendingTicks;
    private int pearlRetryDelay;
    private int pearlRetryTicks;
    private int pearlObservedLatency = 8;
    private Vec3 pearlStartPosition;
    private int pearlStartCount;

    public void toggle(Minecraft mc) {
        enabled = !enabled;
        if (!enabled) resetCombatSequences();
        if (mc.player != null) {
            mc.player.displayClientMessage(
                net.minecraft.network.chat.Component.literal("CPVP AI: " + (enabled ? "ON" : "OFF")), true);
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) {
            enabled = false;
            resetAll();
            return;
        }
        if (!enabled) return;

        if (meleeCooldown > 0) meleeCooldown--;
        if (explosiveCooldown > 0) explosiveCooldown--;
        if (totemVerifyTicks > 0) totemVerifyTicks--;
        if (targetLockTicks > 0) targetLockTicks--;
        if (hudTicks > 0) hudTicks--;

        // Survival logic must continue even when no opponent is currently targetable.
        protectWithTotem(mc);
        updatePearlState(mc);
        if (mc.screen != null) return;

        Player target = selectTarget(mc);
        if (target == null) {
            resetCombatSequences();
            return;
        }

        aimAt(mc, target);
        movementAssist(mc, target);
        updateHud(mc, target);
        tryAutomaticPearl(mc, target);

        // Avoid initiating explosive trades when already in a critical state.
        if (mc.player.getHealth() + mc.player.getAbsorptionAmount() <= 6.0f) {
            resetCombatSequences();
            return;
        }

        attackTarget(mc, target);

        if (explosiveCooldown == 0) {
            if (crystalAura(mc, target)) {
                explosiveCooldown = 1;
            } else if (anchorAura(mc, target)) {
                explosiveCooldown = 1;
            }
        }
    }

    private Player selectTarget(Minecraft mc) {
        if (lockedTargetId != null) {
            Player locked = mc.level.players().stream()
                .filter(p -> p.getUUID().equals(lockedTargetId))
                .findFirst().orElse(null);
            if (isValidTarget(mc, locked) && targetLockTicks > 0) return locked;
        }

        Player next = mc.level.players().stream()
            .filter(p -> isValidTarget(mc, p))
            .min(Comparator.comparingDouble(p -> mc.player.distanceToSqr(p)))
            .orElse(null);
        lockedTargetId = next == null ? null : next.getUUID();
        targetLockTicks = next == null ? 0 : 10;
        return next;
    }

    private boolean isValidTarget(Minecraft mc, Player player) {
        return player != null && player != mc.player && player.isAlive()
            && !player.isSpectator() && !player.isCreative()
            && mc.player.distanceToSqr(player) <= TARGET_RANGE * TARGET_RANGE;
    }

    private void updateHud(Minecraft mc, Player target) {
        if (hudTicks > 0) return;
        String totem = mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) ? "READY" : "MISSING";
        String line = "CPVP AI | " + target.getName().getString()
            + " | " + Math.round(target.getHealth() + target.getAbsorptionAmount())
            + "hp | Totem: " + totem;
        mc.player.displayClientMessage(
            net.minecraft.network.chat.Component.literal(line), true);
        hudTicks = 20;
    }

    private void attackTarget(Minecraft mc, Player target) {
        if (mc.player.distanceTo(target) > MELEE_RANGE || !mc.player.hasLineOfSight(target)) return;
        int swordSlot = findSword(mc);
        if (swordSlot < 0) return;
        selectSlot(mc, swordSlot);
        if (meleeCooldown > 0 || mc.player.getAttackStrengthScale(0.5f) < 0.90f) return;

        // Sprint-hit knockback works with ordinary swords too; Knockback enchantment
        // adds to it when present. Keep the hit inside vanilla attack reach/cooldown.
        mc.player.setSprinting(true);
        mc.gameMode.attack(mc.player, target);
        mc.player.swing(InteractionHand.MAIN_HAND);
        meleeCooldown = 1;
    }

    private int findSword(Minecraft mc) {
        int best = -1;
        int bestScore = -1;
        for (int slot = 0; slot < 9; slot++) {
            var stack = mc.player.getInventory().getItem(slot);
            if (!(stack.is(Items.NETHERITE_SWORD) || stack.is(Items.DIAMOND_SWORD)
                    || stack.is(Items.IRON_SWORD) || stack.is(Items.STONE_SWORD)
                    || stack.is(Items.GOLDEN_SWORD) || stack.is(Items.WOODEN_SWORD))) continue;
            int score = stack.is(Items.NETHERITE_SWORD) ? 5
                : stack.is(Items.DIAMOND_SWORD) ? 4
                : stack.is(Items.IRON_SWORD) ? 3
                : stack.is(Items.STONE_SWORD) ? 2 : 1;
            if (score > bestScore) {
                best = slot;
                bestScore = score;
            }
        }
        return best;
    }

    private void aimAt(Minecraft mc, Player target) {
        Vec3 delta = target.getBoundingBox().getCenter().subtract(mc.player.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0);
        float pitch = Mth.clamp((float) -Math.toDegrees(Math.atan2(delta.y, horizontal)), -88.0f, 88.0f);
        mc.player.setYRot(mc.player.getYRot()
            + Mth.clamp(Mth.wrapDegrees(yaw - mc.player.getYRot()), -12.0f, 12.0f));
        mc.player.setXRot(Mth.clamp(pitch - mc.player.getXRot(), -10.0f, 10.0f) + mc.player.getXRot());
    }

    /**
     * Small approach/strafe assist. It does not change reach or player position
     * directly; it adds a capped horizontal velocity while a target is nearby.
     */
    private void movementAssist(Minecraft mc, Player target) {
        if (!mc.player.onGround() || mc.player.isPassenger() || mc.player.isUsingItem()) return;
        Vec3 offset = target.position().subtract(mc.player.position());
        double distance = Math.sqrt(offset.x * offset.x + offset.z * offset.z);
        if (distance < 0.01 || distance > 8.0) return;

        double nx = offset.x / distance;
        double nz = offset.z / distance;
        double forward = distance > 3.2 ? 0.055 : 0.0;
        if (++strafeTicks >= 12) strafeTicks = 0;
        double side = strafeTicks < 6 ? 0.035 : -0.035;

        Vec3 velocity = mc.player.getDeltaMovement();
        double vx = velocity.x * 0.55 + nx * forward - nz * side;
        double vz = velocity.z * 0.55 + nz * forward + nx * side;
        double speed = Math.sqrt(vx * vx + vz * vz);
        if (speed > 0.18) {
            vx = vx / speed * 0.18;
            vz = vz / speed * 0.18;
        }
        mc.player.setSprinting(distance > 3.2);
        mc.player.setDeltaMovement(vx, velocity.y, vz);
    }


    /**
     * Tracks whether a pearl actually moved the player. Server-side combat tags
     * and custom pearl delays are learned from observed response time; the client
     * never assumes that a local use request means the server accepted it.
     */
    private void updatePearlState(Minecraft mc) {
        if (pearlRetryTicks > 0) pearlRetryTicks--;
        if (!pearlPending || mc.player == null) return;

        pearlPendingTicks++;
        double moved = pearlStartPosition == null ? 0.0
            : mc.player.position().distanceTo(pearlStartPosition);
        if (moved >= 2.5) {
            pearlObservedLatency = Math.max(1,
                Math.min(60, (pearlObservedLatency * 3 + pearlPendingTicks) / 4));
            pearlPending = false;
            pearlPendingTicks = 0;
            pearlRetryDelay = 0;
            pearlRetryTicks = 0;
            pearlStartPosition = null;
            return;
        }

        int currentCount = countPearls(mc);
        // A consumed pearl may be held by a server combat-tag timer. Give it a
        // much longer observation window than a locally rejected use request.
        boolean serverConsumedPearl = currentCount < pearlStartCount;
        int timeout = serverConsumedPearl
            ? Math.max(100, Math.min(200, pearlObservedLatency * 4 + 60))
            : 30;
        if (serverConsumedPearl && pearlPendingTicks <= timeout) return;

        if (pearlPendingTicks > timeout) {
            pearlPending = false;
            pearlPendingTicks = 0;
            pearlStartPosition = null;
            pearlRetryDelay = Math.min(40, pearlRetryDelay == 0 ? 4 : pearlRetryDelay * 2);
            pearlRetryTicks = pearlRetryDelay;
        }
    }

    private void tryAutomaticPearl(Minecraft mc, Player target) {
        int pearlSlot = findHotbarItem(mc, Items.ENDER_PEARL);
        if (pearlPending || pearlRetryTicks > 0 || pearlSlot < 0
                || mc.player.getCooldowns().isOnCooldown(mc.player.getInventory().getItem(pearlSlot))
                || !mc.player.hasLineOfSight(target)) return;

        double distance = mc.player.distanceTo(target);
        float health = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        boolean escape = health <= 8.0f && distance <= 9.0;
        boolean engage = health > 10.0f && distance >= 7.0 && distance <= 12.0;
        if (!escape && !engage) return;

        selectSlot(mc, pearlSlot);
        if (escape) {
            Vec3 away = mc.player.position().subtract(target.position());
            float yaw = (float) (Math.toDegrees(Math.atan2(away.z, away.x)) - 90.0);
            mc.player.setYRot(yaw);
            mc.player.setXRot(28.0f);
        } else {
            // Offensive pearl follows the already-updated target aim; no reach or
            // projectile manipulation is used.
            aimAt(mc, target);
        }

        int before = countPearls(mc);
        InteractionResult result = mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        if (!result.consumesAction()) return;

        mc.player.swing(InteractionHand.MAIN_HAND);
        pearlStartPosition = mc.player.position();
        pearlStartCount = before;
        pearlPendingTicks = 0;
        pearlPending = true;
    }

    private int countPearls(Minecraft mc) {
        int count = mc.player.getOffhandItem().is(Items.ENDER_PEARL)
            ? mc.player.getOffhandItem().getCount() : 0;
        for (int slot = 0; slot < 36; slot++) {
            var stack = mc.player.getInventory().getItem(slot);
            if (stack.is(Items.ENDER_PEARL)) count += stack.getCount();
        }
        return count;
    }

    private boolean crystalAura(Minecraft mc, Player target) {
        EndCrystal crystal = mc.level.getEntitiesOfClass(
                EndCrystal.class, mc.player.getBoundingBox().inflate(7.0),
                e -> e.isAlive() && target.distanceTo(e) <= EXPLOSIVE_TARGET_MAX
                    && mc.player.distanceTo(e) <= ENTITY_REACH)
            .stream()
            .min(Comparator.comparingDouble(e -> target.distanceToSqr(e)))
            .orElse(null);

        if (crystal != null && mc.player.hasLineOfSight(crystal)) {
            mc.gameMode.attack(mc.player, crystal);
            mc.player.swing(InteractionHand.MAIN_HAND);
            awaitingCrystal = false;
            pendingCrystalBase = null;
            if (crystalComboRemaining > 0) crystalComboRemaining--;
            return true;
        }

        if (awaitingCrystal) {
            if (crystalWaitTicks-- > 0) return true;
            awaitingCrystal = false;
            pendingCrystalBase = null;
            if (crystalComboRemaining == 0) crystalComboRemaining = 0;
        }

        int crystalSlot = findHotbarItem(mc, Items.END_CRYSTAL);
        int obsidianSlot = findHotbarItem(mc, Items.OBSIDIAN);
        if (crystalSlot < 0) return false;

        BlockPos base = pendingCrystalBase;
        if (base != null && !mc.level.getBlockState(base).is(Blocks.OBSIDIAN)
                && !mc.level.getBlockState(base).is(Blocks.BEDROCK)) {
            if (obsidianSlot < 0 || !mc.level.getBlockState(base).isAir()) {
                pendingCrystalBase = null;
                base = null;
            } else {
                selectSlot(mc, obsidianSlot);
                BlockPos support = base.below();
                Vec3 hitPoint = Vec3.atCenterOf(support).add(0.0, 0.5, 0.0);
                if (!withinBlockReach(mc, hitPoint)) {
                    pendingCrystalBase = null;
                    return false;
                }
                BlockHitResult hit = new BlockHitResult(hitPoint, Direction.UP, support, false);
                InteractionResult placed = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
                if (placed.consumesAction()) {
                    mc.player.swing(InteractionHand.MAIN_HAND);
                    awaitingCrystal = true;
                    crystalWaitTicks = 2;
                    return true;
                }
                pendingCrystalBase = null;
                return false;
            }
        }

        if (base == null) {
            base = findCrystalBase(mc, target);
            if (base == null) {
                base = findObsidianPlacement(mc, target);
                if (base == null || obsidianSlot < 0) return false;
                pendingCrystalBase = base;
                selectSlot(mc, obsidianSlot);
                BlockPos support = base.below();
                Vec3 hitPoint = Vec3.atCenterOf(support).add(0.0, 0.5, 0.0);
                BlockHitResult hit = new BlockHitResult(hitPoint, Direction.UP, support, false);
                InteractionResult placed = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
                if (placed.consumesAction()) {
                    mc.player.swing(InteractionHand.MAIN_HAND);
                    awaitingCrystal = true;
                    crystalWaitTicks = 2;
                    return true;
                }
                pendingCrystalBase = null;
                return false;
            }
        }

        if (!withinBlockReach(mc, Vec3.atCenterOf(base).add(0.0, 1.0, 0.0))) return false;
        selectSlot(mc, crystalSlot);
        BlockHitResult crystalHit = new BlockHitResult(
            Vec3.atCenterOf(base).add(0.0, 1.0, 0.0), Direction.UP, base, false);
        InteractionResult result = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, crystalHit);
        if (!result.consumesAction()) return false;

        mc.player.swing(InteractionHand.MAIN_HAND);
        pendingCrystalBase = base;
        awaitingCrystal = true;
        crystalWaitTicks = 3;
        if (crystalComboRemaining == 0) crystalComboRemaining = 2;
        return true;
    }

    private BlockPos findCrystalBase(Minecraft mc, Player target) {
        BlockPos center = target.blockPosition();
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (BlockPos mutable : BlockPos.betweenClosed(
                center.offset(-3, -2, -3), center.offset(3, 2, 3))) {
            BlockPos pos = mutable.immutable();
            if (!(mc.level.getBlockState(pos).is(Blocks.OBSIDIAN)
                    || mc.level.getBlockState(pos).is(Blocks.BEDROCK))) continue;
            if (!mc.level.getBlockState(pos.above()).isAir()
                    || !mc.level.getBlockState(pos.above(2)).isAir()) continue;
            Vec3 hit = Vec3.atCenterOf(pos).add(0.0, 1.0, 0.0);
            double selfDistance = mc.player.position().distanceTo(hit);
            double targetDistance = target.position().distanceTo(hit);
            if (selfDistance < CRYSTAL_SELF_MIN || targetDistance > EXPLOSIVE_TARGET_MAX
                    || !withinBlockReach(mc, hit)) continue;
            double score = targetDistance + selfDistance * 0.08;
            if (score < bestScore) {
                bestScore = score;
                best = pos;
            }
        }
        return best;
    }

    private BlockPos findObsidianPlacement(Minecraft mc, Player target) {
        BlockPos center = target.blockPosition();
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (BlockPos mutable : BlockPos.betweenClosed(
                center.offset(-2, -1, -2), center.offset(2, 1, 2))) {
            BlockPos pos = mutable.immutable();
            if (!mc.level.getBlockState(pos).isAir()
                    || !mc.level.getBlockState(pos.above()).isAir()
                    || !mc.level.getBlockState(pos.above(2)).isAir()
                    || !mc.level.getBlockState(pos.below()).isSolid()) continue;
            Vec3 hit = Vec3.atCenterOf(pos.below()).add(0.0, 0.5, 0.0);
            double selfDistance = mc.player.position().distanceTo(Vec3.atCenterOf(pos));
            double targetDistance = target.position().distanceTo(Vec3.atCenterOf(pos));
            if (selfDistance < CRYSTAL_SELF_MIN || targetDistance > EXPLOSIVE_TARGET_MAX
                    || !withinBlockReach(mc, hit)) continue;
            double score = targetDistance + selfDistance * 0.08;
            if (score < bestScore) {
                bestScore = score;
                best = pos;
            }
        }
        return best;
    }

    private boolean anchorAura(Minecraft mc, Player target) {
        if (mc.level.dimension() == Level.NETHER) {
            pendingAnchor = null;
            anchorStage = 0;
            return false;
        }

        BlockPos anchor = pendingAnchor;
        if (anchor == null || !mc.level.getBlockState(anchor).is(Blocks.RESPAWN_ANCHOR)) {
            anchor = findAnchor(mc, target);
        }

        if (anchor == null) {
            int anchorSlot = findHotbarItem(mc, Items.RESPAWN_ANCHOR);
            if (anchorSlot < 0) return false;
            BlockPos placePos = findAnchorPlacement(mc, target);
            if (placePos == null) return false;
            selectSlot(mc, anchorSlot);
            BlockPos support = placePos.below();
            Vec3 hitPoint = Vec3.atCenterOf(support).add(0.0, 0.5, 0.0);
            BlockHitResult hit = new BlockHitResult(hitPoint, Direction.UP, support, false);
            InteractionResult placed = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
            if (placed.consumesAction()) {
                pendingAnchor = placePos;
                anchorStage = 1;
                mc.player.swing(InteractionHand.MAIN_HAND);
                return true;
            }
            return false;
        }

        Vec3 blast = Vec3.atCenterOf(anchor);
        if (mc.player.position().distanceTo(blast) < 5.0
                || target.position().distanceTo(blast) > EXPLOSIVE_TARGET_MAX
                || !withinBlockReach(mc, blast)) return false;

        int charge = mc.level.getBlockState(anchor).getValue(RespawnAnchorBlock.CHARGE);
        if (charge < 1) {
            int glowstoneSlot = findHotbarItem(mc, Items.GLOWSTONE);
            if (glowstoneSlot < 0) return false;
            selectSlot(mc, glowstoneSlot);
        } else {
            int safeSlot = findNonExplosiveHotbarSlot(mc);
            if (safeSlot < 0) return false;
            selectSlot(mc, safeSlot);
        }

        BlockHitResult hit = new BlockHitResult(blast, Direction.UP, anchor, false);
        InteractionResult result = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        if (result.consumesAction()) {
            mc.player.swing(InteractionHand.MAIN_HAND);
            if (charge >= 1) {
                pendingAnchor = null;
                anchorStage = 0;
            } else {
                pendingAnchor = anchor;
                anchorStage = 2;
            }
            return true;
        }
        return false;
    }

    private BlockPos findAnchor(Minecraft mc, Player target) {
        BlockPos center = target.blockPosition();
        return BlockPos.betweenClosedStream(
                center.offset(-3, -2, -3), center.offset(3, 2, 3))
            .map(BlockPos::immutable)
            .filter(pos -> mc.level.getBlockState(pos).is(Blocks.RESPAWN_ANCHOR))
            .filter(pos -> target.distanceToSqr(Vec3.atCenterOf(pos))
                <= EXPLOSIVE_TARGET_MAX * EXPLOSIVE_TARGET_MAX)
            .min(Comparator.comparingDouble(pos -> target.distanceToSqr(Vec3.atCenterOf(pos))))
            .orElse(null);
    }

    private BlockPos findAnchorPlacement(Minecraft mc, Player target) {
        BlockPos center = target.blockPosition();
        return BlockPos.betweenClosedStream(
                center.offset(-2, -1, -2), center.offset(2, 1, 2))
            .map(BlockPos::immutable)
            .filter(pos -> mc.level.getBlockState(pos).isAir())
            .filter(pos -> mc.level.getBlockState(pos.below()).isSolid())
            .filter(pos -> mc.level.getBlockState(pos.above()).isAir())
            .filter(pos -> mc.player.position().distanceTo(Vec3.atCenterOf(pos)) >= 5.0)
            .filter(pos -> target.position().distanceTo(Vec3.atCenterOf(pos)) <= EXPLOSIVE_TARGET_MAX)
            .filter(pos -> withinBlockReach(mc,
                Vec3.atCenterOf(pos.below()).add(0.0, 0.5, 0.0)))
            .min(Comparator.comparingDouble(pos -> target.distanceToSqr(Vec3.atCenterOf(pos))))
            .orElse(null);
    }

    private boolean withinBlockReach(Minecraft mc, Vec3 hitPoint) {
        return mc.player.getEyePosition().distanceTo(hitPoint) <= BLOCK_REACH;
    }

    private int findHotbarItem(Minecraft mc, Item item) {
        for (int slot = 0; slot < 9; slot++) {
            if (mc.player.getInventory().getItem(slot).is(item)) return slot;
        }
        return -1;
    }

    private int findNonExplosiveHotbarSlot(Minecraft mc) {
        for (int slot = 0; slot < 9; slot++) {
            var stack = mc.player.getInventory().getItem(slot);
            if (!stack.isEmpty() && !stack.is(Items.RESPAWN_ANCHOR)
                    && !stack.is(Items.GLOWSTONE) && !stack.is(Items.END_CRYSTAL)) return slot;
        }
        return -1;
    }

    private void selectSlot(Minecraft mc, int slot) {
        if (slot >= 0 && slot < 9) mc.player.getInventory().setSelectedSlot(slot);
    }

    /**
     * Refill offhand from inventory with the inventory SWAP action. The selected
     * main-hand slot is deliberately not consumed as the reserve when another
     * totem stack exists, allowing a main-hand backup to remain available.
     */
    private void protectWithTotem(Minecraft mc) {
        if (mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
            closeTotemInventory(mc);
            totemSwapPending = false;
            totemRetryCount = 0;
            return;
        }

        if (mc.screen != null && !(mc.screen instanceof InventoryScreen)) return;
        if (totemSwapPending) {
            if (totemVerifyTicks > 0) return;
            totemSwapPending = false;
            if (mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
                closeTotemInventory(mc);
                totemRetryCount = 0;
                return;
            }
            if (totemRetryCount >= 3) {
                closeTotemInventory(mc);
                // Retry on the next client tick; never add an artificial cooldown.
                totemRetryCount = 0;
                return;
            }
        }
        int inventorySlot = findInventoryTotem(mc);
        if (inventorySlot < 0) {
            closeTotemInventory(mc);
            return;
        }

        // Open the actual inventory, move a reserve totem to offhand with the
        // vanilla SWAP action (button 40), then verify before closing the screen.
        if (mc.screen == null) {
            mc.setScreen(new InventoryScreen(mc.player));
            totemInventoryOpened = true;
        }
        if (!(mc.screen instanceof InventoryScreen)) return;

        int menuSlot = inventorySlot < 9 ? 36 + inventorySlot : inventorySlot;
        mc.gameMode.handleInventoryMouseClick(
            mc.player.containerMenu.containerId, menuSlot, 40, ClickType.SWAP, mc.player);
        totemSwapPending = true;
        totemVerifyTicks = 1;
        totemRetryCount++;
    }

    private void closeTotemInventory(Minecraft mc) {
        if (totemInventoryOpened && mc.screen instanceof InventoryScreen) {
            mc.setScreen(null);
        }
        totemInventoryOpened = false;
    }

    private int findInventoryTotem(Minecraft mc) {
        // Keep a selected main-hand totem as a backup if another stack is available.
        int selected = mc.player.getInventory().getSelectedSlot();
        for (int slot = 0; slot < 9; slot++) {
            if (slot != selected && mc.player.getInventory().getItem(slot).is(Items.TOTEM_OF_UNDYING)) {
                return slot;
            }
        }
        for (int slot = 9; slot < 36; slot++) {
            if (mc.player.getInventory().getItem(slot).is(Items.TOTEM_OF_UNDYING)) return slot;
        }
        if (selected >= 0 && mc.player.getInventory().getItem(selected).is(Items.TOTEM_OF_UNDYING)) {
            return selected;
        }
        return -1;
    }

    private void resetCombatSequences() {
        crystalWaitTicks = 0;
        crystalComboRemaining = 0;
        awaitingCrystal = false;
        pendingCrystalBase = null;
        pendingAnchor = null;
        anchorStage = 0;
        lockedTargetId = null;
        targetLockTicks = 0;
    }

    private void resetAll() {
        resetCombatSequences();
        totemSwapPending = false;
        totemInventoryOpened = false;
        totemVerifyTicks = 0;
        totemRetryCount = 0;
        totemCooldown = 0;
        pearlPending = false;
        pearlPendingTicks = 0;
        pearlRetryDelay = 0;
        pearlRetryTicks = 0;
        pearlStartPosition = null;
    }
}
