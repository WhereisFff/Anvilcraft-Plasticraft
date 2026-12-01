package dev.anvilcraft.plasticraft.client.event;

import dev.anvilcraft.lib.v2.wheel.api.WheelMenuModel;
import dev.anvilcraft.lib.v2.wheel.client.gui.screen.WheelScreen;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.dubhe.anvilcraft.item.tool.AnvilHammerItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** 将塑料实体的铁砧锤交互分为快速释放和长按轮盘。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
@NullMarked
public final class PlasticHammerInteractionHandler {
    private static @Nullable PlasticHammerWheel pending;

    private PlasticHammerInteractionHandler() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onUseKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || player.isShiftKeyDown()) {
            return;
        }
        if (pending == null) {
            InteractionHand hand = event.getHand();
            if (minecraft.screen != null || !(player.getItemInHand(hand).getItem() instanceof AnvilHammerItem)) {
                return;
            }
            if (minecraft.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof AbstractPlasticEntity target && target.supportsAnvilHammerOrientationMenu()) {
                Direction face = target.nearestInteractionFace(hit.getLocation().subtract(target.position()));
                pending = new PlasticHammerWheel(target, null, hand, face);
            } else if (minecraft.hitResult instanceof BlockHitResult hit && minecraft.level != null
                && minecraft.level.getBlockEntity(hit.getBlockPos()) instanceof BondedEntityBlockEntity bonded
                && bonded.getOrCreateRenderEntity() instanceof AbstractPlasticEntity target
                && target.supportsAnvilHammerOrientationMenu()) {
                pending = new PlasticHammerWheel(target, hit.getBlockPos(), hand, hit.getDirection());
            } else {
                return;
            }
        }
        event.setSwingHand(false);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        var wheel = pending;
        if (wheel == null) {
            return;
        }
        var client = Minecraft.getInstance();
        if (!wheel.isValid(client) || !wheel.matchesScreen(client.screen)) {
            wheel.cancel(client);
            pending = null;
            return;
        }
        wheel.openIfHeld(client);
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        var wheel = pending;
        if (wheel != null && event.getScreen() instanceof WheelScreen screen && wheel.matchesScreen(screen)) {
            wheel.selectCurrentFace(screen);
        }
    }

    @SubscribeEvent
    public static void onKeyReleased(InputEvent.Key event) {
        var client = Minecraft.getInstance();
        if (event.getAction() == GLFW.GLFW_RELEASE && client.options.keyUse.matches(event.getKeyEvent())) {
            release(client);
        }
    }

    @SubscribeEvent
    public static void onMouseReleased(InputEvent.MouseButton.Post event) {
        var client = Minecraft.getInstance();
        if (event.getAction() == GLFW.GLFW_RELEASE
            && client.options.keyUse.matchesMouse(new MouseButtonEvent(0, 0, event.getMouseButtonInfo()))) {
            release(client);
        }
    }

    private static void release(Minecraft client) {
        var wheel = pending;
        if (wheel == null) {
            return;
        }
        if (wheel.isValid(client) && wheel.matchesScreen(client.screen)) {
            wheel.release(client);
        } else {
            wheel.cancel(client);
        }
        pending = null;
    }

    public static boolean isHammerWheelModel(WheelMenuModel model) {
        return pending != null && pending.hasModel(model);
    }

    public static PlasticHammerWheel.@Nullable HammerPreview getPreview(AbstractPlasticEntity entity) {
        return pending == null ? null : pending.preview(entity);
    }
}
