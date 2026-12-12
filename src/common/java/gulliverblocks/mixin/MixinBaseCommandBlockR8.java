package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BaseCommandBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A command block of a lattice level runs its command in the world at the mapped position (DESIGN 13, D396): its
 * selectors find the world's players and {@code ~} is the world block holding it. Vanilla ran it in the
 * playerless lattice dimension at lattice coordinates.
 */
@Mixin(BaseCommandBlock.class)
public abstract class MixinBaseCommandBlockR8 {
    //#if MC >= 1.21.11
    @Redirect(method = "performCommand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/BaseCommandBlock;createCommandSourceStack(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/commands/CommandSource;)Lnet/minecraft/commands/CommandSourceStack;"))
    private CommandSourceStack gb$r8InTheWorld(BaseCommandBlock self, ServerLevel level, CommandSource source) {
        CommandSourceStack stack = self.createCommandSourceStack(level, source);
    //#elif MC >= 1.21.2
    //$$ /** 1.21.10: the command block's own level makes the stack. */
    //$$ @Redirect(method = "performCommand", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/level/BaseCommandBlock;createCommandSourceStack(Lnet/minecraft/commands/CommandSource;)Lnet/minecraft/commands/CommandSourceStack;"))
    //$$ private CommandSourceStack gb$r8InTheWorld(BaseCommandBlock self, CommandSource source) {
    //$$     CommandSourceStack stack = self.createCommandSourceStack(source);
    //$$     ServerLevel level = self.getLevel();
    //#else
    //$$ /** 1.21.1: the command block is its own command source. */
    //$$ @Redirect(method = "performCommand", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/level/BaseCommandBlock;createCommandSourceStack()Lnet/minecraft/commands/CommandSourceStack;"))
    //$$ private CommandSourceStack gb$r8InTheWorld(BaseCommandBlock self) {
    //$$     CommandSourceStack stack = self.createCommandSourceStack();
    //$$     ServerLevel level = self.getLevel();
    //#endif
        if (!(level instanceof LatticeLevel l)) return stack;
        return stack.withLevel(l.parent()).withPosition(ScaleFrame.toWorld(l, stack.getPosition()));
    }
}
