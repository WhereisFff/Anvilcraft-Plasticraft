package dev.anvilcraft.plasticraft.client.button;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.client.renderer.StickerRenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

public final class MountedButtonItemModel extends BlockEntityWithoutLevelRenderer {
    private static @Nullable MountedButtonItemModel instance;

    private MountedButtonItemModel(Minecraft client) {
        super(client.getBlockEntityRenderDispatcher(), client.getEntityModels());
    }

    public static MountedButtonItemModel getInstance() {
        if (instance == null) {
            instance = new MountedButtonItemModel(Minecraft.getInstance());
        }
        return instance;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers,
                             int light, int overlay) {
        var target = StickerRenderTarget.forItem(context);
        BigRedButtonBlockEntityRenderer.model(BigRedButtonBlockEntityRenderer.BASE, pose, buffers, light, overlay, target);
        BigRedButtonBlockEntityRenderer.renderCap(stack.getComponents(), null,
            Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false),
            pose, buffers, light, overlay, context == ItemDisplayContext.GUI, target);
    }
}
