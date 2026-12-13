package gulliverblocks.mixin.item;

import gulliverblocks.item.ScaledRecipes;
//#if MC >= 1.20.5
import net.minecraft.world.item.crafting.RecipeHolder;
//#endif
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * The recipe wrapper (DESIGN.md 11.1): one-scale inputs are matched without
 * their scale, mixed scales match nothing. Both lookups that test recipes
 * (with a hinted recipe and the plain one) are wrapped.
 */
@Mixin(RecipeManager.class)
public abstract class MixinRecipeManager {
    //#if MC >= 1.20.5
    private static final String HINTED = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/crafting/RecipeHolder;)Ljava/util/Optional;";
    //#else
    //$$ private static final String HINTED = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;Lnet/minecraft/resources/Identifier;)Ljava/util/Optional;";
    //#endif
    private static final String PLAIN = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;";

    @Inject(method = {HINTED}, at = @At("HEAD"), cancellable = true)
    //#if MC >= 1.20.5
    private void gb$mixedHinted(RecipeType<?> type, RecipeInput input, Level level, RecipeHolder<?> hint, CallbackInfoReturnable<Optional<?>> cir) {
    //#else
    //$$ private void gb$mixedHinted(RecipeType<?> type, RecipeInput input, Level level, net.minecraft.resources.Identifier hint, CallbackInfoReturnable<Optional<?>> cir) {
    //#endif
        if (ScaledRecipes.scaleOf(input) == ScaledRecipes.MIXED) cir.setReturnValue(Optional.empty());
    }

    @Inject(method = {PLAIN}, at = @At("HEAD"), cancellable = true)
    private void gb$mixedPlain(RecipeType<?> type, RecipeInput input, Level level, CallbackInfoReturnable<Optional<?>> cir) {
        if (ScaledRecipes.scaleOf(input) == ScaledRecipes.MIXED) cir.setReturnValue(Optional.empty());
    }

    @ModifyVariable(method = {HINTED, PLAIN}, at = @At("HEAD"), argsOnly = true)
    private RecipeInput gb$strip(RecipeInput input) {
        return ScaledRecipes.strip(input);
    }
    //#if MC < 1.21.2
    //$$
    //$$ /** Before 1.21.2 the smithing table asks for every matching recipe: none for mixed scales either. */
    //$$ private static final String ALL = "getRecipesFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;)Ljava/util/List;";
    //$$
    //$$ @Inject(method = {ALL}, at = @At("HEAD"), cancellable = true)
    //$$ private void gb$mixedAll(RecipeType<?> type, RecipeInput input, Level level, CallbackInfoReturnable<java.util.List<?>> cir) {
    //$$     if (ScaledRecipes.scaleOf(input) == ScaledRecipes.MIXED) cir.setReturnValue(java.util.List.of());
    //$$ }
    //$$
    //$$ @ModifyVariable(method = {ALL}, at = @At("HEAD"), argsOnly = true)
    //$$ private RecipeInput gb$stripAll(RecipeInput input) {
    //$$     return ScaledRecipes.strip(input);
    //$$ }
    //#endif
}
