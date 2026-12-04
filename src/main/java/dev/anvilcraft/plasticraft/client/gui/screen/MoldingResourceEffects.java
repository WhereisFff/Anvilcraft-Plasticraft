package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.machine.MoldingResourceFilter;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;

/** 在资源消耗后保留短时动画，并与当前加工状态的持续灯效叠加。 */
final class MoldingResourceEffects {
    private static final int[] SPACETIME = gradient(0x7CE826, 0x35B8F0);
    private static final int[] CREATIVE = gradient(0x9E52D8, 0xD29AFF);
    private static final int[] PRISM = gradient(0xE6B1CF, 0xAFDCD8, 0xE9D2A8);
    private static final int[] CREATIVE_PRISM = gradient(0x9E52D8, 0xD29AFF, 0xE6B1CF, 0xAFDCD8, 0xE9D2A8);
    private static final int SLOW_MS_PER_PIXEL = 120;
    private static final int FAST_MS_PER_PIXEL = 40;
    private static final int SPEED_TRACK_WIDTH = 67;
    private static final int SPEED_TRAIL_LENGTH = 16;
    private static final int DEFAULT_MELT = 0xFFB557;
    private static final int PULSE_MS = 1600;

    private long now;
    private long pulseStart;
    private MoldingResourceFilter pulseKind = MoldingResourceFilter.NONE;
    private ItemStack cachedStack = ItemStack.EMPTY;
    private MoldingResourceFilter installed = MoldingResourceFilter.NONE;
    private int containerTint = DEFAULT_MELT;
    private int pulseTint = DEFAULT_MELT;
    private int channelMeltTint;

    void startPulse(MoldingResourceFilter kind) {
        this.pulseKind = kind;
        this.pulseStart = Util.getMillis();
        this.pulseTint = this.containerTint;
    }

    MoldingResourceFilter activePulse() {
        return this.pulseStrength() > 0 ? this.pulseKind : MoldingResourceFilter.NONE;
    }

    void update(ItemStack stack, FluidStack staging) {
        this.now = Util.getMillis();
        if (!ItemStack.isSameItemSameComponents(stack, this.cachedStack)) {
            this.cachedStack = stack.copyWithCount(1);
            this.installed = installedResource(stack);
            this.containerTint = this.installed == MoldingResourceFilter.PLASTIC_MELT
                ? meltTint(FluidUtil.getFluidContained(this.cachedStack).orElse(FluidStack.EMPTY), DEFAULT_MELT) : DEFAULT_MELT;
        }
        this.channelMeltTint = this.containerTint;
        if (this.installed == MoldingResourceFilter.PLASTIC_MELT || this.meltPulse() > 0) {
            this.channelMeltTint = meltTint(staging, this.meltPulse() > 0 ? this.pulseTint : this.containerTint);
            this.pulseTint = this.channelMeltTint;
        }
    }

    private static MoldingResourceFilter installedResource(ItemStack stack) {
        if (stack.isEmpty()) {
            return MoldingResourceFilter.NONE;
        }
        for (MoldingResourceFilter filter : MoldingResourceFilter.values()) {
            if (filter != MoldingResourceFilter.NONE && filter.matches(stack)) {
                return filter;
            }
        }
        return MoldingResourceFilter.NONE;
    }

    private static int meltTint(FluidStack fluid, int fallback) {
        if (!PlasticMaterial.isMelt(fluid)) {
            return fallback;
        }
        int tint = IClientFluidTypeExtensions.of(fluid.getFluid()).getTintColor(fluid);
        return tint == -1 ? fallback : tint & 0xFFFFFF;
    }

    private float pulseStrength() {
        return this.pulseKind == MoldingResourceFilter.NONE ? 0
            : Math.clamp(1f - (this.now - this.pulseStart) / (float) PULSE_MS, 0f, 1f);
    }

    private float meltPulse() {
        return this.pulseKind == MoldingResourceFilter.PLASTIC_MELT ? this.pulseStrength() : 0;
    }

    static void drawOperate(GuiGraphics graphics, int x, int y, boolean creative, boolean typeOverride, int speed) {
        if (creative) {
            border(graphics, x, y, 75, 18, typeOverride ? CREATIVE_PRISM : CREATIVE, SLOW_MS_PER_PIXEL);
        } else if (typeOverride) {
            border(graphics, x, y, 75, 18, PRISM, SLOW_MS_PER_PIXEL);
        } else if (speed > 1) {
            border(graphics, x, y, 75, 18, SPACETIME, FAST_MS_PER_PIXEL * 4 / speed);
        }
        if (speed > 1) {
            int cycle = SPEED_TRACK_WIDTH + SPEED_TRAIL_LENGTH - 1;
            int phase = (int) (Util.getMillis() / Math.max(1, 64 / speed) % cycle);
            speedTrail(graphics, x + 4, y + 14, phase);
        }
    }

