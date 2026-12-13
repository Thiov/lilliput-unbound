package gulliverblocks.item;

import gulliverblocks.api.ItemScale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Tooltip lines of scaled items (DESIGN.md 10.1): "Scale 1/8 · for bodies
 * 1/8", the effective stats when the item doesn't match the holder, and
 * what is left of a bitten portion. Shown on the client; the inventory
 * badge itself is P1's item rendering.
 */
public final class ItemTooltip {
    private ItemTooltip() {}

    /** A lattice as text: ½ ¼ ⅛ for fine lattices, 2 4 8 for coarse ones. */
    public static String scaleText(int k) {
        return switch (k) {
            case -1 -> "½";
            case -2 -> "¼";
            case -3 -> "⅛";
            default -> k < 0 ? "1/" + (1 << -k) : Integer.toString(1 << k);
        };
    }

    public static void append(ItemStack stack, @Nullable Player player, List<Component> lines) {
        if (stack.isEmpty() || lines.isEmpty()) return;
        int k = ItemScale.of(stack);
        float portion = Portions.portion(stack);
        if (portion < 1.0F) {
            lines.add(Component.translatable("tooltip.lilliput_unbound.portion", String.format(Locale.ROOT, "%.1f", portion * 100.0F))
                    .withStyle(ChatFormatting.GRAY));
        }
        boolean tooBig = player != null && !ItemLaws.canHold(player, stack);
        if (k != 0) {
            String s = scaleText(k);
            lines.add(Component.translatable("tooltip.lilliput_unbound.scale", s, s).withStyle(ChatFormatting.BLUE));
        }
        if (tooBig) {
            // more than 8 times the player's size (D310): inert, and not carried outside creative (D311, D316)
            lines.add(Component.translatable("tooltip.lilliput_unbound.too_big").withStyle(ChatFormatting.RED));
            return;
        }
        if (k == 0 || player == null) return;
        double r = ItemLaws.ratio(player, stack);
        if (r == 1.0D) return;
        if (!HandlingLaw.canUse(r)) {
            lines.add(Component.translatable("tooltip.lilliput_unbound.unusable").withStyle(ChatFormatting.RED));
            return;
        }
        lines.add(Component.translatable("tooltip.lilliput_unbound.effective", num(HandlingLaw.damage(r)), num(HandlingLaw.attackSpeed(r)),
                num(HandlingLaw.wear(r))).withStyle(ChatFormatting.DARK_GRAY));
    }

    private static String num(double v) {
        return v >= 10.0D || v == Math.rint(v) ? String.format(Locale.ROOT, "%.0f", v) : String.format(Locale.ROOT, "%.2f", v);
    }
}
