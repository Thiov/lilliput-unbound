package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree;
import gulliverblocks.matter.Exporter;
import gulliverblocks.mixin.projectile.FishingHookAccessorR6P;
import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
//#if MC >= 1.21.2
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
//#else
//$$
//#endif
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Round 6, projectiles carry their scale (docs/status/R6-projectiles.md, D345-D349; part index 24).
 *
 * <p>The arc: a 1/8 arrow shot through Projectile.spawnProjectile with a 1/8 arrow item over a 1/8 plank floor
 * built through the octree (region B, whose frame coordinates are region A's world coordinates, P3's harness)
 * and a normal arrow over a normal plank floor in region A: B's frame position and velocity equal A's every tick,
 * both stick in the planks in the same tick, so the 1/8 arrow lands at exactly 1/8 of the normal distance; picked
 * up they give a 1/8 and a normal arrow. A real bow shot (1/8 bow, 1/8 arrows) and a world dispenser with 1/8
 * arrows launch 1/8 arrows at 1/8 speed; a normal bow's shot is unchanged. Damage: 1/8 arrows at frame speed 1.5
 * hit a normal pig for 3 x sqrt(1/8) and a 1/8 pig for 3, a normal arrow a normal pig for 3. A 1/8 player's 1/8
 * snowball, egg, pearl and splash potion are born at 1/8 (1/8 speed); the 1/8 potion's splash reaches a pig 0.3
 * blocks away but not one 1.5 away. A 1/8 rod casts a 1/8 bobber that floats in 1/8 water, and what it catches
 * comes out at 1/8.
 */
public final class SelfTestR6Projectiles implements SelfTestPart {
    private static final int K = -3;
    private static final double S = 0.125D;
    private static final int O = SelfTestPart.origin(24);
    // region A (the arc): a normal plank floor; region B: the same in 1/8 planks, frame coordinates = A's world coordinates
    private static final int AX = O, AY = SelfTestP3.baseY(K), AZ = O;
    // stations in the world
    private static final int SY = 104, SX = O + 64, SZ = O;
    private static final BlockPos BOW = new BlockPos(SX, SY, SZ), DISPENSER = new BlockPos(SX, SY, SZ + 6), DAMAGE = new BlockPos(SX + 12, SY, SZ),
            THROW = new BlockPos(SX + 12, SY, SZ + 8), POTION = new BlockPos(SX + 24, SY, SZ), POOL = new BlockPos(SX + 24, SY, SZ + 8);
    private static final int BUILD = 3, ARC = 30, ARC_TICKS = 40, STATIONS = 80, DAMAGE_CHECK = 90, POTION_CHECK = 100, FISH = 110,
            FISH_CHECK = 170, END = 180;
    private static final float HEALTH = 200.0F;

    private @Nullable AbstractArrow arrowA, arrowB;
    private int same, stuckA = -1, stuckB = -1;
    private @Nullable String mismatch;
    private double startX;
    private final List<Pig> pigs = new ArrayList<>();
    private final List<Entity> spawned = new ArrayList<>();
    private @Nullable FishingHook hook;
    private @Nullable ServerPlayer angler;
    private double minY = 1e9, maxY = -1e9;
    private int bobTicks;

    @Override
    public String name() {
        return "R6 projectiles";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R6 projectiles: " + what);
    }

