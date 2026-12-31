package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.recipe.GasEnvironment;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 缩短首次及后续火焰更新间隔，蔓延方向、天气与游戏规则仍由火焰方块判定。 */
@Mixin(FireBlock.class)
abstract class FireBlockMixin {
    private static final String DELAY = "Lnet/minecraft/world/level/block/FireBlock;getFireTickDelay(Lnet/minecraft/util/RandomSource;)I";

    @ModifyExpressionValue(method = "onPlace", at = @At(value = "INVOKE", target = DELAY))
    private int plasticraft$firstTick(int delay, @Local(argsOnly = true) Level level, @Local(argsOnly = true) BlockPos pos) {
        return level instanceof ServerLevel server && GasEnvironment.OIL.contains(server, pos) ? delay / 10 : delay;
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = DELAY))
    private int plasticraft$spread(int delay, @Local(argsOnly = true) ServerLevel level, @Local(argsOnly = true) BlockPos pos) {
        return GasEnvironment.OIL.contains(level, pos) ? delay / 10 : delay;
    }
}
