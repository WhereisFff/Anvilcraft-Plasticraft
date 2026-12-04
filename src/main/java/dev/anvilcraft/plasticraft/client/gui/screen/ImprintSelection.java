package dev.anvilcraft.plasticraft.client.gui.screen;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.anvilcraft.plasticraft.client.gui.screen.ImprintCanvas.SelectionMode;
import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.util.Util;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.function.IntBinaryOperator;

final class ImprintSelection {
    private static final int MAX_DIMENSION = 4096;
    private final int width;
    private final int height;
    private final BitSet mask = new BitSet();
    private final List<BitSet> edgeLevels = new ArrayList<>();
    private final Rectangle bounds = new Rectangle();
    private boolean rectangular;
    private @Nullable ImprintRectangleDrag rectangleDrag;
    private boolean proportional;
    private boolean centered;
    private @Nullable SelectionMode gesture;
    private @Nullable Path2D lasso;
    private boolean lassoDirty;
    private int anchorX;
    private int anchorY;
    private int lastX;
    private int lastY;
    private @Nullable Projection cachedView;
    private int[] outline = new int[0];

    ImprintSelection(int width, int height) {
        if (width < 1 || height < 1 || width > MAX_DIMENSION || height > MAX_DIMENSION) {
            throw new IllegalArgumentException("Invalid selection dimensions " + width + "x" + height);
        }
        this.width = width;
        this.height = height;
    }

    boolean active() {
        return !this.bounds.isEmpty();
    }

    boolean drawing() {
        return this.gesture != null || this.rectangleDrag != null;
    }

    void clear() {
        this.gesture = null;
        this.rectangleDrag = null;
        this.lasso = null;
        this.lassoDirty = false;
        this.rectangular = false;
        this.bounds.setBounds(0, 0, 0, 0);
        this.mask.clear();
        this.edgeLevels.clear();
        this.cachedView = null;
    }

    void all() {
        clear();
        this.rectangular = true;
        this.bounds.setBounds(0, 0, this.width, this.height);
    }

    boolean contains(int x, int y) {
        if (x < 0 || y < 0 || x >= this.width || y >= this.height) {
            return false;
        }
        if (!active()) {
            return true;
        }
        if (!this.bounds.contains(x, y)) {
            return false;
        }
        materializeLasso();
        return this.rectangular || this.mask.get(y * this.width + x);
    }

    Rectangle bounds() {
        return active() ? new Rectangle(this.bounds) : new Rectangle(0, 0, this.width, this.height);
    }

    void begin(SelectionMode mode, IntBinaryOperator pixel, int x, int y) {
        clear();
        this.gesture = mode;
        this.anchorX = this.lastX = x;
        this.anchorY = this.lastY = y;
        switch (mode) {
            case RECTANGLE -> {
                this.rectangular = true;
                this.bounds.setBounds(x, y, 1, 1);
                this.rectangleDrag = new ImprintRectangleDrag(new Rectangle(this.bounds), x, y, null);
            }
            case LASSO -> {
                this.lasso = new Path2D.Double(Path2D.WIND_EVEN_ODD);
                this.lasso.moveTo(x + 0.5, y + 0.5);
            }
            case WAND -> {
                this.mask.or(connected(pixel, x, y));
                measureMask();
            }
            case SAME_COLOR -> {
                int target = pixel.applyAsInt(x, y);
                for (int py = 0; py < this.height; py++) {
                    int row = py * this.width;
                    int start = -1;
                    for (int px = 0; px < this.width; px++) {
                        if (pixel.applyAsInt(px, py) == target) {
                            if (start < 0) {
                                start = px;
                            }
                        } else if (start >= 0) {
                            this.mask.set(row + start, row + px);
                            start = -1;
                        }
                    }
                    if (start >= 0) {
                        this.mask.set(row + start, row + this.width);
                    }
                }
                measureMask();
            }
        }
    }

    ImprintRectangleDrag.@Nullable Handle hit(double x, double y, int displayWidth, int displayHeight) {
        if (!active() || !this.rectangular) {
            return null;
        }
        double sx = (double) displayWidth / this.width;
        double sy = (double) displayHeight / this.height;
        return ImprintRectangleDrag.hit(x, y, this.bounds.x * sx, this.bounds.y * sy,
            (this.bounds.x + this.bounds.width) * sx, (this.bounds.y + this.bounds.height) * sy);
    }

    void beginAdjustment(ImprintRectangleDrag.Handle handle, int x, int y) {
        this.rectangleDrag = new ImprintRectangleDrag(new Rectangle(this.bounds), x, y, handle);
        this.lastX = x;
        this.lastY = y;
    }

    ImprintRectangleDrag.@Nullable Handle activeHandle() {
        return this.rectangleDrag == null ? null : this.rectangleDrag.handle();
    }

