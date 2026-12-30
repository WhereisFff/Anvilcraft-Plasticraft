package dev.anvilcraft.plasticraft.client.hud;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.init.PlasticraftAttachments;
import dev.anvilcraft.plasticraft.item.HighViscosityResinBucketItem;
import dev.anvilcraft.plasticraft.item.ImprintedSheetItem;
import dev.anvilcraft.plasticraft.network.ImprintRotationPacket;
import dev.dubhe.anvilcraft.init.item.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** 方块和实体共用同一放置方向，滚轮转动时不移动已固定的预览中心。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class ImprintHud {
    private ImprintHud() {
    }

    private static boolean active(Player player) {
        var main = player.getMainHandItem();
        if (player.isSpectator() || main.is(ItemTags.AXES) || main.is(ModItems.BUILDING_ROD)) {
            return false;
        }
        return main.getItem() instanceof ImprintedSheetItem || player.getOffhandItem().getItem() instanceof ImprintedSheetItem;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void scroll(InputEvent.MouseScrollingEvent event) {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (player == null || !Screen.hasAltDown() || !minecraft.isWindowActive() || event.getScrollDeltaY() == 0 || !active(player)) {
            return;
        }
        event.setCanceled(true);
        int steps = event.getScrollDeltaY() > 0 ? 1 : -1;
        int current = player.getData(PlasticraftAttachments.IMPRINT_ROTATION);
        int turns = Math.floorMod(current + steps, 4);
        if (turns != current) {
            player.setData(PlasticraftAttachments.IMPRINT_ROTATION, turns);
            PacketDistributor.sendToServer(new ImprintRotationPacket(turns));
        }
    }

    @SubscribeEvent
    public static void clonePlayer(ClientPlayerNetworkEvent.Clone event) {
        // 切换维度时服务端可能保留原玩家，客户端会创建新的玩家实例。
        if (event.getOldPlayer().hasData(PlasticraftAttachments.IMPRINT_ROTATION)) {
            int turns = event.getPlayer().getData(PlasticraftAttachments.IMPRINT_ROTATION);
            PacketDistributor.sendToServer(new ImprintRotationPacket(turns));
        }
    }

    public static void render(GuiGraphics graphics, DeltaTracker ignored) {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (player == null || minecraft.screen != null || minecraft.options.hideGui || player.isSpectator()) {
            return;
        }
        var bucket = player.getMainHandItem().getItem() instanceof HighViscosityResinBucketItem
            ? player.getMainHandItem() : player.getOffhandItem();
        int amount = HighViscosityResinBucketItem.amount(bucket);
        if (amount == 0 && !active(player)) {
            return;
        }
        var use = minecraft.options.keyUse.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.GREEN);
        var alt = Component.literal("Alt").withStyle(ChatFormatting.AQUA);
        var ctrl = Component.literal("Ctrl").withStyle(ChatFormatting.AQUA);
        Component hint;
        if (amount > 0) {
            if (amount == HighViscosityResinBucketItem.CAPACITY) {
                var shift = minecraft.options.keyShift.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.AQUA);
                hint = Component.translatable("hud.anvilcraftplasticraft.resin.full", alt, use, ctrl, use, amount, shift, use);
            } else {
                hint = Component.translatable("hud.anvilcraftplasticraft.resin.partial", alt, use, ctrl, use, amount);
            }
        } else {
            var wheel = Component.translatable("hud.anvilcraftplasticraft.imprint.wheel").withStyle(ChatFormatting.AQUA);
            int degrees = player.getData(PlasticraftAttachments.IMPRINT_ROTATION) * 90;
            hint = Component.translatable("hud.anvilcraftplasticraft.imprint.controls", use, ctrl, alt, alt, wheel, degrees);
        }
        var font = minecraft.font;
        var lines = font.split(hint, graphics.guiWidth() - 20);
        int offset = Math.max(Math.max(minecraft.gui.leftHeight, minecraft.gui.rightHeight) + 9, 68);
        int y = graphics.guiHeight() - offset - 7 - lines.size() * 10;
        for (var line : lines) {
            int width = font.width(line);
            int left = (graphics.guiWidth() - width) / 2;
            graphics.fill(left - 3, y - 1, left + width + 3, y + 9, 0x80000000);
            graphics.drawString(font, line, left, y, 0xFFFFFFFF, false);
            y += 10;
        }
    }
}
