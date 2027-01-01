package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.platform.NativeImage;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.api.texture.GeneratedPlasticTexture;
import dev.anvilcraft.plasticraft.api.texture.PlasticBaseTextureSet;
import dev.anvilcraft.plasticraft.api.texture.PlasticColorPalette;
import dev.anvilcraft.plasticraft.api.texture.PlasticSurface;
import dev.anvilcraft.plasticraft.api.texture.PlasticTextureCache;
import dev.anvilcraft.plasticraft.api.texture.PlasticTextureGenerator;
import dev.anvilcraft.plasticraft.api.texture.PlasticTextureInput;
import dev.anvilcraft.plasticraft.api.texture.PlasticTextureLayout;
import dev.anvilcraft.plasticraft.item.CreativeColorVariantItem;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 运行时制品共享的 CPU 生成结果与 GPU 动态纹理生命周期。
 *
 * <p>形状、材质和磁化状态相同的十六种颜色共享图集。只上传首次使用的颜色行。</p>
 */
public final class DynamicPlasticTextureManager implements ResourceManagerReloadListener {
    public static final DynamicPlasticTextureManager INSTANCE = new DynamicPlasticTextureManager();

    private final Map<AtlasKey, ColorAtlas> atlases = new HashMap<>();
    private final Map<AtlasKey, Map<DyeColor, Identifier>> oversizedTextures = new HashMap<>();
    private final Map<PlasticMaterial, ResourceInputs> resources = new HashMap<>();
    private @Nullable MagneticOverlay magneticOverlay;

    @Nullable MagneticOverlay magneticOverlay() {
        return this.magneticOverlay;
    }

    private DynamicPlasticTextureManager() {
    }

    /**
     * 取得制品纹理及其在堆叠图集中的颜色行。
     *
     * <p>只有真正被请求到的颜色才会生成并上传对应行，避免首次见到新形状时付出十六倍的生成开销。</p>
     */
    public synchronized MoldedTextureRef textureRef(MoldedPlasticData data, boolean magnetized) {
        return this.textureRef(data, magnetized, PlasticMeltColor.get(data.materialView()));
    }

    synchronized MoldedTextureRef textureRef(MoldedPlasticData data, boolean magnetized, DyeColor color) {
        return this.textureRef(data.materialView(), data.plasticSurfaces(), data.textureLayout(), data.shapeHash(), magnetized, color);
    }

    synchronized MoldedTextureRef textureRef(FluidStack melt, List<PlasticSurface> surfaces, PlasticTextureLayout layout,
                                             String shapeHash, boolean magnetized, DyeColor color) {
        PlasticMaterial resolved = PlasticMaterial.fromMeltOrNull(melt);
        PlasticMaterial material = resolved == null ? PlasticMaterial.UNIVERSAL : resolved;
        ResourceInputs currentResources = this.loadResources(material);
        AtlasKey key = new AtlasKey(
            shapeHash,
            material,
            magnetized,
            currentResources.baseHash,
            currentResources.paletteHash
        );
        // 无色板的材质与颜色无关，只需单行；行数必须与 paletteRow 的取值域一致。
        int rowCount = material.hasPalette() ? CreativeColorVariantItem.CREATIVE_COLOR_ORDER.size() : 1;
        int paletteRow = material.hasPalette() ? CreativeColorVariantItem.paletteRow(color) : 0;

        // 安全阀：堆叠后的高度超过生成器上限时退回逐色单张纹理，复杂形状不会因为超限抛异常。
        if (layout.atlasHeight() * rowCount > PlasticTextureGenerator.MAX_ATLAS_SIZE) {
            Identifier oversized = this.oversizedTextures
                .computeIfAbsent(key, ignored -> new HashMap<>())
                .computeIfAbsent(color, ignored -> this.createOversizedTexture(
                    key,
                    surfaces,
                    color,
                    currentResources,
                    paletteRow
                ));
            return new MoldedTextureRef(oversized, 0, 1);
        }

        ColorAtlas atlas = this.atlases.get(key);
        if (atlas == null) {
            atlas = createAtlas(key, layout, rowCount);
            this.atlases.put(key, atlas);
        }
        if (!atlas.hasRow(paletteRow)) {
            var generated = this.generate(shapeHash, surfaces, material, currentResources, paletteRow);
            atlas.fillRow(paletteRow, generated, magnetized ? this.magneticOverlay : null);
        }
        return new MoldedTextureRef(atlas.id, paletteRow, rowCount);
    }

    /** 只需要纹理标识、不关心颜色行的调用方入口（物品模型、实体渲染器纹理契约）。 */
    public Identifier texture(MoldedPlasticData data) {
        return this.textureRef(data, false).texture();
    }

    @Override
    public synchronized void onResourceManagerReload(ResourceManager resourceManager) {
        this.clear();
        this.magneticOverlay = MagneticOverlay.load(resourceManager);
    }

    public synchronized void clear() {
        MoldingAtlas.clear();
        Minecraft minecraft = Minecraft.getInstance();
        for (ColorAtlas atlas : this.atlases.values()) {
            minecraft.getTextureManager().release(atlas.id);
        }
        for (Map<DyeColor, Identifier> byColor : this.oversizedTextures.values()) {
            for (Identifier texture : byColor.values()) {
                minecraft.getTextureManager().release(texture);
            }
        }
        this.atlases.clear();
        this.oversizedTextures.clear();
        this.resources.clear();
    }

