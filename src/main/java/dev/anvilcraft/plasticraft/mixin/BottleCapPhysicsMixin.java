package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.button.MountedBottleCap;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BigRedButtonBlockEntity.class)
abstract class BottleCapPhysicsMixin extends BlockEntity implements MountedBottleCap.Holder {
    @Unique
    private final MountedBottleCap plasticraft$cap = new MountedBottleCap((BigRedButtonBlockEntity) (Object) this);

    protected BottleCapPhysicsMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public MountedBottleCap plasticraft$bottleCap() {
        return this.plasticraft$cap;
    }

    @ModifyVariable(method = "setPressed", at = @At("HEAD"), argsOnly = true)
    private boolean plasticraft$includeEntityPressure(boolean handPressed) {
        return this.plasticraft$cap.pressed(handPressed);
    }

    @Inject(method = "clientTick", at = @At("TAIL"))
    private static void plasticraft$animateCap(Level level, BlockPos pos, BlockState state,
                                               BigRedButtonBlockEntity button, CallbackInfo ci) {
        MountedBottleCap.get(button).tick();
    }

    @Override
    public boolean triggerEvent(int id, int value) {
        if (id != MountedBottleCap.TRAVEL_EVENT) {
            return super.triggerEvent(id, value);
        }
        if (this.level != null && this.level.isClientSide()) {
            this.plasticraft$cap.syncProgress(value / 255f);
        }
        return true;
    }
}
