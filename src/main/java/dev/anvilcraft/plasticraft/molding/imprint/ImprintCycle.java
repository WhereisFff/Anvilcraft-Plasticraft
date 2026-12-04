package dev.anvilcraft.plasticraft.molding.imprint;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;

/** 暂存槽可在扫描时继续换料，成品与工作台必须沿用进料时的材质和图案。 */
public record ImprintCycle(ImprintPattern cropped, int originX, int originY, boolean wallpaper, PlasticMaterial material, DyeColor color,
                           long startGameTime, int totalTicks) {
    public static final float SHEET_SIZE = 36f;
    public static final float PLATEN_PIXEL = SHEET_SIZE / ImprintPattern.SIZE;
    public static final int FEED_END = 8;
    public static final int SCAN_END = 36;
    public static final int LIFT_END = 44;
    public static final int DURATION = 60;

    private static final Codec<Integer> ORIGIN = Codec.intRange(0, ImprintPattern.SIZE - 1);
    private static final Codec<PlasticMaterial> MATERIAL = Codec.STRING.comapFlatMap(key -> PlasticMaterial.fromKey(key)
        .map(DataResult::success).orElseGet(() -> DataResult.error(() -> "Unknown plastic material " + key)), PlasticMaterial::key);
    public static final Codec<ImprintCycle> CODEC = RecordCodecBuilder.<ImprintCycle>create(instance -> instance.group(
        ImprintPattern.CODEC.fieldOf("printed").forGetter(ImprintCycle::cropped),
        ORIGIN.fieldOf("origin_x").forGetter(ImprintCycle::originX),
        ORIGIN.fieldOf("origin_y").forGetter(ImprintCycle::originY),
        Codec.BOOL.fieldOf("wallpaper").forGetter(ImprintCycle::wallpaper),
        MATERIAL.fieldOf("material").forGetter(ImprintCycle::material),
        DyeColor.CODEC.fieldOf("color").forGetter(ImprintCycle::color),
        Codec.LONG.fieldOf("start").forGetter(ImprintCycle::startGameTime),
        Codec.intRange(1, Integer.MAX_VALUE).fieldOf("duration").forGetter(ImprintCycle::totalTicks)
    ).apply(instance, ImprintCycle::new)).validate(cycle ->
        cycle.originX + cycle.cropped.width() <= ImprintPattern.SIZE && cycle.originY + cycle.cropped.height() <= ImprintPattern.SIZE
            ? DataResult.success(cycle) : DataResult.error(() -> "Imprint exceeds canvas bounds"));

    public float elapsedTicks(long gameTime, float partialTick) {
        return Math.clamp((gameTime - this.startGameTime) + partialTick, 0, this.totalTicks);
    }

    public float scaledTick(long gameTime, float partialTick) {
        return this.elapsedTicks(gameTime, partialTick) * DURATION / this.totalTicks;
    }

    public static boolean scanning(float scaledTick) {
        return scaledTick >= FEED_END && scaledTick < SCAN_END;
    }

    public static float scanProgress(float scaledTick) {
        return smoothstep(scaledTick, FEED_END, SCAN_END);
    }

    // 模型光束位于龙门中心后方 1.5 至 3 个模型单位，画布纵轴朝向进料端。
    public static float beamTop(float scaledTick) {
        return 1 - scanProgress(scaledTick) + 1.5f / SHEET_SIZE;
    }

    public static float beamBottom(float scaledTick) {
        return 1 - scanProgress(scaledTick) + 3f / SHEET_SIZE;
    }

    public static float smoothstep(float value, float start, float end) {
        float t = Math.clamp((value - start) / (end - start), 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    public ItemStack product() {
        ItemStack result = new ItemStack(this.wallpaper ? PlasticraftItems.PLASTIC_WALLPAPER.get()
            : PlasticraftItems.PLASTIC_STICKER.get());
        result.set(PlasticraftDataComponents.IMPRINT_PATTERN.get(), this.cropped);
        PlasticItemData.setMaterial(result, this.material.key());
        PlasticMeltColor.set(result, this.color);
        return result;
    }
}
