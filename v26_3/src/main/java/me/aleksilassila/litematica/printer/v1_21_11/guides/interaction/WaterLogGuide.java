package me.aleksilassila.litematica.printer.v1_21_11.guides.interaction;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.world.SchematicWorldHandler;
import me.aleksilassila.litematica.printer.v1_21_11.LitematicaMixinMod;
import me.aleksilassila.litematica.printer.v1_21_11.MovementHandler;
import me.aleksilassila.litematica.printer.v1_21_11.Printer;
import me.aleksilassila.litematica.printer.v1_21_11.SchematicBlockState;
import me.aleksilassila.litematica.printer.v1_21_11.actions.Action;
import me.aleksilassila.litematica.printer.v1_21_11.config.PrinterConfig;
import me.aleksilassila.litematica.printer.v1_21_11.guides.Guide;
import me.aleksilassila.litematica.printer.v1_21_11.mixin.MixinAccessorClientPlayerEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class WaterLogGuide extends Guide {
    public WaterLogGuide(SchematicBlockState state) {
        super(state);
    }

    @Override
    protected @NotNull List<ItemStack> getRequiredItems() {
        return List.of(new ItemStack(Items.WATER_BUCKET));
    }

    private boolean canWaterlog(Minecraft client, LocalPlayer player) {
        if (!PrinterConfig.WATERLOGGING.getBooleanValue() || !targetState.getOptionalValue(BlockStateProperties.WATERLOGGED).orElse(false)
                || client.level == null || client.level != state.world || SchematicWorldHandler.getSchematicWorld() != state.schematic
                || state.schematic.getBlockState(state.blockPos) != targetState
                || !DataManager.getRenderLayerRange().isPositionWithinRange(state.blockPos)
                || Printer.hasPendingPlacement(state.blockPos)) return false;
        BlockState actual = client.level.getBlockState(state.blockPos);
        if (!actual.is(targetState.getBlock()) || actual.getValue(BlockStateProperties.WATERLOGGED)
                || !(actual.getBlock() instanceof SimpleWaterloggedBlock block)) return false;
        // Vanilla falls back to placing a source next to the hit if sneaking or unable to fill it.
        return !player.isPassenger() && !player.isShiftKeyDown() && !player.getLastSentInput().shift()
                && !client.options.keyShift.isDown()
                && block.canPlaceLiquid(player, client.level, state.blockPos, actual, Fluids.WATER)
                && !client.level.environmentAttributes().getValue(
                        EnvironmentAttributes.WATER_EVAPORATES, state.blockPos);
    }

    @Override
    public boolean canExecute(LocalPlayer player) {
        return canWaterlog(Minecraft.getInstance(), player) && playerHasRightItem(player)
                && (!player.getMainHandItem().is(Items.WATER_BUCKET) || findAim(player) != null);
    }

    @Override
    public @NotNull List<Action> execute(LocalPlayer player) {
        return canWaterlog(Minecraft.getInstance(), player) ? List.of(new UseWaterBucket()) : List.of();
    }

    private record Aim(float yaw, float pitch) {}

    @Nullable
    private Aim findAim(LocalPlayer player) {
        Vec3 eye = player.getEyePosition();
        double reach = player.blockInteractionRange();
        double limit = Math.min(reach, LitematicaMixinMod.PRINTING_RANGE.getDoubleValue());
        BlockState actual = state.world.getBlockState(state.blockPos);
        for (AABB local : actual.getShape(state.world, state.blockPos, CollisionContext.of(player)).toAabbs()) {
            AABB box = local.move(state.blockPos);
            // Try the middle first, then points inside the corners for partly obstructed shapes.
            Aim center = aimAt(player, eye, box.getCenter(), reach, limit);
            if (center != null) return center;
            for (int corner = 0; corner < 8; corner++) {
                Vec3 point = new Vec3(box.minX + box.getXsize() * ((corner & 1) == 0 ? 0.02 : 0.98),
                        box.minY + box.getYsize() * ((corner & 2) == 0 ? 0.02 : 0.98),
                        box.minZ + box.getZsize() * ((corner & 4) == 0 ? 0.02 : 0.98));
                Aim aim = aimAt(player, eye, point, reach, limit);
                if (aim != null) return aim;
            }
        }
        return null;
    }

    @Nullable
    private Aim aimAt(LocalPlayer player, Vec3 eye, Vec3 point, double reach, double limit) {
        Vec3 delta = point.subtract(eye);
        float yaw = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        float pitch = (float) Math.toDegrees(Math.atan2(-delta.y, delta.horizontalDistance()));
        // Match Item.raycast exactly, including the float angles serialized by PlayerInteractItemC2SPacket.
        Vec3 end = eye.add(player.calculateViewVector(pitch, yaw).scale(reach));
        BlockHitResult hit = state.world.clip(new ClipContext(eye, end,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(state.blockPos)
                && hit.getLocation().distanceToSqr(eye) <= limit * limit ? new Aim(yaw, pitch) : null;
    }

    private final class UseWaterBucket extends Action {
        @Override
        public boolean send(Minecraft client, LocalPlayer player) {
            if (client.player != player || client.gameMode == null || !canWaterlog(client, player)) return false;
            ItemStack bucket = getRequiredItem(player).stream().findFirst().orElse(ItemStack.EMPTY);
            if (bucket.isEmpty() || !Printer.inventoryManager.select(bucket)
                    || !player.getMainHandItem().is(Items.WATER_BUCKET) || !canWaterlog(client, player)) return false;
            // Scaffolding, for example, changes its outline when the previously held item is put away.
            Aim aim = findAim(player);
            if (aim == null || !Printer.tryAcquirePlacementPacket()) return false;

            float yaw = player.getYRot();
            float pitch = player.getXRot();
            InteractionResult result;
            try {
                if (PrinterConfig.PRINTER_GRIM_ROTATION.getBooleanValue()) {
                    MovementHandler.grimRotate(player, aim.yaw, aim.pitch);
                }
                player.setYRot(aim.yaw);
                player.setXRot(aim.pitch);
                result = client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
                // The server applies the item packet's angles. Let vanilla restore them on its next move.
                MixinAccessorClientPlayerEntity sent = (MixinAccessorClientPlayerEntity) player;
                sent.setLastYaw(aim.yaw);
                sent.setLastPitch(aim.pitch);
            } finally {
                player.setYRot(yaw);
                player.setXRot(pitch);
            }
            if (!result.consumesAction()) return false;
            // The normal item-use path owns the sequence and inventory prediction. Wait for the block update.
            Printer.trackPlacement(state.blockPos, targetState, bucket, -1);
            Printer.addTimeout(state.blockPos);
            player.swing(InteractionHand.MAIN_HAND, player.getItemInHand(InteractionHand.MAIN_HAND).getInteractAnimation(), true);
            return true;
        }
    }
}
