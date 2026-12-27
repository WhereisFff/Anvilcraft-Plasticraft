package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.plasticraft.recipe.EscapingVaporEffects;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** 直接授予等级时也可享受增幅。经验点换级已经计算过收益，必须跳过第二次抽取。 */
@Mixin(Player.class)
abstract class PlayerExperienceMixin {
    @Unique
    private boolean plasticraft$convertingPoints;

    @WrapOperation(
        method = "giveExperiencePoints",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;giveExperienceLevels(I)V")
    )
    private void plasticraft$convertPoints(Player player, int levels, Operation<Void> original) {
        plasticraft$convertingPoints = true;
        try {
            original.call(player, levels);
        } finally {
            plasticraft$convertingPoints = false;
        }
    }

    @ModifyVariable(method = "giveExperienceLevels", at = @At("HEAD"), argsOnly = true)
    private int plasticraft$directLevels(int levels) {
        return plasticraft$convertingPoints ? levels : EscapingVaporEffects.amplify((Player) (Object) this, levels);
    }
}
