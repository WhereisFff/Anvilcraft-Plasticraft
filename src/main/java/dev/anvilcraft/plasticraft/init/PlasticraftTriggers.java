package dev.anvilcraft.plasticraft.init;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import net.minecraft.advancements.triggers.Criterion;
import net.minecraft.advancements.triggers.CriterionTrigger;
import net.minecraft.advancements.triggers.PlayerTrigger;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Optional;
import java.util.function.Supplier;

/** 记录原版物品获取和方块放置条件无法区分的玩家操作。 */
public final class PlasticraftTriggers {
    private static final DeferredRegister<CriterionTrigger<?>> TRIGGERS =
        DeferredRegister.create(Registries.TRIGGER_TYPE, AnvilcraftPlasticraft.MOD_ID);

    public static final Supplier<PlayerTrigger> HAMMER_RECOIL = TRIGGERS.register("hammer_recoil", PlayerTrigger::new);
    public static final Supplier<PlayerTrigger> EXPERIENCE_VAPOR = TRIGGERS.register("experience_vapor", PlayerTrigger::new);
    public static final Supplier<PlayerTrigger> CAPTURE_SPAWNER = TRIGGERS.register("capture_spawner", PlayerTrigger::new);
    public static final Supplier<PlayerTrigger> INSTALL_BOTTLE_CAP = TRIGGERS.register("install_bottle_cap", PlayerTrigger::new);
    public static final Supplier<PlayerTrigger> APPLY_WALLPAPER = TRIGGERS.register("apply_wallpaper", PlayerTrigger::new);
    public static final Supplier<PlayerTrigger> APPLY_STICKER = TRIGGERS.register("apply_sticker", PlayerTrigger::new);
    public static final Supplier<PlaceMoldedProductTrigger> PLACE_MOLDED_PRODUCT =
        TRIGGERS.register("place_molded_product", PlaceMoldedProductTrigger::new);

    private PlasticraftTriggers() {
    }

    public static void register(IEventBus bus) {
        TRIGGERS.register(bus);
    }

    public static Criterion<PlayerTrigger.TriggerInstance> performed(Supplier<PlayerTrigger> trigger) {
        return trigger.get().createCriterion(new PlayerTrigger.TriggerInstance(Optional.empty()));
    }
}
