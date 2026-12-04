package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.PlasticraftGuiSounds;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingGuiTransform;
import dev.anvilcraft.plasticraft.inventory.PlasticMoldingChamberMenu;
import dev.anvilcraft.plasticraft.molding.machine.MoldingProductionMode;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;

import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

final class MoldingModeRoller {
    private static final int LEFT = 41;
    private static final int TOP = 164;
    private static final int WIDTH = 40;
    private static final int HEIGHT = 12;
    private static final double RADIUS = WIDTH / 2d;
    private static final int SECTOR_TEX_WIDTH = 42;
    private static final double SECTOR_CENTER = SECTOR_TEX_WIDTH * 0.5;
    private static final int ICON_SIZE = 10;
    private static final double MODE_ANGLE = Math.TAU / MoldingProductionMode.values().length;
    private static final int DETENT_WIDTH = 7;
    private static final long CONFIRMATION_TIMEOUT_MS = 500;
    private static final ResourceLocation ROLLER_TEXTURE = icon("mode_roller");
    private static final ResourceLocation[] ICONS = {icon("cycle"), icon("redstone"), icon("once")};
    private final PlasticMoldingChamberMenu menu;
    private final BooleanSupplier readyToSend;
    private final IntConsumer sendMode;
    private double scrollRemainder;
    private int target;
    private double position;
    private long lastFrame;
    private boolean localTarget;
    private int pendingMode = -1;
    private long sentRevision;
    private long pendingSince;
    private boolean dragging;
    private double startX;
    private double startPosition;
    private boolean moved;
    private int dragDetent;
    private long nextTickTime;

    MoldingModeRoller(PlasticMoldingChamberMenu menu, BooleanSupplier readyToSend, IntConsumer sendMode) {
        this.menu = menu;
        this.readyToSend = readyToSend;
        this.sendMode = sendMode;
        this.target = menu.productionMode().protocolId();
        this.position = this.target;
        this.lastFrame = Util.getMillis();
    }

    private static ResourceLocation icon(String name) {
        return AnvilcraftPlasticraft.of("textures/gui/button/plastic_molding_chamber/" + name + ".png");
    }

    static boolean contains(double x, double y) {
        return x >= LEFT && x < LEFT + WIDTH && y >= TOP && y < TOP + HEIGHT;
    }

    MoldingProductionMode mode() {
        return MoldingProductionMode.fromProtocolId(Math.floorMod(this.target, ICONS.length));
    }

    void synchronize() {
        int actual = this.menu.productionMode().protocolId();
        boolean awaitingConfirmation = this.pendingMode >= 0 && this.pendingMode != actual;
        if (!this.menu.writable() || awaitingConfirmation && (this.sentRevision != this.menu.revision()
            || Util.getMillis() - this.pendingSince >= CONFIRMATION_TIMEOUT_MS)) {
            this.dragging = false;
            this.localTarget = false;
            this.pendingMode = -1;
        }
        if (!this.localTarget) {
            this.target += Math.floorMod(actual - this.target + 1, ICONS.length) - 1;
            return;
        }
        // 服务端一次确认一档，快速拨满一圈时初始档位与最终目标可能相同。
        if (this.pendingMode >= 0 && this.pendingMode != actual) {
            return;
        }
        this.pendingMode = -1;
        int desired = this.mode().protocolId();
        if (actual == desired) {
            this.localTarget = false;
        } else if (this.readyToSend.getAsBoolean()) {
            this.pendingMode = desired;
            this.sentRevision = this.menu.revision();
            this.pendingSince = Util.getMillis();
            this.sendMode.accept(desired);
        }
    }

    boolean hasUnsentMode() {
        return this.localTarget && this.mode().protocolId() != this.pendingMode;
    }

    void scroll(double amount) {
        this.synchronize();
        if (this.menu.writable() && !this.dragging && amount != 0) {
            if (Math.signum(amount) != Math.signum(this.scrollRemainder)) {
                this.scrollRemainder = 0;
            }
            this.scrollRemainder += amount;
            int steps = (int) this.scrollRemainder;
            this.scrollRemainder -= steps;
            if (steps != 0) {
                this.select(-steps);
            }
        }
    }

    void press(double x) {
        this.synchronize();
        if (this.menu.writable()) {
            this.dragging = true;
            this.startX = x;
            this.startPosition = this.position;
            this.moved = false;
            this.dragDetent = 0;
        }
    }

    boolean drag(double x) {
        if (this.dragging && this.menu.writable()) {
            int detent = (int) (this.updateDragPosition(x) / DETENT_WIDTH);
            if (detent != this.dragDetent) {
                this.dragDetent = detent;
                long now = Util.getMillis();
                if (now >= this.nextTickTime) {
                    PlasticraftGuiSounds.tick(1.22f, 0.29f);
                    this.nextTickTime = now + 50;
                }
            }
        }
        return this.dragging;
    }

    private double updateDragPosition(double x) {
        double distance = Math.clamp(this.startX - x, -20, 20);
        this.moved |= Math.abs(distance) >= 2;
        this.position = this.startPosition + distance / 20;
        return distance;
    }

