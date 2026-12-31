package dev.anvilcraft.plasticraft.client.renderer.molding;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;

/** 编辑器的离屏目标与世界相机尺寸不同，需要独立的深度范围、透射率和颜色累积附件。 */
final class ViewportTransparency implements AutoCloseable {
    private final List<TextureTarget> attachments = new ArrayList<>();
    private final TextureTarget bounds;
    private final TextureTarget culled;
    private final TextureTarget[] bins = new TextureTarget[LevelRenderer.OIT_TRANSMITTANCE_TARGET_COUNT];
    private final TextureTarget accumulation;

    ViewportTransparency(int width, int height) {
        try {
            this.bounds = attachment("Plastic bounds", width, height, GpuFormat.RGBA32_FLOAT);
            this.culled = attachment("Plastic visible bounds", width, height, GpuFormat.RGBA32_FLOAT);
            for (int i = 0; i < this.bins.length; i++) {
                this.bins[i] = attachment("Plastic transmittance " + i, width, height, GpuFormat.RGBA16_FLOAT);
            }
            this.accumulation = attachment("Plastic accumulation", width, height, GpuFormat.RGBA16_FLOAT);
        } catch (RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    private TextureTarget attachment(String label, int width, int height, GpuFormat format) {
        TextureTarget texture = new TextureTarget(label, width, height, format, null);
        this.attachments.add(texture);
        return texture;
    }

    void render(TextureTarget target, BiConsumer<RenderPass, OitStage> drawScene) {
        var layout = RenderPassDescriptor.builder(RenderPassLayouts.OIT);
        layout.withAttachment(Objects.requireNonNull(target.getColorTextureView()));
        layout.withAttachment(Objects.requireNonNull(target.getDepthTextureView()));
        var depth = layout.withAttachmentDontStore(
            Objects.requireNonNull(this.bounds.getColorTextureView()), LevelRenderer.DEPTH_BOUNDS_CLEAR_COLOR);
        var visible = layout.withAttachmentDontLoadDontStore(Objects.requireNonNull(this.culled.getColorTextureView()));
        for (var bin : this.bins) {
            layout.withAttachmentDontStore(Objects.requireNonNull(bin.getColorTextureView()), LevelRenderer.ZERO_CLEAR_COLOR);
        }
        var color = layout.withAttachmentDontStore(
            Objects.requireNonNull(this.accumulation.getColorTextureView()), LevelRenderer.ZERO_CLEAR_COLOR);
        try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(layout.build())) {
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DepthBoundsSampler", depth);
            bindBins(pass);
            for (OitStage stage : OitStage.values()) {
                drawScene.accept(pass, stage);
                if (stage == OitStage.DEPTH_BOUNDS) {
                    // 原版的遮挡裁剪会把不透明表面之后的区间排除在颜色累积之外。
                    pass.nextSubpass();
                    pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.BLIT_DEPTH_BOUNDS, pass.activeSubpass()));
                    pass.draw(3, 1, 0, 0);
                    pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.OIT_DEPTH_BOUNDS_CULL, pass.activeSubpass()));
                    pass.draw(3, 1, 0, 0);
                    pass.setUniform("DepthBoundsSampler", visible);
                }
                pass.nextSubpass();
            }
            pass.setUniform("AccumulateSampler", color);
            bindBins(pass);
            pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.OIT_COMPOSITE, pass.activeSubpass()));
            pass.draw(3, 1, 0, 0);
        }
    }

    private void bindBins(RenderPass pass) {
        for (int i = 0; i < this.bins.length; i++) {
            pass.setUniform("Bins" + i, this.bins[i].getColorTextureView());
        }
    }

    @Override
    public void close() {
        this.attachments.forEach(TextureTarget::destroyBuffers);
        this.attachments.clear();
    }
}
