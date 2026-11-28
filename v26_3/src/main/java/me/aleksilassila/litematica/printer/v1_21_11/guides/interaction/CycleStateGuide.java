package me.aleksilassila.litematica.printer.v1_21_11.guides.interaction;

import me.aleksilassila.litematica.printer.v1_21_11.SchematicBlockState;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.world.SchematicWorldHandler;
import me.aleksilassila.litematica.printer.v1_21_11.LitematicaMixinMod;
import me.aleksilassila.litematica.printer.v1_21_11.Printer;
import me.aleksilassila.litematica.printer.v1_21_11.actions.Action;
import me.aleksilassila.litematica.printer.v1_21_11.config.PrinterConfig;
import me.aleksilassila.litematica.printer.v1_21_11.mixin.MixinAccessorClientPlayerEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.List;

public class CycleStateGuide extends InteractionGuide {
    public CycleStateGuide(SchematicBlockState state) {
        super(state);
    }

    @Override
    public boolean canExecute(LocalPlayer player) {
        // Respect the user's sneak key and offhand. Sneaking may suppress a
        // normal block interaction when the offhand holds an item.
        return !player.isShiftKeyDown() && playerHasRightItem(player)
                && needsInteraction(currentState, targetState)
                && !hasPendingInteraction(currentState, state.blockPos)
                && canInteractWithoutChangingFacing(currentState, player.getYRot(),
                        ((MixinAccessorClientPlayerEntity) player).getLastYaw());
    }

    @Override
    public @NotNull List<Action> execute(LocalPlayer player) {
        if (!(targetState.getBlock() instanceof DaylightDetectorBlock)) return super.execute(player);
        // Vanilla toggles this block only on the server. Await that update even
        // while stationary so delayed replies cannot produce a second toggle.
        return List.of(new Action() {
            @Override
            public boolean send(Minecraft client, LocalPlayer currentPlayer) {
                return client.level == state.world && client.gameMode != null
                        && SchematicWorldHandler.getSchematicWorld() == state.schematic
                        && state.schematic.getBlockState(state.blockPos) == targetState
                        && DataManager.getRenderLayerRange().isPositionWithinRange(state.blockPos)
                        && !Printer.hasPendingPlacement(state.blockPos) && tune(client, currentPlayer, state);
            }
        });
    }

    public static Property<?> tuningProperty(BlockState state) {
        if (state.getBlock() instanceof RepeaterBlock) return RepeaterBlock.DELAY;
        if (state.getBlock() instanceof ComparatorBlock) return ComparatorBlock.MODE;
        if (state.getBlock() instanceof NoteBlock) return NoteBlock.NOTE;
        if (state.getBlock() instanceof DaylightDetectorBlock) return DaylightDetectorBlock.INVERTED;
        if (state.getBlock() instanceof LeverBlock) return LeverBlock.POWERED;
        if (state.is(Blocks.IRON_DOOR) || state.is(Blocks.IRON_TRAPDOOR)) return null;
        if (state.getBlock() instanceof DoorBlock) return DoorBlock.OPEN;
        if (state.getBlock() instanceof TrapDoorBlock) return TrapDoorBlock.OPEN;
        if (state.getBlock() instanceof FenceGateBlock) return FenceGateBlock.OPEN;
        return null;
    }

    private static BlockPos otherDoorHalf(BlockState state, BlockPos pos) {
        return state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
    }

    private static boolean hasPendingInteraction(BlockState actual, BlockPos pos) {
        return Printer.hasPendingPlacement(pos) || (actual.getBlock() instanceof DoorBlock
                && Printer.hasPendingPlacement(otherDoorHalf(actual, pos)));
    }

