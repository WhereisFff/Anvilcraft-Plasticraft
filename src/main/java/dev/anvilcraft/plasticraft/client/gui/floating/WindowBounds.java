package dev.anvilcraft.plasticraft.client.gui.floating;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.jspecify.annotations.Nullable;

/** 用同一个比例转换渲染和输入坐标，拖动期间保留亚像素精度。 */
record WindowBounds(double x, double y, int width, int height, double scale) {
    static final WindowBounds ROOT = new WindowBounds(0, 0, 0, 0, 1);

    static WindowBounds beside(int width, int height, int screenWidth, int screenHeight, WindowBounds anchor, ScreenRectangle host) {
        int left = host.left();
        int right = screenWidth - host.right();
        boolean onLeft = anchor.centerX() <= host.left() + host.width() / 2d;
        if ((onLeft ? left : right) - 12 < width * 0.5) {
            onLeft = left > right;
        }
        double room = onLeft ? left : right;
        double scale = Math.min(1, Math.min((room - 12) / width, (screenHeight - 8d) / height));
        if (scale < 0.5 || !host.containsPoint((int) anchor.centerX(), (int) anchor.centerY())) {
            return place(width, height, screenWidth, screenHeight, anchor);
        }
        double x = onLeft ? left - width * scale - 8 : host.right() + 8;
        double y = Math.clamp(anchor.centerY() - height * scale / 2, 4, Math.max(4, screenHeight - height * scale - 4));
        return new WindowBounds(x, y, width, height, scale);
    }

    static WindowBounds place(int width, int height, int screenWidth, int screenHeight, WindowBounds anchor) {
        double cx = anchor.centerX();
        double cy = anchor.centerY();
        double gapX = anchor.width * anchor.scale / 2 + 12;
        double gapY = anchor.height * anchor.scale / 2 + 12;
        double side = Math.min((Math.max(cx, screenWidth - cx) - gapX - 4) / width, (screenHeight - 8d) / height);
        double vertical = Math.min((Math.max(cy, screenHeight - cy) - gapY - 4) / height, (screenWidth - 8d) / width);
        double scale = Math.clamp(Math.max(side, vertical), 0.25, 1);
        double w = width * scale;
        double h = height * scale;
        double x = cx - w / 2;
        double y = cy - h / 2;
        if (side >= vertical) {
            x = cx < screenWidth / 2d ? cx + gapX : cx - gapX - w;
        } else {
            y = cy < screenHeight / 2d ? cy + gapY : cy - gapY - h;
        }
        return new WindowBounds(Math.clamp(x, 4, Math.max(4, screenWidth - w - 4)),
            Math.clamp(y, 4, Math.max(4, screenHeight - h - 4)), width, height, scale);
    }

    WindowBounds transform(ScreenRectangle area) {
        return new WindowBounds(this.x + area.left() * this.scale, this.y + area.top() * this.scale,
            area.width(), area.height(), this.scale);
    }

    ScreenRectangle clip() {
        int left = (int) Math.floor(this.x);
        int top = (int) Math.floor(this.y);
        return new ScreenRectangle(left, top, (int) Math.ceil(this.x + this.width * this.scale) - left,
            (int) Math.ceil(this.y + this.height * this.scale) - top);
    }

    WindowBounds align(double guiScale) {
        // 保持比例的连续精度，只把平移对齐到物理像素，防止同一缩放倍率下不同位置采样不同的纹理列。
        double left = (double) Math.round(this.x * guiScale) / guiScale;
        double top = (double) Math.round(this.y * guiScale) / guiScale;
        return left == this.x && top == this.y ? this : new WindowBounds(left, top, this.width, this.height, this.scale);
    }

    double localX(double mouseX) {
        return (mouseX - this.x) / this.scale;
    }

    double localY(double mouseY) {
        return (mouseY - this.y) / this.scale;
    }

    boolean contains(double mouseX, double mouseY) {
        return mouseX >= this.x && mouseX < this.x + this.width * this.scale
            && mouseY >= this.y && mouseY < this.y + this.height * this.scale;
    }

    Edge edge(double mouseX, double mouseY) {
        double border = Math.clamp(3 * this.scale, 1.5, 5);
        int dx = mouseX < this.x + border ? -1 : mouseX >= this.x + this.width * this.scale - border ? 1 : 0;
        int dy = mouseY < this.y + border ? -1 : mouseY >= this.y + this.height * this.scale - border ? 1 : 0;
        return new Edge(dx, dy);
    }

    WindowBounds drag(Edge edge, double dx, double dy) {
        return this.drag(edge, dx, dy, 0.25);
    }

