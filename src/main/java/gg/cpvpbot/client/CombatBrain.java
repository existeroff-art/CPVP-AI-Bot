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
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

/**
 * Client-side CPvP practice controller. Uses normal client interactions and
 * deliberately refuses explosive actions when the local player is too close.
 */
public final class CombatBrain {
    private boolean enabled;
    private int actionCooldown;
    private int totemCooldown;

    private static final double TARGET_RANGE_SQ = 18.0 * 18.0;
    private static final double EXPLOSION_SAFE_DISTANCE = 6.5;
    private static final double TARGET_EXPLOSION_DISTANCE = 5.5;

    public void toggle(Minecraft mc) {
        enabled = !enabled;
        if (!enabled) releaseMovement(mc);
        if (mc.player != null) {
            mc.player.displayClientMessage(
                net.minecraft.network.chat.Component.literal("CPVP AI: " + (enabled ? "ON" : "OFF")), true);
        }
    }

    public boolean isEnabled() { return enabled; }

    public void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) {
            enabled = false;
            return;
        }

        if (actionCooldown > 0) actionCooldown--;
        if (totemCooldown > 0) totemCooldown--;

        if (!enabled) {
            releaseMovement(mc);
            return;
        }

        // Survival is processed before any offensive action on every tick.
        protectWithTotem(mc);

        Player target = selectTarget(mc);
        if (target == null) {
            releaseMovement(mc);
            return;
        }

        boolean emergency = mc.player.getHealth() <= 8.0f;
        if (emergency) {
            retreat(mc);
            return;
        }

        aimAt(mc, target);
        moveForSpacing(mc, target);

        if (actionCooldown == 0) {
            if (crystalAction(mc, target)) actionCooldown = 4;
            else if (anchorAction(mc, target)) actionCooldown = 5;
        }
    }

    private Player selectTarget(Minecraft mc) {
        return mc.level.players().stream()
            .filter(p -> p != mc.player && !p.isSpectator() && p.isAlive())
            .filter(p -> mc.player.distanceToSqr(p) <= TARGET_RANGE_SQ)
            .min(Comparator.comparingDouble(p -> mc.player.distanceToSqr(p)))
            .orElse(null);
    }

    private void aimAt(Minecraft mc, Player enemy) {
        Vec3 delta = enemy.getBoundingBox().getCenter().subtract(mc.player.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float desiredYaw = (float)(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0);
        float desiredPitch = Mth.clamp(
            (float)-Math.toDegrees(Math.atan2(delta.y, horizontal)), -89.0f, 89.0f);

        // Bounded turn per tick avoids the previous instant full-angle snap.
        float yawStep = Mth.clamp(Mth.wrapDegrees(desiredYaw - mc.player.getYRot()), -12.0f, 12.0f);
        float pitchStep = Mth.clamp(desiredPitch - mc.player.getXRot(), -9.0f, 9.0f);
        mc.player.setYRot(mc.player.getYRot() + yawStep);
        mc.player.setXRot(Mth.clamp(mc.player.getXRot() + pitchStep, -89.0f, 89.0f));
    }

    private boolean crystalAction(Minecraft mc, Player enemy) {
        EndCrystal crystal = mc.level.getEntitiesOfClass(EndCrystal.class,
                mc.player.getBoundingBox().inflate(6.0),
                c -> c.isAlive() && mc.player.distanceToSqr(c) <= 36.0)
            .stream()
            .min(Comparator.comparingDouble(c -> mc.player.distanceToSqr(c)))
            .orElse(null);

        if (crystal != null) {
            double selfDistance = mc.player.distanceTo(crystal);
            double targetDistance = enemy.distanceTo(crystal);
            if (selfDistance < EXPLOSION_SAFE_DISTANCE
                    || targetDistance > TARGET_EXPLOSION_DISTANCE
                    || !mc.player.hasLineOfSight(crystal)) return false;

            mc.gameMode.attack(mc.player, crystal);
            mc.player.swing(InteractionHand.MAIN_HAND);
            return true;
        }

        if (!mc.player.getMainHandItem().is(Items.END_CRYSTAL)) return false;
        BlockPos base = findSafeCrystalBase(mc, enemy);
        if (base == null) return false;

        BlockHitResult hit = new BlockHitResult(
            Vec3.atCenterOf(base).add(0, 0.5, 0), Direction.UP, base, false);
        InteractionResult result = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        if (result.consumesAction()) {
            mc.player.swing(InteractionHand.MAIN_HAND);
            return true;
        }
        return false;
    }

    private BlockPos findSafeCrystalBase(Minecraft mc, Player enemy) {
        BlockPos center = enemy.blockPosition();
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;

        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-3, -2, -3), center.offset(3, 2, 3))) {
            if (!(mc.level.getBlockState(pos).is(Blocks.OBSIDIAN)
                    || mc.level.getBlockState(pos).is(Blocks.BEDROCK))) continue;
            if (!mc.level.getBlockState(pos.above()).isAir()
                    || !mc.level.getBlockState(pos.above(2)).isAir()) continue;

            Vec3 explosion = Vec3.atCenterOf(pos).add(0, 1.0, 0);
            double selfDistance = mc.player.position().distanceTo(explosion);
            double targetDistance = enemy.position().distanceTo(explosion);
            if (selfDistance < EXPLOSION_SAFE_DISTANCE
                    || targetDistance > TARGET_EXPLOSION_DISTANCE) continue;

            double score = targetDistance + selfDistance * 0.15;
            if (score < bestScore) {
                bestScore = score;
                best = pos.immutable();
            }
        }
        return best;
    }

    private boolean anchorAction(Minecraft mc, Player enemy) {
        if (mc.level.dimension() == Level.OVERWORLD) return false;

        BlockPos center = enemy.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-3, -2, -3), center.offset(3, 2, 3))) {
            if (!mc.level.getBlockState(pos).is(Blocks.RESPAWN_ANCHOR)) continue;
            if (mc.level.getBlockState(pos).getValue(RespawnAnchorBlock.CHARGE) <= 0) continue;
            if (mc.player.getMainHandItem().is(Items.GLOWSTONE)) continue;

            Vec3 explosion = Vec3.atCenterOf(pos);
            if (mc.player.position().distanceTo(explosion) < EXPLOSION_SAFE_DISTANCE) continue;
            if (enemy.position().distanceTo(explosion) > TARGET_EXPLOSION_DISTANCE) continue;

            BlockHitResult hit = new BlockHitResult(explosion, Direction.UP, pos, false);
            InteractionResult result = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
            if (result.consumesAction()) {
                mc.player.swing(InteractionHand.MAIN_HAND);
                return true;
            }
        }
        return false;
    }

    private void protectWithTotem(Minecraft mc) {
        if (totemCooldown > 0 || mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) return;

        for (int inventorySlot = 0; inventorySlot < 36; inventorySlot++) {
            if (!mc.player.getInventory().getItem(inventorySlot).is(Items.TOTEM_OF_UNDYING)) continue;

            if (inventorySlot < 9) {
                // Offhand menu slot 45 swapped with hotbar button 0..8.
                mc.gameMode.handleInventoryMouseClick(
                    mc.player.containerMenu.containerId, 45, inventorySlot, ClickType.SWAP, mc.player);
            } else {
                // Main inventory menu slots 9..35: exchange cursor stack with offhand.
                mc.gameMode.handleInventoryMouseClick(
                    mc.player.containerMenu.containerId, inventorySlot, 0, ClickType.PICKUP, mc.player);
                mc.gameMode.handleInventoryMouseClick(
                    mc.player.containerMenu.containerId, 45, 0, ClickType.PICKUP, mc.player);
                mc.gameMode.handleInventoryMouseClick(
                    mc.player.containerMenu.containerId, inventorySlot, 0, ClickType.PICKUP, mc.player);
            }
            totemCooldown = 15;
            return;
        }
    }

    private void moveForSpacing(Minecraft mc, Player enemy) {
        double distance = mc.player.distanceTo(enemy);
        mc.options.keySprint.setDown(distance > 4.0 && mc.player.getFoodData().getFoodLevel() > 6);
        mc.options.keyLeft.setDown(distance < 2.8);
        mc.options.keyRight.setDown(distance >= 2.8 && distance < 4.2);
        mc.options.keyDown.setDown(false);
    }

    private void retreat(Minecraft mc) {
        mc.options.keySprint.setDown(mc.player.getFoodData().getFoodLevel() > 6);
        mc.options.keyDown.setDown(true);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
    }

    private void releaseMovement(Minecraft mc) {
        mc.options.keySprint.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keyDown.setDown(false);
    }
}
