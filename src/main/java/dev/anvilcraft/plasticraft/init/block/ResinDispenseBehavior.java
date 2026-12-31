package dev.anvilcraft.plasticraft.init.block;

import com.mojang.serialization.MapCodec;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.item.HighViscosityResinBlockItem;
import dev.anvilcraft.plasticraft.item.ResinAnvilItem;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.List;
import java.util.function.BiFunction;

/** 发射器通过物品组件选择树脂捕获与释放行为，组件序列化需要稳定的行为类型。 */
enum ResinDispenseBehavior implements DispenseBehavior {
    ANVIL("resin_anvil", ResinAnvilItem::dispense),
    BLOCK("high_viscosity_resin_block", HighViscosityResinBlockItem::dispense);

    private final String id;
    private final BiFunction<BlockSource, ItemStack, ItemStack> dispense;
    private final MapCodec<ResinDispenseBehavior> codec = MapCodec.unit(this);

    ResinDispenseBehavior(String id, BiFunction<BlockSource, ItemStack, ItemStack> dispense) {
        this.id = id;
        this.dispense = dispense;
    }

    static void register(RegisterEvent event) {
        event.register(Registries.DISPENSE_BEHAVIOR_TYPE, registry -> {
            for (ResinDispenseBehavior behavior : values()) {
                registry.register(AnvilcraftPlasticraft.of(behavior.id), behavior.codec);
            }
        });
    }

    Item.Properties apply(Item.Properties properties) {
        return properties.component(DataComponents.DISPENSE_BEHAVIOR, Holder.direct(List.of(this)));
    }

    @Override
    public DispenseResult execute(BlockSource source, ItemStack stack) {
        return DispenseResult.success(this.dispense.apply(source, stack));
    }

    @Override
    public MapCodec<ResinDispenseBehavior> codec() {
        return this.codec;
    }
}