    boolean release(double x) {
        if (!this.dragging) {
            return false;
        }
        this.dragging = false;
        if (this.menu.writable()) {
            double distance = this.updateDragPosition(x);
            if (Math.abs(distance) >= DETENT_WIDTH || x < LEFT || x >= LEFT + WIDTH) {
                this.select(distance > 0 ? 1 : -1);
            } else if (this.moved) {
                PlasticraftGuiSounds.tick(1.05f, 0.25f, settleSoundDelay());
            }
        }
        return true;
    }

    void cancelDrag() {
        this.dragging = false;
    }

    private void select(int step) {
        this.target += step;
        this.localTarget = true;
        this.synchronize();
        PlasticraftGuiSounds.click(settleSoundDelay());
    }

    private int settleSoundDelay() {
        return Util.getMillis() < this.nextTickTime ? 1 : 0;
    }

    void render(GuiGraphics graphics, int left, int top, MoldingGuiTransform transform) {
        long now = Util.getMillis();
        if (!this.dragging) {
            this.position = this.target + (this.position - this.target) * Math.exp((this.lastFrame - now) / 65d);
        }
        if (!this.dragging && Math.abs(this.position - this.target) < 0.0001) {
            this.position = this.target;
        }
        this.lastFrame = now;
        int x = left + LEFT;
        int y = top + TOP;
        boolean writable = this.menu.writable();
        Rect2i clip = transform.screenBounds(x, y, WIDTH, HEIGHT);
        graphics.enableScissor(clip.getX(), clip.getY(), clip.getX() + clip.getWidth(), clip.getY() + clip.getHeight());
        int nearest = (int) Math.round(this.position);
        double offset = this.position - nearest;
        double halfArc = Math.PI / (2 * MODE_ANGLE);
        int firstCol = (int) Math.floor(SECTOR_CENTER + (offset - halfArc) * SECTOR_TEX_WIDTH);
        int endCol = (int) Math.ceil(SECTOR_CENTER + (offset + halfArc) * SECTOR_TEX_WIDTH);
        for (int col = firstCol; col < endCol; col++) {
            int u = Math.floorMod(col, SECTOR_TEX_WIDTH);
            drawColumn(graphics, x, y, col, offset, ROLLER_TEXTURE, u, SECTOR_TEX_WIDTH, HEIGHT, writable);
        }
        if (this.position == this.target) {
            float brightness = (tint(255, writable) & 255) / 255f;
            graphics.setColor(brightness, brightness, brightness, 1);
            graphics.blit(ICONS[Math.floorMod(this.target, ICONS.length)],
                x + 15, y + 1, 0, 0, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
            graphics.setColor(1, 1, 1, 1);
        } else {
            for (int slot = -1; slot <= 1; slot++) {
                ResourceLocation icon = ICONS[Math.floorMod(nearest + slot, ICONS.length)];
                int firstIconCol = slot * SECTOR_TEX_WIDTH + (SECTOR_TEX_WIDTH - ICON_SIZE) / 2;
                for (int ic = 0; ic < ICON_SIZE; ic++) {
                    drawColumn(graphics, x, y + 1, firstIconCol + ic, offset, icon, ic, ICON_SIZE, ICON_SIZE, writable);
                }
            }
        }
        for (int edge = 0; edge < 5; edge++) {
            int shadow = (112 - 22 * edge) << 24;
            graphics.fill(x + edge, y, x + edge + 1, y + HEIGHT, shadow);
            graphics.fill(x + WIDTH - edge - 1, y, x + WIDTH - edge, y + HEIGHT, shadow);
        }
        graphics.fill(x, y, x + WIDTH, y + 1, 0x44000000);
        graphics.disableScissor();
    }

    private static void drawColumn(
        GuiGraphics graphics, int x, int y, int col, double offset,
        ResourceLocation texture, int u, int textureWidth, int height, boolean writable
    ) {
        double theta0 = columnAngle(col, offset);
        double theta1 = columnAngle(col + 1, offset);
        float x0 = (float) (x + RADIUS + RADIUS * Math.sin(theta0));
        float x1 = (float) (x + RADIUS + RADIUS * Math.sin(theta1));
        float width = x1 - x0;
        if (width <= 0.001f) {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x0, y, 0);
        graphics.pose().scale(width, 1, 1);
        float facing = (float) Math.cos((theta0 + theta1) * 0.5);
        int color = tint(Math.round(122 + 133 * facing), writable);
        graphics.setColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, (color >>> 24) / 255f);
        graphics.blit(texture, 0, 0, u, 0, 1, height, textureWidth, height);
        graphics.setColor(1, 1, 1, 1);
        graphics.pose().popPose();
    }

    private static double columnAngle(int col, double offset) {
        return Math.clamp(((col - SECTOR_CENTER) / SECTOR_TEX_WIDTH - offset) * MODE_ANGLE, -Math.PI / 2, Math.PI / 2);
    }

    private static int tint(int light, boolean writable) {
        int gray = writable ? light : light * 53 / 100;
        return 0xFF000000 | gray * 0x010101;
    }
}
