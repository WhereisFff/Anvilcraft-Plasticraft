package dev.anvilcraft.plasticraft.client.event;

import dev.anvilcraft.lib.v2.wheel.api.WheelMenuBuilder;
import dev.anvilcraft.lib.v2.wheel.api.WheelMenuModel;
import dev.anvilcraft.lib.v2.wheel.client.gui.screen.WheelScreen;
import dev.anvilcraft.lib.v2.wheel.client.input.WheelScreenController;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.client.renderer.PlasticOrientationIcon;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.mixin.WheelScreenAccessor;
import dev.anvilcraft.plasticraft.network.BondedPlasticHammerRotatePacket;
import dev.anvilcraft.plasticraft.network.BondedPlasticHammerUsePacket;
import dev.anvilcraft.plasticraft.network.PlasticEntityHammerRotatePacket;
import dev.anvilcraft.plasticraft.network.PlasticEntityHammerUsePacket;
import dev.dubhe.anvilcraft.item.tool.AnvilHammerItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** 一次铁砧锤交互共享目标、轮盘选项和世界预览，确保确认的方向与预览一致。 */
@NullMarked
public final class PlasticHammerWheel {
    private static final List<Direction> DIRECTIONS = List.of(
        Direction.UP, Direction.DOWN, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    );
    private static final int HOLD_DELAY_MS = 150;

    private final AbstractPlasticEntity target;
    private final @Nullable BlockPos bondedBlockPos;
    private final InteractionHand hand;
    private final Direction interactionFace;
    private final long startedAt = Util.getMillis();
    private final WheelScreenController controller = new WheelScreenController();
    private @Nullable WheelMenuModel model;

    PlasticHammerWheel(AbstractPlasticEntity target, @Nullable BlockPos bondedBlockPos, InteractionHand hand, Direction interactionFace) {
        this.target = target;
        this.bondedBlockPos = bondedBlockPos == null ? null : bondedBlockPos.immutable();
        this.hand = hand;
        this.interactionFace = interactionFace;
    }

    boolean hasModel(WheelMenuModel model) {
        return this.model == model;
    }

    boolean matchesScreen(@Nullable Screen screen) {
        return this.model == null ? screen == null
            : screen instanceof WheelScreenAccessor wheel && this.hasModel(wheel.plasticraft$model());
    }

    boolean isValid(Minecraft client) {
        if (client.level == null || client.player == null || !client.isWindowActive() || !client.player.isAlive()
            || !(client.player.getItemInHand(this.hand).getItem() instanceof AnvilHammerItem)) {
            return false;
        }
        if (this.bondedBlockPos == null) {
            return this.target.isAlive() && client.level.getEntity(this.target.getId()) == this.target
                && client.player.isWithinEntityInteractionRange(this.target, 0);
        }
        return client.player.isWithinBlockInteractionRange(this.bondedBlockPos, 0)
            && client.level.getBlockEntity(this.bondedBlockPos) instanceof BondedEntityBlockEntity bonded
            && bonded.getOrCreateRenderEntity() == this.target;
    }

    void openIfHeld(Minecraft client) {
        if (this.model != null || !client.options.keyUse.isDown() || Util.getMillis() - this.startedAt < HOLD_DELAY_MS) {
            return;
        }
        var builder = WheelMenuBuilder.create()
            .slotsPerPage(DIRECTIONS.size())
            .focusTarget(this.bondedBlockPos == null ? BlockPos.containing(this.target.getBoundingBox().getCenter()) : this.bondedBlockPos)
            .focusSelection((direction, currentIndex) -> DIRECTIONS.indexOf(direction));
        for (Direction direction : DIRECTIONS) {
            builder.action(
                direction.getName(),
                Component.translatable("screen.anvilcraftplasticraft.hammer_direction." + direction.getName()),
                (graphics, pose, width, height) -> this.renderIcon(graphics, Math.min(width, height), direction),
                context -> this.rotate(direction)
            );
        }
        this.model = builder.build();
        this.controller.onHoldKeyPressed(this.model);
    }

    void selectCurrentFace(WheelScreen screen) {
        var widget = ((WheelScreenAccessor) screen).plasticraft$widget();
        if (widget != null) {
            widget.setCurrentIndex(DIRECTIONS.indexOf(this.target.getOrientation().attachmentFace()));
            var client = Minecraft.getInstance();
            var window = client.getWindow();
            screen.holdSelectionAt(client.mouseHandler.getScaledXPos(window), client.mouseHandler.getScaledYPos(window));
        }
    }

    void release(Minecraft client) {
        if (this.model != null) {
            if (client.screen instanceof WheelScreenAccessor wheel) {
                var widget = wheel.plasticraft$widget();
                if (widget != null && !widget.isClosingAnimationStarted()) {
                    this.controller.onHoldKeyReleased();
                }
            }
        } else if (this.bondedBlockPos == null) {
            ClientPacketDistributor.sendToServer(new PlasticEntityHammerUsePacket(this.target.getId(), this.hand, this.interactionFace));
        } else {
            ClientPacketDistributor.sendToServer(new BondedPlasticHammerUsePacket(this.bondedBlockPos, this.hand, this.interactionFace));
        }
    }

    void cancel(Minecraft client) {
        if (this.model != null && this.matchesScreen(client.screen)) {
            client.setScreen(null);
        }
    }

    @Nullable HammerPreview preview(AbstractPlasticEntity entity) {
        if (this.target != entity || !(Minecraft.getInstance().screen instanceof WheelScreenAccessor wheel)
            || !this.hasModel(wheel.plasticraft$model())) {
            return null;
        }
        var widget = wheel.plasticraft$widget();
        if (widget == null || widget.isClosingAnimationStarted()) {
            return null;
        }
        int index = wheel.plasticraft$selectedEntryIndex();
        return index < 0 ? null : this.preview(DIRECTIONS.get(index));
    }

    private HammerPreview preview(Direction direction) {
        var orientation = new PlasticEntityOrientation(direction, this.target.getOrientation().quarterTurn());
        if (this.bondedBlockPos == null) {
            return new HammerPreview(orientation, this.target.canHammerRotateTo(orientation));
        }
        var level = Minecraft.getInstance().level;
        boolean valid = level != null && level.getBlockEntity(this.bondedBlockPos) instanceof BondedEntityBlockEntity bonded
            && bonded.canHammerRotateTo(orientation);
        return new HammerPreview(orientation, valid);
    }

    private void rotate(Direction direction) {
        if (!this.preview(direction).valid()) {
            return;
        }
        if (this.bondedBlockPos == null) {
            ClientPacketDistributor.sendToServer(new PlasticEntityHammerRotatePacket(this.target.getId(), this.hand, direction));
        } else {
            ClientPacketDistributor.sendToServer(new BondedPlasticHammerRotatePacket(this.bondedBlockPos, this.hand, direction));
        }
    }

    private void renderIcon(GuiGraphicsExtractor graphics, int size, Direction direction) {
        var orientation = new PlasticEntityOrientation(direction, this.target.getOrientation().quarterTurn());
        PlasticOrientationIcon.renderWheel(graphics, size, this.target, orientation);
    }

    public record HammerPreview(PlasticEntityOrientation orientation, boolean valid) {
    }
}