    private static void border(GuiGraphics graphics, int x, int y, int width, int height, int[] palette, int millisPerPixel) {
        int perimeter = 2 * (width + height - 2);
        int phase = (int) (Util.getMillis() / millisPerPixel % perimeter);
        for (int i = 0; i < width; i += 2) {
            int end = Math.min(i + 2, width);
            int top = borderColor(palette, perimeter, i - phase);
            int bottom = borderColor(palette, perimeter, width + height - 2 + width - end - phase);
            graphics.fill(x + i, y, x + end, y + 1, top);
            graphics.fill(x + i, y + height - 1, x + end, y + height, bottom);
        }
        for (int i = 1; i < height - 1; i += 2) {
            int end = Math.min(i + 2, height - 1);
            int right = borderColor(palette, perimeter, width - 1 + i - phase);
            int left = borderColor(palette, perimeter, perimeter - i - phase);
            graphics.fill(x + width - 1, y + i, x + width, y + end, right);
            graphics.fill(x, y + i, x + 1, y + end, left);
        }
    }

    private static int borderColor(int[] palette, int perimeter, int position) {
        return palette[Math.floorMod(position, perimeter) * palette.length / perimeter];
    }

    private static void speedTrail(GuiGraphics graphics, int x, int y, int head) {
        for (int tail = 0; tail < SPEED_TRAIL_LENGTH; tail++) {
            int pixel = head - tail;
            if (pixel >= 0 && pixel < SPEED_TRACK_WIDTH) {
                int color = mix(0x82F02C, 0x35C2F6, Math.min(tail / (SPEED_TRAIL_LENGTH / 2f), 1));
                graphics.fill(x + pixel, y, x + pixel + 1, y + 1, FastColor.ARGB32.color(160 - 9 * tail, color));
            }
        }
    }

    void drawButtonPulse(GuiGraphics graphics, int x, int y) {
        int color = switch (this.activePulse()) {
            case SUPER_CAPACITOR -> 0x5CEEFF;
            case CAPACITOR -> 0xFFDA62;
            case PLASTIC_MELT -> this.channelMeltTint;
            default -> -1;
        };
        if (color != -1) {
            float attack = Math.clamp((this.now - this.pulseStart) / 100f, 0f, 1f);
            int alpha = Math.round(170 * attack * this.pulseStrength());
            graphics.fill(x, y, x + 6, y + 1, FastColor.ARGB32.color(alpha, color));
        }
    }

    void drawChannel(GuiGraphics graphics, int x, int y, int tankRight) {
        float pulse = this.pulseStrength();
        MoldingResourceFilter channel = pulse > 0 ? this.pulseKind : this.installed;
        switch (channel) {
            case SPACETIME_SUPERCOMPUTER -> border(graphics, x, y, 20, 20, SPACETIME, FAST_MS_PER_PIXEL);
            case CREATIVE_GENERATOR -> border(graphics, x, y, 20, 20, CREATIVE, SLOW_MS_PER_PIXEL);
            case MULTIPHASE_TRANSCENDIUM -> border(graphics, x, y, 20, 20, PRISM, SLOW_MS_PER_PIXEL);
            case CAPACITOR, SUPER_CAPACITOR -> {
                int color = channel == MoldingResourceFilter.CAPACITOR ? 0xFFCA73 : 0x83DDEA;
                int alpha = Math.round((this.installed == channel ? 56 * (1 - pulse) : 0) + 180 * pulse);
                graphics.renderOutline(x, y, 20, 20, FastColor.ARGB32.color(alpha, color));
            }
            case PLASTIC_MELT -> {
                if (pulse > 0) {
                    int color = FastColor.ARGB32.color(Math.round(160 * pulse), this.channelMeltTint);
                    graphics.renderOutline(x, y, 20, 20, color);
                    int travel = (int) ((x - tankRight) * (1 - pulse));
                    int px = x - 1 - travel;
                    graphics.fill(px, y + 17, px + 1, y + 18, color);
                }
            }
            default -> {
            }
        }
    }

    private static int[] gradient(int... colors) {
        int[] palette = new int[colors.length * 24];
        for (int i = 0; i < palette.length; i++) {
            int color = mix(colors[i / 24], colors[(i / 24 + 1) % colors.length], (i % 24) / 24f);
            palette[i] = FastColor.ARGB32.color(144, color);
        }
        return palette;
    }

    private static int mix(int from, int to, float amount) {
        return FastColor.ARGB32.lerp(amount, FastColor.ARGB32.color(255, from), FastColor.ARGB32.color(255, to));
    }
}
