package me.aleksilassila.litematica.printer.v1_21_11.guides.interaction;

import me.aleksilassila.litematica.printer.v1_21_11.LitematicaMixinMod;
import me.aleksilassila.litematica.printer.v1_21_11.Printer;
import me.aleksilassila.litematica.printer.v1_21_11.SchematicBlockState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Map;

public class LogStrippingGuide extends InteractionGuide {
    private static final Map<Block, Block> STRIPPED_BLOCKS = strippedBlocks();

    private static Map<Block, Block> strippedBlocks() {
        var blocks = BuiltInRegistries.BLOCK;
        var pairs = new java.util.HashMap<Block, Block>();
        for (Block block : blocks) {
            var id = blocks.getKey(block);
            blocks.getOptional(id.withPrefix("stripped_")).ifPresent(stripped -> pairs.put(block, stripped));
        }
        return Map.copyOf(pairs);
    }

    public LogStrippingGuide(SchematicBlockState state) {
        super(state);
    }

    /** Prefer the finished block. When it is missing, place the matching unstripped block on its final axis. */
    public static BlockState placementTarget(LocalPlayer player, BlockState desired) {
        if (!LitematicaMixinMod.STRIP_LOGS.getBooleanValue() || !desired.hasProperty(BlockStateProperties.AXIS)
                || !STRIPPED_BLOCKS.containsValue(desired.getBlock())
                || Printer.inventoryManager.hasMaterial(new ItemStack(desired.getBlock()))
                || availableAxe(player).isEmpty()) return desired;
        for (var entry : STRIPPED_BLOCKS.entrySet()) {
            if (entry.getValue() == desired.getBlock() && Printer.inventoryManager.hasMaterial(new ItemStack(entry.getKey()))) {
                return entry.getKey().withPropertiesOf(desired);
            }
        }
        return desired;
    }

    private static ItemStack availableAxe(LocalPlayer player) {
        // Vanilla gives a blocking offhand priority over a main-hand axe unless the player sneaks.
        if (player.getOffhandItem().has(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS) && !player.isSecondaryUseActive()) return ItemStack.EMPTY;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(ItemTags.AXES) && Printer.inventoryManager.hasMaterial(stack)) return stack;
        }
        return player.getAbilities().instabuild ? Items.DIAMOND_AXE.getDefaultInstance() : ItemStack.EMPTY;
    }

    @Override
    public boolean canExecute(LocalPlayer player) {
        return LitematicaMixinMod.STRIP_LOGS.getBooleanValue()
                && STRIPPED_BLOCKS.get(currentState.getBlock()) == targetState.getBlock()
                && statesEqual(targetState.getBlock().withPropertiesOf(currentState), targetState)
                && playerHasRightItem(player);
    }

    @Override
    protected boolean requiresShiftRelease() {
        return false;
    }

    @Override
    protected @NotNull List<ItemStack> getRequiredItems() {
        ItemStack axe = availableAxe(Minecraft.getInstance().player);
        return axe.isEmpty() ? List.of() : List.of(axe);
    }
}
