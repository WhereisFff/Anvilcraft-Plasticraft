package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.util.Arrays;

final class MoldingOperateButton {
    private static final ResourceLocation ATLAS = AnvilcraftPlasticraft.of("textures/gui/button/plastic_molding_chamber/operate.png");
    private static final int WIDTH = 75;
    private static final int HEIGHT = 18;
    private static final int FRAMES = 9;
    private static final int LOCKED = 6;
    private static final int STRIKE_MS = 110;
    // 两侧共享从外框到图标的分界。中间两列分界随裂口移动，锁芯和喷嘴保持原宽。
    private static final int[] RETRACTED = {0, 1, 3, 4, 6, 31};
    private static final int[] EXTENDED = {0, 1, 15, 18, 24, 31};
    private static final int[] CLOSED = {0, 1, 16, 17, 31, 31};
    private static final int[] CRACKED = {0, 1, 15, 19, 31, 31};
    private static final int[] OPEN = {0, 1, 12, 21, 31, 31};
    private static final int[][] CUTS = {RETRACTED, EXTENDED, EXTENDED, RETRACTED, EXTENDED, EXTENDED, CLOSED, CRACKED, OPEN};
    private final float[] start = new float[FRAMES];
    private final float[] weights = new float[FRAMES];
    private final float[] cuts = new float[RETRACTED.length];
    private int target = -1;
    private long started;
    private int duration;
    private boolean striking;

    void render(GuiGraphics graphics, int x, int y, int frame) {
        long now = Util.getMillis();
        if (this.target == -1) {
            this.target = frame;
            this.weights[frame] = 1;
        }
        if (this.duration > 0) {
            this.advance(now);
        }
        if (this.target != frame) {
            System.arraycopy(this.weights, 0, this.start, 0, FRAMES);
            this.striking = this.target < LOCKED && frame >= LOCKED;
            this.duration = this.striking ? 170 : pressed(frame) || pressed(this.target) ? 130 : 160;
            this.started = now;
            this.target = frame;
        }
        if (this.weights[frame] == 1) {
            graphics.blit(ATLAS, x, y, 0, frame * HEIGHT, WIDTH, HEIGHT, WIDTH, FRAMES * HEIGHT);
            return;
        }
        Arrays.fill(this.cuts, 0);
        float travel = 0;
        for (int i = 0; i < FRAMES; i++) {
            if (pressed(i)) {
                travel += this.weights[i];
            }
            for (int j = 0; j < this.cuts.length; j++) {
                this.cuts[j] += this.weights[i] * CUTS[i][j];
            }
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.fill(0, 0, WIDTH, 1, 0xFF8A8A8A);
        float total = 0;
        for (int i = 0; i < FRAMES; i++) {
            float weight = this.weights[i];
            if (weight <= 0) {
                continue;
            }
            // 图集各层均不透明，依次归一化源透明度，得到各关键帧的实际混合权重。
            total += weight;
            int color = Math.round(255 * weight / total) << 24 | 0xFFFFFF;
            this.drawFrame(graphics, i, travel, color);
        }
        graphics.pose().popPose();
    }

    private void advance(long now) {
        long elapsed = now - this.started;
        if (elapsed >= this.duration) {
            Arrays.fill(this.weights, 0);
            this.weights[this.target] = 1;
            this.duration = 0;
            return;
        }
        if (this.striking && elapsed >= STRIKE_MS) {
            float rebound = ease((float) (elapsed - STRIKE_MS) / (this.duration - STRIKE_MS));
            Arrays.fill(this.weights, 0);
            this.weights[LOCKED] = 1 - rebound;
            this.weights[this.target] += rebound;
        } else {
            float progress = ease((float) elapsed / (this.striking ? STRIKE_MS : this.duration));
            for (int i = 0; i < FRAMES; i++) {
                this.weights[i] = this.start[i] * (1 - progress);
            }
            this.weights[this.striking ? LOCKED : this.target] += progress;
        }
    }

    private static float ease(float progress) {
        return progress * progress * (3 - 2 * progress);
    }

    private static boolean pressed(int frame) {
        return frame % 3 == 2;
    }

    private void drawFrame(GuiGraphics graphics, int frame, float travel, int color) {
        int depth = pressed(frame) ? 1 : 0;
        int v = HEIGHT * frame + depth;
        strip(graphics, 0, travel, WIDTH, 7, 0, v, WIDTH, 7, color);
        strip(graphics, 31, 7 + travel, WIDTH - 62, 5, 31, v + 7, WIDTH - 62, 5, color);
        for (int j = 1; j < this.cuts.length; j++) {
            int from = CUTS[frame][j - 1];
            int to = CUTS[frame][j];
            float width = this.cuts[j] - this.cuts[j - 1];
            // 闭锁横杆在目标帧紧贴锁芯。过渡期间，尚未伸到的区域用同帧面板底色补齐。
            if (from == to) {
                strip(graphics, this.cuts[j - 1], 7 + travel, width, 5, 3, v + 3, 1, 1, color);
                strip(graphics, WIDTH - this.cuts[j], 7 + travel, width, 5, 3, v + 3, 1, 1, color);
            } else {
                strip(graphics, this.cuts[j - 1], 7 + travel, width, 5, from, v + 7, to - from, 5, color);
                strip(graphics, WIDTH - this.cuts[j], 7 + travel, width, 5, WIDTH - to, v + 7, to - from, 5, color);
            }
        }
        strip(graphics, 0, 12 + travel, WIDTH, 3, 0, v + 12, WIDTH, 3, color);
        strip(graphics, 0, 15 + travel, WIDTH, 2 - travel, 0, v + 15, WIDTH, 2 - depth, color);
        strip(graphics, 0, 17, WIDTH, 1, 0, frame * HEIGHT + 17, WIDTH, 1, color);
    }

    private static void strip(
        GuiGraphics graphics, float x, float y, float width, float height,
        int u, int v, int sourceWidth, int sourceHeight, int color
    ) {
        if (width <= 0) {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(width / sourceWidth, height / sourceHeight, 1);
        graphics.setColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, (color >>> 24) / 255f);
        graphics.blit(ATLAS, 0, 0, u, v, sourceWidth, sourceHeight, WIDTH, FRAMES * HEIGHT);
        graphics.setColor(1, 1, 1, 1);
        graphics.pose().popPose();
    }
}
