package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.PlasticraftGuiSounds;
import dev.anvilcraft.plasticraft.inventory.PlasticMoldingChamberMenu;
import dev.anvilcraft.plasticraft.molding.machine.MoldingProductionMode;
import net.minecraft.client.ScrollWheelHandler;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

final class MoldingModeRoller {
    private static final int LEFT = 46;
    private static final int TOP = 161;
    private static final int WIDTH = 36;
    private static final int HEIGHT = 12;
    private static final int STRIDE = 27;
    private static final int DETENT_WIDTH = 7;
    private static final long CONFIRMATION_TIMEOUT_MS = 500;
    private static final Identifier[] ICONS = {icon("cycle"), icon("redstone"), icon("once")};
    private final PlasticMoldingChamberMenu menu;
    private final BooleanSupplier readyToSend;
    private final IntConsumer sendMode;
    private final ScrollWheelHandler wheel = new ScrollWheelHandler();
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

    private static Identifier icon(String name) {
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
            int steps = this.wheel.onMouseScroll(0, amount).y;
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

    void render(GuiGraphicsExtractor graphics, int left, int top) {
        long now = Util.getMillis();
        if (!this.dragging) {
            this.position = this.target + (this.position - this.target) * Math.exp((this.lastFrame - now) / 65d);
        }
        this.lastFrame = now;
        int x = left + LEFT;
        int y = top + TOP;
        graphics.enableScissor(x + 1, y + 1, x + WIDTH - 1, y + HEIGHT - 1);
        int first = (int) Math.floor(this.position);
        for (int slot = first; slot <= first + 1; slot++) {
            double offset = (slot - this.position) * STRIDE;
            if (Math.abs(offset) >= 22) {
                continue;
            }
            double depth = Math.min(1, Math.abs(offset) / 20);
            int shade = 255 - (int) Math.round(150 * depth * depth);
            graphics.blit(RenderPipelines.GUI_TEXTURED, ICONS[Math.floorMod(slot, ICONS.length)],
                x + 13 + (int) Math.round(offset), y + 1, 0, 0, 10, 10, 10, 10, 0xFF000000 | shade * 0x010101);
        }
        graphics.disableScissor();
        if (!this.menu.writable()) {
            graphics.fill(x, y, x + WIDTH, y + HEIGHT, 0x78000000);
        }
    }
}
