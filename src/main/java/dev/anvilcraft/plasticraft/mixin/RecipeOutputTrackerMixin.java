package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.lib.v2.recipe.cache.item.ICacheElement;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.recipe.CauldronImpactRecipeProcessor;
import dev.dubhe.anvilcraft.recipe.anvil.util.RecipeOutputTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 压缩配方只能识别当前大锅为撞击前产物建立的输入视图。 */
@Mixin(RecipeOutputTracker.class)
abstract class RecipeOutputTrackerMixin {
    @ModifyReturnValue(method = "isRecipeOutput", at = @At("RETURN"))
    private static boolean plasticraft$acceptPriorOutput(boolean original, ICacheElement element, Level level, BlockPos pos) {
        return original || CauldronImpactRecipeProcessor.activeRecipeTarget() instanceof UniversalPlasticEntity pot
            && pot.level() == level && pos.equals(CauldronImpactRecipeProcessor.activeRecipeTargetCell())
            && pot.isLargeRecipeOutput(element.getSource());
    }
}
