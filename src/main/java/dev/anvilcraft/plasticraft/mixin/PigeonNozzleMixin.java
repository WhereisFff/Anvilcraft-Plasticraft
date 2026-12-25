package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.pigeonplus.recipe.NozzleJetRecipe;
import dev.anvilcraft.pigeonplus.util.NozzleExhaustUtil;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** 鸽+ 会在没有喷管时也检查推进剂，敞口锅仍应显示高热燃料的蓝焰。 */
@Pseudo
@Mixin(targets = "dev.anvilcraft.pigeonplus.util.NozzleExhaustUtil", remap = false)
abstract class PigeonNozzleMixin {
    @ModifyExpressionValue(
        method = "findRecipe",
        at = @At(value = "INVOKE", target = "Ldev/anvilcraft/pigeonplus/recipe/NozzleJetRecipe;"
            + "matches(Ldev/anvilcraft/pigeonplus/recipe/NozzleJetRecipe$Input;Lnet/minecraft/world/level/Level;)Z")
    )
    private static boolean plasticraft$requireNozzle(
        boolean matches, LargeCauldronBlockEntity cauldron, @Local NozzleJetRecipe recipe
    ) {
        if (!matches || recipe.fuel().value().right().orElse(null) != PlasticraftFluids.HIGH_HEAT_FUEL.get()) {
            return matches;
        }
        var level = cauldron.getLevel();
        return level != null && NozzleExhaustUtil.getNozzleFacing(level, cauldron.getBlockPos()) != null;
    }
}
