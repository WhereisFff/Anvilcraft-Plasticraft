package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.entity.CauldronCover;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 监守者依靠振动积累愤怒，选敌时会跳过普通生物的可见性检查。 */
@Mixin(Warden.class)
abstract class WardenTargetMixin {
    @ModifyReturnValue(method = "canTargetEntity", at = @At("RETURN"))
    private boolean plasticraft$ignoreCoveredPlayer(boolean valid, @Nullable Entity target) {
        return valid && !(target instanceof Player player && CauldronCover.isHidden(player));
    }
}