    void updateModifiers(boolean proportional, boolean centered) {
        if (this.rectangleDrag != null && (this.proportional != proportional || this.centered != centered)) {
            drag(this.lastX, this.lastY, proportional, centered);
        }
    }

    void drag(int x, int y, boolean proportional, boolean centered) {
        if (x == this.lastX && y == this.lastY && this.proportional == proportional && this.centered == centered) {
            return;
        }
        if (this.rectangleDrag != null) {
            this.bounds.setBounds(this.rectangleDrag.boundsAt(x, y, this.width, this.height, proportional, centered));
        } else if (this.lasso != null && (x != this.lastX || y != this.lastY)) {
            this.lasso.lineTo(x + 0.5, y + 0.5);
            if (!active()) {
                this.bounds.setBounds(this.anchorX, this.anchorY, 1, 1);
            }
            this.bounds.add(x, y);
            this.bounds.add(x + 1, y + 1);
            this.lassoDirty = true;
        } else {
            return;
        }
        this.lastX = x;
        this.lastY = y;
        this.proportional = proportional;
        this.centered = centered;
        this.cachedView = null;
    }

    void finish() {
        materializeLasso();
        if (this.lasso != null) {
            this.lasso = null;
            this.cachedView = null;
        }
        this.gesture = null;
        this.rectangleDrag = null;
    }

    private void materializeLasso() {
        if (!this.lassoDirty || this.lasso == null) {
            return;
        }
        this.lassoDirty = false;
        this.mask.clear();
        this.edgeLevels.clear();
        Rectangle area = this.bounds;
        var raster = new BufferedImage(area.width, area.height, BufferedImage.TYPE_BYTE_BINARY);
        Graphics2D g = raster.createGraphics();
        try {
            g.translate(-area.x, -area.y);
            Path2D closed = (Path2D) this.lasso.clone();
            closed.closePath();
            g.setColor(Color.WHITE);
            g.fill(closed);
            g.translate(-0.5, -0.5);
            g.draw(closed);
        } finally {
            g.dispose();
        }
        byte[] data = ((DataBufferByte) raster.getRaster().getDataBuffer()).getData();
        int stride = (area.width + 7) / 8;
        for (int row = 0; row < area.height; row++) {
            int base = (area.y + row) * this.width + area.x;
            for (int b = 0; b < stride; b++) {
                int bits = data[row * stride + b] & 255;
                if (bits == 255) {
                    this.mask.set(base + b * 8, base + Math.min(b * 8 + 8, area.width));
                } else {
                    while (bits != 0) {
                        int bit = Integer.numberOfTrailingZeros(bits);
                        this.mask.set(base + b * 8 + 7 - bit);
                        bits &= bits - 1;
                    }
                }
            }
        }
    }

    BitSet connected(IntBinaryOperator pixel, int x, int y) {
        BitSet visited = new BitSet();
        if (!contains(x, y)) {
            return visited;
        }
        int target = pixel.applyAsInt(x, y);
        var runs = new IntArrayFIFOQueue();
        visitRun(pixel, target, x, y, visited, runs);
        while (!runs.isEmpty()) {
            int start = runs.dequeueInt();
            int end = runs.dequeueInt();
            int row = start / this.width;
            int left = start % this.width;
            for (int neighbor = row - 1; neighbor <= row + 1; neighbor += 2) {
                if (neighbor < 0 || neighbor >= this.height) {
                    continue;
                }
                int base = neighbor * this.width;
                for (int px = left; px <= end;) {
                    if (visited.get(base + px)) {
                        px++;
                    } else if (contains(px, neighbor) && pixel.applyAsInt(px, neighbor) == target) {
                        px = visitRun(pixel, target, px, neighbor, visited, runs) + 1;
                    } else {
                        px++;
                    }
                }
            }
        }
        return visited;
    }

    private int visitRun(IntBinaryOperator pixel, int target, int x, int y, BitSet visited, IntArrayFIFOQueue runs) {
        int left = x;
        int right = x;
        while (contains(left - 1, y) && pixel.applyAsInt(left - 1, y) == target) {
            left--;
        }
        while (contains(right + 1, y) && pixel.applyAsInt(right + 1, y) == target) {
            right++;
        }
        int base = y * this.width;
        visited.set(base + left, base + right + 1);
        runs.enqueue(base + left);
        runs.enqueue(right);
        return right;
    }

    void project(BitSet source, int sourceWidth, int offsetX, int offsetY) {
        clear();
        for (int i = source.nextSetBit(0); i >= 0; i = source.nextSetBit(i + 1)) {
            int x = offsetX + i % sourceWidth;
            int y = offsetY + i / sourceWidth;
            if (x >= 0 && y >= 0 && x < this.width && y < this.height) {
                this.mask.set(y * this.width + x);
            }
        }
        measureMask();
    }