    WindowBounds drag(Edge edge, double dx, double dy, double minScale) {
        if (edge.interior()) {
            return new WindowBounds(this.x + dx, this.y + dy, this.width, this.height, this.scale);
        }
        // 沿选中边的法线或角的对角线投影，固定对边中点或对角。
        double vx = edge.x * this.width;
        double vy = edge.y * this.height;
        double delta = Math.max(minScale - this.scale, (dx * vx + dy * vy) / (vx * vx + vy * vy));
        return new WindowBounds(this.x - (1 - edge.x) * this.width * delta / 2,
            this.y - (1 - edge.y) * this.height * delta / 2, this.width, this.height, this.scale + delta);
    }

    WindowBounds centered(int w, int h) {
        return new WindowBounds(this.centerX() - w / 2d, this.centerY() - h / 2d, w, h, 1);
    }

    /** 设置窗沿朝向元件的一侧接线，避免远端的连线穿过同列其他窗口。 */
    WindowBounds facing(double x, double y) {
        int w = Math.min(20, this.width);
        int h = Math.min(20, this.height);
        double localX = this.localX(x);
        if (this.localY(y) > this.height && localX >= 0 && localX < this.width) {
            // 上方的设置窗从靠近侧边的位置接入，避开下方预览的居中标题。
            localX = localX < this.width / 2d ? this.width / 8d : this.width * 7d / 8;
        }
        double left = Math.clamp(localX - w / 2d, 0, this.width - w);
        double top = Math.clamp(this.localY(y) - h / 2d, 0, this.height - h);
        return new WindowBounds(this.x + left * this.scale, this.y + top * this.scale, w, h, this.scale);
    }

    WindowBounds relativeTo(WindowBounds oldParent, WindowBounds newParent) {
        double ratio = newParent.scale / oldParent.scale;
        return new WindowBounds(newParent.x + (this.x - oldParent.x) * ratio, newParent.y + (this.y - oldParent.y) * ratio,
            this.width, this.height, this.scale * ratio);
    }

    WindowBounds fit(int screenWidth, int screenHeight) {
        double size = Math.min(this.scale, Math.min((double) screenWidth / this.width, (double) screenHeight / this.height));
        return new WindowBounds(Math.clamp(this.x, 0, Math.max(0, screenWidth - this.width * size)),
            Math.clamp(this.y, 0, Math.max(0, screenHeight - this.height * size)), this.width, this.height, size);
    }

    double centerX() {
        return this.x + this.width * this.scale / 2;
    }

    double centerY() {
        return this.y + this.height * this.scale / 2;
    }

    private double exitDistance(double ux, double uy, double offset) {
        double halfWidth = this.width * this.scale / 2;
        double halfHeight = this.height * this.scale / 2;
        double horizontal = ux == 0 ? Double.POSITIVE_INFINITY : (Math.copySign(halfWidth, ux) + uy * offset) / ux;
        double vertical = uy == 0 ? Double.POSITIVE_INFINITY : (Math.copySign(halfHeight, uy) - ux * offset) / uy;
        return Math.min(horizontal, vertical);
    }

    double cornerOffset(double ux, double uy) {
        return (ux * Math.copySign(this.height, uy) - uy * Math.copySign(this.width, ux)) * this.scale / 2;
    }

    @Nullable Link linkTo(WindowBounds window) {
        double dx = window.centerX() - this.centerX();
        double dy = window.centerY() - this.centerY();
        double distance = Math.hypot(dx, dy);
        if (distance == 0) {
            return null;
        }
        double ux = dx / distance;
        double uy = dy / distance;
        if (distance <= this.exitDistance(ux, uy, 0) + window.exitDistance(-ux, -uy, 0)) {
            return null;
        }
        return new Link(this, window, ux, uy);
    }

    /** 粗线两侧分别与矩形相交，贴边的端面始终沿矩形边缘。 */
    record Link(WindowBounds from, WindowBounds to, double ux, double uy) {
        boolean crosses(WindowBounds box) {
            double dx = box.centerX() - this.from.centerX();
            double dy = box.centerY() - this.from.centerY();
            double along = dx * this.ux + dy * this.uy;
            double distance = Math.abs(dx * this.uy - dy * this.ux);
            double radius = (box.width * Math.abs(this.uy) + box.height * Math.abs(this.ux)) * box.scale / 2;
            return along > 0 && along < Math.hypot(this.to.centerX() - this.from.centerX(), this.to.centerY() - this.from.centerY())
                && distance <= radius + 2;
        }

        Segment segment(double offset) {
            double start = this.from.exitDistance(this.ux, this.uy, offset);
            double end = this.to.exitDistance(-this.ux, -this.uy, -offset);
            return new Segment(this.from.centerX() + this.ux * start - this.uy * offset,
                this.from.centerY() + this.uy * start + this.ux * offset,
                this.to.centerX() - this.ux * end - this.uy * offset,
                this.to.centerY() - this.uy * end + this.ux * offset);
        }
    }

    record Segment(double x0, double y0, double x1, double y1) {
    }

    record Edge(int x, int y) {
        boolean interior() {
            return this.x == 0 && this.y == 0;
        }
    }
}
