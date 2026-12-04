package dev.anvilcraft.plasticraft.client.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.entity.PlasticMoldingChamberBlockEntity;
import dev.anvilcraft.plasticraft.client.gui.PlasticraftGuiSounds;
import dev.anvilcraft.plasticraft.inventory.PlasticMoldingChamberMenu;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPalette;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.DyeColor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.regex.Pattern;

final class ImprintColorPanel {
    private static final String PREFIX = "screen.anvilcraftplasticraft.molding.palette.";
    private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath(AnvilcraftPlasticraft.MOD_ID,
        "textures/gui/background/plastic_molding_chamber_imprint_palette.png");
    private static final ResourceLocation PIGMENT_BEAD = ResourceLocation.fromNamespaceAndPath(AnvilcraftPlasticraft.MOD_ID,
        "textures/gui/background/plastic_molding_chamber_pigment_bead.png");
    private static final ResourceLocation PIGMENT_GLASS = ResourceLocation.fromNamespaceAndPath(AnvilcraftPlasticraft.MOD_ID,
        "textures/gui/background/plastic_molding_chamber_pigment_glass.png");
    private static final int SIZE = 58;
    private static final int LAST = SIZE - 1;
    private static final int GLINT_DURATION = 240;
    private static final int DARK = 0xFF383A40;
    private static final int WHITE = 0xFFFFFFFF;
    private static final Pattern HEX = Pattern.compile("#?[0-9a-fA-F]{6}");
    private static final Pattern NUMBER = Pattern.compile("[0-9]{1,3}");
    private static final List<DyeColor> DYES = List.of(DyeColor.WHITE, DyeColor.LIGHT_GRAY, DyeColor.GRAY, DyeColor.BLACK,
        DyeColor.RED, DyeColor.ORANGE, DyeColor.BROWN, DyeColor.YELLOW, DyeColor.LIME, DyeColor.GREEN,
        DyeColor.CYAN, DyeColor.LIGHT_BLUE, DyeColor.BLUE, DyeColor.PURPLE, DyeColor.MAGENTA, DyeColor.PINK);
    private final ImprintCanvas canvas;
    private final PlasticMoldingChamberMenu menu;
    private final Runnable addPigment;
    private final Consumer<@Nullable EditBox> focusBox;
    private final Gradient square;
    private final Gradient spectrum;
    private final boolean[] unlocked = new boolean[SIZE * SIZE];
    private final int[] squareColors = new int[SIZE * SIZE];
    private final BitSet selectable = new BitSet(SIZE * SIZE);
    private @Nullable DyeColor gridBase;
    private @Nullable PlasticMaterial gridMaterial;
    private int gridMask = -1;
    private float gridHue = Float.NaN;
    private final List<EditBox> boxes = new ArrayList<>(4);
    private @Nullable Field focused;
    private @Nullable DyeColor cachedBase;
    private int cachedMask = -1;
    private float cachedHue = Float.NaN;
    private int colorVersion = -1;
    private int left;
    private int top;
    private boolean visible;
    private boolean fieldEdited;
    private Drag drag = Drag.NONE;
    private long lastDragSound;
    private int capturedButtons;
    private int hoveredPigment = -1;
    private long pigmentGlintStart;

    ImprintColorPanel(ImprintCanvas canvas, PlasticMoldingChamberMenu menu, Runnable addPigment, Consumer<@Nullable EditBox> focusBox) {
        this.canvas = canvas;
        this.menu = menu;
        this.addPigment = addPigment;
        this.focusBox = focusBox;
        String path = "imprint/" + menu.sessionId() + "/";
        this.square = new Gradient(path + "sv", SIZE);
        this.spectrum = new Gradient(path + "hue", 8);
    }