    private void measureMask() {
        int minX = this.width;
        int maxX = -1;
        int minY = this.height;
        int maxY = -1;
        for (int first = this.mask.nextSetBit(0); first >= 0;) {
            int y = first / this.width;
            int row = y * this.width;
            minX = Math.min(minX, first - row);
            maxX = Math.max(maxX, this.mask.previousSetBit(row + this.width - 1) - row);
            minY = Math.min(minY, y);
            maxY = y;
            first = this.mask.nextSetBit(row + this.width);
        }
        if (maxX >= minX) {
            this.bounds.setBounds(minX, minY, maxX - minX + 1, maxY - minY + 1);
            this.rectangular = this.mask.cardinality() == this.bounds.width * this.bounds.height;
        }
    }

    void render(GuiGraphicsExtractor graphics, int x, int y, int displayWidth, int displayHeight, Rect2i clip) {
        if (!active() || displayWidth <= 0 || displayHeight <= 0) {
            return;
        }
        int left = Math.max(x, clip.getX());
        int top = Math.max(y, clip.getY());
        int right = Math.min(x + displayWidth, clip.getX() + clip.getWidth());
        int bottom = Math.min(y + displayHeight, clip.getY() + clip.getHeight());
        if (left >= right || top >= bottom) {
            return;
        }
        var view = new Projection(x, y, displayWidth, displayHeight, left, top, right - left, bottom - top);
        if (!view.equals(this.cachedView)) {
            this.outline = projectOutline(view);
            this.cachedView = view;
        }
        if (this.outline.length > 0) {
            var pose = new Matrix3x2f(graphics.pose());
            var bounds = new ScreenRectangle(left, top, right - left, bottom - top).transformMaxBounds(pose);
            var scissor = graphics.peekScissorStack();
            graphics.submitGuiElementRenderState(new Outline(this.outline, view, (int) (Util.getMillis() / 30), pose,
                scissor, scissor == null ? bounds : bounds.intersection(scissor)));
        }
    }

