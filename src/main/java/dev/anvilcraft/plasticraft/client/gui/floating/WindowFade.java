package dev.anvilcraft.plasticraft.client.gui.floating;

final class WindowFade {
    private static final int DURATION = 120;
    private static final int CLOSE_DURATION = 90;
    private long firstFrame = -1;
    private long closingAt = -1;
    private float opacity;
    private float closingOpacity;

    float opacity(long now) {
        if (this.closing()) {
            float remaining = 1 - Math.clamp((now - this.closingAt) / (float) CLOSE_DURATION, 0, 1);
            return this.closingOpacity * remaining * remaining;
        }
        if (this.firstFrame < 0) {
            this.firstFrame = now;
        }
        float remaining = 1 - Math.clamp((now - this.firstFrame) / (float) DURATION, 0, 1);
        this.opacity = 1 - remaining * remaining;
        return this.opacity;
    }

    // 关窗时冻结首批物品的淡入进度，之后只随整窗一起变暗。
    float contentOpacity(long now, WindowFade window) {
        return window.closing() ? this.opacity : this.opacity(now);
    }

    void close(long now) {
        if (!this.closing()) {
            this.closingAt = now;
            this.closingOpacity = this.opacity;
        }
    }

    boolean closing() {
        return this.closingAt >= 0;
    }

    boolean finished(long now) {
        return this.closing() && (this.closingOpacity == 0 || now - this.closingAt >= CLOSE_DURATION);
    }
}
