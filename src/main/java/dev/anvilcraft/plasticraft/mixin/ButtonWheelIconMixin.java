package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.plasticraft.client.button.ButtonWheelIconPreview;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "dev.dubhe.anvilcraft.client.gui.screen.HammerWheelIcon", remap = false)
abstract class ButtonWheelIconMixin {
    @WrapOperation(method = {"bounds", "render"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/ClientLevel;getBlockEntity(Lnet/minecraft/core/BlockPos;)"
            + "Lnet/minecraft/world/level/block/entity/BlockEntity;"))
    private @Nullable BlockEntity plasticraft$previewButton(
        ClientLevel level, BlockPos pos, Operation<@Nullable BlockEntity> original
    ) {
        return ButtonWheelIconPreview.resolve(pos, original.call(level, pos));
    }
}
