package dev.anvilcraft.plasticraft.init;

import dev.anvilcraft.lib.v2.registrum.util.entry.MenuEntry;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.screen.HardenedResinAnvilScreen;
import dev.anvilcraft.plasticraft.client.gui.screen.PlasticChuteScreen;
import dev.anvilcraft.plasticraft.client.gui.screen.PlasticMoldingChamberScreen;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.entity.redstone.MoldedTrayComponentSupport;
import dev.anvilcraft.plasticraft.inventory.HardenedResinAnvilMenu;
import dev.anvilcraft.plasticraft.inventory.PlasticChuteMenu;
import dev.anvilcraft.plasticraft.inventory.PlasticMoldingChamberMenu;
import dev.anvilcraft.plasticraft.molding.product.MoldedTrayCell;
import dev.anvilcraft.plasticraft.molding.product.MoldedTrayComponent;
import dev.dubhe.anvilcraft.client.gui.screen.AdvancedComparatorScreen;
import dev.dubhe.anvilcraft.client.gui.screen.ItemDetectorScreen;
import dev.dubhe.anvilcraft.client.gui.screen.PulseGeneratorScreen;
import dev.dubhe.anvilcraft.inventory.AdvancedComparatorMenu;
import dev.dubhe.anvilcraft.inventory.ItemDetectorMenu;
import dev.dubhe.anvilcraft.inventory.PulseGeneratorMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Objects;

public final class PlasticraftMenuTypes {
    public static final MenuEntry<PlasticMoldingChamberMenu> PLASTIC_MOLDING_CHAMBER = AnvilcraftPlasticraft.REGISTRUM
        .menu(
            "plastic_molding_chamber",
            (type, id, inventory, buffer) -> new PlasticMoldingChamberMenu(type, id, inventory, buffer),
            () -> PlasticMoldingChamberScreen::new
        )
        .register();

    public static final MenuEntry<HardenedResinAnvilMenu> HARDEND_RESIN_ANVIL = AnvilcraftPlasticraft.REGISTRUM
        .menu(
            "hardend_resin_anvil",
            (type, id, inventory, buffer) -> new HardenedResinAnvilMenu(type, id, inventory, buffer),
            () -> HardenedResinAnvilScreen::new
        )
        .register();

    public static final MenuEntry<PlasticChuteMenu> PLASTIC_CHUTE = AnvilcraftPlasticraft.REGISTRUM
        .menu("plastic_chute", PlasticChuteMenu::new, () -> PlasticChuteScreen::new)
        .register();

    public static final MenuEntry<AdvancedComparatorMenu> TRAY_ADVANCED_COMPARATOR = AnvilcraftPlasticraft.REGISTRUM
        .menu("tray_advanced_comparator",
            (type, id, inventory, buffer) -> new AdvancedComparatorMenu(type, id, inventory, trayComponent(inventory, buffer)),
            () -> AdvancedComparatorScreen::new)
        .register();
    public static final MenuEntry<ItemDetectorMenu> TRAY_ITEM_DETECTOR = AnvilcraftPlasticraft.REGISTRUM
        .menu("tray_item_detector",
            (type, id, inventory, buffer) -> new ItemDetectorMenu(type, id, inventory, trayComponent(inventory, buffer)),
            () -> ItemDetectorScreen::new)
        .register();
    public static final MenuEntry<PulseGeneratorMenu> TRAY_PULSE_GENERATOR = AnvilcraftPlasticraft.REGISTRUM
        .menu("tray_pulse_generator",
            (type, id, inventory, buffer) -> new PulseGeneratorMenu(type, id, inventory, trayComponent(inventory, buffer)),
            () -> PulseGeneratorScreen::new)
        .register();

    // 支架可能在开窗消息到达前跨格或被拆除。菜单使用独立快照，服务端仍校验实际元件身份。
    private static BlockEntity trayComponent(Inventory inventory, RegistryFriendlyByteBuf buffer) {
        var level = inventory.player.level();
        BlockPos position = buffer.readBlockPos();
        int hostId = buffer.readVarInt();
        MoldedTrayCell cell = MoldedTrayCell.fromIndex(buffer.readVarInt());
        MoldedTrayComponent component = MoldedTrayComponent.STREAM_CODEC.decode(buffer);
        BlockEntity replica = level.getEntity(hostId) instanceof UniversalPlasticEntity tray && tray.isMoldedTray()
            ? MoldedTrayComponentSupport.createBlockEntity(component, tray, cell)
            : MoldedTrayComponentSupport.createBlockEntity(component, position, level);
        return Objects.requireNonNull(replica, "Missing tray menu component");
    }

    private PlasticraftMenuTypes() {
    }

    public static void register() {
        HardenedResinAnvilMenu.configureMenuType(HARDEND_RESIN_ANVIL::get);
    }

}
