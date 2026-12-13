package gulliverblocks.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.TicketMirror;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree;
import gulliverblocks.lattice.octree.LatticeOctree.Info;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
//#if MC >= 1.21.11
import net.minecraft.server.permissions.Permissions;
//#endif
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * {@code /lilliput_unbound} debug commands (DESIGN.md 22, P0). Positions are
 * world coordinates (fractions allowed); the cell is the lattice-k cell
 * containing that point.
 */
public final class GBCommands {
    private GBCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context) {
        dispatcher.register(Commands.literal("lilliput_unbound")
                //#if MC >= 1.21.11
                .requires(src -> src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                //#else
                //$$ .requires(src -> src.hasPermission(2)) // game masters (1.21.10 has permission levels)
                //#endif
                .then(Commands.literal("place")
                        .then(Commands.argument("lattice", IntegerArgumentType.integer(-5, 5))
                                .then(Commands.argument("pos", Vec3Argument.vec3(false))
                                        .then(Commands.argument("block", BlockStateArgument.block(context))
                                                .executes(c -> place(c, false))
                                                .then(Commands.argument("force", BoolArgumentType.bool())
                                                        .executes(c -> place(c, BoolArgumentType.getBool(c, "force"))))))))
                .then(Commands.literal("remove")
                        .then(Commands.argument("lattice", IntegerArgumentType.integer(-5, 5))
                                .then(Commands.argument("pos", Vec3Argument.vec3(false)).executes(GBCommands::remove))))
                .then(Commands.literal("owner")
                        .then(Commands.argument("lattice", IntegerArgumentType.integer(-5, 5))
                                .then(Commands.argument("pos", Vec3Argument.vec3(false)).executes(GBCommands::owner))))
                .then(Commands.literal("verify")
                        .executes(c -> verify(c, 8))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, 64))
                                .executes(c -> verify(c, IntegerArgumentType.getInteger(c, "radius")))))
                .then(Commands.literal("stats")
                        .executes(c -> stats(c, 8))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, 64))
                                .executes(c -> stats(c, IntegerArgumentType.getInteger(c, "radius"))))));
    }

    /** Lattice cell of a world point, per axis. */
    public static int cellOf(int k, double world) {
        return Mth.floor(Math.scalb(world, -k));
    }

    private static int[] cell(CommandContext<CommandSourceStack> c, int k) throws CommandSyntaxException {
        Vec3 p = Vec3Argument.getVec3(c, "pos");
        return new int[]{cellOf(k, p.x), cellOf(k, p.y), cellOf(k, p.z)};
    }

    private static ServerLevel world(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        return level instanceof LatticeLevel l ? l.parent() : level;
    }

    private static int place(CommandContext<CommandSourceStack> c, boolean force) throws CommandSyntaxException {
        int k = IntegerArgumentType.getInteger(c, "lattice");
        int[] p = cell(c, k);
        BlockState state = BlockStateArgument.getBlock(c, "block").getState();
        String refused = LatticeWorld.of(world(c)).place(k, p[0], p[1], p[2], state, force);
        if (refused != null) {
            c.getSource().sendFailure(Component.literal("Not placed: " + refused));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal("Placed " + state + " at " + LatticeOctree.scaleName(k)
                + " cell " + p[0] + " " + p[1] + " " + p[2]), true);
        return 1;
    }

    private static int remove(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        int k = IntegerArgumentType.getInteger(c, "lattice");
        int[] p = cell(c, k);
        String refused = LatticeWorld.of(world(c)).remove(k, p[0], p[1], p[2]);
        if (refused != null) {
            c.getSource().sendFailure(Component.literal("Not removed: " + refused));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal("Emptied " + LatticeOctree.scaleName(k) + " cell " + p[0] + " " + p[1] + " " + p[2]), true);
        return 1;
    }

    private static int owner(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        int k = IntegerArgumentType.getInteger(c, "lattice");
        int[] p = cell(c, k);
        Info<BlockState> info = LatticeWorld.of(world(c)).classify(k, p[0], p[1], p[2]);
        String text = LatticeOctree.scaleName(k) + " cell " + p[0] + " " + p[1] + " " + p[2] + ": " + info.kind()
                + (info.kind() == LatticeOctree.Kind.SPLIT ? "" : " " + info.state() + " owned by " + LatticeOctree.scaleName(info.owner().k())
                + " cell " + info.owner().x() + " " + info.owner().y() + " " + info.owner().z())
                + (info.problem() != null ? " (" + info.problem() + ")" : "");
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static Box around(CommandContext<CommandSourceStack> c, int radius) {
        Vec3 p = c.getSource().getPosition();
        int x = Mth.floor(p.x), y = Mth.floor(p.y), z = Mth.floor(p.z);
        return new Box(x - radius, y - radius, z - radius, x + radius + 1, y + radius + 1, z + radius + 1);
    }

    private static int verify(CommandContext<CommandSourceStack> c, int radius) {
        List<String> violations = LatticeWorld.of(world(c)).verify(around(c, radius));
        if (violations.isEmpty()) {
            c.getSource().sendSuccess(() -> Component.literal("Lattice ownership valid within " + radius + " blocks"), false);
            return 1;
        }
        c.getSource().sendFailure(Component.literal(violations.size() + " ownership violation(s):"));
        for (String v : violations.subList(0, Math.min(8, violations.size()))) c.getSource().sendFailure(Component.literal(" " + v));
        return 0;
    }

    private static int stats(CommandContext<CommandSourceStack> c, int radius) {
        LatticeWorld w = LatticeWorld.of(world(c));
        StringBuilder sb = new StringBuilder("Lattices of " + w.level().dimension().identifier() + ":");
        for (int k = w.minLattice(); k <= w.maxLattice(); k++) {
            if (k == 0) continue;
            List<LatticeLevel> levels = k < 0 ? w.tiles(k) : (w.lattice(k) == null ? List.of() : List.of(w.lattice(k)));
            for (LatticeLevel l : levels) {
                int ticketed = 0;
                for (long chunk : l.index().chunks()) {
                    if (TicketMirror.appliedRadius(l, (int) chunk, (int) (chunk >> 32)) >= 0) ticketed++;
                }
                sb.append("\n ").append(LatticeOctree.scaleName(k)).append(k < 0 ? " tile " + l.tileX() + " " + l.tileZ() : "")
                        .append(": ").append(l.index().size()).append(" chunks with data, ").append(ticketed).append(" mirrored, ")
                        .append(l.getChunkSource().getLoadedChunksCount()).append(" loaded");
            }
        }
        int[][] rows = w.octree().stats(around(c, radius));
        sb.append("\nWithin ").append(radius).append(" blocks (real / split):");
        for (int[] row : rows) sb.append(' ').append(LatticeOctree.scaleName(row[0])).append('=').append(row[1]).append('/').append(row[2]);
        c.getSource().sendSuccess(() -> Component.literal(sb.toString()), false);
        return 1;
    }
}
