//#if MC < 1.20.5
//$$ package gulliverblocks.version.classic;
//$$
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.core.registries.BuiltInRegistries;
//$$ import net.minecraft.server.level.ServerPlayer;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.EquipmentSlot;
//$$ import net.minecraft.world.entity.Mob;
//$$ import net.minecraft.world.entity.SlotAccess;
//$$ import net.minecraft.world.entity.ai.attributes.Attribute;
//$$ import net.minecraft.world.entity.ai.attributes.AttributeModifier;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import net.minecraft.world.entity.projectile.AbstractArrow;
//$$ import net.minecraft.world.entity.projectile.Projectile;
//$$ import net.minecraft.world.entity.projectile.ThrownTrident;
//$$ import net.minecraft.world.food.FoodData;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.item.ProjectileWeaponItem;
//$$ import net.minecraft.world.item.enchantment.EnchantmentHelper;
//$$ import net.minecraft.world.level.ChunkPos;
//$$ import net.minecraft.world.level.Level;
//$$ import net.minecraft.world.level.gameevent.GameEvent;
//$$ import net.minecraft.world.phys.AABB;
//$$ import org.jspecify.annotations.Nullable;
//$$
//$$ import java.util.function.BiConsumer;
//$$ import java.util.function.Consumer;
//$$ import java.util.function.Supplier;
//$$
//$$ /** Vanilla methods that came after 1.20.1, for the callers the remap points here (what they answer is the newer versions' rule). */
//$$ public final class Old {
//$$     private Old() {}
//$$
//$$     /** {@code Player.blockInteractionRange}: 4.5 blocks, 5 in creative (Forge: its reach attribute). */
//$$     public static double reach(Player p) {
        //#if FORGE
//$$         return gulliverblocks.matter.ItemUse.reach(p, p.getBlockReach());
        //#else
//$$         return gulliverblocks.matter.ItemUse.reach(p, (p.isCreative() ? 5.0D : 4.5D) * gulliverblocks.api.Bodies.external(p)); // Gulliver scales the reach with the size
        //#endif
