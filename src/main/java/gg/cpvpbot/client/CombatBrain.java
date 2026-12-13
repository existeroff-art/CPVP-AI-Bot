package gg.cpvpbot.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import java.util.UUID;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

/**
 * Client-side combat controller for worlds/servers where automated interactions
 * are explicitly permitted. Uses ordinary client game-mode interactions.
 */
public final class CombatBrain {
    private static final double TARGET_RANGE = 18.0;
    private static final double MELEE_RANGE = 3.05;
    private static final double CRYSTAL_SELF_MIN = 2.5;
    private static final double CRYSTAL_TARGET_MAX = 5.5;
    private static final double EXPLOSIVE_SCAN_RANGE = 6.0;
    // Conservative vanilla survival interaction limits; never extend reach.
    private static final double BLOCK_REACH = 4.5;
    private static final double ENTITY_REACH = 3.0;

    private boolean enabled;
    private int meleeCooldown;
    private int explosiveCooldown;
    private int totemCooldown;
    private int totemVerifyTicks;
    private boolean totemSwapPending;
    private int totemRetryCount;
    private UUID lockedTargetId;
    private int targetLockTicks;
    private int hudTicks;
    private int crystalComboRemaining;
    private int crystalWaitTicks;
    private boolean awaitingCrystal;
    private BlockPos anchorPlan;

    public void toggle(Minecraft mc) {
        enabled = !enabled;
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
            resetSequences();
            return;
        }
        if (!enabled) return;

        if (meleeCooldown > 0) meleeCooldown--;
        if (explosiveCooldown > 0) explosiveCooldown--;
        if (totemCooldown > 0) totemCooldown--;
        if (totemVerifyTicks > 0) totemVerifyTicks--;
        if (targetLockTicks > 0) targetLockTicks--;
        if (hudTicks > 0) hudTicks--;

        protectWithTotem(mc);
        Player target = selectTarget(mc);
        if (target == null) {
            resetCombatSequences();
            return;
        }

        aimAt(mc, target);
        updateHud(mc, target);

        // Defensive disengage: do not start an explosive sequence at critical health.
        if (mc.player.getHealth() + mc.player.getAbsorptionAmount() <= 7.0f) {
            resetSequences();
            return;
        }

