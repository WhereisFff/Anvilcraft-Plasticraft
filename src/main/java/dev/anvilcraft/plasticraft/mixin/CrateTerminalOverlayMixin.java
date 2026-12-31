package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.molding.product.storage.CrateTerminals;
import dev.dubhe.anvilcraft.client.support.TerminalRemoteOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.UUID;

@Mixin(value = TerminalRemoteOverlay.class, remap = false)
abstract class CrateTerminalOverlayMixin {
    @ModifyReturnValue(method = "storageIdOf", at = @At("RETURN"))
    private static @Nullable UUID plasticraft$hover(@Nullable UUID original, ItemStack stack) {
        UUID id = CrateTerminals.id(stack);
        var client = Minecraft.getInstance();
        if (id == null || client.player == null || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
            || FloatingScreens.isHost(screen) || !screen.getMenu().getCarried().isEmpty()) {
            return original;
        }
        return CrateTerminals.find(client.player, id).isEmpty() ? original : id;
    }
}
