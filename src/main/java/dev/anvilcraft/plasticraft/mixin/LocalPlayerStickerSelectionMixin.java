package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.client.renderer.StickerSelection;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LocalPlayer.class)
abstract class LocalPlayerStickerSelectionMixin implements StickerSelection {
    @Unique
    private @Nullable Ray plasticraft$ray;

    @Override
    public @Nullable Ray plasticraft$stickerRay() {
        return plasticraft$ray;
    }

    @Override
    public void plasticraft$setStickerRay(@Nullable Ray ray) {
        plasticraft$ray = ray;
    }

}