    private int[] projectOutline(Projection view) {
        int unit = view.unit();
        int w = (view.visibleWidth + unit - 1) / unit;
        int h = (view.visibleHeight + unit - 1) / unit;
        var raster = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_BINARY);
        Graphics2D g = raster.createGraphics();
        try {
            g.setColor(Color.WHITE);
            double sx = (double) view.width / this.width / unit;
            double sy = (double) view.height / this.height / unit;
            double tx = (double) (view.x - view.left) / unit;
            double ty = (double) (view.y - view.top) / unit;
            if (this.rectangular) {
                int x0 = (int) Math.floor(tx + this.bounds.x * sx);
                int y0 = (int) Math.floor(ty + this.bounds.y * sy);
                int x1 = (int) Math.ceil(tx + (this.bounds.x + this.bounds.width) * sx);
                int y1 = (int) Math.ceil(ty + (this.bounds.y + this.bounds.height) * sy);
                g.drawRect(x0, y0, Math.max(0, x1 - x0 - 1), Math.max(0, y1 - y0 - 1));
            } else if (this.lasso != null) {
                var transform = new AffineTransform(sx, 0, 0, sy, tx, ty);
                Path2D closed = (Path2D) this.lasso.clone();
                closed.closePath();
                g.draw(transform.createTransformedShape(closed));
            } else {
                drawMask(g, tx, ty, sx, sy, w, h);
            }
        } finally {
            g.dispose();
        }
        byte[] data = ((DataBufferByte) raster.getRaster().getDataBuffer()).getData();
        int stride = (w + 7) / 8;
        var spans = new IntArrayList();
        for (int py = 0; py < h; py++) {
            int start = -1;
            for (int px = 0; px <= w; px++) {
                boolean set = px < w && (data[py * stride + px / 8] & 128 >> (px & 7)) != 0;
                if (set && start < 0) {
                    start = px;
                } else if (!set && start >= 0) {
                    spans.add((py << 20) | (start << 10) | (px - start));
                    start = -1;
                }
            }
        }
        return spans.toIntArray();
    }

    private void drawMask(Graphics2D g, double tx, double ty, double sx, double sy, int w, int h) {
        int level = 0;
        while (Math.max(sx, sy) * (1 << (level + 1)) <= 1) {
            level++;
        }
        int step = 1 << level;
        int cols = (this.width + step - 1) / step;
        int rows = (this.height + step - 1) / step;
        double cellX = sx * step;
        double cellY = sy * step;
        BitSet edge = edges(level);
        int minX = Math.clamp((int) Math.floor(-tx / cellX), 0, cols);
        int maxX = Math.clamp((int) Math.ceil((w - tx) / cellX), 0, cols);
        int minY = Math.clamp((int) Math.floor(-ty / cellY), 0, rows);
        int maxY = Math.clamp((int) Math.ceil((h - ty) / cellY), 0, rows);
        for (int row = minY; row < maxY; row++) {
            int base = row * cols;
            int end = base + maxX;
            for (int i = edge.nextSetBit(base + minX); i >= 0 && i < end; i = edge.nextSetBit(i + 1)) {
                int col = i - base;
                int x0 = (int) Math.floor(tx + col * cellX);
                int y0 = (int) Math.floor(ty + row * cellY);
                int x1 = Math.max(x0 + 1, (int) Math.ceil(tx + (col + 1) * cellX));
                int y1 = Math.max(y0 + 1, (int) Math.ceil(ty + (row + 1) * cellY));
                if (level > 0 || Math.max(sx, sy) <= 1) {
                    g.fillRect(x0, y0, x1 - x0, y1 - y0);
                } else {
                    if (col == 0 || !this.mask.get(i - 1)) {
                        g.fillRect(x0, y0, 1, y1 - y0);
                    }
                    if (col + 1 == cols || !this.mask.get(i + 1)) {
                        g.fillRect(x1 - 1, y0, 1, y1 - y0);
                    }
                    if (row == 0 || !this.mask.get(i - cols)) {
                        g.fillRect(x0, y0, x1 - x0, 1);
                    }
                    if (row + 1 == rows || !this.mask.get(i + cols)) {
                        g.fillRect(x0, y1 - 1, x1 - x0, 1);
                    }
                }
            }
        }
    }

    private BitSet edges(int level) {
        if (this.edgeLevels.isEmpty()) {
            BitSet edge = new BitSet();
            for (int i = this.mask.nextSetBit(0); i >= 0; i = this.mask.nextSetBit(i + 1)) {
                int x = i % this.width;
                if (x == 0 || x == this.width - 1 || i < this.width || i >= this.width * (this.height - 1)
                    || !this.mask.get(i - 1) || !this.mask.get(i + 1) || !this.mask.get(i - this.width) || !this.mask.get(i + this.width)) {
                    edge.set(i);
                }
            }
            this.edgeLevels.add(edge);
        }
        while (this.edgeLevels.size() <= level) {
            int step = 1 << (this.edgeLevels.size() - 1);
            int cols = (this.width + step - 1) / step;
            int nextCols = (cols + 1) / 2;
            BitSet source = this.edgeLevels.getLast();
            BitSet next = new BitSet();
            for (int i = source.nextSetBit(0); i >= 0; i = source.nextSetBit(i + 1)) {
                next.set((i / cols / 2) * nextCols + (i % cols / 2));
            }
            this.edgeLevels.add(next);
        }
        return this.edgeLevels.get(level);
    }

    static int outlineColor(int phase) {
        return Outline.COLORS[phase & 63];
    }

    private record Projection(int x, int y, int width, int height, int left, int top, int visibleWidth, int visibleHeight) {
        int unit() {
            // 轮廓按可见分辨率采样，超大窗口最多保留 512×512 个采样点。
            return Math.max(1, (Math.max(this.visibleWidth, this.visibleHeight) + 511) / 512);
        }
    }

    private record Outline(int[] spans, Projection view, int phase, Matrix3x2f pose,
                           @Nullable ScreenRectangle scissorArea, @Nullable ScreenRectangle bounds) implements GuiElementRenderState {
        private static final int[] COLORS = colors();

        private static int[] colors() {
            int[] colors = new int[64];
            for (int i = 0; i < colors.length; i++) {
                colors[i] = Color.HSBtoRGB(i / 64f, 0.78f, 1);
            }
            return colors;
        }

        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.GUI;
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }

        @Override
        public void buildVertices(VertexConsumer buffer) {
            int unit = this.view.unit();
            for (int span : this.spans) {
                int top = this.view.top + (span >>> 20) * unit;
                int bottom = Math.min(top + unit, this.view.top + this.view.visibleHeight);
                int x = this.view.left + (span >>> 10 & 1023) * unit;
                int end = Math.min(x + (span & 1023) * unit, this.view.left + this.view.visibleWidth);
                while (x < end) {
                    int right = Math.min(x + 8 * unit, end);
                    int startColor = outlineColor(this.phase + x + top);
                    int endColor = outlineColor(this.phase + right + top);
                    buffer.addVertexWith2DPose(this.pose, x, top).setColor(startColor);
                    buffer.addVertexWith2DPose(this.pose, x, bottom).setColor(startColor);
                    buffer.addVertexWith2DPose(this.pose, right, bottom).setColor(endColor);
                    buffer.addVertexWith2DPose(this.pose, right, top).setColor(endColor);
                    x = right;
                }
            }
        }
    }
}
