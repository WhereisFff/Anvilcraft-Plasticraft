package dev.anvilcraft.plasticraft.molding.product;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.molding.bake.ChutePort;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.Collections;
import java.util.List;

/** 只同步可变的九格缓存和配置，物品进出时无需重新发送成型网格。 */
public record ChuteContents(
    ItemContainerContents items, ItemContainerContents filters, boolean filtering, int disabled, List<Integer> limits, List<ChuteMode> modes
) {
    public static final int SLOTS = 9;
    public static final ChuteContents EMPTY = new ChuteContents(ItemContainerContents.EMPTY, ItemContainerContents.EMPTY,
        false, 0, Collections.nCopies(SLOTS, 64), List.of());
    private static final Codec<ItemContainerContents> SLOTS_CODEC = ItemContainerContents.CODEC.validate(contents ->
        contents.getSlots() <= SLOTS ? DataResult.success(contents) : DataResult.error(() -> "Too many chute slots"));
    public static final Codec<ChuteContents> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        SLOTS_CODEC.fieldOf("items").forGetter(ChuteContents::items),
        SLOTS_CODEC.fieldOf("filters").forGetter(ChuteContents::filters),
        Codec.BOOL.fieldOf("filtering").forGetter(ChuteContents::filtering),
        Codec.intRange(0, (1 << SLOTS) - 1).fieldOf("disabled").forGetter(ChuteContents::disabled),
        Codec.intRange(1, 64).listOf(SLOTS, SLOTS).fieldOf("limits").forGetter(ChuteContents::limits),
        ChuteMode.CODEC.listOf(0, ChutePort.MAX_PARTS).fieldOf("modes").forGetter(ChuteContents::modes)
    ).apply(instance, ChuteContents::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, ChuteContents> STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public ChuteContents {
        limits = List.copyOf(limits);
        modes = List.copyOf(modes);
    }

    public static ChuteContents get(ItemStack stack) {
        return stack.getOrDefault(PlasticraftDataComponents.CHUTE_CONTENTS.get(), EMPTY);
    }

    public void applyTo(ItemStack stack) {
        if (this.equals(EMPTY)) {
            stack.remove(PlasticraftDataComponents.CHUTE_CONTENTS.get());
        } else {
            stack.set(PlasticraftDataComponents.CHUTE_CONTENTS.get(), this);
        }
    }
}
