package gulliverblocks.common;

import gulliverblocks.item.ResizingWandItem;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

/**
 * While the resizing wand is in hand, a right-click must RESIZE the block, not
 * use it. Vanilla runs a block's own interaction first (a door/trapdoor toggles,
 * a chest opens, consuming the click via useWithoutItem) before the held item's
 * useOn ever runs — so without this the wand could never shrink a functional
 * block. This callback fires before the block interaction and, when the wand is
 * held, hands the click straight to the wand and cancels the block's use.
 */
public final class WandInteraction {
    private WandInteraction() {}

    public static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof ResizingWandItem wand) {
                // resize (or fail) — either way, swallow the click so the block
                // never opens/toggles while the wand is out.
                InteractionResult result = wand.useOn(new UseOnContext(player, hand, hit));
                return result == InteractionResult.PASS ? InteractionResult.FAIL : result;
            }
            return InteractionResult.PASS;
        });
    }
}
