package gulliverblocks.item;

import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.hands.Wand;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * The Lattice Wand (DESIGN.md 9.4): right click shrinks a placed block by
 * one lattice step as an object, into the clicked corner, keeping its
 * block entity's contents; sneak + right click grows it by one step (which
 * is also how a block split by hand is joined again). Sneak + right click
 * at nothing switches the lattice grid overlay (client).
 *
 * Clicks on lattice blocks arrive through the lattice action packet
 * ({@code Hands.use}); {@link #useOn} covers blocks of the world reached by
 * vanilla's own packet.
 */
public final class WandItem extends Item {
    /** Client hook: switches the grid overlay (set by the client's targeting). */
    public static Runnable gridSwitch = () -> {};

    public WandItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level instanceof ServerLevel world) || world instanceof LatticeLevel || !(context.getPlayer() instanceof ServerPlayer p))
            return InteractionResult.PASS;
        BlockPos pos = context.getClickedPos();
        LatticeBlockHitResult hit = new LatticeBlockHitResult(context.getClickLocation(), context.getClickedFace(),
                new Cell(0, pos.getX(), pos.getY(), pos.getZ()), context.isInside());
        return Wand.use(p, LatticeWorld.of(world), hit, p.isSecondaryUseActive());
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!player.isSecondaryUseActive()) return InteractionResult.PASS;
        if (level.isClientSide()) gridSwitch.run();
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        builder.accept(Component.translatable("item.gulliver_blocks.lattice_wand.shrink").withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("item.gulliver_blocks.lattice_wand.grow").withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("item.gulliver_blocks.lattice_wand.grid").withStyle(ChatFormatting.DARK_GRAY));
    }
}
