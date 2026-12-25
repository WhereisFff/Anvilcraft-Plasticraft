package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.client.button.MountedButtonAnimation;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BigRedButtonBlockEntity.class, priority = 1100)
abstract class ButtonAnimationMixin {
    @Inject(method = "clientTick", at = @At("TAIL"))
    private static void plasticraft$animateMountedBlock(Level level, BlockPos pos, BlockState state,
                                                      BigRedButtonBlockEntity button, CallbackInfo ci) {
        MountedButtonAnimation.tick(button, level, state);
    }

    @Inject(method = "setRemoved", at = @At("HEAD"))
    private void plasticraft$removeMountedAnimation(CallbackInfo ci) {
        BigRedButtonBlockEntity button = (BigRedButtonBlockEntity) (Object) this;
        Level level = button.getLevel();
        if (level != null && level.isClientSide()) {
            MountedButtonAnimation.remove(button);
        }
    }
}
