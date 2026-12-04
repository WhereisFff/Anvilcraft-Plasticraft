package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.anvilcraft.plasticraft.entity.PlasticSurfaceUse;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 实体表面已选中生成格，积雪等可替换方块只参与原版生成高度的计算。 */
@Mixin(SpawnEggItem.class)
abstract class PlasticSpawnEggMixin {
    @ModifyExpressionValue(method = "useOn", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/shapes/VoxelShape;isEmpty()Z"))
    private boolean plasticraft$useSelectedCell(boolean empty, UseOnContext context) {
        return empty || context instanceof PlasticSurfaceUse;
    }
}
