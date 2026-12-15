package dev.anvilcraft.plasticraft.client.gui.floating;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.lwjgl.opengl.GL11;

/** 在显卡上保留浮窗下方的颜色，绘制完成后反向混合，物品、附魔光效与文字共用同一透明度。 */
final class WindowFade {
    private static final int DURATION = 120;
    private static final int CLOSE_DURATION = 90;
    private long firstFrame = -1;
    private long closingAt = -1;
    private float opacity;
    private float closingOpacity;
    private int texture;
    private int width;
    private int height;
    private float left;
    private float top;
    private float right;
    private float bottom;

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

    boolean capture(WindowBounds bounds) {
        var window = Minecraft.getInstance().getWindow();
        return this.capture(bounds, window.getWidth(), window.getHeight(), window.getGuiScale());
    }

    boolean capture(WindowBounds bounds, int frameWidth, int frameHeight, double scale) {
        // 裁剪先取整到界面坐标。按同一边界复制，避免非整数缩放时露出一圈未混合的像素。
        var clip = bounds.clip();
        int x0 = Math.max(0, (int) Math.floor(clip.left() * scale));
        int y0 = Math.max(0, (int) Math.floor(clip.top() * scale));
        int x1 = Math.min(frameWidth, (int) Math.ceil(clip.right() * scale));
        int y1 = Math.min(frameHeight, (int) Math.ceil(clip.bottom() * scale));
        if (x0 >= x1 || y0 >= y1) {
            return false;
        }
        this.left = (float) (x0 / scale);
        this.top = (float) (y0 / scale);
        this.right = (float) (x1 / scale);
        this.bottom = (float) (y1 / scale);
        if (this.texture == 0) {
            this.texture = TextureUtil.generateTextureId();
        }
        if (this.width != x1 - x0 || this.height != y1 - y0) {
            this.width = x1 - x0;
            this.height = y1 - y0;
            // 只取原界面已经显示的颜色，避免颜色附件中的透明度再次参与混合。
            TextureUtil.prepareImage(NativeImage.InternalGlFormat.RGB, this.texture, 0, this.width, this.height);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        } else {
            RenderSystem.bindTexture(this.texture);
        }
        GlStateManager._glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, x0, frameHeight - y1, this.width, this.height);
        RenderSystem.bindTexture(0);
        return true;
    }

    void blend(float opacity) {
        int previous = RenderSystem.getShaderTexture(0);
        RenderSystem.setShaderTexture(0, this.texture);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1, 1, 1, 1 - opacity);
        try {
            var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            buffer.addVertex(this.left, this.top, 0).setUv(0, 1);
            buffer.addVertex(this.left, this.bottom, 0).setUv(0, 0);
            buffer.addVertex(this.right, this.bottom, 0).setUv(1, 0);
            buffer.addVertex(this.right, this.top, 0).setUv(1, 1);
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        } finally {
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
            RenderSystem.enableDepthTest();
            RenderSystem.setShaderTexture(0, previous);
        }
    }

    void release() {
        if (this.texture != 0) {
            TextureUtil.releaseTextureId(this.texture);
            this.texture = 0;
            this.width = 0;
            this.height = 0;
        }
    }
}
