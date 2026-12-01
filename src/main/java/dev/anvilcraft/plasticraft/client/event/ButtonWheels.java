package dev.anvilcraft.plasticraft.client.event;

import dev.anvilcraft.lib.v2.wheel.api.WheelMenuBuilder;
import dev.anvilcraft.lib.v2.wheel.api.WheelMenuModel;
import dev.anvilcraft.lib.v2.wheel.client.gui.screen.WheelScreen;
import dev.anvilcraft.lib.v2.wheel.client.input.WheelScreenController;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.anvilcraft.plasticraft.button.ChromaticButtonMode;
import dev.anvilcraft.plasticraft.button.MountedButtonBlock;
import dev.anvilcraft.plasticraft.client.button.MountedWheelSelection;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.mixin.HammerWheelDirectionInvoker;
import dev.anvilcraft.plasticraft.mixin.HammerWheelLabelInvoker;
import dev.anvilcraft.plasticraft.mixin.WheelScreenAccessor;
import dev.anvilcraft.plasticraft.network.ChangeMountedButtonStatePacket;
import dev.anvilcraft.plasticraft.network.SwitchButtonBasePacket;
import dev.anvilcraft.plasticraft.network.SwitchPlacedButtonPacket;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.block.multipart.IMultiPartBlockModelHolder.ModelRenderTarget;
import dev.dubhe.anvilcraft.block.utility.redstone.BigRedButtonBlock;
import dev.dubhe.anvilcraft.client.init.ModKeyMappings;
import dev.dubhe.anvilcraft.client.support.HammerWheelIconRenderer;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.item.tool.AnvilHammerItem;
import dev.dubhe.anvilcraft.util.StateUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class ButtonWheels {
    private static @Nullable WheelScreenController hold;
    private static @Nullable WheelMenuModel pending;
    private static @Nullable BigRedButtonBlockEntity target;
    private static @Nullable MountedButtonBlock initial;
    private static List<MountedButtonBlock> choices = List.of();
    private static long startTick;

    private ButtonWheels() {
    }

    public static boolean isHammerWheelModel(WheelMenuModel model) {
        return initial != null && model == pending;
    }

    public static @Nullable MountedButtonBlock previewMountedBlock(BigRedButtonBlockEntity button) {
        var actual = MountedButtonBlock.get(button.components());
        if (target != button || hold == null || initial == null || !initial.equals(actual)
            || !(Minecraft.getInstance().screen instanceof WheelScreenAccessor wheel)
            || wheel.plasticraft$model() != pending || wheel.plasticraft$widget() == null
            || wheel.plasticraft$widget().isClosingAnimationStarted()) {
            return actual;
        }
        int index = wheel.plasticraft$selectedEntryIndex();
        return index >= 0 && index < choices.size() ? choices.get(index) : actual;
    }

    public static void adjust(BigRedButtonBlockEntity button, BlockHitResult hit, MountedButtonBlock mounted) {
        var client = Minecraft.getInstance();
        if (client.level == null || client.getCameraEntity() == null) {
            return;
        }
        if (pending != null && (initial != null || hold != null
            || !client.options.keyUse.getKey().equals(ModKeyMappings.SWITCH_TOOL_MODE.get().getKey()))) {
            return;
        }
        boolean chromatic = mounted.state().is(ModBlocks.CHROMATIC_STONE);
        var menu = WheelMenuBuilder.create().focusTarget(button.getBlockPos());
        Function<MountedButtonBlock, Component> label;
        if (chromatic) {
            choices = Arrays.stream(ChromaticButtonMode.values()).map(mounted::withMode).toList();
            menu.slotsPerPage(choices.size());
            label = choice -> Component.translatable("screen.anvilcraft.big_red_button." + choice.mode().getSerializedName());
        } else {
            var property = AnvilHammerItem.findModifyableProperty(mounted.state());
            if (property == null) {
                return;
            }
            var states = StateUtil.hammerStates(mounted.state(), property);
            choices = states.stream().map(mounted::withState).toList();
            menu.slotsPerPage(StateUtil.hasHammerPages(mounted.state(), property) ? 4 : states.size());
            var selection = HammerWheelDirectionInvoker.plasticraft$selection(states, property, mounted.state());
            if (selection != null) {
                menu.focusSelection(new MountedWheelSelection(button.getBlockState().getValue(BigRedButtonBlock.FACING), selection));
            }
            label = choice -> HammerWheelLabelInvoker.plasticraft$describe(choice.state(), property);
        }
        var camera = client.getCameraEntity().getRotationVector();
        var base = new ModelRenderTarget(button.getBlockPos(), button.getBlockState());
        int index = 0;
        for (var choice : choices) {
            var preview = new BigRedButtonBlockEntity(base.pos(), base.state());
            preview.setLevel(client.level);
            preview.setComponents(DataComponentMap.builder().addAll(button.components())
                .set(PlasticraftDataComponents.MOUNTED_BLOCK.get(), choice).build());
            var icon = new HammerWheelIconRenderer(client.level, base);
            ((ButtonIcon) (Object) icon).plasticraft$setButton(preview);
            var packet = new ChangeMountedButtonStatePacket(button.getBlockPos(), hit.getLocation(), mounted.state(),
                choice.state(), chromatic ? Optional.of(choice.mode()) : Optional.empty());
            menu.action("state_" + index++, label.apply(choice),
                (graphics, pose, width, height) -> icon.render(graphics, camera, Math.min(width, height)),
                context -> applyChoice(packet));
        }
        target = button;
        initial = mounted;
        pending = menu.build();
        startTick = client.level.getGameTime();
    }

    @SubscribeEvent
    public static void key(InputEvent.Key event) {
        if (!ModKeyMappings.shouldIgnoreForDebugChord(event.getAction())) {
            var client = Minecraft.getInstance();
            input(client, event.getAction(), client.options.keyUse.matches(event.getKeyEvent()),
                ModKeyMappings.SWITCH_TOOL_MODE.get().matches(event.getKeyEvent()));
        }
    }

    @SubscribeEvent
    public static void mouse(InputEvent.MouseButton.Post event) {
        var client = Minecraft.getInstance();
        var button = new MouseButtonEvent(0, 0, event.getMouseButtonInfo());
        input(client, event.getAction(), client.options.keyUse.matchesMouse(button),
            ModKeyMappings.SWITCH_TOOL_MODE.get().matchesMouse(button));
    }

    private static void input(Minecraft client, int action, boolean use, boolean switchMode) {
        if (use && action == GLFW.GLFW_RELEASE && initial != null) {
            finish(false);
        } else if (switchMode) {
            modeKey(client, action);
        }
    }

    private static void modeKey(Minecraft client, int action) {
        if (action == GLFW.GLFW_RELEASE && initial == null) {
            finish(client.screen == null && client.isWindowActive());
            return;
        }
        if (action != GLFW.GLFW_PRESS || pending != null || client.screen != null || client.level == null
            || client.player == null || client.player.isSpectator()) {
            return;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = client.player.getItemInHand(hand);
            if (stack.is(ModBlocks.BIG_RED_BUTTON.asItem())) {
                switchWheel(stack, new SwitchButtonBasePacket(hand,
                    stack.getOrDefault(DataComponents.BASE_COLOR, DyeColor.RED), ButtonCaps.isBare(stack)), client.level.getGameTime());
                return;
            }
        }
        if (client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && client.player.mayBuild()
            && client.level.getBlockEntity(hit.getBlockPos()) instanceof BigRedButtonBlockEntity button) {
            var stack = ModBlocks.BIG_RED_BUTTON.asStack();
            stack.applyComponents(button.components());
            switchWheel(stack, new SwitchPlacedButtonPacket(hit.getBlockPos(), hit.getLocation(),
                ButtonCaps.isBare(button.components())), client.level.getGameTime());
        }
    }

    private static void switchWheel(ItemStack stack, CustomPacketPayload packet, long time) {
        var preview = stack.copyWithCount(1);
        ButtonCaps.switchBase(preview);
        pending = WheelMenuBuilder.create().slotsPerPage(1)
            .action("switch_button_base", preview.getItemName(), (graphics, pose, width, height) -> graphics.fakeItem(preview, -8, -8),
                context -> applyChoice(packet)).build();
        startTick = time;
    }

    private static void applyChoice(CustomPacketPayload packet) {
        var client = Minecraft.getInstance();
        if (client.screen instanceof WheelScreenAccessor wheel && wheel.plasticraft$widget() != null
            && !wheel.plasticraft$widget().isClosingAnimationStarted() && client.isWindowActive()) {
            ClientPacketDistributor.sendToServer(packet);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (pending == null) {
            return;
        }
        var client = Minecraft.getInstance();
        var screen = client.screen;
        boolean current = screen instanceof WheelScreenAccessor wheel && wheel.plasticraft$model() == pending;
        if (client.level == null || client.player == null || !client.isWindowActive()
            || (hold != null ? !current : screen != null)
            || target != null && (target.getLevel() != client.level || target.isRemoved()
                || initial == null || !initial.equals(MountedButtonBlock.get(target.components()))
                || !initial.canAdjustWithHammer(client.player))) {
            if (current && screen != null) {
                screen.onClose();
            }
            reset();
            return;
        }
        if (hold != null) {
            return;
        }
        if (initial != null && (!(client.hitResult instanceof BlockHitResult hit) || target == null
            || !target.getBlockPos().equals(hit.getBlockPos()) || !ButtonCaps.isBaseHit(target.getBlockState(), client.level, hit))) {
            reset();
            return;
        }
        if (client.level.getGameTime() - startTick >= (initial == null ? 5 : 3)) {
            hold = new WheelScreenController();
            hold.onHoldKeyPressed(pending);
            if (initial != null && client.screen instanceof WheelScreen wheel) {
                var accessor = (WheelScreenAccessor) wheel;
                if (accessor.plasticraft$model() == pending && accessor.plasticraft$widget() != null) {
                    accessor.plasticraft$selectFocusEntry(choices.indexOf(initial));
                    var window = client.getWindow();
                    wheel.holdSelectionAt(client.mouseHandler.getScaledXPos(window), client.mouseHandler.getScaledYPos(window));
                }
            }
        }
    }

    private static void finish(boolean tap) {
        if (hold != null) {
            hold.onHoldKeyReleased();
        } else if (tap && pending != null) {
            new WheelScreenController().openTap(pending);
        }
        reset();
    }

    private static void reset() {
        pending = null;
        initial = null;
        target = null;
        choices = List.of();
        hold = null;
    }

    /** 每个图标持有自身的按钮预览，关闭动画结束后随轮盘释放。 */
    public interface ButtonIcon {
        void plasticraft$setButton(BigRedButtonBlockEntity button);
    }
}