    void updateLayout(int leftPos, int topPos, boolean visible) {
        left = leftPos + 264;
        top = topPos + 17;
        if (!visible && this.visible) {
            if (menu.modelEditable()) {
                blur(true);
                finishDrag();
            } else {
                cancelEditing();
            }
            hoveredPigment = -1;
        }
        this.visible = visible;
        if (visible && boxes.isEmpty()) {
            for (Field field : Field.ORDER) {
                EditBox box = new EditBox(Minecraft.getInstance().font, field.width - 2, 9, label(field.key));
                box.setBordered(false);
                box.setTextShadow(false);
                boxes.add(box);
            }
        }
        if (boxes.isEmpty()) {
            return;
        }
        for (Field field : Field.ORDER) {
            EditBox box = box(field);
            box.setX(left + field.left + 1);
            box.setY(top + field.top + (field == Field.HEX ? 2 : 3));
            box.setVisible(visible);
        }
        Field focusedField = focused;
        if (focusedField != null && !box(focusedField).isFocused()) {
            focusBox.accept(box(focusedField));
        }
    }

    void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!visible) {
            return;
        }
        synchronizeFields();
        updateTextures();
        graphics.blit(BACKGROUND, left, top, 0, 0, 80, 116, 80, 116);
        square.blit(graphics, left + 5, top + 27);
        spectrum.blit(graphics, left + 67, top + 27);
        swatch(graphics, !canvas.editingSecondary());
        swatch(graphics, canvas.editingSecondary());
        int x = mouseX - left;
        int y = mouseY - top;
        boolean editable = menu.modelEditable();
        if (editable && inside(x, y, 16, 4, 6, 7)) {
            graphics.fill(left + 16, top + 4, left + 22, top + 11, 0x45FFFFFF);
        }
        List<Integer> history = canvas.colorHistory();
        for (int i = 0; i < history.size(); i++) {
            int hx = left + 25 + i * 5;
            colorChip(graphics, hx, top + 17, 5, 6, history.get(i));
            if (editable && inside(x, y, 25 + i * 5, 17, 5, 6)) {
                graphics.renderOutline(hx, top + 17, 5, 6, WHITE);
            }
        }
        if (menu.effectivePigmentMask() != 0) {
            drawCursors(graphics);
        }
        drawPigments(graphics, x, y);
        for (Field field : Field.ORDER) {
            EditBox box = box(field);
            int padding = Math.max(0, (field.width - 2 - Minecraft.getInstance().font.width(box.getValue())) / 2);
            box.setX(left + field.left + 1 + padding);
            MoldingGuiGraphics.enableScissor(graphics, box.getX(), box.getY() - 1, box.getRight(), box.getBottom());
            box.render(graphics, mouseX, mouseY, partialTick);
            graphics.disableScissor();
        }
        if (!editable) {
            graphics.fill(left, top, left + 80, top + 116, 0x66404040);
        }
    }

    private void swatch(GuiGraphics graphics, boolean secondary) {
        int x = left + (secondary ? 10 : 4);
        int y = top + (secondary ? 11 : 4);
        colorChip(graphics, x + 1, y + 1, 10, 10, secondary ? canvas.secondaryColor() : canvas.primaryColor());
        if (secondary != canvas.editingSecondary()) {
            graphics.renderOutline(x, y, 12, 12, DARK);
            return;
        }
        int phase = (int) (Util.getMillis() / 30);
        for (int i = 0; i < 11; i++) {
            outlinePixel(graphics, x + i, y, phase, i);
            outlinePixel(graphics, x + 11, y + i, phase, 11 + i);
            outlinePixel(graphics, x + 11 - i, y + 11, phase, 22 + i);
            outlinePixel(graphics, x, y + 11 - i, phase, 33 + i);
        }
    }

    private static void outlinePixel(GuiGraphics graphics, int x, int y, int phase, int distance) {
        graphics.fill(x, y, x + 1, y + 1, ImprintSelection.outlineColor(phase + distance * 64 / 44));
    }

    private static void colorChip(GuiGraphics graphics, int x, int y, int width, int height, int argb) {
        if ((argb >>> 24) != 255) {
            graphics.fill(x, y, x + width, y + height, 0xFF65686D);
            graphics.fill(x, y, x + width / 2, y + height / 2, 0xFFACAFB3);
            graphics.fill(x + width / 2, y + height / 2, x + width, y + height, 0xFFACAFB3);
        }
        graphics.fill(x, y, x + width, y + height, argb);
    }

    private void drawCursors(GuiGraphics graphics) {
        int cx = left + 5 + Math.round(canvas.saturation() * LAST);
        int cy = top + 27 + Math.round((1f - canvas.value()) * LAST);
        MoldingGuiGraphics.enableScissor(graphics, left + 5, top + 27, left + 5 + SIZE, top + 27 + SIZE);
        graphics.fill(cx - 1, cy - 2, cx + 2, cy - 1, 0xFF111111);
        graphics.fill(cx - 1, cy + 2, cx + 2, cy + 3, 0xFF111111);
        graphics.fill(cx - 2, cy - 1, cx - 1, cy + 2, 0xFF111111);
        graphics.fill(cx + 2, cy - 1, cx + 3, cy + 2, 0xFF111111);
        graphics.renderOutline(cx - 1, cy - 1, 3, 3, WHITE);
        graphics.disableScissor();
        int hy = top + 27 + Math.clamp(Math.round(canvas.hue() * SIZE / 360f), 0, LAST);
        drawPointer(graphics, left + 65, left + 67, hy);
        drawPointer(graphics, left + 76, left + 74, hy);
    }

    private static void drawPointer(GuiGraphics graphics, int edge, int tip, int y) {
        graphics.fill(edge, y - 2, edge + 1, y + 3, DARK);
        graphics.fill(Math.min(edge, tip), y - 1, Math.max(edge, tip) + 1, y + 2, DARK);
        graphics.fill(edge, y - 1, edge + 1, y + 2, WHITE);
        graphics.fill(Math.min(edge, tip), y, Math.max(edge, tip) + 1, y + 1, WHITE);
    }

    private void drawPigments(GuiGraphics graphics, int mouseX, int mouseY) {
        int mask = menu.effectivePigmentMask();
        long now = Util.getMillis();
        int hovered = -1;
        for (int i = 0; i < DYES.size(); i++) {
            DyeColor dye = DYES.get(i);
            int x = left + 8 + 4 * i;
            int color = ImprintPalette.representativeColor(dye);
            if ((mask & (1 << dye.getId())) != 0) {
                graphics.fill(x, top + 89, x + 4, top + 96, color);
                MoldingGuiGraphics.withAlphaBlend(() -> graphics.blit(PIGMENT_BEAD, x, top + 89, 0, 0, 4, 7, 4, 7));
                if (menu.modelEditable() && inside(mouseX, mouseY, 8 + 4 * i, 89, 4, 7)) {
                    hovered = i;
                }
            }
        }
        if (hovered != hoveredPigment) {
            hoveredPigment = hovered;
            pigmentGlintStart = now;
        }
        long elapsed = now - pigmentGlintStart;
        if (hovered >= 0 && elapsed < GLINT_DURATION) {
            drawGlint(graphics, left + 8 + 4 * hovered, top + 89, (float) elapsed / GLINT_DURATION);
        }
        MoldingGuiGraphics.withAlphaBlend(() -> graphics.blit(PIGMENT_GLASS, left + 8, top + 89, 0, 0, 64, 7, 64, 7));
        if (menu.modelEditable() && inside(mouseX, mouseY, 7, 88, 66, 9) && carriedDye() != null) {
            graphics.renderOutline(left + 7, top + 88, 66, 9, 0xDFFFFFFF);
        }
    }

    private static void drawGlint(GuiGraphics graphics, int x, int y, float progress) {
        for (int row = 0; row < 7; row++) {
            float center = progress * 9 - 2 - row * 0.5f;
            for (int col = 0; col < 4; col++) {
                int alpha = Math.round(155 * Math.max(0, 1 - Math.abs(col - center)));
                if (alpha > 0) {
                    graphics.fill(x + col, y + row, x + col + 1, y + row + 1, alpha << 24 | 0xFFFFFF);
                }
            }
        }
    }

    private void updateTextures() {
        DyeColor base = menu.imprintBaseColor();
        int mask = menu.effectivePigmentMask();
        boolean pigmentsChanged = base != cachedBase || mask != cachedMask;
        if (pigmentsChanged) {
            DynamicTexture texture = spectrum.texture();
            NativeImage pixels = Objects.requireNonNull(texture.getPixels());
            for (int row = 0; row < SIZE; row++) {
                float hue = rowHue(row);
                int color = ImprintPalette.hsvToRgb(hue, 1f, 1f);
                if (mask == 0) {
                    color = 0xFF242424;
                } else if (mask != ImprintPalette.ALL_PIGMENTS && !ImprintPalette.hueHasUnlocked(hue, base, mask)) {
                    color = mix(color, 0xFF1E2024, 78);
                }
                for (int col = 0; col < spectrum.width; col++) {
                    pixels.setPixelRGBA(col, row, FastColor.ABGR32.fromArgb32(color));
                }
            }
            texture.upload();
        }
        float hue = canvas.hue();
        if (pigmentsChanged || hue != cachedHue || menu.imprintMaterial() != gridMaterial) {
            updateGrid(hue);
            drawSquare();
        }
        cachedBase = base;
        cachedMask = mask;
        cachedHue = hue;
    }

    private void updateGrid(float hue) {
        DyeColor base = menu.imprintBaseColor();
        int mask = menu.effectivePigmentMask();
        PlasticMaterial material = menu.imprintMaterial();
        if (hue == gridHue && base == gridBase && mask == gridMask && material == gridMaterial) {
            return;
        }
        gridHue = hue;
        gridBase = base;
        gridMask = mask;
        gridMaterial = material;
        for (int row = 0; row < SIZE; row++) {
            float value = 1f - row / (float) LAST;
            for (int col = 0; col < SIZE; col++) {
                float sat = col / (float) LAST;
                int index = row * SIZE + col;
                unlocked[index] = mask == ImprintPalette.ALL_PIGMENTS
                    || ImprintPalette.isDyeUnlocked(ImprintPalette.ownerDye(hue, sat, value), base, mask);
                int color = ImprintPalette.hsvToRgb(hue, sat, value);
                squareColors[index] = color;
                // 8 位 RGB 舍入可能改变边界像素的染料归属，吸附点还需符合服务端判定。
                selectable.set(index, unlocked[index] && (mask == ImprintPalette.ALL_PIGMENTS
                    || ImprintPalette.allowsColor(color, material, base, mask)));
            }
        }
    }

    private void drawSquare() {
        DynamicTexture texture = square.texture();
        NativeImage pixels = Objects.requireNonNull(texture.getPixels());
        for (int row = 0; row < SIZE; row++) {
            for (int col = 0; col < SIZE; col++) {
                int index = row * SIZE + col;
                int color = squareColors[index];
                if (gridMask == 0) {
                    color = (col + row) % 4 < 2 ? 0xFF282828 : 0xFF202020;
                } else if (!unlocked[index]) {
                    int charcoal = ((col + row) % 4 < 2) ? 0xFF27292D : 0xFF1E2024;
                    color = mix(color, charcoal, 78);
                    boolean border = col > 0 && unlocked[index - 1] || col < LAST && unlocked[index + 1]
                        || row > 0 && unlocked[index - SIZE] || row < LAST && unlocked[index + SIZE];
                    if (border) {
                        color = mix(color, 0xFFAAAAAA, 22);
                    }
                }
                pixels.setPixelRGBA(col, row, FastColor.ABGR32.fromArgb32(color));
            }
        }
        texture.upload();
    }

    private static int mix(int color, int tint, int percent) {
        int rgb = 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = color >> shift & 255;
            int b = tint >> shift & 255;
            rgb |= (a * (100 - percent) + b * percent) / 100 << shift;
        }
        return rgb;
    }

    List<Component> tooltip(double mouseX, double mouseY) {
        double x = mouseX - left;
        double y = mouseY - top;
        if (!visible) {
            return List.of();
        }
        for (Field field : Field.ORDER) {
            if (field.contains(x, y)) {
                return List.of(label(field.key));
            }
        }
        if (secondaryAt(x, y)) {
            return List.of(label("secondary"));
        }
        if (inside(x, y, 4, 4, 12, 12)) {
            return List.of(label("primary"));
        }
        if (inside(x, y, 16, 4, 6, 7)) {
            return List.of(label("swap"));
        }
        if (inside(x, y, 25, 17, 50, 6)) {
            int index = ((int) x - 25) / 5;
            if (index < canvas.colorHistory().size()) {
                return List.of(Component.translatable(PREFIX + "history", hex(canvas.colorHistory().get(index))));
            }
        }
        if (inside(x, y, 8, 89, 64, 7)) {
            DyeColor dye = dyeAt(x);
            Component name = Component.translatable("item.minecraft." + dye.getName() + "_dye");
            if (!menu.modelEditable() || (menu.pigmentMask() & (1 << dye.getId())) != 0
                || (dye == menu.imprintBaseColor() && carriedDye() != dye)) {
                return List.of(name);
            }
            return List.of(Component.translatable(PREFIX + "insert_dye", name));
        }
        return List.of();
    }

    boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!visible) {
            return false;
        }
        synchronizeFields();
        double x = mouseX - left;
        double y = mouseY - top;
        Field target = fieldAt(x, y);
        if (focused != target) {
            blur(true);
        }
        if (!inside(x, y, 0, 0, 80, 116)) {
            return false;
        }
        capturedButtons |= 1 << button;
        if (button == 0 || button == 1) {
            canvas.commitFloating();
        }
        if (target == null) {
            focusBox.accept(null);
        }
        if (target != null && button == 0) {
            if (focused != target) {
                focus(target);
            } else {
                box(target).mouseClicked(mouseX, mouseY, button);
            }
        } else if (inside(x, y, 7, 88, 66, 9)) {
            DyeColor carried = carriedDye();
            if ((button == 0 || button == 1) && carried != null && menu.modelEditable()) {
                addPigment.run();
                if ((menu.pigmentMask() & (1 << carried.getId())) == 0) {
                    PlasticraftGuiSounds.click();
                }
            } else if (button == 0 && menu.getCarried().isEmpty() && inside(x, y, 8, 89, 64, 7)) {
                DyeColor dye = dyeAt(x);
                boolean unlocked = ImprintPalette.isDyeUnlocked(dye, menu.imprintBaseColor(), menu.pigmentMask());
                if (applyColor(unlocked && canvas.setRgb(ImprintPalette.representativeColor(dye)))) {
                    PlasticraftGuiSounds.click();
                }
            }
        } else if (button == 0) {
            clickColor(x, y);
        }
        return true;
    }

    boolean contains(double mouseX, double mouseY) {
        return visible && inside(mouseX, mouseY, left, top, 80, 116);
    }

    private void clickColor(double x, double y) {
        if (secondaryAt(x, y)) {
            canvas.setEditingSecondary(true);
        } else if (inside(x, y, 4, 4, 12, 12)) {
            canvas.setEditingSecondary(false);
        } else if (inside(x, y, 16, 4, 6, 7)) {
            canvas.swapColors();
        } else if (inside(x, y, 25, 17, 50, 6)) {
            int index = ((int) x - 25) / 5;
            if (index >= canvas.colorHistory().size() || !applyColor(canvas.setRgb(canvas.colorHistory().get(index)))) {
                return;
            }
        } else if (inside(x, y, 4, 26, 60, 60) || inside(x, y, 66, 26, 10, 60)) {
            if (menu.effectivePigmentMask() == 0) {
                return;
            }
            drag = x < 64 ? Drag.SQUARE : Drag.HUE;
            dragColor(x, y);
            lastDragSound = Util.getMillis();
        } else {
            return;
        }
        PlasticraftGuiSounds.click();
    }

    private boolean secondaryAt(double x, double y) {
        return inside(x, y, 10, 11, 12, 12) && (canvas.editingSecondary() || !inside(x, y, 4, 4, 12, 12));
    }

    boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if ((capturedButtons & 1 << button) == 0) {
            return false;
        }
        if (button == 0) {
            if (drag != Drag.NONE) {
                float hue = canvas.hue();
                float saturation = canvas.saturation();
                float value = canvas.value();
                dragColor(mouseX - left, mouseY - top);
                long now = Util.getMillis();
                if (drag == Drag.HUE && hue != canvas.hue() && now - lastDragSound >= 50) {
                    PlasticraftGuiSounds.tick(0.95f + 0.5f * canvas.hue() / 360f, 0.30f);
                    lastDragSound = now;
                } else if (drag == Drag.SQUARE && (saturation != canvas.saturation() || value != canvas.value())
                    && now - lastDragSound >= 60) {
                    PlasticraftGuiSounds.tick(1.10f + 0.15f * canvas.value(), 0.25f);
                    lastDragSound = now;
                }
            } else if (focused != null) {
                box(focused).mouseDragged(mouseX, mouseY, button, dx, dy);
            }
        }
        return true;
    }

    private void dragColor(double x, double y) {
        int row = Math.clamp((int) Math.floor(y - 27), 0, LAST);
        float hue = canvas.hue();
        float sat = canvas.saturation();
        float value = canvas.value();
        if (drag == Drag.HUE) {
            hue = nearestHue(row);
            if (hue == canvas.hue()) {
                return;
            }
            if (ImprintPalette.isDyeUnlocked(ImprintPalette.ownerDye(hue, sat, value), menu.imprintBaseColor(), menu.pigmentMask())
                && canvas.setHsv(hue, sat, value)) {
                return;
            }
        } else {
            int col = Math.clamp((int) Math.floor(x - 5), 0, LAST);
            updateGrid(hue);
            sat = col / (float) LAST;
            value = 1f - row / (float) LAST;
            if (selectable.get(row * SIZE + col)) {
                canvas.setHsv(hue, sat, value);
                return;
            }
        }
        updateGrid(hue);
        float column = sat * LAST;
        float line = (1f - value) * LAST;
        float nearest = Float.POSITIVE_INFINITY;
        int best = -1;
        for (int i = selectable.nextSetBit(0); i >= 0; i = selectable.nextSetBit(i + 1)) {
            float dx = i % SIZE - column;
            float dy = i / SIZE - line;
            float distance = dx * dx + dy * dy;
            if (distance < nearest) {
                nearest = distance;
                best = i;
            }
        }
        if (best >= 0) {
            canvas.setHsv(hue, (best % SIZE) / (float) LAST, 1f - (best / SIZE) / (float) LAST);
        }
    }

    private float nearestHue(int row) {
        int mask = menu.effectivePigmentMask();
        DyeColor base = menu.imprintBaseColor();
        if (mask == ImprintPalette.ALL_PIGMENTS || ImprintPalette.hueHasUnlocked(rowHue(row), base, mask)) {
            return rowHue(row);
        }
        int closest = row;
        int distance = SIZE;
        for (int i = 0; i < SIZE; i++) {
            if (Math.abs(row - i) < distance && ImprintPalette.hueHasUnlocked(rowHue(i), base, mask)) {
                closest = i;
                distance = Math.abs(row - i);
            }
        }
        return rowHue(closest);
    }

    private static float rowHue(int row) {
        return row * 360f / SIZE;
    }

    boolean mouseReleased(double mouseX, double mouseY, int button) {
        int bit = 1 << button;
        if ((capturedButtons & bit) == 0) {
            return false;
        }
        capturedButtons &= ~bit;
        if (button == 0 && drag != Drag.NONE) {
            canvas.rememberColor();
            drag = Drag.NONE;
        }
        return true;
    }

    void finishDrag() {
        if (drag != Drag.NONE) {
            canvas.rememberColor();
        }
        drag = Drag.NONE;
        capturedButtons = 0;
    }

    void cancelEditing() {
        blur(false);
        drag = Drag.NONE;
        capturedButtons = 0;
    }

    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (!visible || amount == 0) {
            return false;
        }
        Field field = fieldAt(mouseX - left, mouseY - top);
        if (field == null || field == Field.HEX) {
            return false;
        }
        blur(true);
        int step = Screen.hasShiftDown() ? 10 : 1;
        int previous = displayNumber(field);
        int value = previous + (amount > 0 ? step : -step);
        applyNumber(field, Math.clamp(value, 0, field.max));
        if (previous != displayNumber(field)) {
            PlasticraftGuiSounds.tick(amount > 0 ? 1.30f : 1.15f, 0.32f);
        }
        synchronizeFields();
        return true;
    }

    boolean keyPressed(int key, int scanCode, int modifiers) {
        Field field = focused;
        if (field == null) {
            return false;
        }
        switch (key) {
            case InputConstants.KEY_ESCAPE -> blur(false);
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> blur(true);
            case InputConstants.KEY_TAB -> {
                blur(true);
                int direction = (modifiers & 1) != 0 ? -1 : 1;
                focus(Field.ORDER.get(Math.floorMod(field.ordinal() + direction, Field.ORDER.size())));
            }
            default -> {
                EditBox box = box(field);
                String before = box.getValue();
                box.keyPressed(key, scanCode, modifiers);
                fieldEdited |= !before.equals(box.getValue());
            }
        }
        return true;
    }

    boolean charTyped(char character, int modifiers) {
        if (focused == null) {
            return false;
        }
        EditBox box = box(focused);
        String before = box.getValue();
        box.charTyped(character, modifiers);
        fieldEdited |= !before.equals(box.getValue());
        return true;
    }

    private void focus(Field field) {
        focused = field;
        EditBox box = box(field);
        focusBox.accept(box);
        fieldEdited = false;
        box.moveCursorToEnd(false);
        box.setHighlightPos(0);
    }

    private void blur(boolean commit) {
        Field field = focused;
        if (field == null) {
            return;
        }
        EditBox box = box(field);
        String input = box.getValue().strip();
        focusBox.accept(null);
        focused = null;
        if (commit && fieldEdited) {
            if (field == Field.HEX && HEX.matcher(input).matches()) {
                String digits = input.startsWith("#") ? input.substring(1) : input;
                applyColor(canvas.setRgb(0xFF000000 | Integer.parseInt(digits, 16)));
            } else if (field != Field.HEX && NUMBER.matcher(input).matches()) {
                int value = Integer.parseInt(input);
                if (value <= field.max) {
                    applyNumber(field, value);
                }
            }
        } else if (commit) {
            canvas.rememberColor();
        }
        colorVersion = -1;
        synchronizeFields();
    }

    private void applyNumber(Field field, int number) {
        float hue = field == Field.HUE ? number : canvas.hue();
        float sat = field == Field.SATURATION ? number / 100f : canvas.saturation();
        float value = field == Field.VALUE ? number / 100f : canvas.value();
        applyColor(canvas.setHsv(hue, sat, value));
    }

    private boolean applyColor(boolean accepted) {
        if (accepted) {
            canvas.rememberColor();
        } else {
            menu.showTitleMessage(Component.translatable("message.anvilcraftplasticraft.molding.imprint_palette_locked"));
        }
        return accepted;
    }

    private void synchronizeFields() {
        if (colorVersion != canvas.colorVersion()) {
            for (Field field : Field.ORDER) {
                box(field).setValue(display(field));
            }
            fieldEdited = false;
            colorVersion = canvas.colorVersion();
        }
    }

    private String display(Field field) {
        return field == Field.HEX ? hex(canvas.color()) : Integer.toString(displayNumber(field));
    }

    private int displayNumber(Field field) {
        return switch (field) {
            case HUE -> Math.round(canvas.hue()) % 360;
            case SATURATION -> Math.round(canvas.saturation() * 100);
            case VALUE -> Math.round(canvas.value() * 100);
            case HEX -> throw new IllegalArgumentException(field.key);
        };
    }

    private static String hex(int color) {
        return String.format(Locale.ROOT, "#%06x", color & 0xFFFFFF);
    }

    private static Component label(String key) {
        return Component.translatable(PREFIX + key);
    }

    private @Nullable DyeColor carriedDye() {
        return PlasticMoldingChamberBlockEntity.imprintDyeColor(menu.getCarried());
    }

    private static DyeColor dyeAt(double x) {
        return DYES.get(Math.clamp(((int) x - 8) / 4, 0, DYES.size() - 1));
    }

    private static boolean inside(double x, double y, int left, int top, int width, int height) {
        return x >= left && y >= top && x < left + width && y < top + height;
    }

    private static @Nullable Field fieldAt(double x, double y) {
        for (Field field : Field.ORDER) {
            if (field.contains(x, y)) {
                return field;
            }
        }
        return null;
    }

    private EditBox box(Field field) {
        return boxes.get(field.ordinal());
    }

    void close() {
        finishDrag();
        blur(false);
        square.close();
        spectrum.close();
        cachedMask = -1;
    }

    private enum Drag {
        NONE, SQUARE, HUE
    }

    private enum Field {
        HEX("hex", 24, 4, 52, 11, 0),
        HUE("hue", 4, 99, 22, 13, 359),
        SATURATION("saturation", 29, 99, 22, 13, 100),
        VALUE("value", 54, 99, 22, 13, 100);

        private static final List<Field> ORDER = List.of(values());
        private final String key;
        private final int left;
        private final int top;
        private final int width;
        private final int height;
        private final int max;

        Field(String key, int x, int y, int width, int height, int max) {
            this.key = key;
            this.left = x;
            this.top = y;
            this.width = width;
            this.height = height;
            this.max = max;
        }

        boolean contains(double mouseX, double mouseY) {
            return inside(mouseX, mouseY, left, top, width, height);
        }
    }

    private static final class Gradient {
        private final ResourceLocation id;
        private final int width;
        private @Nullable DynamicTexture texture;

        private Gradient(String name, int width) {
            this.id = ResourceLocation.fromNamespaceAndPath(AnvilcraftPlasticraft.MOD_ID, "dynamic/" + name);
            this.width = width;
        }

        private DynamicTexture texture() {
            if (texture == null) {
                DynamicTexture created = new DynamicTexture(width, SIZE, false);
                try {
                    Minecraft.getInstance().getTextureManager().register(id, created);
                } catch (RuntimeException exception) {
                    created.close();
                    throw exception;
                }
                texture = created;
            }
            return texture;
        }

        private void blit(GuiGraphics graphics, int x, int y) {
            graphics.blit(id, x, y, 0, 0, width, SIZE, width, SIZE);
        }

        private void close() {
            if (texture != null) {
                Minecraft.getInstance().getTextureManager().release(id);
                texture = null;
            }
        }
    }
}
