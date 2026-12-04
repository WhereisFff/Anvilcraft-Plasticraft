package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.entity.PlasticSurfaceUse;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.decoration.HangingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 挂画的每个背衬格都可由贴合该面的塑料实体支撑。 */
@Mixin(HangingEntity.class)
abstract class PlasticPaintingSupportMixin {
    @ModifyReturnValue(method = "lambda$survives$2", at = @At("RETURN"))
    private boolean plasticraft$supportsPainting(boolean supported, BlockPos pos) {
        HangingEntity hanging = (HangingEntity) (Object) this;
        return supported || PlasticSurfaceUse.supports(hanging.level(), pos, hanging.getDirection());
    }
}
