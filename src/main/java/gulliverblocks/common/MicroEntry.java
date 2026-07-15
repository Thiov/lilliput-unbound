package gulliverblocks.common;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One scaled-down block living inside a micro host cell. Position and
 * size are in micro units (1/8 block); size is 1, 2 or 4 (scale 1/8,
 * 1/4, 1/2). Any BlockState from any mod fits.
 */
public final class MicroEntry {
    public byte x, y, z;
    public byte size;
    public BlockState state;
    /** Serialized guest block-entity data waiting for instantiation. */
    public CompoundTag guestNbt;
    /** Live guest block entity (server side; lazily created). */
    public BlockEntity guest;

    public MicroEntry(int x, int y, int z, int size, BlockState state) {
        this.x = (byte) x;
        this.y = (byte) y;
        this.z = (byte) z;
        this.size = (byte) size;
        this.state = state;
    }

    public int step() {
        return switch (size) {
            case 1 -> -3;
            case 2 -> -2;
            default -> -1;
        };
    }

    public float scale() {
        return size / (float) ScaleMath.GRID;
    }

    /** Bounds in local block coordinates [0..1]. */
    public AABB localBounds() {
        double u = 1.0 / ScaleMath.GRID;
        return new AABB(x * u, y * u, z * u, (x + size) * u, (y + size) * u, (z + size) * u);
    }

    public boolean contains(Vec3 local) {
        AABB b = localBounds();
        return local.x >= b.minX - 1.0E-6 && local.x <= b.maxX + 1.0E-6
                && local.y >= b.minY - 1.0E-6 && local.y <= b.maxY + 1.0E-6
                && local.z >= b.minZ - 1.0E-6 && local.z <= b.maxZ + 1.0E-6;
    }

    public boolean overlaps(int ox, int oy, int oz, int osize) {
        return x < ox + osize && ox < x + size
                && y < oy + osize && oy < y + size
                && z < oz + osize && oz < z + size;
    }

    /** Outline shape in local block coordinates, scaled from the real state's shape. */
    public VoxelShape shape(BlockGetter level, BlockPos pos) {
        double u = 1.0 / ScaleMath.GRID;
        return ShapeUtil.scaleTranslate(state.getShape(level, pos), scale(),
                x * u, y * u, z * u, true);
    }

    /**
     * Collision shape, threading the vanilla CollisionContext through so
     * context-sensitive blocks (snow layers, carpets, scaffolding, and a
     * shrunk Gulliver player's own collision mixins) compute against the real
     * querying entity instead of an empty context.
     */
    public VoxelShape collisionShape(BlockGetter level, BlockPos pos,
                                     net.minecraft.world.phys.shapes.CollisionContext ctx) {
        double u = 1.0 / ScaleMath.GRID;
        return ShapeUtil.scaleTranslate(state.getCollisionShape(level, pos, ctx), scale(),
                x * u, y * u, z * u, true);
    }

    public void save(ValueOutput out) {
        out.putByte("x", x);
        out.putByte("y", y);
        out.putByte("z", z);
        out.putByte("s", size);
        out.store("state", BlockState.CODEC, state);
        if (guestNbt != null && !guestNbt.isEmpty()) {
            out.store("guest", CompoundTag.CODEC, guestNbt);
        }
    }

    public static MicroEntry load(ValueInput in) {
        int x = in.getByteOr("x", (byte) 0);
        int y = in.getByteOr("y", (byte) 0);
        int z = in.getByteOr("z", (byte) 0);
        int s = in.getByteOr("s", (byte) 1);
        BlockState state = in.read("state", BlockState.CODEC).orElse(Blocks.STONE.defaultBlockState());
        MicroEntry e = new MicroEntry(x, y, z, s == 2 ? 2 : s == 4 ? 4 : s == 1 ? 1 : 1, state);
        e.size = (byte) (s == 2 || s == 4 ? s : 1);
        in.read("guest", CompoundTag.CODEC).ifPresent(tag -> e.guestNbt = tag);
        return e;
    }
}
