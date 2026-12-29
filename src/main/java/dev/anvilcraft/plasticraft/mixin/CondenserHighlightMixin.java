package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.lib.v2.cube.client.CubeHighlightEvents;
import dev.anvilcraft.plasticraft.block.CondenserTowerBlock;
import dev.anvilcraft.plasticraft.client.selection.MachineBlockSelection;
import net.neoforged.neoforge.client.event.ExtractBlockOutlineRenderStateEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CubeHighlightEvents.class, remap = false)
abstract class CondenserHighlightMixin {
    @Inject(method = "highlight", at = @At("HEAD"), cancellable = true)
    private static void plasticraft$skipPartOutline(ExtractBlockOutlineRenderStateEvent event, CallbackInfo callback) {
        if (event.getBlockState().getBlock() instanceof CondenserTowerBlock && MachineBlockSelection.condenserOutline() != null) {
            callback.cancel();
        }
    }
}
