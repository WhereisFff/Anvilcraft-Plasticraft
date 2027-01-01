package dev.anvilcraft.plasticraft.client.hud;

import com.google.common.base.Strings;
import com.mojang.blaze3d.platform.InputConstants;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.init.PlasticraftAttachments;
import dev.anvilcraft.plasticraft.item.HighViscosityResinBucketItem;
import dev.anvilcraft.plasticraft.item.ImprintedSheetItem;
import dev.anvilcraft.plasticraft.network.ImprintRotationPacket;
import dev.dubhe.anvilcraft.init.item.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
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
    private static final Scroll SCROLL = new Scroll();

    private ImprintHud() {
    }

    /** 双持时只为主手物品处理预览、按键和提示。 */
    public static boolean placingSheet(Player player) {
        var main = player.getMainHandItem();
        if (player.isSpectator() || main.is(ItemTags.AXES) || main.is(ModItems.BUILDING_ROD)
            || main.getItem() instanceof HighViscosityResinBucketItem) {
            return false;
        }
        return main.getItem() instanceof ImprintedSheetItem || player.getOffhandItem().getItem() instanceof ImprintedSheetItem;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void scroll(InputEvent.MouseScrollingEvent event) {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        double delta = event.getScrollDeltaY();
        int steps = Math.abs(delta) < 1 ? (int) Math.signum(delta) : (int) delta;
        if (player == null || !Screen.hasAltDown() || !minecraft.isWindowActive() || steps == 0 || !placingSheet(player)) {
            return;
        }
        event.setCanceled(true);
        int current = player.getData(PlasticraftAttachments.IMPRINT_ROTATION);
        int degrees = SCROLL.rotate(current, steps, Util.getMillis());
        if (degrees != current) {
            player.setData(PlasticraftAttachments.IMPRINT_ROTATION, degrees);
            PacketDistributor.sendToServer(new ImprintRotationPacket(degrees));
        }
    }

    @SubscribeEvent
    public static void release(InputEvent.Key event) {
        if (event.getAction() == InputConstants.RELEASE
            && (event.getKey() == InputConstants.KEY_LALT || event.getKey() == InputConstants.KEY_RALT)) {
            SCROLL.direction = 0;
        }
    }

    static final class Scroll {
        private long last;
        private int direction;

        int rotate(int current, int steps, long now) {
            int sign = Integer.signum(steps);
            // 首格和换向用于微调。同向滚动按两次输入的间隔加速，限制同一帧内的最大步长。
            int speed = sign == this.direction ? Math.clamp(160 / Math.max(1, now - this.last), 1, 12) : 1;
            this.last = now;
            this.direction = sign;
            return Math.floorMod(current + (long) steps * speed, 360);
        }
    }

    @SubscribeEvent
    public static void clonePlayer(ClientPlayerNetworkEvent.Clone event) {
        // 切换维度时服务端可能保留原玩家，客户端会创建新的玩家实例。
        if (event.getOldPlayer().hasData(PlasticraftAttachments.IMPRINT_ROTATION)) {
            int degrees = event.getPlayer().getData(PlasticraftAttachments.IMPRINT_ROTATION);
            PacketDistributor.sendToServer(new ImprintRotationPacket(degrees));
        }
    }

    private static Component key(Component label) {
        return Component.literal("[").append(label).append("]").withStyle(ChatFormatting.YELLOW);
    }

    private static Component altKey(Component control) {
        // 两侧 Alt 均有效。用同侧 Ctrl 的译名识别方位词，兼容方位词在键名前后的语言。
        var alt = InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_LALT).getDisplayName();
        String name = alt.getString();
        String ctrl = control.getString();
        String label = name.substring(Strings.commonPrefix(name, ctrl).length());
        label = label.substring(0, label.length() - Strings.commonSuffix(label, ctrl).length()).strip();
        return key(label.isEmpty() ? alt : Component.literal(label));
    }

    public static void render(GuiGraphics graphics, DeltaTracker ignored) {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (player == null || minecraft.screen != null || minecraft.options.hideGui || player.isSpectator()) {
            return;
        }
        boolean sheet = placingSheet(player);
        if (!sheet && HighViscosityResinBucketItem.amount(player.getMainHandItem()) == 0
            && HighViscosityResinBucketItem.amount(player.getOffhandItem()) == 0) {
            return;
        }
        boolean alt = Screen.hasAltDown();
        var control = InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_LCONTROL).getDisplayName();
        var hint = !sheet && !alt
            ? Component.translatable("hud.anvilcraftplasticraft.resin.apply", altKey(control))
            : Component.translatable("hud.anvilcraftplasticraft.free_placement", key(control));
        if (sheet) {
            hint.append("\n").append(alt
                ? Component.translatable("hud.anvilcraftplasticraft.imprint.rotate",
                    key(Component.translatable("hud.anvilcraftplasticraft.imprint.wheel")),
                    player.getData(PlasticraftAttachments.IMPRINT_ROTATION))
                : Component.translatable("hud.anvilcraftplasticraft.imprint.pin", altKey(control)));
        }
        var font = minecraft.font;
        var lines = font.split(hint, graphics.guiWidth() - 20);
        int offset = Math.max(Math.max(minecraft.gui.leftHeight, minecraft.gui.rightHeight) + 9, 68);
        int y = graphics.guiHeight() - offset - 7 - lines.size() * 10;
        for (var line : lines) {
            int width = font.width(line);
            int left = (graphics.guiWidth() - width) / 2;
            graphics.fill(left - 3, y - 1, left + width + 3, y + 10, 0x80000000);
            graphics.drawCenteredString(font, line, graphics.guiWidth() / 2, y, 0xFFFFFFFF);
            y += 10;
        }
    }
}
