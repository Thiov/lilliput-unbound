package gulliverblocks.mixin;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import gulliverblocks.lattice.LatticeLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** {@code /execute in} and friends refuse lattice levels: nobody is ever in one (DESIGN.md 5.1). */
@Mixin(DimensionArgument.class)
public abstract class MixinDimensionArgument {
    @Unique
    private static final DynamicCommandExceptionType GB$LATTICE = new DynamicCommandExceptionType(
            id -> Component.translatable("argument.dimension.invalid", String.valueOf(id)));

    @Inject(method = "getDimension", at = @At("RETURN"))
    private static void gb$refuseLattice(CommandContext<CommandSourceStack> context, String name,
                                         CallbackInfoReturnable<ServerLevel> cir) throws CommandSyntaxException {
        ServerLevel level = cir.getReturnValue();
        if (LatticeLevels.isLattice(level)) throw GB$LATTICE.create(level.dimension().identifier());
    }
}
