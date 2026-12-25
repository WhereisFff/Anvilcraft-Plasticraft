package dev.anvilcraft.plasticraft.integration.jade;

import dev.anvilcraft.plasticraft.block.PlasticMoldingChamberBlock;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.integration.jade.provider.BondedBlockProvider;
import dev.anvilcraft.plasticraft.integration.jade.provider.BondedEntityProvider;
import dev.anvilcraft.plasticraft.integration.jade.provider.PlasticEntityProvider;
import dev.anvilcraft.plasticraft.integration.jade.provider.PlasticFluidStorageProvider;
import dev.anvilcraft.plasticraft.integration.jade.provider.PlasticItemStorageProvider;
import dev.anvilcraft.plasticraft.integration.jade.provider.PlasticMoldingChamberProvider;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import snownee.jade.api.IWailaClientRegistration;

/** 隔离 Jade 客户端提供器注册，避免专用服务端验证插件类时加载客户端界面类型。 */
final class PlasticraftJadeClient {
    private PlasticraftJadeClient() {
    }

    static void register(IWailaClientRegistration registration) {
        registration.usePickedResult(ModBlocks.BIG_RED_BUTTON.get());
        registration.registerEntityIcon(PlasticEntityProvider.Client.INSTANCE, AbstractPlasticEntity.class);
        registration.registerEntityComponent(PlasticEntityProvider.Client.INSTANCE, AbstractPlasticEntity.class);
        registration.registerEntityComponent(BondedEntityProvider.Client.INSTANCE, Entity.class);
        registration.registerBlockComponent(BondedBlockProvider.Client.INSTANCE, Block.class);
        registration.registerItemStorageClient(PlasticItemStorageProvider.INSTANCE);
        registration.registerFluidStorageClient(PlasticFluidStorageProvider.INSTANCE);
        registration.addTooltipCollectedCallback(PlasticJadeLayout::finish);
        registration.registerBlockComponent(
            PlasticMoldingChamberProvider.Client.INSTANCE,
            PlasticMoldingChamberBlock.class
        );
    }
}
