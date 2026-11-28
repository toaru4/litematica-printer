package me.aleksilassila.litematica.printer.v1_21_11;

import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public class PortPlacementChecks {
    public static void run() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            var sign = Blocks.OAK_WALL_SIGN.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, direction);
            if (NativeAttachment.preferredFace(sign) != direction) {
                throw new AssertionError("Wall sign mounting face: " + direction);
            }
        }
        if (!PlacementStages.initialTarget(Blocks.FARMLAND.defaultBlockState()).is(Blocks.DIRT)
                || !PlacementStages.initialTarget(Blocks.WATER_CAULDRON.defaultBlockState()).is(Blocks.CAULDRON)) {
            throw new AssertionError("Initial placement stage");
        }
    }
}
