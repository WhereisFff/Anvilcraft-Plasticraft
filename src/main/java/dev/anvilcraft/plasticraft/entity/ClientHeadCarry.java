package dev.anvilcraft.plasticraft.entity;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.List;

/** 客户端先更新实体再更新关卡。等玩家和乘客都完成移动后再确定这一刻的插值区间。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID)
final class ClientHeadCarry {
    private static final List<AbstractPlasticEntity> PENDING = new ArrayList<>();

    private ClientHeadCarry() {
    }

    static void defer(AbstractPlasticEntity load) {
        PENDING.add(load);
    }

    @SubscribeEvent
    public static void afterEntities(LevelTickEvent.Pre event) {
        if (!event.getLevel().isClientSide() || PENDING.isEmpty()) {
            return;
        }
        try {
            for (AbstractPlasticEntity load : PENDING) {
                if (load.level() == event.getLevel() && !load.isRemoved()) {
                    load.tickClientHeadCarry();
                }
            }
        } finally {
            PENDING.clear();
        }
    }
}
