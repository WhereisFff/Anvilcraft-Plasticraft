package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.anvilcraft.plasticraft.entity.PlasticSurfaceUse;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 展示框沿原版方向检查与塑料实体表面的接触。 */
@Mixin(ItemFrame.class)
abstract class PlasticItemFrameSupportMixin {
    @ModifyExpressionValue(method = "survives", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/block/state/BlockState;isSolid()Z"))
    private boolean plasticraft$supportsFrame(boolean original) {
        if (original) {
            return true;
        }
        ItemFrame frame = (ItemFrame) (Object) this;
        Direction face = frame.getDirection();
        BlockPos pos = frame.getPos();
        Direction towardSupport = face.getOpposite();
        if (PlasticFaceSupport.hasAdjacent(frame.level(), pos, towardSupport)) {
            return true;
        }
        // 两个相邻格共用同一接触平面，从展示框所在格即可用整数坐标检查该面所在区段。
        return face != Direction.UP && PlasticFaceSupport.mayContact(frame.level(), pos, towardSupport)
            && PlasticSurfaceUse.supports(frame.level(), pos.relative(towardSupport), face);
    }
}
