package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.anvilcraft.lib.v2.recipe.InWorldRecipe;
import dev.anvilcraft.lib.v2.recipe.util.InWorldRecipeContext;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.recipe.MoldedLargeCauldronFluidRecipes;
import dev.anvilcraft.plasticraft.recipe.PlasticMeltRecipeColor;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import dev.dubhe.anvilcraft.recipe.FluidMixingRecipe;
import dev.dubhe.anvilcraft.recipe.anvil.predicate.block.HasCauldron;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

import java.util.List;
import java.util.stream.Stream;

/** 在本体大锅结算前锁定实际扣除的熔体和产物颜色。 */
@Mixin(LargeCauldronBlockEntity.class)
abstract class LargeCauldronBlockEntityMixin {
    @ModifyReturnValue(method = "findSourceTank", at = @At("RETURN"))
    private static int plasticraft$selectMelt(int selected, List<FluidStack> layers, HasCauldron predicate) {
        if (selected >= 0 && layers.get(selected).getAmount() < predicate.consume() && PlasticMaterial.isMelt(layers.get(selected))) {
            return MoldedLargeCauldronFluidRecipes.sourceLayer(layers, predicate);
        }
        return selected;
    }

    @ModifyExpressionValue(
        method = "triggerOneRecipe",
        at = @At(value = "INVOKE", target = "Ldev/anvilcraft/lib/v2/recipe/InWorldRecipe;"
            + "matches(Ldev/anvilcraft/lib/v2/recipe/util/InWorldRecipeContext;Lnet/minecraft/world/level/Level;)Z")
    )
    private static boolean plasticraft$checkDye(
        boolean matched, @Local InWorldRecipeContext context, @Local RecipeHolder<InWorldRecipe> holder,
        @Local(argsOnly = true) ItemStack input
    ) {
        if (!matched) {
            return false;
        }
        var color = plasticraft$dye(holder, input);
        if (color == null || PlasticMeltRecipeColor.canDyeLargeCauldron(context, color)) {
            return true;
        }
        // 本体会在同一上下文里继续匹配下一候选，必须先退还本次预留的染料和流体。
        var stack = context.getStack();
        while (!stack.isEmpty()) {
            context.pop(stack.getLast());
        }
        return false;
    }

    @WrapOperation(
        method = "previewGroup",
        at = @At(value = "FIELD",
            target = "Ldev/dubhe/anvilcraft/block/entity/LargeCauldronBlockEntity$PreviewState;usedPrimarySlot:Z")
    )
    private boolean plasticraft$previewDye(
        @Coerce Object state, Operation<Boolean> original, @Local RecipeHolder<InWorldRecipe> holder,
        @Local(argsOnly = true, ordinal = 2) List<ItemStack> source, @Local(argsOnly = true, ordinal = 0) int slot
    ) {
        if (!original.call(state)) {
            return false;
        }
        DyeColor color = plasticraft$dye(holder, source.get(slot));
        if (color == null) {
            return true;
        }
        // 预览逐次消耗模拟库存，液层也要同步染色，否则下一次仍会认领相同的染料。
        var recipe = holder.value();
        var layers = ((LargeCauldronPreviewAccessor) state).plasticraft$getFluids();
        var predicates = Stream.concat(recipe.nonConflicting().stream(), recipe.conflicting().stream());
        var check = predicates.filter(HasCauldron.class::isInstance).map(HasCauldron.class::cast).findFirst().orElse(null);
        if (check == null) {
            return true;
        }
        int layer = MoldedLargeCauldronFluidRecipes.sourceLayer(layers, check);
        return layer >= 0 && PlasticMeltRecipeColor.recolorLayer(layers, layer, color);
    }

    @Unique
    private static @Nullable DyeColor plasticraft$dye(RecipeHolder<InWorldRecipe> holder, ItemStack input) {
        var id = holder.id();
        if (!id.getNamespace().equals(AnvilcraftPlasticraft.MOD_ID) || !id.getPath().startsWith("solid_liquid/dye_")) {
            return null;
        }
        return input.getItem() instanceof DyeItem dye ? dye.getDyeColor() : null;
    }

    @WrapOperation(
        method = "tryProcessFluidMixingRecipe",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/recipe/FluidMixingRecipe;getItemResults()Ljava/util/List;")
    )
    private List<ItemStack> plasticraft$coloredResults(
        FluidMixingRecipe recipe, Operation<List<ItemStack>> original,
        @Local(ordinal = 0) List<FluidStack> before, @Local(ordinal = 1) List<FluidStack> after,
        @Share("layers") LocalRef<List<FluidStack>> layers, @Share("outputs") LocalRef<List<ItemStack>> outputs
    ) {
        // 每个候选配方有独立的模拟结果。仅同一候选的容量检查和最终入库共用上色后的副本。
        if (layers.get() != after) {
            List<ItemStack> results = original.call(recipe);
            if (results.stream().anyMatch(stack -> PlasticMaterial.fromGranule(stack).isPresent())) {
                results = results.stream().map(stack -> PlasticMeltRecipeColor.mixedOutput(stack, before, after)).toList();
            }
            layers.set(after);
            outputs.set(results);
        }
        return outputs.get();
    }
}