        attackTarget(mc, target);
        if (explosiveCooldown == 0) {
            if (crystalAura(mc, target)) explosiveCooldown = 2;
            else if (anchorAura(mc, target)) explosiveCooldown = 3;
        }
    }

    private Player selectTarget(Minecraft mc) {
        // Keep the current opponent briefly to avoid target flicker when two
        // players cross paths. Drop the lock immediately if the target is invalid.
        if (lockedTargetId != null) {
            Player locked = mc.level.players().stream()
                .filter(p -> p.getUUID().equals(lockedTargetId))
                .findFirst().orElse(null);
            if (isValidTarget(mc, locked)) {
                if (targetLockTicks > 0) return locked;
            } else {
                lockedTargetId = null;
                targetLockTicks = 0;
            }
        }

        Player next = mc.level.players().stream()
            .filter(p -> isValidTarget(mc, p))
            .min(Comparator.comparingDouble(p -> mc.player.distanceToSqr(p)))
            .orElse(null);
        lockedTargetId = next == null ? null : next.getUUID();
        targetLockTicks = next == null ? 0 : 12;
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
        if (meleeCooldown > 0 || mc.player.distanceTo(target) > MELEE_RANGE) return;
        if (!mc.player.hasLineOfSight(target)) return;
        if (mc.player.getAttackStrengthScale(0.5f) < 0.92f) return;

        mc.gameMode.attack(mc.player, target);
        mc.player.swing(InteractionHand.MAIN_HAND);
        meleeCooldown = 1;
    }

    private void aimAt(Minecraft mc, Player target) {
        Vec3 delta = target.getBoundingBox().getCenter().subtract(mc.player.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0);
        float pitch = Mth.clamp((float) -Math.toDegrees(Math.atan2(delta.y, horizontal)), -88.0f, 88.0f);
        mc.player.setYRot(mc.player.getYRot()
            + Mth.clamp(Mth.wrapDegrees(yaw - mc.player.getYRot()), -10.0f, 10.0f));
        mc.player.setXRot(Mth.clamp(mc.player.getXRot()
            + Mth.clamp(pitch - mc.player.getXRot(), -8.0f, 8.0f), -88.0f, 88.0f));
    }

    private boolean crystalAura(Minecraft mc, Player target) {
        EndCrystal crystal = mc.level.getEntitiesOfClass(
                EndCrystal.class, mc.player.getBoundingBox().inflate(EXPLOSIVE_SCAN_RANGE),
                e -> e.isAlive() && target.distanceTo(e) <= CRYSTAL_TARGET_MAX
                    && mc.player.distanceTo(e) <= ENTITY_REACH)
            .stream()
            .min(Comparator.comparingDouble(e -> target.distanceToSqr(e)))
            .orElse(null);

        if (awaitingCrystal) {
            if (crystal != null && mc.player.hasLineOfSight(crystal)
                    && mc.player.distanceTo(crystal) <= ENTITY_REACH) {
                mc.gameMode.attack(mc.player, crystal);
                mc.player.swing(InteractionHand.MAIN_HAND);
                awaitingCrystal = false;
                crystalWaitTicks = 0;
                crystalComboRemaining--;
                return true;
            }
            if (crystalWaitTicks-- > 0) return true;
            awaitingCrystal = false;
            crystalComboRemaining = 0;
            return false;
        }

        if (crystal != null) {
            if (!mc.player.hasLineOfSight(crystal)
                    || mc.player.distanceTo(crystal) > ENTITY_REACH) return false;
            mc.gameMode.attack(mc.player, crystal);
            mc.player.swing(InteractionHand.MAIN_HAND);
            return true;
        }

        if (crystalComboRemaining == 0) crystalComboRemaining = 2;
        int crystalSlot = findHotbarItem(mc, Items.END_CRYSTAL);
        if (crystalSlot < 0) {
            crystalComboRemaining = 0;
            return false;
        }

        BlockPos base = findCrystalBase(mc, target);
        if (base == null) {
            crystalComboRemaining = 0;
            return false;
        }
        selectSlot(mc, crystalSlot);

        BlockHitResult hit = new BlockHitResult(
            Vec3.atCenterOf(base).add(0.0, 0.5, 0.0), Direction.UP, base, false);
        InteractionResult result = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        if (!result.consumesAction()) return false;

        mc.player.swing(InteractionHand.MAIN_HAND);
        awaitingCrystal = true;
        crystalWaitTicks = 8;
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

            Vec3 explosion = Vec3.atCenterOf(pos).add(0.0, 1.0, 0.0);
            double selfDistance = mc.player.position().distanceTo(explosion);
            double targetDistance = target.position().distanceTo(explosion);
            if (selfDistance < CRYSTAL_SELF_MIN || targetDistance > CRYSTAL_TARGET_MAX) continue;
            Vec3 hitPoint = Vec3.atCenterOf(pos).add(0.0, 1.0, 0.0);
            if (!withinBlockReach(mc, hitPoint)) continue;

            double score = targetDistance + selfDistance * 0.12;
            if (score < bestScore) {
                bestScore = score;
                best = pos;
            }
        }
        return best;
    }

    private boolean anchorAura(Minecraft mc, Player target) {
        // Respawn anchors are safe to use in the Nether; they explode in the Overworld and End.
        if (mc.level.dimension() == Level.NETHER) {
            anchorPlan = null;
            return false;
        }

        BlockPos anchor = findAnchor(mc, target);
        if (anchor == null) {
            int anchorSlot = findHotbarItem(mc, Items.RESPAWN_ANCHOR);
            if (anchorSlot < 0) return false;
            BlockPos placePos = findAnchorPlacement(mc, target);
            if (placePos == null) return false;
            selectSlot(mc, anchorSlot);
            Vec3 placePoint = Vec3.atCenterOf(placePos.below()).add(0.0, 0.5, 0.0);
            if (!withinBlockReach(mc, placePoint)) return false;
            BlockHitResult placeHit = new BlockHitResult(
                placePoint, Direction.UP, placePos.below(), false);
            InteractionResult placed = mc.gameMode.useItemOn(
                mc.player, InteractionHand.MAIN_HAND, placeHit);
            if (placed.consumesAction()) {
                anchorPlan = placePos;
                mc.player.swing(InteractionHand.MAIN_HAND);
                return true;
            }
            return false;
        }

        Vec3 blast = Vec3.atCenterOf(anchor);
        if (mc.player.position().distanceTo(blast) < CRYSTAL_SELF_MIN
                || target.position().distanceTo(blast) > CRYSTAL_TARGET_MAX
                || !withinBlockReach(mc, blast)) return false;

        int charge = mc.level.getBlockState(anchor).getValue(RespawnAnchorBlock.CHARGE);
        if (charge < 4) {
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
            return true;
        }
        return false;
    }

    private BlockPos findAnchor(Minecraft mc, Player target) {
        BlockPos center = target.blockPosition();
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos mutable : BlockPos.betweenClosed(
                center.offset(-3, -2, -3), center.offset(3, 2, 3))) {
            BlockPos pos = mutable.immutable();
            if (!mc.level.getBlockState(pos).is(Blocks.RESPAWN_ANCHOR)) continue;
            double distance = target.distanceToSqr(Vec3.atCenterOf(pos));
            if (distance < bestDistance) {
                bestDistance = distance;
                best = pos;
            }
        }
        return best;
    }

    private BlockPos findAnchorPlacement(Minecraft mc, Player target) {
        BlockPos center = target.blockPosition();
        for (BlockPos mutable : BlockPos.betweenClosed(
                center.offset(-2, -1, -2), center.offset(2, 1, 2))) {
            BlockPos pos = mutable.immutable();
            if (!mc.level.getBlockState(pos).isAir()) continue;
            if (!mc.level.getBlockState(pos.below()).isSolid()) continue;
            Vec3 blast = Vec3.atCenterOf(pos);
            if (mc.player.position().distanceTo(blast) < CRYSTAL_SELF_MIN
                    || target.position().distanceTo(blast) > CRYSTAL_TARGET_MAX
                    || !withinBlockReach(mc, Vec3.atCenterOf(pos.below()).add(0.0, 0.5, 0.0))) continue;
            return pos;
        }
        return null;
    }

    private boolean withinBlockReach(Minecraft mc, Vec3 hitPoint) {
        return mc.player.getEyePosition().distanceTo(hitPoint) <= BLOCK_REACH;
    }

    private int findHotbarItem(Minecraft mc, net.minecraft.world.item.Item item) {
        for (int slot = 0; slot < 9; slot++) {
            if (mc.player.getInventory().getItem(slot).is(item)) return slot;
        }
        return -1;
    }

    private int findNonExplosiveHotbarSlot(Minecraft mc) {
        for (int slot = 0; slot < 9; slot++) {
            if (!mc.player.getInventory().getItem(slot).isEmpty()
                    && !mc.player.getInventory().getItem(slot).is(Items.RESPAWN_ANCHOR)
                    && !mc.player.getInventory().getItem(slot).is(Items.GLOWSTONE)) return slot;
        }
        return -1;
    }

    private void selectSlot(Minecraft mc, int slot) {
        mc.player.getInventory().setSelectedSlot(slot);
    }

    /**
     * Reserve-totem controller. Uses one player-inventory SWAP action, verifies
     * the resulting offhand state, and backs off instead of flooding clicks.
     */
    private void protectWithTotem(Minecraft mc) {
        if (mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
            totemSwapPending = false;
            totemRetryCount = 0;
            return;
        }
        // Never send player-menu slot clicks while another container is open.
        if (mc.screen != null || !(mc.player.containerMenu instanceof InventoryMenu)) return;

        if (totemSwapPending) {
            if (totemVerifyTicks > 0) return;
            totemSwapPending = false;
            if (mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
                totemRetryCount = 0;
                return;
            }
            if (totemRetryCount >= 3) {
                totemCooldown = 30;
                totemRetryCount = 0;
                return;
            }
        }
        if (totemCooldown > 0) return;

        int invSlot = findInventoryTotem(mc);
        if (invSlot < 0) return;
        int menuSlot = invSlot < 9 ? 36 + invSlot : invSlot;
        mc.gameMode.handleInventoryMouseClick(
            mc.player.containerMenu.containerId, menuSlot, 40, ClickType.SWAP, mc.player);

        totemSwapPending = true;
        totemVerifyTicks = 5;
        totemCooldown = 8;
        totemRetryCount++;
    }

    private int findInventoryTotem(Minecraft mc) {
        // Prefer hotbar reserve stacks, then main inventory.
        for (int slot = 0; slot < 9; slot++) {
            if (mc.player.getInventory().getItem(slot).is(Items.TOTEM_OF_UNDYING)) return slot;
        }
        for (int slot = 9; slot < 36; slot++) {
            if (mc.player.getInventory().getItem(slot).is(Items.TOTEM_OF_UNDYING)) return slot;
        }
        return -1;
    }

    private void resetCombatSequences() {
        crystalComboRemaining = 0;
        awaitingCrystal = false;
        crystalWaitTicks = 0;
        anchorPlan = null;
        lockedTargetId = null;
        targetLockTicks = 0;
    }

    private void resetSequences() {
        resetCombatSequences();
        totemSwapPending = false;
        totemVerifyTicks = 0;
        totemRetryCount = 0;
    }
}
