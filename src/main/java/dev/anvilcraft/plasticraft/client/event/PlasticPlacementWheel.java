package dev.anvilcraft.plasticraft.client.event;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.platform.InputConstants;
import dev.anvilcraft.lib.v2.wheel.api.WheelEntry;
import dev.anvilcraft.lib.v2.wheel.api.WheelMenuBuilder;
import dev.anvilcraft.lib.v2.wheel.api.WheelMenuModel;
import dev.anvilcraft.lib.v2.wheel.api.WheelOpenMode;
import dev.anvilcraft.lib.v2.wheel.client.gui.component.WheelWidget;
import dev.anvilcraft.lib.v2.wheel.client.gui.screen.WheelScreen;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.renderer.PlasticOrientationIcon;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.AbstractPlasticEntityItem;
import dev.anvilcraft.plasticraft.mixin.WheelScreenAccessor;
import dev.anvilcraft.plasticraft.network.LockPlasticPlacementPacket;
import dev.dubhe.anvilcraft.client.init.ModKeyMappings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class PlasticPlacementWheel {
    private static final List<Direction> FACES = List.of(
        Direction.UP, Direction.DOWN, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    );
    private static final int TURNS = 4;

    private static @Nullable Selection active;

    private PlasticPlacementWheel() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void key(InputEvent.Key event) {
        if (ModKeyMappings.shouldIgnoreForDebugChord(event.getAction())) {
            return;
        }
        if (ModKeyMappings.SWITCH_TOOL_MODE.get().matches(event.getKey(), event.getScanCode())) {
            handle(event.getAction());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void mouse(InputEvent.MouseButton.Post event) {
        if (ModKeyMappings.SWITCH_TOOL_MODE.get().matchesMouse(event.getButton())) {
            handle(event.getAction());
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var selection = active;
        if (selection != null) {
            var client = Minecraft.getInstance();
            if (client.screen != selection.screen()) {
                active = null;
            } else if (!selection.isValid(client)) {
                client.setScreen(null);
                active = null;
            }
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        active = null;
        PlasticOrientationIcon.clearItemPreviews();
    }

    private static void handle(int action) {
        var client = Minecraft.getInstance();
        if (action == InputConstants.RELEASE && active != null) {
            var selection = active;
            active = null;
            if (client.screen == selection.screen()) {
                if (selection.isValid(client)) {
                    var widget = ((WheelScreenAccessor) selection.screen()).plasticraft$widget();
                    if (widget != null && !widget.isClosingAnimationStarted()) {
                        selection.screen().triggerFromHoldRelease();
                    }
                } else {
                    client.setScreen(null);
                }
            }
            return;
        }
        if (action != InputConstants.PRESS || client.screen != null
            || client.level == null || client.player == null || !client.player.isAlive() || client.player.isSpectator()) {
            return;
        }
        // Shift 修饰组合保留给铁砧工艺的其他轮盘，单独绑定 Shift 时仍可使用放置轮盘。
        int key = ModKeyMappings.SWITCH_TOOL_MODE.get().getKey().getValue();
        if (Screen.hasShiftDown() && key != InputConstants.KEY_LSHIFT && key != InputConstants.KEY_RSHIFT) {
            return;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = client.player.getItemInHand(hand);
            if (!stack.isEmpty() && stack.getItem() instanceof AbstractPlasticEntityItem<?> item) {
                open(client, client.player, hand, stack, item);
                return;
            }
        }
    }

    private static void open(Minecraft client, LocalPlayer player, InteractionHand hand, ItemStack stack, AbstractPlasticEntityItem<?> item) {
        var level = player.level();
        var builder = WheelMenuBuilder.create().slotsPerPage(TURNS);
        byte slot = (byte) player.getInventory().selected;
        for (Direction face : FACES) {
            for (int turn = 0; turn < TURNS; turn++) {
                var orientation = new PlasticEntityOrientation(face, turn);
                var preview = Suppliers.memoize(() -> item.createOrientationPreview(level, stack, orientation));
                var label = Component.translatable("screen.anvilcraftplasticraft.placement_orientation",
                    Component.translatable("screen.anvilcraftplasticraft.hammer_direction." + face.getName()), turn * 90);
                builder.action(face.getName() + "_" + turn, label,
                    (graphics, pose, width, height) -> {
                        var entity = preview.get();
                        if (entity != null) {
                            PlasticOrientationIcon.renderWheel(pose, Math.min(width, height), entity, orientation);
                        }
                    },
                    context -> PacketDistributor.sendToServer(new LockPlasticPlacementPacket(hand, slot, item, orientation.pack())));
            }
        }
        var rotations = builder.build();
        var screen = stack.has(PlasticraftDataComponents.PLACEMENT_ORIENTATION.get())
            ? lockedWheel(rotations, LockPlasticPlacementPacket.unlock(hand, slot, item))
            : WheelScreen.hold(rotations);
        active = new Selection(screen, player, hand, slot, stack);
        client.setScreen(screen);
    }

    private static WheelScreen lockedWheel(WheelMenuModel rotations, LockPlasticPlacementPacket unlock) {
        var barrier = new ItemStack(Items.BARRIER);
        var reset = WheelEntry.action("unlock", Component.translatable("screen.anvilcraftplasticraft.unlock_orientation"),
            (graphics, pose, width, height) -> {
                float scale = Math.min(width, height) / 16f;
                if (scale > 0) {
                    pose.scale(scale, scale, 1);
                    graphics.renderFakeItem(barrier, -8, -8);
                }
            },
            context -> PacketDistributor.sendToServer(unlock));
        var model = withUnlock(rotations, reset);
        return new WheelScreen(model, WheelOpenMode.HOLD) {
            @Override
            protected void init() {
                var screen = (WheelScreenAccessor) this;
                // 窗口缩放时从首页重建，确保控件缓存的初始页始终是五瓣。
                boolean resizing = screen.plasticraft$widget() != null;
                if (resizing) {
                    screen.plasticraft$selectFocusEntry(0);
                }
                super.init();
                var widget = Objects.requireNonNull(screen.plasticraft$widget());
                widget.setPageLayers(model.pageCount(), 0, page -> sections(model, page));
                if (resizing) {
                    var client = Minecraft.getInstance();
                    var window = client.getWindow();
                    this.holdSelectionAt(client.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth(),
                        client.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
                }
            }
        };
    }

    static WheelMenuModel withUnlock(WheelMenuModel rotations, WheelEntry reset) {
        // 菜单按固定页宽查找动作，控件按各页实际选项数划分扇区。只在页尾补空槽，保持选中下标一致。
        int slots = rotations.slotsPerPage() + 1;
        var entries = new ArrayList<WheelEntry>();
        for (int page = 0; page < rotations.pageCount(); page++) {
            var face = new ArrayList<>(rotations.page(page).slots());
            if (page == 0) {
                face.addFirst(reset);
            }
            entries.addAll(WheelMenuModel.of(face, slots, rotations.deadZone()).page(0).slots());
        }
        return WheelMenuModel.of(entries, slots, rotations.deadZone(), rotations.selectionEffect(), rotations.selectionEffectColor());
    }

    static List<WheelWidget.RawSection> sections(WheelMenuModel model, int page) {
        return model.page(page).slots().stream()
            .filter(entry -> entry.isSelectable(WheelOpenMode.HOLD))
            .map(entry -> {
                var renderer = entry.renderer();
                return new WheelWidget.RawSection(entry.label(), renderer == null ? null : renderer::render);
            })
            .toList();
    }

    private record Selection(WheelScreen screen, LocalPlayer player, InteractionHand hand, byte slot, ItemStack stack) {
        boolean isValid(Minecraft client) {
            return client.isWindowActive() && client.player == this.player && this.player.isAlive() && !this.player.isSpectator()
                && this.player.getItemInHand(this.hand) == this.stack && !this.stack.isEmpty()
                && (this.hand == InteractionHand.OFF_HAND || this.player.getInventory().selected == this.slot);
        }
    }
}
