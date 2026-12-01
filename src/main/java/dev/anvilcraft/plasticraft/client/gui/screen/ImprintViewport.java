package dev.anvilcraft.plasticraft.client.gui.screen;

/** 画布用同一组显示边界换算鼠标像素和绘制位置，缩放时保留指针下的图像坐标。 */
final class ImprintViewport {
    private double centerX = 0.5;
    private double centerY = 0.5;
    private double zoom = 1;
    private int width;
    private int height;
    private int columns;
    private int rows;
    private boolean preview;

    void layout(int width, int height, int columns, int rows, boolean preview) {
        boolean resized = width != this.width || height != this.height;
        if (this.columns != columns || this.rows != rows || this.preview != preview) {
            reset();
        }
        this.width = width;
        this.height = height;
        this.columns = columns;
        this.rows = rows;
        this.preview = preview;
        if (resized) {
            keepVisible(frame());
        }
    }

    void reset() {
        this.centerX = 0.5;
        this.centerY = 0.5;
        this.zoom = 1;
    }

    private double fit() {
        double fit = Math.min((this.width - 4d) / this.columns, (this.height - 4d) / this.rows);
        return this.preview ? Math.max(0.001, fit) : Math.max(1, Math.floor(fit));
    }

    Frame frame() {
        double scale = fit() * this.zoom;
        if (!this.preview) {
            scale = Math.max(1, Math.round(scale));
        }
        int w = Math.max(1, (int) Math.round(scale * this.columns));
        int h = Math.max(1, (int) Math.round(scale * this.rows));
        return new Frame((int) Math.round(this.width * 0.5 - w * this.centerX),
            (int) Math.round(this.height * 0.5 - h * this.centerY), w, h);
    }

    boolean zoomAt(double x, double y, double wheel) {
        Frame before = frame();
        double fit = fit();
        double maximum = this.preview ? Math.max(32, 8 / fit) : 32;
        this.zoom = Math.clamp(this.zoom * Math.pow(1.5, wheel), this.preview ? 0.125 : 1 / fit, maximum);
        Frame after = frame();
        if (before.width == after.width && before.height == after.height) {
            return false;
        }
        this.centerX = (x - before.x) / before.width + (this.width * 0.5 - x) / after.width;
        this.centerY = (y - before.y) / before.height + (this.height * 0.5 - y) / after.height;
        keepVisible(after);
        return true;
    }

    void pan(double dx, double dy) {
        Frame frame = frame();
        this.centerX -= dx / frame.width;
        this.centerY -= dy / frame.height;
        keepVisible(frame);
    }

    private void keepVisible(Frame frame) {
        double marginX = Math.max(0, this.width * 0.5 - 8) / frame.width;
        double marginY = Math.max(0, this.height * 0.5 - 8) / frame.height;
        this.centerX = Math.clamp(this.centerX, -marginX, 1 + marginX);
        this.centerY = Math.clamp(this.centerY, -marginY, 1 + marginY);
    }

    record Frame(int x, int y, int width, int height) {
        int columnAt(double pointerX, int columns) {
            return Math.clamp((int) Math.floor((pointerX - this.x) * columns / this.width), 0, columns - 1);
        }

        int rowAt(double pointerY, int rows) {
            return Math.clamp((int) Math.floor((pointerY - this.y) * rows / this.height), 0, rows - 1);
        }
    }
}
