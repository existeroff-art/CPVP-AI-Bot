package gg.cpvpbot.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

/** Local CPvP practice controller using ordinary vanilla client interactions. */
public final class CombatBrain {
    private boolean enabled;
    private boolean autoCrystal = true, anchorAura, autoTotem = true, aimAssist = true, movementAssist;
    private int actionCooldown, totemCooldown;

    public void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) { reset(); return; }
        if (actionCooldown > 0) actionCooldown--;
        if (totemCooldown > 0) totemCooldown--;
        if (!enabled) { releaseMovement(mc); return; }

        Player target = selectTarget(mc);
        if (autoTotem) protectWithTotem(mc);
        if (target == null) { releaseMovement(mc); return; }
        if (aimAssist) aimAt(mc, target);
        if (movementAssist) movement(mc, target);
        if (actionCooldown == 0) {
            if (autoCrystal && crystalAction(mc, target)) actionCooldown = 4;
            else if (anchorAura && anchorAction(mc, target)) actionCooldown = 5;
        }
    }

    public void toggle() { enabled = !enabled; }
    public boolean isEnabled() { return enabled; }
    public void toggleCrystal() { autoCrystal = !autoCrystal; }
    public void toggleAnchor() { anchorAura = !anchorAura; }
    public void toggleTotem() { autoTotem = !autoTotem; }
    public void toggleAim() { aimAssist = !aimAssist; }
    public void toggleMovement() { movementAssist = !movementAssist; }

    private Player selectTarget(Minecraft mc) {
        return mc.level.players().stream()
            .filter(p -> p != mc.player && !p.isSpectator() && p.isAlive())
            .filter(p -> mc.player.distanceToSqr(p) <= 18.0 * 18.0)
            .min(Comparator.comparingDouble(p -> mc.player.distanceToSqr(p))).orElse(null);
    }

    private void aimAt(Minecraft mc, Player enemy) {
        Vec3 delta = enemy.getBoundingBox().getCenter().subtract(mc.player.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        mc.player.setYRot((float)(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0));
        mc.player.setXRot(Math.max(-89.0f, Math.min(89.0f,
            (float)-Math.toDegrees(Math.atan2(delta.y, horizontal)))));
    }

    private boolean crystalAction(Minecraft mc, Player enemy) {
        List<EndCrystal> crystals = mc.level.getEntitiesOfClass(EndCrystal.class,
            mc.player.getBoundingBox().inflate(5.0), c -> c.isAlive() && mc.player.distanceToSqr(c) <= 25.0);
        EndCrystal crystal = crystals.stream().min(Comparator.comparingDouble((EndCrystal e) -> mc.player.distanceToSqr(e))).orElse(null);
        if (crystal != null && mc.player.hasLineOfSight(crystal)) {
            mc.gameMode.attack(mc.player, crystal);
            mc.player.swing(InteractionHand.MAIN_HAND);
            return true;
        }
        if (!mc.player.getMainHandItem().is(Items.END_CRYSTAL)) return false;
        BlockPos base = findCrystalBase(mc, enemy);
        if (base == null) return false;
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(base).add(0, 0.5, 0),
            Direction.UP, base, false);
        InteractionResult result = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        if (result.consumesAction()) {
            mc.player.swing(InteractionHand.MAIN_HAND);
            return true;
        }
        return false;
    }

    private BlockPos findCrystalBase(Minecraft mc, Player enemy) {
        BlockPos center = enemy.blockPosition(), best = null;
        double bestScore = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-3, -2, -3), center.offset(3, 2, 3))) {
            if (!(mc.level.getBlockState(pos).is(Blocks.OBSIDIAN) || mc.level.getBlockState(pos).is(Blocks.BEDROCK))) continue;
            if (!mc.level.getBlockState(pos.above()).isAir() || !mc.level.getBlockState(pos.above(2)).isAir()) continue;
            double self = mc.player.distanceToSqr(Vec3.atCenterOf(pos));
            double foe = enemy.distanceToSqr(Vec3.atCenterOf(pos));
            if (self > 25.0 || foe > 30.25) continue;
            double score = foe + self * 0.35;
            if (score < bestScore) { bestScore = score; best = pos.immutable(); }
        }
        return best;
    }

    private boolean anchorAction(Minecraft mc, Player enemy) {
        if (mc.level.dimension() == net.minecraft.world.level.Level.OVERWORLD) return false;
        BlockPos feet = enemy.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-2, -1, -2), feet.offset(2, 1, 2))) {
            if (!mc.level.getBlockState(pos).is(Blocks.RESPAWN_ANCHOR)
                || mc.player.distanceToSqr(Vec3.atCenterOf(pos)) > 20.25) continue;
            if (!mc.player.hasLineOfSight(enemy)) continue;
            if (mc.level.getBlockState(pos).getValue(net.minecraft.world.level.block.RespawnAnchorBlock.CHARGE) <= 0) {
                if (!mc.player.getMainHandItem().is(Items.GLOWSTONE)) continue;
            }
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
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
        for (int slot = 0; slot < 36; slot++) {
            if (!mc.player.getInventory().getItem(slot).is(Items.TOTEM_OF_UNDYING)) continue;
            if (slot < 9) {
                mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, 45, slot, ClickType.SWAP, mc.player);
            } else {
                // Inventory main slots map directly to menu slots 9..35.
                mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, 45, 0, ClickType.SWAP, mc.player);
                mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, slot, 0, ClickType.PICKUP, mc.player);
                mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, 45, 0, ClickType.PICKUP, mc.player);
            }
            totemCooldown = 12;
            return;
        }
    }

    private void movement(Minecraft mc, Player enemy) {
        double distance = mc.player.distanceTo(enemy);
        mc.options.keySprint.setDown(distance > 4.0 && mc.player.getFoodData().getFoodLevel() > 6);
        mc.options.keyLeft.setDown(distance < 3.0);
        mc.options.keyRight.setDown(distance >= 3.0 && distance < 5.0);
    }

    private void releaseMovement(Minecraft mc) {
        mc.options.keySprint.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
    }

    public void reset() { enabled = false; }
}
