package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.entity.PlasticSurfaceUse;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Predicate;

/** 挂画的每个背衬格都可由贴合该面的塑料实体支撑。 */
@Mixin(HangingEntity.class)
abstract class PlasticPaintingSupportMixin {
    @ModifyArg(method = "survives", at = @At(value = "INVOKE",
        target = "Ljava/util/stream/Stream;filter(Ljava/util/function/Predicate;)Ljava/util/stream/Stream;"), index = 0)
    private Predicate<BlockPos> plasticraft$supportsPainting(Predicate<BlockPos> unsupported) {
        HangingEntity hanging = (HangingEntity) (Object) this;
        Direction face = hanging.getDirection();
        Level level = hanging.level();
        return pos -> unsupported.test(pos) && !PlasticSurfaceUse.supports(level, pos, face);
    }
}