//$$     }
//$$
//$$     /** {@code Player.canInteractWithBlock}: the eye within the reach plus a buffer of the block's box. */
//$$     public static boolean canInteract(Player p, BlockPos pos, double buffer) {
//$$         double r = reach(p) + buffer;
//$$         return new AABB(pos).distanceToSqr(p.getEyePosition()) < r * r;
//$$     }
//$$
//$$     /** {@code LivingEntity.getWeaponItem} with Lilliput's holding law: nothing when the body can't hold what is in its hand. */
//$$     public static ItemStack weaponOf(net.minecraft.world.entity.LivingEntity body) {
//$$         ItemStack main = body.getMainHandItem();
//$$         boolean usable = body instanceof Player ? main.isEmpty() || gulliverblocks.item.ItemLaws.canHold(body, main) : gulliverblocks.matter.MobGear.usable(body, main);
//$$         return usable ? main : ItemStack.EMPTY;
//$$     }
//$$
//$$     private static final java.util.Map<ItemStack, java.lang.ref.WeakReference<net.minecraft.world.entity.LivingEntity>> DRAWN = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
//$$
//$$     /** This body starts using this stack (a crossbow's charge time depends on it). */
//$$     public static void draws(ItemStack stack, net.minecraft.world.entity.LivingEntity user) {
//$$         if (stack.getItem() instanceof net.minecraft.world.item.CrossbowItem) DRAWN.put(stack, new java.lang.ref.WeakReference<>(user));
//$$     }
//$$
//$$     public static net.minecraft.world.entity.@Nullable LivingEntity drawer(ItemStack stack) {
//$$         var user = DRAWN.get(stack);
//$$         return user == null ? null : user.get();
//$$     }
//$$
//$$     public static int chargeDuration(ItemStack stack, net.minecraft.world.entity.LivingEntity user) {
//$$         draws(stack, user);
//$$         return net.minecraft.world.item.CrossbowItem.getChargeDuration(stack);
//$$     }
//$$
//$$     public static String name(GameEvent event) {
//$$         return String.valueOf(BuiltInRegistries.GAME_EVENT.getKey(event));
//$$     }
//$$
//$$     public static void forEachModifier(ItemStack stack, EquipmentSlot slot, BiConsumer<Attribute, AttributeModifier> each) {
//$$         stack.getAttributeModifiers(slot).forEach(each);
//$$     }
//$$
//$$     /** {@code Projectile.getWeaponItem} for a mob's arrow: the launcher in its hands (arrows don't remember it yet). */
//$$     public static @Nullable ItemStack weapon(Projectile projectile, Mob mob) {
//$$         if (!(projectile instanceof AbstractArrow) || projectile instanceof ThrownTrident) return null;
//$$         if (mob.getMainHandItem().getItem() instanceof ProjectileWeaponItem) return mob.getMainHandItem();
//$$         return mob.getOffhandItem().getItem() instanceof ProjectileWeaponItem ? mob.getOffhandItem() : null;
//$$     }
//$$
//$$     /** {@code AbstractArrow.getPickupItemStackOrigin}: the arrow makes its item when it is asked. */
//$$     public static ItemStack pickup(AbstractArrow arrow) {
//$$         return ((gulliverblocks.mixin.projectile.ArrowPickupInvokerClassic) arrow).gb$pickupItem();
//$$     }
//$$
//$$     /** Whether this player is sent that chunk. */
//$$     public static boolean sees(ServerPlayer player, ChunkPos at) {
//$$         ChunkPos here = player.chunkPosition();
//$$         return net.minecraft.server.level.ChunkMap.isChunkInRange(at.x, at.z, here.x, here.z, player.server.getPlayerList().getViewDistance());
//$$     }
//$$
//$$     public static SlotAccess slotAccess(Supplier<ItemStack> get, Consumer<ItemStack> set) {
//$$         return new SlotAccess() {
//$$             @Override
//$$             public ItemStack get() {
//$$                 return get.get();
//$$             }
//$$
//$$             @Override
//$$             public boolean set(ItemStack stack) {
//$$                 set.accept(stack);
//$$                 return true;
//$$             }
//$$         };
//$$     }
//$$
//$$     /** The MINING_EFFICIENCY attribute: the efficiency enchantment's bonus. */
//$$     public static float miningEfficiency(Player p) {
//$$         int level = p.getMainHandItem().isEmpty() ? 0 : EnchantmentHelper.getBlockEfficiency(p);
//$$         return level > 0 ? level * level + 1 : 0.0F;
//$$     }
//$$
//$$     /** Feeds exactly this nutrition and saturation (a food of the newer versions has its saturation as points). */
//$$     public static void feed(FoodData data, int nutrition, float saturation) {
//$$         data.eat(nutrition, 0.0F);
//$$         data.setSaturation(Math.min(data.getSaturationLevel() + saturation, data.getFoodLevel()));
//$$     }
//$$
//$$     /** A normal arrow made from an arrow item, as a bow makes it (the self-tests' arrow without owner). */
//$$     public static net.minecraft.world.entity.projectile.Arrow arrow(Level level, double x, double y, double z, ItemStack stack) {
//$$         var shooter = new net.minecraft.world.entity.decoration.ArmorStand(level, x, y, z);
//$$         var arrow = (net.minecraft.world.entity.projectile.Arrow) ((net.minecraft.world.item.ArrowItem) stack.getItem()).createArrow(level, stack, shooter);
//$$         arrow.setOwner(null);
//$$         arrow.setPos(x, y, z);
//$$         return arrow;
//$$     }
//$$
//$$     /** Somebody, where vanilla asks for a player it only looks at (self-tests). */
//$$     public static Player bystander(Level level) {
//$$         return new ServerPlayer(level.getServer(), (net.minecraft.server.level.ServerLevel) level, new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("bystander".getBytes()), "bystander"));
//$$     }
//$$
//$$     public static void encode(net.minecraft.network.FriendlyByteBuf buf, net.minecraft.network.protocol.Packet<?> packet) {
//$$         packet.write(buf);
//$$     }
//$$
//$$     /** Nobody, for a clip context: 1.20.1 asks for an entity (Forge takes none; on Fabric a marker far below everything). */
//$$     public static @Nullable Entity nobody(Level level) {
        //#if FORGE
//$$         return null;
        //#else
//$$         Entity e = new net.minecraft.world.entity.Marker(net.minecraft.world.entity.EntityType.MARKER, level);
//$$         e.setPosRaw(0.0D, -1.0E7D, 0.0D);
//$$         return e;
        //#endif
//$$     }
//$$ }
//#endif