    private static ColorAtlas createAtlas(AtlasKey key, PlasticTextureLayout layout, int rowCount) {
        // 按满尺寸分配，未填充的行保持透明；calloc 保证未生成的行不会读到未初始化内存。
        NativeImage image = new NativeImage(
            layout.atlasWidth(),
            layout.atlasHeight() * rowCount,
            true
        );
        Identifier id = key.textureId();
        DynamicTexture texture = new DynamicTexture(id::toString, image);
        Minecraft.getInstance().getTextureManager().register(id, texture);
        return new ColorAtlas(id, texture, layout.atlasHeight(), rowCount);
    }

    private Identifier createOversizedTexture(
        AtlasKey key,
        List<PlasticSurface> surfaces,
        DyeColor color,
        ResourceInputs resourceInputs,
        int paletteRow
    ) {
        var generated = this.generate(key.shapeHash, surfaces, key.material, resourceInputs, paletteRow);
        Identifier id = key.textureId().withSuffix("_" + color.getName());
        var image = new NativeImage(generated.layout().atlasWidth(), generated.layout().atlasHeight(), false);
        try {
            PlasticTextureSpriteSource.writePixels(image, 0, generated, key.magnetized ? this.magneticOverlay : null);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, image));
            return id;
        } catch (RuntimeException | Error failure) {
            image.close();
            throw failure;
        }
    }

    private GeneratedPlasticTexture generate(
        String shapeHash,
        List<PlasticSurface> surfaces,
        PlasticMaterial material,
        ResourceInputs resourceInputs,
        int paletteRow
    ) {
        PlasticTextureInput input = new PlasticTextureInput(
            PlasticTextureGenerator.VERSION,
            shapeHash,
            surfaces,
            material.baseTexture(16).toString(),
            resourceInputs.baseHash,
            material.hasPalette() ? material.paletteTexture().toString() : "none",
            resourceInputs.paletteHash,
            paletteRow
        );
        return PlasticTextureCache.getOrGenerate(
            input,
            () -> {
                if (!resourceInputs.available(material)) return PlasticTextureGenerator.placeholder(input);
                return material.isTransparent()
                    ? PlasticTextureGenerator.generateTransparent(input, resourceInputs.bases, resourceInputs.palette)
                    : PlasticTextureGenerator.generate(input, resourceInputs.bases, resourceInputs.palette);
            }
        );
    }

    private ResourceInputs loadResources(PlasticMaterial material) {
        ResourceInputs cached = this.resources.get(material);
        if (cached != null) return cached;
        ResourceInputs loadedResources;
        try {
            ResourceManager manager = Minecraft.getInstance().getResourceManager();
            PlasticTextureResourceLoader.LoadedResources loaded = PlasticTextureResourceLoader.load(
                manager,
                material
            );
            loadedResources = new ResourceInputs(
                loaded.bases(),
                loaded.palette(),
                loaded.baseHash(),
                loaded.paletteHash()
            );
        } catch (IOException | IllegalArgumentException exception) {
            AnvilcraftPlasticraft.LOGGER.error(
                "Unable to load dynamic plastic texture resources; using placeholders",
                exception
            );
            loadedResources = ResourceInputs.unavailable();
        }
        this.resources.put(material, loadedResources);
        return loadedResources;
    }

    /**
     * 纹理引用：{@code colorRow} 是颜色在堆叠图集中的行号，{@code rowCount} 是堆叠总行数。
     *
     * <p>网格 UV 仍按单色图块的 0 至 1 计算，由渲染侧施加 {@code v → (v + colorRow) / rowCount}
     * 的行偏移，因此 {@code PreparedMesh} 缓存可以继续只按形状哈希索引。</p>
     */
    public record MoldedTextureRef(Identifier texture, int colorRow, int rowCount) {
        public float mapV(float v) {
            return (v + this.colorRow) / this.rowCount;
        }
    }

    /** 每张图集纵向堆叠全部颜色行，按需填充。 */
    private static final class ColorAtlas {
        private final Identifier id;
        private final DynamicTexture texture;
        private final int rowHeight;
        private final boolean[] filledRows;

        private ColorAtlas(Identifier id, DynamicTexture texture, int rowHeight, int rowCount) {
            this.id = id;
            this.texture = texture;
            this.rowHeight = rowHeight;
            this.filledRows = new boolean[rowCount];
        }

        private boolean hasRow(int row) {
            return this.filledRows[row];
        }

        private void fillRow(int row, GeneratedPlasticTexture generated, @Nullable MagneticOverlay overlay) {
            NativeImage image = this.texture.getPixels();
            if (image == null) {
                return;
            }
            PlasticTextureSpriteSource.writePixels(image, row * this.rowHeight, generated, overlay);
            this.texture.upload();
            this.filledRows[row] = true;
        }
    }

    private record AtlasKey(
        String shapeHash,
        PlasticMaterial material,
        boolean magnetized,
        String baseHash,
        String paletteHash
    ) {
        private Identifier textureId() {
            return AnvilcraftPlasticraft.of("dynamic/molded_" + this.material.key() + "_" + this.shapeHash
                + (this.magnetized ? "_magnetic" : ""));
        }
    }

    private record ResourceInputs(
        @Nullable PlasticBaseTextureSet bases,
        @Nullable PlasticColorPalette palette,
        String baseHash,
        String paletteHash
    ) {
        private static ResourceInputs unavailable() {
            return new ResourceInputs(null, null, "unavailable", "unavailable");
        }

        private boolean available(PlasticMaterial material) {
            return this.bases != null && (!material.hasPalette() || this.palette != null);
        }
    }
}
