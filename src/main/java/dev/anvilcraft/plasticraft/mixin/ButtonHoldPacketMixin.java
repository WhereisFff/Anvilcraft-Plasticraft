package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.anvilcraft.plasticraft.button.ButtonDisplayPower;
import dev.anvilcraft.plasticraft.button.MountedButtonBlock;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.network.BigRedButtonHoldPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BigRedButtonHoldPacket.class, remap = false)
abstract class ButtonHoldPacketMixin {
    @Shadow
    public abstract BlockPos pos();

    @Shadow
    public abstract Vec3 hitLocation();

    @Inject(method = "canPress", at = @At("HEAD"), cancellable = true)
    private void plasticraft$verifyCap(Player player, CallbackInfoReturnable<Boolean> cir) {
        if (!player.isAlive() || player.isSpectator()
            || !(player.level().getBlockEntity(this.pos()) instanceof BigRedButtonBlockEntity button)
            || ButtonCaps.isBare(button.components())) {
            cir.setReturnValue(false);
            return;
        }
        var hit = ButtonCaps.visibleHit(player, button, this.hitLocation(), ButtonDisplayPower.get(button).isHeldBy(player));
        var mounted = MountedButtonBlock.get(button.components());
        cir.setReturnValue(hit != null && (mounted == null || !mounted.canAdjustWithHammer(player)
            || !ButtonCaps.isBaseHit(button.getBlockState(), player.level(), hit)));
    }
}
