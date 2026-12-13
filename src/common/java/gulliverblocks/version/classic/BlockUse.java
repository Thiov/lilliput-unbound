//#if MC < 1.20.5
//$$ package gulliverblocks.version.classic;
//$$
//$$ import gulliverblocks.family.Insertion;
//$$ import gulliverblocks.item.Boundary;
//$$ import gulliverblocks.item.ItemLaws;
//$$ import net.minecraft.core.NonNullList;
//$$ import net.minecraft.tags.ItemTags;
//$$ import net.minecraft.world.InteractionHand;
//$$ import net.minecraft.world.InteractionResult;
//$$ import net.minecraft.world.entity.player.Inventory;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.item.RecordItem;
//$$ import net.minecraft.world.item.context.UseOnContext;
//$$ import net.minecraft.world.level.Level;
//$$ import net.minecraft.world.level.block.JukeboxBlock;
//$$ import net.minecraft.world.level.block.LecternBlock;
//$$ import net.minecraft.world.level.block.state.BlockBehaviour;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import net.minecraft.world.phys.BlockHitResult;
//$$ import org.jspecify.annotations.Nullable;
//$$
//$$ import java.util.function.Supplier;
//$$
//$$ /**
//$$  * A block use before 1.20.5 (D472): one {@code BlockState.use} reads the player's hand itself, where the newer versions ask
//$$  * the block with the item first and then as with an empty hand. A use Lilliput refuses the item for runs with that hand
//$$  * emptied (main hand; nothing for the off hand, as the newer versions), and a disc or a book goes into a jukebox or lectern
//$$  * through the item, inside the same framed use.
//$$  */
//$$ public final class BlockUse {
//$$     private BlockUse() {}
//$$
//$$     /** Whether the held item is refused by this block (D365) or too big or small to hold (D310). */
//$$     private static boolean refused(BlockBehaviour.BlockStateBase state, ItemStack held, Level level, Player player) {
//$$         if (held.isEmpty()) return false;
//$$         return Insertion.refuses(state, held, Boundary.latticeOf(level), player) || !Insertion.stripped(held) && !ItemLaws.canHold(player, held);
//$$     }
//$$
//$$     /** Asked at the head of {@code BlockState.use}: the result of the empty-handed use, or null when vanilla's goes on. */
//$$     public static @Nullable InteractionResult instead(BlockBehaviour.BlockStateBase state, Level level, Player player, InteractionHand hand, Supplier<InteractionResult> use) {
//$$         if (player == null || !refused(state, player.getItemInHand(hand), level, player)) return null;
//$$         return hand == InteractionHand.MAIN_HAND ? emptyHanded(player, use) : InteractionResult.PASS;
//$$     }
//$$
//$$     private static InteractionResult emptyHanded(Player player, Supplier<InteractionResult> use) {
//$$         Inventory inv = player.getInventory();
//$$         NonNullList<ItemStack> items = inv.items;
//$$         int slot = inv.selected;
//$$         ItemStack held = items.get(slot);
//$$         items.set(slot, ItemStack.EMPTY);
//$$         try {
//$$             return use.get();
//$$         } finally {
//$$             ItemStack got = items.get(slot);
//$$             items.set(slot, held);
//$$             if (!got.isEmpty() && !inv.add(got)) player.drop(got, false);
//$$         }
//$$     }
//$$
//$$     /** Hands' use of a lattice block: the block's, or the item's own for a disc or book the block takes. */
//$$     public static InteractionResult use(BlockState state, Level level, Player player, InteractionHand hand, BlockHitResult hit) {
//$$         ItemStack held = player.getItemInHand(hand);
//$$         boolean takes = state.getBlock() instanceof JukeboxBlock && held.getItem() instanceof RecordItem && !state.getValue(JukeboxBlock.HAS_RECORD)
//$$                 || state.getBlock() instanceof LecternBlock && held.is(ItemTags.LECTERN_BOOKS) && !state.getValue(LecternBlock.HAS_BOOK);
//$$         if (takes && !refused(state, held, level, player)) return held.useOn(new UseOnContext(level, player, hand, held, hit));
//$$         return state.use(level, player, hand, hit);
//$$     }
//$$ }
//#endif
