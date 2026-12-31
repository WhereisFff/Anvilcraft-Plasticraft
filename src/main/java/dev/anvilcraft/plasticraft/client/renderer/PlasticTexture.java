package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.anvilcraft.plasticraft.api.texture.GeneratedPlasticTexture;
import dev.anvilcraft.plasticraft.api.texture.PlasticSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** 外部纹理提供器不释放显存，创建纹理的图集或界面负责关闭它。 */
public final class PlasticTexture implements AutoCloseable {
    private final Identifier id;
    private final TextureResources resources;

    public PlasticTexture(Identifier id, NativeImage image) {
        this.id = id;
        this.resources = TextureResources.from2dImage(id::toString, image);
        try {
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(this.resources));
        } catch (RuntimeException | Error failure) {
            this.resources.close();
            throw failure;
        }
    }

    static PlasticTexture empty(Identifier id, int width, int height) {
        try (var image = new NativeImage(width, height, true)) {
            return new PlasticTexture(id, image);
        }
    }

    static NativeImage pixels(GeneratedPlasticTexture generated, List<PlasticSurface> surfaces, @Nullable MagneticOverlay overlay) {
        var image = new NativeImage(generated.layout().atlasWidth(), generated.layout().atlasHeight(), false);
        try {
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    image.setPixel(x, y, generated.argbAt(x, y));
                }
            }
            if (overlay != null) {
                overlay.apply(image, generated, surfaces);
            }
            return image;
        } catch (RuntimeException | Error failure) {
            image.close();
            throw failure;
        }
    }

    Identifier id() {
        return this.id;
    }

    public void upload(NativeImage image, int x, int y) {
        image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), this.resources.texture(), 0, 0, x, y);
    }

    @Override
    public void close() {
        Minecraft.getInstance().getTextureManager().release(this.id);
        this.resources.close();
    }
}
