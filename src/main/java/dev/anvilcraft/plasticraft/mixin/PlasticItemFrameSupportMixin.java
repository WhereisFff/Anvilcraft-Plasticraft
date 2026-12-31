package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.entity.PlasticSurfaceUse;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 展示框沿原版方向检查与塑料实体表面的接触。 */
@Mixin(ItemFrame.class)
abstract class PlasticItemFrameSupportMixin {
    @Redirect(method = "survives", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/block/state/BlockState;isSolid()Z"))
    private boolean plasticraft$supportsFrame(BlockState state) {
        ItemFrame frame = (ItemFrame) (Object) this;
        Direction face = frame.getDirection();
        return state.isSolid() || PlasticSurfaceUse.supports(frame.level(), frame.getPos().relative(face.getOpposite()), face);
    }
}