    /** Send one dial/toggle step and wait for the corresponding server state. */
    public static boolean tune(Minecraft client, LocalPlayer player, SchematicBlockState state) {
        BlockPos pos = state.blockPos;
        BlockState actual = state.world.getBlockState(pos);
        Property<?> property = tuningProperty(actual);
        if (property == null || !needsInteraction(actual, state.targetState) || player.isShiftKeyDown()
                || player.getLastSentInput().shift() || client.options.keyShift.isDown()
                || !client.level.getWorldBorder().isWithinBounds(pos) || hasPendingInteraction(actual, pos)
                || !canInteractWithoutChangingFacing(actual, player.getYRot(),
                        ((MixinAccessorClientPlayerEntity) player).getLastYaw())) return false;
        BlockPos otherPos = actual.getBlock() instanceof DoorBlock ? otherDoorHalf(actual, pos) : null;
        BlockState otherState = otherPos == null ? null : state.world.getBlockState(otherPos);
        if (otherState != null && (!otherState.is(actual.getBlock())
                || otherState.getValue(DoorBlock.HALF) == actual.getValue(DoorBlock.HALF))) return false;
        Vec3 eye = player.getEyePosition();
        Vec3 center = actual.getShape(client.level, pos).bounds().getCenter().add(Vec3.atLowerCornerOf(pos));
        double reach = Math.min(player.blockInteractionRange(), LitematicaMixinMod.PRINTING_RANGE.getDoubleValue());
        BlockHitResult hit = new BlockHitResult(center, Direction.UP, pos, false);
        if (PrinterConfig.RAYCAST.getBooleanValue()) {
            hit = client.level.clip(new ClipContext(eye, center, ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE, player));
            if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos)) return false;
        }
        if (eye.distanceToSqr(hit.getLocation()) > reach * reach || !Printer.inventoryManager.select(ItemStack.EMPTY)
                || !player.getMainHandItem().isEmpty() || !Printer.tryAcquirePlacementPacket()) return false;
        // Do not locally predict a dial step: a neighbor update already in
        // flight must not cause the next scan to send that step twice.
        BlockHitResult checkedHit = hit;
        BlockState expected = actual.cycle(property);
        client.gameMode.startPrediction(client.level, sequence -> {
            Printer.trackPlacement(pos, expected, ItemStack.EMPTY, sequence);
            // A single door use changes both halves. Reserve both until their
            // updates arrive, including when the player stops moving meanwhile.
            if (otherState != null) {
                Printer.trackPlacement(otherPos, otherState.setValue(DoorBlock.OPEN, expected.getValue(DoorBlock.OPEN)),
                        ItemStack.EMPTY, sequence);
            }
            return new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND, checkedHit, sequence);
        });
        Printer.addTimeout(pos);
        if (otherPos != null) Printer.addTimeout(otherPos);
        player.swing(InteractionHand.MAIN_HAND, player.getItemInHand(InteractionHand.MAIN_HAND).getInteractAnimation(), true);
        return true;
    }

    @Override
    protected boolean requiresShiftRelease() {
        // canExecute already requires non-sneaking. Do not rewrite or resend
        // the user's movement input for an empty-hand state interaction.
        return false;
    }

    public static boolean canInteractWithoutChangingFacing(BlockState current, float cameraYaw, float serverYaw) {
        if (!(current.getBlock() instanceof FenceGateBlock) || current.getValue(FenceGateBlock.OPEN)) return true;
        // Vanilla opening flips a gate when facing it from its opposite yaw.
        // Both client prediction and server interaction must preserve FACING;
        // defer this legacy action until they do rather than turning the view.
        Direction opposite = current.getValue(FenceGateBlock.FACING).getOpposite();
        return Float.isFinite(cameraYaw) && Float.isFinite(serverYaw)
                && Direction.fromYRot(cameraYaw) != opposite
                && Direction.fromYRot(serverYaw) != opposite;
    }

    public static boolean needsInteraction(BlockState current, BlockState target) {
        if (current.getBlock() != target.getBlock()) return false;
        Block block = current.getBlock();
        if (block instanceof LeverBlock) return current.getValue(LeverBlock.POWERED) != target.getValue(LeverBlock.POWERED);
        if (block instanceof RepeaterBlock) return !current.getValue(RepeaterBlock.DELAY).equals(target.getValue(RepeaterBlock.DELAY));
        if (block instanceof ComparatorBlock) return current.getValue(ComparatorBlock.MODE) != target.getValue(ComparatorBlock.MODE);
        if (block instanceof NoteBlock) return !current.getValue(NoteBlock.NOTE).equals(target.getValue(NoteBlock.NOTE));
        if (block instanceof DaylightDetectorBlock) return current.getValue(DaylightDetectorBlock.INVERTED) != target.getValue(DaylightDetectorBlock.INVERTED);
        if (block == Blocks.IRON_DOOR || block == Blocks.IRON_TRAPDOOR) return false;
        if (block instanceof DoorBlock) return current.getValue(DoorBlock.OPEN) != target.getValue(DoorBlock.OPEN);
        if (block instanceof TrapDoorBlock) return current.getValue(TrapDoorBlock.OPEN) != target.getValue(TrapDoorBlock.OPEN);
        if (block instanceof FenceGateBlock) return current.getValue(FenceGateBlock.OPEN) != target.getValue(FenceGateBlock.OPEN);
        // Orientation, hinge, attachment and redstone-derived state cannot be
        // repaired by repeatedly right-clicking an otherwise correct block.
        return false;
    }

    @Override
    protected @NotNull List<ItemStack> getRequiredItems() {
        return Collections.singletonList(ItemStack.EMPTY);
    }
}
