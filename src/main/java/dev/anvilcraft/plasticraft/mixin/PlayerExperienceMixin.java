package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.plasticraft.init.PlasticraftTriggers;
import dev.anvilcraft.plasticraft.recipe.EscapingVaporEffects;
import dev.anvilcraft.plasticraft.recipe.GasEnvironment;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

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

    @WrapMethod(method = "giveExperienceLevels")
    private void plasticraft$gainLevels(int levels, Operation<Void> original) {
        Player player = (Player) (Object) this;
        int before = player.experienceLevel;
        original.call(plasticraft$convertingPoints ? levels : EscapingVaporEffects.amplify(player, levels));
        // 等级事件可以修改或取消本次收益，只按结算后实际跨过的等级判定。
        if (before < 2027 && player.experienceLevel >= 2027 && player instanceof ServerPlayer serverPlayer
            && !player.isSpectator() && GasEnvironment.EXPERIENCE.contains(serverPlayer.serverLevel(), player.blockPosition())) {
            PlasticraftTriggers.EXPERIENCE_VAPOR.get().trigger(serverPlayer);
        }
    }
}
