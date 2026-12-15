package dev.anvilcraft.plasticraft.client.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.network.InventoryTrayEdit;
import dev.dubhe.anvilcraft.block.entity.ItemDetectorBlockEntity;
import dev.dubhe.anvilcraft.client.gui.component.CycleFilterModeButton;
import dev.dubhe.anvilcraft.client.gui.component.ItemCollectorButton;
import dev.dubhe.anvilcraft.client.gui.component.SwitchableButton;
import dev.dubhe.anvilcraft.constant.Constant;
import dev.dubhe.anvilcraft.constant.SharedTextures;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** 检测器只在浮窗中呈现设置和九个样本格，样本由下层背包的指针或快捷键提供。 */
final class TrayDetectorScreen extends Screen {
    private static final Identifier BACKGROUND = SharedTextures.bg("machine", "item_detector");
    private final TrayEditor editor;
    private final ItemDetectorBlockEntity detector;
    private int hovered = -1;

    TrayDetectorScreen(TrayEditor editor, ItemDetectorBlockEntity detector, Component title) {
        super(title);
        this.editor = editor;
        this.detector = detector;
    }

    @Override
    protected void init() {
        this.addRenderableWidget(new CycleFilterModeButton(75, 54, button -> {
            this.detector.setFilterMode(this.detector.getFilterMode().cycle());
            this.save();
        }, this.detector::getFilterMode));
        var output = this.addRenderableWidget(new SwitchableButton(57, 54, 16, 16,
            List.of(SharedTextures.BUTTON_REVERSE_OFF, SharedTextures.BUTTON_REVERSE_ON, SharedTextures.BUTTON_INVERSE),
            16, 16, 32, (button, index) -> {
                this.detector.setOutputMode(ItemDetectorBlockEntity.OutputMode.values()[index]);
                this.save();
            }, List.of(
                Component.translatable("screen.anvilcraft.button.reverse_off"),
                Component.translatable("screen.anvilcraft.button.reverse"),
                Component.translatable("screen.anvilcraft.button.inverse")
            )));
        output.setCurrent(this.detector.getOutputMode().ordinal());
        this.addRenderableWidget(new ItemCollectorButton(43, 23, "minus", button -> this.range(-1)));
        this.addRenderableWidget(new ItemCollectorButton(81, 23, "add", button -> this.range(1)));
    }

    private void save() {
        this.editor.send(new InventoryTrayEdit.Detector(this.detector.getRange(), this.detector.getFilterMode(),
            this.detector.getOutputMode()));
    }

    private void range(int delta) {
        int previous = this.detector.getRange();
        this.detector.setRange(previous + delta);
        if (previous != this.detector.getRange()) {
            this.save();
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int x, int y, float partialTick) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, 0, 0, 0, 0, this.width, this.height, 256, 256);
        graphics.text(this.font, this.title, (this.width - this.font.width(this.title)) / 2, Constant.SCREEN_TITLE_Y, 0xFF404040, false);
        graphics.centeredText(this.font, Integer.toString(this.detector.getRange()), 67, 24, 0xFFFFFFFF);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int x, int y, float partialTick) {
        super.extractRenderState(graphics, x, y, partialTick);
        this.hovered = filterAt(x, y);
        for (int i = 0; i < 9; i++) {
            var item = this.detector.getFilter().getItem(i);
            int left = 98 + i % 3 * 18;
            int top = 18 + i / 3 * 18;
            graphics.item(item, left, top);
            graphics.itemDecorations(this.font, item, left, top);
            if (i == this.hovered) {
                graphics.fill(left - 1, top - 1, left + 17, top + 17, 0x80FFFFFF);
                if (this.minecraft.player != null && this.minecraft.player.containerMenu.getCarried().isEmpty()) {
                    if (item.isEmpty()) {
                        graphics.setTooltipForNextFrame(Component.translatable("tooltip.anvilcraftplasticraft.tray_filter"), x, y);
                    } else {
                        graphics.setComponentTooltipForNextFrame(this.font, List.of(item.getHoverName(),
                            Component.translatable("screen.anvilcraft.filter.scroll_to_change"),
                            Component.translatable("screen.anvilcraft.filter.shift_to_scroll_faster")), x, y);
                    }
                }
            }
        }
    }

    private static int filterAt(double x, double y) {
        return x >= 97 && x < 151 && y >= 17 && y < 71 ? ((int) y - 17) / 18 * 3 + ((int) x - 97) / 18 : -1;
    }

    private void filter(int index, ItemStack item) {
        if (MoldedPlasticData.get(item).filter(data -> MoldingProductTypes.isTray(data.finalType())).isPresent()) {
            return;
        }
        this.detector.getFilter().setItem(index, item.copy());
        this.editor.send(new InventoryTrayEdit.Filter(index, item.copy()));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int slot = filterAt(event.x(), event.y());
        if (slot >= 0 && this.minecraft.player != null) {
            var cursor = this.minecraft.player.containerMenu.getCarried();
            if (event.button() == 0 || event.button() == 1) {
                if (!cursor.isEmpty()) {
                    this.filter(slot, event.button() == 1 ? cursor.copyWithCount(1) : cursor);
                } else if (event.hasShiftDown() || event.button() == 1) {
                    this.filter(slot, ItemStack.EMPTY);
                }
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.hovered >= 0 && this.minecraft.player != null) {
            var key = InputConstants.getKey(event);
            if (this.minecraft.options.keySwapOffhand.isActiveAndMatches(key)) {
                this.filter(this.hovered, this.minecraft.player.getOffhandItem());
                return true;
            }
            for (int i = 0; i < Inventory.SELECTION_SIZE; i++) {
                if (this.minecraft.options.keyHotbarSlots[i].isActiveAndMatches(key)) {
                    this.filter(this.hovered, this.minecraft.player.getInventory().getItem(i));
                    return true;
                }
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        int step = (int) Math.signum(dy);
        if (x >= 43 && x < 91 && y >= 22 && y < 35) {
            this.range(step);
            return true;
        }
        int slot = filterAt(x, y);
        if (slot >= 0) {
            var item = this.detector.getFilter().getItem(slot);
            if (!item.isEmpty()) {
                int count = Math.clamp(item.getCount() + step * (this.minecraft.hasShiftDown() ? 5 : 1), 1, item.getMaxStackSize());
                this.filter(slot, item.copyWithCount(count));
            }
            return true;
        }
        return false;
    }

    @Override
    public void removed() {
        this.editor.removed();
    }
}
