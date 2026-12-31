package dev.anvilcraft.plasticraft.client.gui.screen;

import org.jspecify.annotations.Nullable;

import java.awt.Rectangle;

/** 拖动期间保留按下时的边界，切换修饰键后仍能从同一个锚点计算选框。 */
record ImprintRectangleDrag(Rectangle original, int anchorX, int anchorY, @Nullable Handle handle) {
    record Handle(int sideX, int sideY) {
        boolean moves() {
            return this.sideX == 0 && this.sideY == 0;
        }
    }

    static @Nullable Handle hit(double pointerX, double pointerY, double left, double top, double right, double bottom) {
        if (pointerX < left - 2.5 || pointerX > right + 2.5 || pointerY < top - 2.5 || pointerY > bottom + 2.5) {
            return null;
        }
        return new Handle(sideAt(pointerX, left, right), sideAt(pointerY, top, bottom));
    }

    private static int sideAt(double pointer, double start, double end) {
        // 单像素选框只有一个整数指针位置，内部用于平移，两侧相邻位置用于拉伸。
        if (end - start <= 2 && pointer >= start && pointer < end) {
            return 0;
        }
        // 很窄的选框仍给内部平移保留一半宽度，外侧的命中容差不随缩放变化。
        double inset = Math.min(2.5, (end - start) / 4);
        if (pointer <= start + inset) {
            return -1;
        }
        return pointer >= end - inset ? 1 : 0;
    }

    Rectangle boundsAt(int x, int y, int width, int height, boolean proportional, boolean centered) {
        int dx = x - this.anchorX;
        int dy = y - this.anchorY;
        if (this.handle == null) {
            int sideX = dx < 0 || dx == 0 && this.anchorX == width - 1 ? -1 : 1;
            int sideY = dy < 0 || dy == 0 && this.anchorY == height - 1 ? -1 : 1;
            int maxX = centered ? Math.min(this.anchorX, width - 1 - this.anchorX) : sideX < 0 ? this.anchorX : width - 1 - this.anchorX;
            int maxY = centered ? Math.min(this.anchorY, height - 1 - this.anchorY) : sideY < 0 ? this.anchorY : height - 1 - this.anchorY;
            int extent = Math.min(Math.max(Math.abs(dx), Math.abs(dy)), Math.min(maxX, maxY));
            int rx = proportional ? extent : Math.min(Math.abs(dx), maxX);
            int ry = proportional ? extent : Math.min(Math.abs(dy), maxY);
            return new Rectangle(this.anchorX - (centered || sideX < 0 ? rx : 0), this.anchorY - (centered || sideY < 0 ? ry : 0),
                1 + (centered ? 2 * rx : rx), 1 + (centered ? 2 * ry : ry));
        }
        Rectangle box = this.original;
        if (this.handle.moves()) {
            return new Rectangle(Math.clamp(box.x + dx, 0, width - box.width), Math.clamp(box.y + dy, 0, height - box.height),
                box.width, box.height);
        }
        int sideX = this.handle.sideX;
        int sideY = this.handle.sideY;
        int anchorSideX = centered ? 0 : sideX;
        int anchorSideY = centered ? 0 : sideY;
        int maxWidth = maxSize(box.x, box.width, width, anchorSideX);
        int maxHeight = maxSize(box.y, box.height, height, anchorSideY);
        int requestedWidth = box.width + dx * sideX * (centered ? 2 : 1);
        int requestedHeight = box.height + dy * sideY * (centered ? 2 : 1);
        int w;
        int h;
        if (proportional) {
            // 整数像素只能按约分后的宽高成组变化。中心锚定还要求新旧尺寸奇偶性一致。
            int divisor = gcd(box.width, box.height);
            int unitX = box.width / divisor;
            int unitY = box.height / divisor;
            double factor;
            if (sideX == 0) {
                factor = (double) requestedHeight / unitY;
            } else if (sideY == 0) {
                factor = (double) requestedWidth / unitX;
            } else {
                factor = ((double) requestedWidth * unitX + (double) requestedHeight * unitY) / (unitX * unitX + unitY * unitY);
            }
            int maxFactor = Math.min(maxWidth / unitX, maxHeight / unitY);
            int count = boundedSize(factor, maxFactor, divisor, centered);
            w = count * unitX;
            h = count * unitY;
        } else {
            w = boundedSize(requestedWidth, maxWidth, box.width, centered);
            h = boundedSize(requestedHeight, maxHeight, box.height, centered);
        }
        return new Rectangle(position(box.x, box.width, w, anchorSideX), position(box.y, box.height, h, anchorSideY), w, h);
    }

    private static int maxSize(int start, int size, int limit, int side) {
        if (side == 0) {
            return size + 2 * Math.min(start, limit - start - size);
        }
        return side < 0 ? start + size : limit - start;
    }

    private static int position(int start, int size, int next, int side) {
        if (side == 0) {
            return start + Math.floorDiv(size - next, 2);
        }
        return side < 0 ? start + size - next : start;
    }

    private static int boundedSize(double requested, int max, int original, boolean centered) {
        if (!centered) {
            return Math.clamp(Math.round(requested), 1, max);
        }
        int min = original % 2 == 0 ? 2 : 1;
        return min + 2 * Math.clamp(Math.round((requested - min) / 2), 0, (max - min) / 2);
    }

    private static int gcd(int first, int second) {
        while (second != 0) {
            int remainder = first % second;
            first = second;
            second = remainder;
        }
        return first;
    }
}
