package dev.anvilcraft.plasticraft.client.renderer;

import dev.dubhe.anvilcraft.client.init.ModRenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.function.Function;

/** 为运行时生成纹理复用 AnvilCraft 标准塑料预览着色器。 */
public final class PlasticPreviewRenderTypes {
    public static RenderType coloredQuads() {
        return RenderTypes.debugQuads();
    }

    private static final Function<Identifier, RenderType> MOLDED_PREVIEW = Util.memoize(texture ->
        RenderType.create("anvilcraftplasticraft:molded_plastic_preview",
            RenderSetup.builder(ModRenderPipelines::coloredOverlay).useLightmap().sortOnUpload()
                .withTexture("Sampler0", texture).createRenderSetup())
    );

    private PlasticPreviewRenderTypes() {
    }

    public static RenderType moldedPreview(Identifier texture) {
        return MOLDED_PREVIEW.apply(texture);
    }
}
