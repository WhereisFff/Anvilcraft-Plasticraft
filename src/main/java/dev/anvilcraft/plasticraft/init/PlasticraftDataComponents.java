package dev.anvilcraft.plasticraft.init;

import com.mojang.serialization.Codec;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.button.ButtonCap;
import dev.anvilcraft.plasticraft.button.MountedButtonBlock;
import dev.anvilcraft.plasticraft.entity.HardenedResinCauldronContents;
import dev.anvilcraft.plasticraft.entity.MoldedPlasticCauldronState;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.machine.MeltLayers;
import dev.anvilcraft.plasticraft.molding.product.ChuteContents;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.world.item.ItemStackTemplate;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.List;
import java.util.function.Supplier;

/** Plasticraft 物品数据组件注册入口。 */
public final class PlasticraftDataComponents {
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(
        Registries.DATA_COMPONENT_TYPE,
        AnvilcraftPlasticraft.MOD_ID
    );

    private static final DeferredRegister<EntityDataSerializer<?>> ENTITY_SERIALIZERS = DeferredRegister.create(
        NeoForgeRegistries.Keys.ENTITY_DATA_SERIALIZERS, AnvilcraftPlasticraft.MOD_ID
    );
    public static final EntityDataSerializer<ChuteContents> CHUTE_SERIALIZER =
        EntityDataSerializer.forValueType(ChuteContents.STREAM_CODEC);
    public static final EntityDataSerializer<CompoundTag> COMPOUND_TAG = new EntityDataSerializer<>() {
        @Override
        public StreamCodec<ByteBuf, CompoundTag> codec() {
            return ByteBufCodecs.COMPOUND_TAG;
        }

        @Override
        public CompoundTag copy(CompoundTag value) {
            return value.copy();
        }
    };

    /** 记录还能涂几次胶，避免工具修理和经验修补凭空补充树脂。 */
    public static final Supplier<DataComponentType<Integer>> RESIN_USES = COMPONENTS.register(
        "resin_uses", () -> DataComponentType.<Integer>builder()
            .persistent(Codec.intRange(1, 20)).networkSynchronized(ByteBufCodecs.VAR_INT).build()
    );

    public static final Supplier<DataComponentType<ButtonCap>> BUTTON_CAP = COMPONENTS.register(
        "button_cap", () -> DataComponentType.<ButtonCap>builder()
            .persistent(ButtonCap.CODEC).networkSynchronized(ButtonCap.STREAM_CODEC).build()
    );
    public static final Supplier<DataComponentType<MountedButtonBlock>> MOUNTED_BLOCK = COMPONENTS.register(
        "mounted_block", () -> DataComponentType.<MountedButtonBlock>builder()
            .persistent(MountedButtonBlock.CODEC).networkSynchronized(MountedButtonBlock.STREAM_CODEC).build()
    );
    public static final Supplier<DataComponentType<ItemStackTemplate>> PLASTIC_BUTTON_CAP = COMPONENTS.register(
        "plastic_button_cap", () -> DataComponentType.<ItemStackTemplate>builder()
            .persistent(ItemStackTemplate.CODEC).networkSynchronized(ItemStackTemplate.STREAM_CODEC).build()
    );

    public static final Supplier<DataComponentType<PlasticEntityOrientation>> PLACEMENT_ORIENTATION = COMPONENTS.register(
        "placement_orientation", () -> DataComponentType.<PlasticEntityOrientation>builder()
            .persistent(PlasticEntityOrientation.CODEC).networkSynchronized(PlasticEntityOrientation.STREAM_CODEC).build()
    );

    public static final Supplier<DataComponentType<MeltLayers>> MELT_LIMITS = COMPONENTS.register(
        "melt_limits", () -> DataComponentType.<MeltLayers>builder().persistent(MeltLayers.LIMITS_CODEC).build()
    );
    public static final Supplier<DataComponentType<MoldedPlasticData>> MOLDED_PLASTIC = COMPONENTS.register(
        "molded_plastic",
        () -> DataComponentType.<MoldedPlasticData>builder()
            .persistent(MoldedPlasticData.CODEC)
            .networkSynchronized(MoldedPlasticData.STREAM_CODEC)
            .build()
    );

    public static final Supplier<DataComponentType<ChuteContents>> CHUTE_CONTENTS = COMPONENTS.register(
        "chute_contents", () -> DataComponentType.<ChuteContents>builder()
            .persistent(ChuteContents.CODEC).networkSynchronized(ChuteContents.STREAM_CODEC).build()
    );

    public static final Supplier<DataComponentType<List<EntitySticker>>> ENTITY_STICKERS = COMPONENTS.register(
        "entity_stickers", () -> DataComponentType.<List<EntitySticker>>builder().persistent(EntitySticker.CODEC.listOf())
            .networkSynchronized(EntitySticker.STREAM_CODEC).build()
    );

    public static final Supplier<DataComponentType<ImprintPattern>> IMPRINT_PATTERN = COMPONENTS.register(
        "imprint_pattern",
        () -> DataComponentType.<ImprintPattern>builder().persistent(ImprintPattern.CODEC)
            .networkSynchronized(ImprintPattern.STREAM_CODEC).build()
    );

    /** 硬化树脂锅 Ctrl 中键复制时保留的物品、流体与功能状态。 */
    public static final Supplier<DataComponentType<HardenedResinCauldronContents>> HARDENED_RESIN_CAULDRON_CONTENTS =
        COMPONENTS.register(
            "hardened_resin_cauldron_contents",
            () -> DataComponentType.<HardenedResinCauldronContents>builder()
                .persistent(HardenedResinCauldronContents.CODEC)
                .networkSynchronized(HardenedResinCauldronContents.STREAM_CODEC)
                .build()
        );

    /** 成型塑料锅 Ctrl 中键复制时保留的出料口与点燃状态。 */
    public static final Supplier<DataComponentType<MoldedPlasticCauldronState>> MOLDED_PLASTIC_CAULDRON_STATE =
        COMPONENTS.register(
            "molded_plastic_cauldron_state",
            () -> DataComponentType.<MoldedPlasticCauldronState>builder()
                .persistent(MoldedPlasticCauldronState.CODEC)
                .networkSynchronized(MoldedPlasticCauldronState.STREAM_CODEC)
                .build()
        );

    private PlasticraftDataComponents() {
    }

    public static void register(IEventBus eventBus) {
        COMPONENTS.register(eventBus);
        ENTITY_SERIALIZERS.register("compound_tag", () -> COMPOUND_TAG);
        ENTITY_SERIALIZERS.register("chute_contents", () -> CHUTE_SERIALIZER);
        ENTITY_SERIALIZERS.register(eventBus);
    }
}