    private static ServerPlayer player(MinecraftServer server, ServerLevel world, String name, @Nullable Double size) {
        ServerPlayer p = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes(("gulliver_blocks_" + name).getBytes()), name),
                ClientInformation.createDefault()) {
            @Override
            public void sendSystemMessage(Component message, boolean overlay) {
            }

            /** A pearl's cooldown is sent to the client: this player has no connection. */
            @Override
            protected net.minecraft.world.item.ItemCooldowns createItemCooldowns() {
                return new net.minecraft.world.item.ItemCooldowns();
            }
        };
        if (size != null) Bodies.setTestSize(p, size);
        p.refreshDimensions();
        return p;
    }

    private static ItemStack at(Item item, int count, int k) {
        return ItemScale.with(new ItemStack(item, count), k);
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == BUILD) build(world, w);
        else if (tick == ARC) arc(world, w);
        else if (tick > ARC && tick <= ARC + ARC_TICKS) compare(tick - ARC);
        if (tick == ARC + ARC_TICKS + 1) arcResult(server, world, w);
        if (tick == STATIONS) {
            bow(server, world);
            damage(server, world);
            thrown(server, world);
            potion(world);
            world.setBlock(DISPENSER.west(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        }
        if (tick == STATIONS + 8) dispensed(world);
        if (tick == DAMAGE_CHECK) damageResult();
        if (tick == POTION_CHECK) potionResult();
        if (tick == FISH) cast(server, world);
        if (tick > FISH + 30 && tick <= FISH_CHECK) watchHook(tick);
        if (tick == FISH_CHECK) fishResult(world);
        if (tick == END) cleanup(world, w);
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
    }

    // ------------------------------------------------------------------ building

    private static Vec3 worldPoint(LatticeWorld w, Vec3 at) {
        int ox = SelfTestP3.offX(K), oy = SelfTestP3.offY(w, K);
        return new Vec3(Math.scalb(at.x + ox, K), Math.scalb(at.y + oy, K), Math.scalb(at.z + ox, K));
    }

    private static AABB boxA() {
        return new AABB(AX - 2, AY - 3, AZ - 2, AX + 36, AY + 8, AZ + 6);
    }

    private void build(ServerLevel world, LatticeWorld w) {
        AABB a = boxA();
        SelfTest.forceArea(world, (int) a.minX, (int) a.minZ, (int) a.maxX, (int) a.maxZ, true);
        SelfTestP3.clear(world, a);
        AABB b = SelfTestP3.worldBox(w, K, a.minX, a.minY, a.minZ, a.maxX, a.maxY, a.maxZ);
        SelfTest.forceArea(world, (int) Math.floor(b.minX), (int) Math.floor(b.minZ), (int) Math.floor(b.maxX), (int) Math.floor(b.maxZ), true);
        SelfTestP3.clear(world, b);
        int ox = SelfTestP3.offX(K), oy = SelfTestP3.offY(w, K);
        BlockState planks = Blocks.OAK_PLANKS.defaultBlockState();
        boolean placed = true;
        for (int x = 0; x < 34; x++)
            for (int z = 0; z < 4; z++) {
                world.setBlock(new BlockPos(AX + x, AY - 1, AZ + z), planks, Block.UPDATE_ALL);
                placed &= w.place(K, AX + x + ox, AY - 1 + oy, AZ + z + ox, planks, false) == null;
            }
        check(placed, "the arc's plank floor is built in the world and in 1/8 planks through the octree");

        // the stations: a stone floor at SY - 1, air above
        AABB st = new AABB(SX - 4, SY - 2, SZ - 4, SX + 32, SY + 8, SZ + 16);
        SelfTest.forceArea(world, (int) st.minX, (int) st.minZ, (int) st.maxX, (int) st.maxZ, true);
        SelfTestP3.clear(world, st);
        for (int x = (int) st.minX; x < st.maxX; x++)
            for (int z = (int) st.minZ; z < st.maxZ; z++) world.setBlock(new BlockPos(x, SY - 1, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        world.setBlock(DISPENSER, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
        if (world.getBlockEntity(DISPENSER) instanceof DispenserBlockEntity d) d.setItem(0, at(Items.ARROW, 4, K));
        // the pool: a ring of normal stone around a 2 x 2 opening holding 1/8 water three tiny blocks deep
        for (int x = -1; x <= 2; x++)
            for (int z = -1; z <= 2; z++) {
                if (x >= 0 && x <= 1 && z >= 0 && z <= 1) continue;
                world.setBlock(POOL.offset(x, 0, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            }
        boolean water = true;
        BlockState src = Blocks.WATER.defaultBlockState();
        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++)
                for (int y = 0; y < 3; y++) water &= w.place(K, (POOL.getX() << 3) + x, (POOL.getY() << 3) + y, (POOL.getZ() << 3) + z, src, false) == null;
        SelfTest.settle(w);
        check(water, "a 1/8 pool (2 x 2 blocks, 3/8 deep) is built");
    }

    // ------------------------------------------------------------------ the arc

    private void arc(ServerLevel world, LatticeWorld w) {
        Vec3 at = new Vec3(AX + 1.5D, AY + 1.5D, AZ + 1.5D);
        startX = at.x;
        arrowA = launch(world, at, at(Items.ARROW, 1, 0), 3.0F);
        arrowB = launch(world, worldPoint(w, at), at(Items.ARROW, 1, K), 3.0F);
        Vec3 va = arrowA.getDeltaMovement(), vb = arrowB.getDeltaMovement();
        check(Exporter.home(arrowB) == K && ItemScale.of(arrowB.getPickupItemStackOrigin()) == K && Exporter.home(arrowA) == 0
                        && va.x == vb.x * 8.0D && va.y == vb.y * 8.0D && va.z == vb.z * 8.0D && va.length() == 3.0D,
                "an arrow made from a 1/8 arrow is born at 1/8: home -3, its stack 1/8, launched at 1/8 of the normal arrow's speed (" + vb + " vs " + va + ")");
    }

    /** An arrow without owner made from {@code stack} at {@code at}, shot along +x with power {@code pow} and no spread. */
    private Arrow launch(ServerLevel world, Vec3 at, ItemStack stack, float pow) {
        Arrow a = new Arrow(world, at.x, at.y, at.z, stack, null);
        a.pickup = AbstractArrow.Pickup.ALLOWED;
        //#if MC >= 1.21.2
        Projectile.spawnProjectile(a, world, stack, p -> p.shoot(1.0D, 0.0D, 0.0D, pow, 0.0F));
        //#else
        //$$ // before 1.21.2 the arrow was born at its item's scale when it was made (D450): shot and added as vanilla does
        //$$ a.shoot(1.0D, 0.0D, 0.0D, pow, 0.0F);
        //$$ world.addFreshEntity(a);
        //#endif
        spawned.add(a);
        return a;
    }

    private void compare(int t) {
        AbstractArrow a = arrowA, b = arrowB;
        if (a == null || b == null || mismatch != null) return;
        if (a.isRemoved() || b.isRemoved()) {
            mismatch = "tick " + t + ": an arrow was removed";
            return;
        }
        ScaleFrame.State st = ScaleFrame.state(b);
        if (st == null || st.lattice() != K || st.frameLevel() == null) {
            mismatch = "tick " + t + ": the 1/8 arrow is not in lattice -3's frame";
            return;
        }
        Vec3 pa = a.position(), fb = st.framePosition();
        Vec3 va = a.getDeltaMovement(), vb = b.getDeltaMovement().scale(8.0D);
        if (pa.x != fb.x || pa.y != fb.y || pa.z != fb.z) mismatch = "tick " + t + ": position " + pa + " vs frame " + fb;
        else if (va.x != vb.x || va.y != vb.y || va.z != vb.z) mismatch = "tick " + t + ": velocity " + va + " vs " + vb;
        if (mismatch != null) return;
        same++;
        //#if MC >= 1.21.2
        if (stuckA < 0 && va.equals(Vec3.ZERO)) stuckA = t;
        if (stuckB < 0 && vb.equals(Vec3.ZERO)) stuckB = t;
        //#else
        //$$ // before 1.21.2 an arrow at rest keeps a velocity: its in-ground flag says it stuck (D452)
        //$$ if (stuckA < 0 && ((gulliverblocks.mixin.projectile.AbstractArrowGroundAccessorClassic) a).gb$inGround()) stuckA = t;
        //$$ if (stuckB < 0 && ((gulliverblocks.mixin.projectile.AbstractArrowGroundAccessorClassic) b).gb$inGround()) stuckB = t;
        //#endif
    }

    private void arcResult(MinecraftServer server, ServerLevel world, LatticeWorld w) {
        AbstractArrow a = arrowA, b = arrowB;
        if (a == null || b == null) return;
        check(mismatch == null && same == ARC_TICKS, "the 1/8 arrow flies the normal arrow's arc in its frame, exactly, for " + same + "/" + ARC_TICKS
                + " ticks" + (mismatch == null ? "" : " (first mismatch: " + mismatch + ")"));
        double da = a.getX() - startX, db = b.getX() - Math.scalb(startX + SelfTestP3.offX(K), K);
        check(stuckA > 0 && stuckA == stuckB && da > 10.0D && Math.abs(db - da * S) < 1.0E-6D,
                "both stick in the same tick (" + stuckA + ", " + stuckB + "); the 1/8 one lands at 1/8 of the distance (" + db + " vs " + da + ")");
        ScaleFrame.State st = ScaleFrame.state(b);
        Vec3 fb = st == null ? b.position() : st.framePosition();
        int ox = SelfTestP3.offX(K), oy = SelfTestP3.offY(w, K);
        BlockPos under = BlockPos.containing(fb.x, fb.y - 0.1D, fb.z);
        LatticeOctree.Info<BlockState> info = w.classify(K, under.getX() + ox, under.getY() + oy, under.getZ() + ox);
        BlockPos underA = BlockPos.containing(a.getX(), a.getY() - 0.1D, a.getZ());
        check(info.kind() == LatticeOctree.Kind.REAL && info.state().is(Blocks.OAK_PLANKS) && world.getBlockState(underA).is(Blocks.OAK_PLANKS),
                "the 1/8 arrow sticks in 1/8 planks (" + info.kind() + " " + info.state() + "), the normal one in planks");
        // picked up
        ServerPlayer p = player(server, world, "r6p_picker", null);
        b.shakeTime = 0;
        a.shakeTime = 0;
        b.playerTouch(p);
        a.playerTouch(p);
        int tiny = 0, normal = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.is(Items.ARROW)) continue;
            if (ItemScale.of(s) == K) tiny += s.getCount();
            else if (ItemScale.of(s) == 0) normal += s.getCount();
        }
        check(tiny == 1 && normal == 1 && a.isRemoved() && b.isRemoved(),
                "picked up, the 1/8 arrow gives a 1/8 arrow and the normal one a normal arrow (" + tiny + ", " + normal + ")");
    }

    // ------------------------------------------------------------------ bows and dispensers

    private void bow(MinecraftServer server, ServerLevel world) {
        Vec3[] speeds = new Vec3[2];
        int[] homes = new int[2], stacks = new int[2], count = new int[2];
        for (int i = 0; i < 2; i++) {
            int k = i == 0 ? K : 0;
            ServerPlayer p = player(server, world, "r6p_archer" + i, k == 0 ? null : S);
            p.snapTo(BOW.getX() + 0.5D, SY, BOW.getZ() + 0.5D + 3 * i, -90.0F, 0.0F);
            ItemStack bow = at(Items.BOW, 1, k);
            p.setItemInHand(InteractionHand.MAIN_HAND, bow);
            p.getInventory().setItem(1, at(Items.ARROW, 8, k));
            bow.releaseUsing(world, p, bow.getUseDuration(p) - 20);
            List<AbstractArrow> shot = world.getEntitiesOfClass(AbstractArrow.class, new AABB(BOW).inflate(4.0D).move(0, 0, 3 * i));
            count[i] = shot.size();
            if (shot.isEmpty()) continue;
            AbstractArrow a = shot.getFirst();
            speeds[i] = a.getDeltaMovement();
            homes[i] = Exporter.home(a);
            stacks[i] = ItemScale.of(a.getPickupItemStackOrigin());
            for (AbstractArrow x : shot) x.discard();
            Bodies.setTestSize(p, null);
        }
        double tiny = speeds[0] == null ? -1 : speeds[0].length(), normal = speeds[1] == null ? -1 : speeds[1].length();
        check(count[0] == 1 && homes[0] == K && stacks[0] == K && tiny > 0.375D * 0.9D && tiny < 0.375D * 1.1D,
                "a 1/8 player's 1/8 bow shoots a 1/8 arrow at 1/8 of the speed (" + count[0] + " arrows, home " + homes[0] + ", stack " + stacks[0]
                        + ", speed " + tiny + ")");
        check(count[1] == 1 && homes[1] == 0 && stacks[1] == 0 && normal > 2.7D && normal < 3.3D,
                "a normal bow's shot is unchanged (" + count[1] + " arrows, home " + homes[1] + ", speed " + normal + ")");
    }

    private void dispensed(ServerLevel world) {
        List<AbstractArrow> shot = world.getEntitiesOfClass(AbstractArrow.class, new AABB(DISPENSER).inflate(5.0D));
        AbstractArrow a = shot.isEmpty() ? null : shot.getFirst();
        double v = a == null ? -1 : a.getDeltaMovement().length();
        check(shot.size() == 1 && Exporter.home(a) == K && ItemScale.of(a.getPickupItemStackOrigin()) == K && v > 0.0D && v < 0.3D,
                "a dispenser with 1/8 arrows shoots a 1/8 arrow, slowly (" + shot.size() + " arrows, speed " + v + ")");
        for (AbstractArrow x : shot) x.discard();
    }

    // ------------------------------------------------------------------ damage

    private Pig pig(ServerLevel world, Vec3 at, @Nullable Double size) {
        Pig pig = EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND);
        if (size != null) Bodies.setTestSize(pig, size);
        pig.refreshDimensions();
        pig.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.setSilent(true);
        pig.setPersistenceRequired();
        pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(HEALTH);
        pig.setHealth(HEALTH);
        world.addFreshEntity(pig);
        pigs.add(pig);
        return pig;
    }

    private final float[] expected = new float[4];

    private void damage(MinecraftServer server, ServerLevel world) {
        Vec3 base = Vec3.atBottomCenterOf(DAMAGE);
        // 0: a 1/8 arrow into a normal pig; 1: into a 1/8 pig; 2: a normal arrow into a normal pig; 3: a 1/8 player's 1/8 arrow into a normal pig
        pig(world, base, null);
        pig(world, base.add(0, 0, 3), S);
        pig(world, base.add(0, 0, 6), null);
        pig(world, base.add(0, 0, 9), null);
        launch(world, base.add(-0.5D, 0.45D, 0), at(Items.ARROW, 1, K), 1.5F);
        launch(world, base.add(-0.1D, 0.05D, 3), at(Items.ARROW, 1, K), 1.5F);
        //#if MC >= 1.21.2
        launch(world, base.add(-0.5D, 0.45D, 6), at(Items.ARROW, 1, 0), 1.5F);
        //#else
        //$$ // before 1.21.2 an arrow whose step starts inside a body's box inflated by 0.3 passes through it (vanilla's
        //$$ // tunnelling, as D421's on 1.21.10): the normal arrow starts outside the normal pig's (D452)
        //$$ launch(world, base.add(-1.0D, 0.45D, 6), at(Items.ARROW, 1, 0), 1.5F);
        //#endif
        ServerPlayer owner = player(server, world, "r6p_owner", S);
        owner.snapTo(base.x - 3.0D, base.y, base.z + 9, -90.0F, 0.0F);
        Arrow owned = launch(world, base.add(-0.5D, 0.45D, 9), at(Items.ARROW, 1, K), 1.5F);
        owned.setOwner(owner);
        float r = (float) Math.sqrt(S);
        expected[0] = 3.0F * r;
        expected[1] = 3.0F;
        expected[2] = 3.0F;
        expected[3] = 3.0F * r;
    }

    private void damageResult() {
        StringBuilder got = new StringBuilder();
        boolean ok = pigs.size() >= 4;
        for (int i = 0; i < 4 && i < pigs.size(); i++) {
            float took = HEALTH - pigs.get(i).getHealth();
            got.append(i == 0 ? "" : ", ").append(took).append(" (").append(expected[i]).append(")");
            ok &= Math.abs(took - expected[i]) < 1.0E-3F;
        }
        check(ok, "damage is vanilla's for the frame speed times sqrt(arrow size / body size): a 1/8 arrow into a normal pig, into a 1/8 pig, "
                + "a normal arrow into a normal pig, a 1/8 player's 1/8 arrow into a normal pig: " + got);
    }

    // ------------------------------------------------------------------ thrown items

    private void thrown(MinecraftServer server, ServerLevel world) {
        Item[] items = {Items.SNOWBALL, Items.EGG, Items.ENDER_PEARL, Items.SPLASH_POTION};
        double[] pow = {1.5D, 1.5D, 1.5D, 0.5D};
        StringBuilder got = new StringBuilder();
        boolean ok = true;
        for (int i = 0; i < items.length; i++) {
            ServerPlayer p = player(server, world, "r6p_thrower" + i, S);
            p.snapTo(THROW.getX() + 0.5D + 3 * i, SY, THROW.getZ() + 0.5D, -90.0F, -30.0F);
            ItemStack stack = at(items[i], 4, K);
            if (items[i] == Items.SPLASH_POTION) stack.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS, new PotionContents(Potions.SLOWNESS));
            p.setItemInHand(InteractionHand.MAIN_HAND, stack);
            stack.use(world, p, InteractionHand.MAIN_HAND);
            List<ThrowableItemProjectile> out = world.getEntitiesOfClass(ThrowableItemProjectile.class, new AABB(p.blockPosition()).inflate(2.0D));
            ThrowableItemProjectile t = out.isEmpty() ? null : out.getFirst();
            double v = t == null ? -1 : t.getDeltaMovement().length();
            boolean one = out.size() == 1 && Exporter.home(t) == K && ItemScale.of(t.getItem()) == K && v > pow[i] * S * 0.85D && v < pow[i] * S * 1.15D;
            ok &= one;
            got.append(i == 0 ? "" : "; ").append(items[i]).append(": ").append(out.size()).append(" home ").append(t == null ? 0 : Exporter.home(t))
                    .append(" speed ").append(v);
            for (Entity e : out) e.discard();
            Bodies.setTestSize(p, null);
        }
        check(ok, "a 1/8 player's 1/8 snowball, egg, ender pearl and splash potion are born at 1/8 with 1/8 of the speed (" + got + ")");
    }

    private Pig near, far, nearNormal, farNormal;

    private void potion(ServerLevel world) {
        Vec3 c = Vec3.atBottomCenterOf(POTION);
        near = pig(world, c.add(0.3D, 0, 0), null);
        far = pig(world, c.add(1.5D, 0, 0), null);
        Vec3 c2 = c.add(0, 0, 6);
        nearNormal = pig(world, c2.add(0.3D, 0, 0), null);
        farNormal = pig(world, c2.add(1.5D, 0, 0), null);
        for (int i = 0; i < 2; i++) {
            Vec3 at = (i == 0 ? c : c2).add(0, 0.2D, 0);
            ItemStack stack = at(Items.SPLASH_POTION, 1, i == 0 ? K : 0);
            stack.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS, new PotionContents(Potions.SLOWNESS));
            //#if MC >= 1.21.2
            ThrownSplashPotion pot = new ThrownSplashPotion(world, at.x, at.y, at.z, stack);
            Projectile.spawnProjectile(pot, world, stack, p -> p.shoot(0.0D, -1.0D, 0.0D, 0.5F, 0.0F));
            //#else
            //$$ net.minecraft.world.entity.projectile.ThrownPotion pot = new net.minecraft.world.entity.projectile.ThrownPotion(world, at.x, at.y, at.z);
            //$$ pot.setItem(stack);
            //$$ pot.shoot(0.0D, -1.0D, 0.0D, 0.5F, 0.0F);
            //$$ world.addFreshEntity(pot);
            //#endif
            spawned.add(pot);
        }
    }

    private void potionResult() {
        boolean a = near.hasEffect(MobEffects.SLOWNESS), b = far.hasEffect(MobEffects.SLOWNESS);
        boolean c = nearNormal.hasEffect(MobEffects.SLOWNESS), d = farNormal.hasEffect(MobEffects.SLOWNESS);
        check(a && !b && c && d, "a 1/8 splash potion reaches a pig 0.3 blocks away but not one 1.5 away; a normal one both (1/8: " + a + ", " + b
                + "; normal: " + c + ", " + d + ")");
    }

    // ------------------------------------------------------------------ fishing

    private void cast(MinecraftServer server, ServerLevel world) {
        ServerPlayer p = player(server, world, "r6p_angler", S);
        // on the ring's edge, looking 30 degrees down into the pool (the hook leaves 0.3 blocks ahead, over the water)
        p.snapTo(POOL.getX() - 0.1D, SY + 1, POOL.getZ() + 1.0D, -90.0F, 30.0F);
        ItemStack rod = at(Items.FISHING_ROD, 1, K);
        p.setItemInHand(InteractionHand.MAIN_HAND, rod);
        rod.use(world, p, InteractionHand.MAIN_HAND);
        angler = p;
        hook = p.fishing;
        FishingHook h = hook;
        Vec3 v = h == null ? Vec3.ZERO : h.getDeltaMovement();
        check(h != null && Exporter.home(h) == K && v.length() > 0.05D && v.length() < 0.25D,
                "a 1/8 rod casts a 1/8 bobber at 1/8 of the speed (" + (h == null ? "none" : "home " + Exporter.home(h) + ", speed " + v.length()) + ")");
    }

    private void watchHook(int tick) {
        FishingHook h = hook;
        if (h == null || h.isRemoved()) return;
        ScaleFrame.State st = ScaleFrame.state(h);
        if (st == null || st.lattice() != K) return;
        if (tick > FISH_CHECK - 20) {
            minY = Math.min(minY, h.getY());
            maxY = Math.max(maxY, h.getY());
            if (h.isInWater()) bobTicks++;
        }
    }

    private void fishResult(ServerLevel world) {
        FishingHook h = hook;
        double surface = SY + 3.0D * S;
        // a bobbing hook sits at the surface and dips in and out of the water: it touched it, and stayed within 1/8 below the surface
        boolean floating = h != null && !h.isRemoved() && bobTicks > 0 && minY > surface - S && maxY < surface + S && h.getX() > POOL.getX()
                && h.getX() < POOL.getX() + 2;
        check(floating, "the 1/8 bobber floats in 1/8 water at its surface (" + (h == null ? "none" : "removed " + h.isRemoved() + ", "
                + bobTicks + "/20 ticks in water, y " + (minY - SY) + ".." + (maxY - SY) + " above the floor, surface " + (surface - SY) + ", x " + (h.getX() - POOL.getX()))
                + ")");
        if (h == null || h.isRemoved() || angler == null) return;
        String caught;
        try {
            ((FishingHookAccessorR6P) h).gb$r6pSetNibble(20);
            h.retrieve(angler.getMainHandItem());
            List<ItemEntity> items = world.getEntitiesOfClass(ItemEntity.class, new AABB(POOL).inflate(3.0D));
            boolean all = !items.isEmpty();
            StringBuilder s = new StringBuilder();
            for (ItemEntity e : items) {
                all &= ItemScale.of(e.getItem()) == K;
                s.append(e.getItem()).append(" ");
                spawned.add(e);
            }
            caught = all ? null : "caught " + s;
        } catch (RuntimeException e) {
            caught = "retrieve threw " + e;
        }
        check(caught == null, "what a 1/8 bobber catches comes out at 1/8" + (caught == null ? "" : " - " + caught));
    }

    // ------------------------------------------------------------------ cleanup

    private void cleanup(ServerLevel world, LatticeWorld w) {
        for (Entity e : spawned) if (!e.isRemoved()) e.discard();
        for (Pig p : pigs) {
            Bodies.setTestSize(p, null);
            p.discard();
        }
        if (hook != null && !hook.isRemoved()) hook.discard();
        if (angler != null) Bodies.setTestSize(angler, null);
        AABB a = boxA();
        SelfTest.forceArea(world, (int) a.minX, (int) a.minZ, (int) a.maxX, (int) a.maxZ, false);
        AABB b = SelfTestP3.worldBox(w, K, a.minX, a.minY, a.minZ, a.maxX, a.maxY, a.maxZ);
        SelfTest.forceArea(world, (int) Math.floor(b.minX), (int) Math.floor(b.minZ), (int) Math.floor(b.maxX), (int) Math.floor(b.maxZ), false);
        SelfTest.forceArea(world, SX - 4, SZ - 4, SX + 32, SZ + 16, false);
    }
}
