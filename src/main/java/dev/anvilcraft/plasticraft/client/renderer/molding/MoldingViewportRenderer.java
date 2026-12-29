package dev.anvilcraft.plasticraft.client.renderer.molding;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorDrawPhase;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorDrawState;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorSceneMesh;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorScenePart;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorVertex;
import dev.anvilcraft.plasticraft.client.molding.scene.PrintingViewportScene;
import dev.anvilcraft.plasticraft.client.molding.scene.ViewportFrame;
import dev.anvilcraft.plasticraft.client.renderer.MoldingAtlas;
import dev.anvilcraft.plasticraft.client.renderer.PlasticBlockModel;
import dev.anvilcraft.plasticraft.client.renderer.blockentity.Plastic3DPrintingComponentRenderer;
import dev.anvilcraft.plasticraft.client.renderer.blockentity.PlasticMoldingChamberRenderer;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrinterMotion;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/** 在离屏颜色与深度附件中绘制成型视口，按阶段缓存静态顶点。 */
public final class MoldingViewportRenderer implements MoldingViewportBackend {
    private static final int BLOCK_BUFFER_CAPACITY = 786432;
    private @Nullable MoldingAtlas surfaceTexture;
    private final Map<EditorDrawPhase, CachedBuffer> buffers = new EnumMap<>(EditorDrawPhase.class);
    private static final RenderPipeline TRANSLUCENT_SURFACE;
    private static final Map<EditorDrawPhase, RenderPipeline> PIPELINES = new EnumMap<>(EditorDrawPhase.class);
    private final ProjectionMatrixBuffer projection = new ProjectionMatrixBuffer("Plastic molding viewport");

    static {
        TRANSLUCENT_SURFACE = RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
            .withLocation(AnvilcraftPlasticraft.of("pipeline/editor_surface_translucent"))
            .withVertexShader(AnvilcraftPlasticraft.of("core/molding_surface"))
            .withFragmentShader(AnvilcraftPlasticraft.of("core/molding_surface"))
            .withSampler("Sampler0")
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
            .withShaderDefine("MOLDING_TRANSLUCENT")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false))
            .withCull(true)
            .build();
        Map<EditorDrawState, RenderPipeline> shared = new EnumMap<>(EditorDrawState.class);
        for (EditorDrawPhase phase : EditorDrawPhase.values()) {
            EditorDrawState state = phase.drawState();
            if (!usesEditorShader(phase) && shared.containsKey(state)) {
                PIPELINES.put(phase, shared.get(state));
                continue;
            }
            boolean solid = isSolid(state);
            String name = usesEditorShader(phase) ? phase.name() : state.name();
            var builder = RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                .withLocation(AnvilcraftPlasticraft.of("pipeline/editor_" + name.toLowerCase(Locale.ROOT)))
                .withCull(state == EditorDrawState.OPAQUE)
                .withColorTargetState(solid ? ColorTargetState.DEFAULT : new ColorTargetState(BlendFunction.TRANSLUCENT));
            if (phase.outline()) {
                builder.withVertexShader(AnvilcraftPlasticraft.of("core/molding_outline"))
                    .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS);
            } else if (phase == EditorDrawPhase.MANUFACTURING_SURFACE) {
                builder.withVertexShader(AnvilcraftPlasticraft.of("core/molding_surface"))
                    .withFragmentShader(AnvilcraftPlasticraft.of("core/molding_surface"))
                    .withSampler("Sampler0")
                    .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS);
            }
            if (state == EditorDrawState.ALWAYS_VISIBLE) {
                builder.withDepthStencilState(Optional.empty());
            } else {
                builder.withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, solid));
            }
            RenderPipeline pipeline = builder.build();
            PIPELINES.put(phase, pipeline);
            if (!usesEditorShader(phase)) {
                shared.put(state, pipeline);
            }
        }
    }

    public static void register(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(TRANSLUCENT_SURFACE);
        PIPELINES.values().stream().distinct().forEach(event::registerPipeline);
    }

    private static boolean usesEditorShader(EditorDrawPhase phase) {
        return phase == EditorDrawPhase.MANUFACTURING_SURFACE || phase.outline();
    }

    private final ByteBufferBuilder blockBuffer = new ByteBufferBuilder(BLOCK_BUFFER_CAPACITY);
    private final ByteBufferBuilder translucentBuffer = new ByteBufferBuilder(Sheets.translucentBlockSheet().bufferSize());
    private final MultiBufferSource.BufferSource blockBuffers = MultiBufferSource.immediateWithBuffers(
        new LinkedHashMap<>(Map.of(Sheets.translucentBlockSheet(), this.translucentBuffer)), this.blockBuffer
    );
    // 模型的透明方块面与熔体共用批次，让上传时的面排序也能比较玻璃和液面。
    private final MultiBufferSource modelBuffers = type -> this.blockBuffers.getBuffer(
        type == Sheets.translucentBlockItemSheet() ? Sheets.translucentBlockSheet() : type
    );
    private final MoldingViewportTargetLifecycle<TextureTarget> targetLifecycle =
        new MoldingViewportTargetLifecycle<>(new MoldingViewportTargetLifecycle.Adapter<>() {
            @Override
            public TextureTarget create(int width, int height) {
                return new TextureTarget("Plastic molding viewport", width, height, true);
            }

            @Override
            public void resize(TextureTarget target, int width, int height) {
                target.resize(width, height);
            }

            @Override
            public void release(TextureTarget target) {
                target.destroyBuffers();
            }
        });
    private EditorSceneMesh uploadedMesh;
    private boolean closed;

    public MoldingViewportRenderer() {
        MoldingViewportResources.INSTANCE.register(this);
    }

    @Override
    public void ensureTarget(int width, int height) {
        requireOpen();
        RenderSystem.assertOnRenderThread();
        this.targetLifecycle.ensure(width, height);
    }

    @Override
    public void updateMesh(EditorSceneMesh mesh) {
        requireOpen();
        RenderSystem.assertOnRenderThread();
        if (this.uploadedMesh == mesh) {
            return;
        }
        this.uploadedMesh = null;
        Map<EditorDrawPhase, EditorScenePart> replacements = new EnumMap<>(EditorDrawPhase.class);
        for (EditorScenePart part : mesh.parts()) replacements.put(part.phase(), part);
        this.buffers.entrySet().removeIf(entry -> {
            if (replacements.containsKey(entry.getKey())) return false;
            entry.getValue().close();
            return true;
        });
        for (Map.Entry<EditorDrawPhase, EditorScenePart> entry : replacements.entrySet()) {
            CachedBuffer current = this.buffers.get(entry.getKey());
            EditorScenePart replacement = entry.getValue();
            if (current != null && current.part.geometry() == replacement.geometry()) {
                current.part = replacement;
                continue;
            }
            long fingerprint = fingerprint(replacement);
            if (current != null && current.fingerprint == fingerprint) {
                current.part = replacement;
                continue;
            }
            this.buffers.put(entry.getKey(), upload(replacement, fingerprint));
            if (current != null) {
                current.close();
            }
        }
        this.uploadedMesh = mesh;
    }

    @Override
    public void render(ViewportFrame frame) {
        requireOpen();
        RenderSystem.assertOnRenderThread();
        TextureTarget target = Objects.requireNonNull(
            this.targetLifecycle.target(),
            "Viewport target was not allocated"
        );
        this.updateMesh(frame.scene());
        CachedBuffer surface = this.buffers.get(EditorDrawPhase.MANUFACTURING_SURFACE);
        this.surfaceTexture = surface == null ? null : MoldingAtlas.get(surface.part.textures());
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.clearColorAndDepthTextures(target.getColorTexture(), frame.clearColor(), target.getDepthTexture(), 1);
        var previousColor = RenderSystem.outputColorTextureOverride;
        var previousDepth = RenderSystem.outputDepthTextureOverride;
        RenderSystem.outputColorTextureOverride = target.getColorTextureView();
        RenderSystem.outputDepthTextureOverride = target.getDepthTextureView();
        RenderSystem.backupProjectionMatrix();
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        try {
            modelView.identity();
            Matrix4f projectionMatrix = frame.transform().projectionMatrix();
            if (RenderSystem.getDevice().isZZeroToOne()) {
                projectionMatrix = new Matrix4f().translation(0, 0, 0.5f).scale(1, 1, 0.5f).mul(projectionMatrix);
            }
            RenderSystem.setProjectionMatrix(this.projection.getBuffer(projectionMatrix),
                frame.transform().perspective() ? ProjectionType.PERSPECTIVE : ProjectionType.ORTHOGRAPHIC);
            PoseStack pose = new PoseStack();
            Matrix4f view = frame.transform().viewMatrix();
            pose.mulPose(view);
            var uniforms = RenderSystem.getDynamicUniforms();
            var white = new Vector4f(1);
            var identity = new Matrix4f();
            var transform = uniforms.writeTransform(view, white, new Vector3f(), identity);
            // 在开启绘制通道前写入各阶段的悬停区间，避免绘制中更新统一缓冲区。
            Map<EditorDrawPhase, GpuBufferSlice> transforms = new EnumMap<>(EditorDrawPhase.class);
            for (CachedBuffer batch : this.buffers.values()) {
                EditorDrawPhase phase = batch.part.phase();
                transforms.put(phase, usesEditorShader(phase)
                    ? uniforms.writeTransform(view, white, batch.part.shaderParameters(frame.transform()), identity)
                    : transform);
            }
            drawScene(target, transforms, true);
            if (frame.controllerState() != null) {
                renderController(frame, pose);
            }
            if (frame.printingScene() != null) {
                renderPrinterOpaque(frame, pose);
            }
            this.blockBuffers.endBatch();
            drawScene(target, transforms, false);
        } finally {
            modelView.popMatrix();
            RenderSystem.restoreProjectionMatrix();
            RenderSystem.outputColorTextureOverride = previousColor;
            RenderSystem.outputDepthTextureOverride = previousDepth;
        }
    }

    private static boolean isSolid(EditorDrawState state) {
        return state == EditorDrawState.OPAQUE || state == EditorDrawState.DOUBLE_SIDED;
    }

    private void drawScene(TextureTarget target, Map<EditorDrawPhase, GpuBufferSlice> transforms, boolean solid) {
        boolean transparent = !solid && this.surfaceTexture != null && this.surfaceTexture.translucent();
        int maxIndexCount = this.buffers.entrySet().stream()
            .filter(entry -> isSolid(entry.getKey().drawState()) == solid
                || transparent && entry.getKey() == EditorDrawPhase.MANUFACTURING_SURFACE)
            .mapToInt(entry -> entry.getValue().indexCount).max().orElse(0);
        if (maxIndexCount == 0) {
            return;
        }
        var indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
        var indexBuffer = indices.getBuffer(maxIndexCount);
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        try (var pass = encoder.createRenderPass(() -> "Plastic molding mesh", target.getColorTextureView(),
                OptionalInt.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            for (EditorDrawPhase phase : EditorDrawPhase.values()) {
                var batch = this.buffers.get(phase);
                boolean translucent = transparent && phase == EditorDrawPhase.MANUFACTURING_SURFACE;
                if (batch == null || isSolid(phase.drawState()) != solid && !translucent) {
                    continue;
                }
                pass.setPipeline(translucent ? TRANSLUCENT_SURFACE : PIPELINES.get(phase));
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", transforms.get(phase));
                if (phase == EditorDrawPhase.MANUFACTURING_SURFACE && this.surfaceTexture != null) {
                    var texture = Minecraft.getInstance().getTextureManager().getTexture(this.surfaceTexture.id());
                    pass.bindTexture("Sampler0", texture.getTextureView(),
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                }
                pass.setVertexBuffer(0, batch.buffer);
                pass.setIndexBuffer(indexBuffer, indices.type());
                pass.drawIndexed(0, 0, batch.indexCount, 1);
            }
        }
    }

    @Override
    public void compose(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        requireOpen();
        TextureTarget target = this.targetLifecycle.target();
        if (target != null) {
            graphics.blit(target.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR),
                x, y, x + width, y + height, 0, 1, 1, 0);
        }
    }

    @Override
    public void reloadResources() {
        if (this.closed) return;
        RenderSystem.assertOnRenderThread();
        releaseResources();
    }

    @Override
    public void close() {
        if (this.closed) return;
        RenderSystem.assertOnRenderThread();
        this.closed = true;
        releaseBuffers();
        this.targetLifecycle.close();
        this.blockBuffer.close();
        this.translucentBuffer.close();
        this.projection.close();
        MoldingViewportResources.INSTANCE.unregister(this);
    }

    private void releaseResources() {
        releaseBuffers();
        this.targetLifecycle.reload();
    }

    private void releaseBuffers() {
        this.buffers.values().forEach(CachedBuffer::close);
        this.buffers.clear();
        this.uploadedMesh = null;
    }

    private void requireOpen() {
        if (this.closed) throw new IllegalStateException("Viewport backend is closed");
    }

    private void renderController(ViewportFrame frame, PoseStack rootPose) {
        PoseStack pose = copyPose(rootPose);
        Vector3d controllerOrigin = Objects.requireNonNull(frame.controllerOrigin());
        pose.translate(controllerOrigin.x, controllerOrigin.y, controllerOrigin.z);
        pose.scale(16.0F, 16.0F, 16.0F);
        PlasticBlockModel.render(
            frame.controllerState(),
            pose,
            this.modelBuffers,
            frame.controllerLight(),
            OverlayTexture.NO_OVERLAY
        );
    }

    private void renderPrinterOpaque(ViewportFrame frame, PoseStack rootPose) {
        PrintingViewportScene scene = Objects.requireNonNull(frame.printingScene());
        Vector3d componentOrigin = scene.controllerOrigin().add(0.0D, 16.0D, 0.0D);
        PoseStack componentPose = copyPose(rootPose);
        componentPose.translate(componentOrigin.x, componentOrigin.y, componentOrigin.z);
        componentPose.scale(16.0F, 16.0F, 16.0F);
        PlasticBlockModel.render(
            scene.componentState(),
            componentPose,
            this.modelBuffers,
            scene.packedLight(),
            OverlayTexture.NO_OVERLAY
        );
        Plastic3DPrintingComponentRenderer.renderDynamicParts(
            scene.componentState(),
            scene.componentLayers(),
            scene.componentCapacity(),
            componentPose,
            this.blockBuffers,
            scene.packedLight()
        );

        renderPrinterModel(
            rootPose, scene, PlasticMoldingChamberRenderer.PRINTER_GUI_MODEL,
            PlasticMoldingChamberRenderer.PRINTER_MODEL_ORIGIN,
            scene.packedLight(), Sheets.cutoutBlockSheet()
        );
        MoldingVec3 head = scene.headPosition();
        MoldingVec3 movement = head.subtract(MoldingPrinterMotion.DEFAULT_POSITION);
        MoldingVec3 modelOrigin = PlasticMoldingChamberRenderer.PRINTER_MODEL_ORIGIN;
        renderPrinterModel(
            rootPose, scene, PlasticMoldingChamberRenderer.PRINTER_Y_MODEL,
            modelOrigin.add(new MoldingVec3(0.0D, movement.y(), 0.0D)),
            scene.packedLight(), Sheets.cutoutBlockSheet()
        );
        renderPrinterModel(
            rootPose, scene, PlasticMoldingChamberRenderer.PRINTER_X_MODEL,
            modelOrigin.add(new MoldingVec3(movement.x(), movement.y(), 0.0D)),
            scene.packedLight(), Sheets.cutoutBlockSheet()
        );
        renderPrinterModel(
            rootPose, scene, PlasticMoldingChamberRenderer.PRINTER_Z_MODEL,
            modelOrigin.add(movement), scene.packedLight(), Sheets.cutoutBlockSheet()
        );
        renderPrinterModel(
            rootPose, scene, PlasticMoldingChamberRenderer.PRINTER_Z_EYE_MODEL,
            modelOrigin.add(movement), LightCoordsUtil.pack(15, 0), Sheets.cutoutBlockSheet()
        );
        renderPrinterModel(
            rootPose, scene, PlasticMoldingChamberRenderer.PRINTER_DOOR_LEFT_MODEL,
            modelOrigin.add(new MoldingVec3(scene.doorProgress() * 16.0D, 0.0D, 0.0D)),
            scene.packedLight(), Sheets.cutoutBlockSheet()
        );
        renderPrinterModel(
            rootPose, scene, PlasticMoldingChamberRenderer.PRINTER_DOOR_RIGHT_MODEL,
            modelOrigin.add(new MoldingVec3(scene.doorProgress() * -16.0D, 0.0D, 0.0D)),
            scene.packedLight(), Sheets.cutoutBlockSheet()
        );
    }

    private void renderPrinterModel(
        PoseStack rootPose,
        PrintingViewportScene scene,
        PlasticBlockModel location,
        MoldingVec3 origin,
        int packedLight,
        RenderType renderType
    ) {
        BlockStateModel model = location.baked();
        PoseStack pose = copyPose(rootPose);
        pose.translate(origin.x(), origin.y(), origin.z());
        pose.scale(16.0F, 16.0F, 16.0F);
        PlasticBlockModel.render(
            pose.last(),
            this.blockBuffers.getBuffer(renderType),
            model,
            1.0F,
            1.0F,
            1.0F,
            packedLight,
            OverlayTexture.NO_OVERLAY
        );
    }

    private static PoseStack copyPose(PoseStack source) {
        PoseStack copy = new PoseStack();
        copy.mulPose(source.last().pose());
        return copy;
    }

    private static CachedBuffer upload(EditorScenePart part, long fingerprint) {
        boolean outline = part.phase().outline();
        boolean surface = part.phase() == EditorDrawPhase.MANUFACTURING_SURFACE;
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
            outline || surface ? DefaultVertexFormat.POSITION_TEX_COLOR : DefaultVertexFormat.POSITION_COLOR);
        var vertices = part.geometry();
        if (outline) {
            for (int i = 0; i < vertices.size(); i += 2) {
                addEdge(builder, vertices.get(i), vertices.get(i + 1));
            }
        } else {
            for (EditorVertex vertex : vertices) {
                var target = builder.addVertex(vertex.x(), vertex.y(), vertex.z());
                if (surface) {
                    target.setUv(vertex.u(), vertex.v());
                }
                target.setColor(vertex.color());
            }
        }
        try (MeshData mesh = builder.buildOrThrow()) {
            GpuBuffer buffer = RenderSystem.getDevice().createBuffer(() -> "Molding " + part.phase(),
                GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
            return new CachedBuffer(part, fingerprint, buffer, mesh.drawState().indexCount());
        }
    }

    private static void addEdge(BufferBuilder builder, EditorVertex start, EditorVertex end) {
        // 用八面体编码把世界空间方向放入 UV0，转动相机时由顶点着色器重新计算线宽。
        float x = end.x() - start.x();
        float y = end.y() - start.y();
        float z = end.z() - start.z();
        float length = Math.abs(x) + Math.abs(y) + Math.abs(z);
        if (length > 0) {
            x /= length;
            y /= length;
        }
        float u = z < 0 ? (1 - Math.abs(y)) * (x < 0 ? -1 : 1) : x;
        float v = z < 0 ? (1 - Math.abs(x)) * (y < 0 ? -1 : 1) : y;
        builder.addVertex(start.x(), start.y(), start.z()).setUv(u, v).setColor(start.color());
        builder.addVertex(end.x(), end.y(), end.z()).setUv(u, v).setColor(end.color());
        builder.addVertex(end.x(), end.y(), end.z()).setUv(u, v).setColor(end.color());
        builder.addVertex(start.x(), start.y(), start.z()).setUv(u, v).setColor(start.color());
    }

    private static long fingerprint(EditorScenePart part) {
        long hash = 0xCBF29CE484222325L;
        for (EditorVertex vertex : part.geometry()) {
            hash = mix(hash, Float.floatToIntBits(vertex.x()));
            hash = mix(hash, Float.floatToIntBits(vertex.y()));
            hash = mix(hash, Float.floatToIntBits(vertex.z()));
            hash = mix(hash, vertex.color());
            hash = mix(hash, Float.floatToIntBits(vertex.u()));
            hash = mix(hash, Float.floatToIntBits(vertex.v()));
        }
        return hash;
    }

    private static long mix(long hash, int value) {
        return (hash ^ Integer.toUnsignedLong(value)) * 0x100000001B3L;
    }

    private static final class CachedBuffer implements AutoCloseable {
        private EditorScenePart part;
        private final long fingerprint;
        private final GpuBuffer buffer;
        private final int indexCount;

        private CachedBuffer(EditorScenePart part, long fingerprint, GpuBuffer buffer, int indexCount) {
            this.part = part;
            this.fingerprint = fingerprint;
            this.buffer = buffer;
            this.indexCount = indexCount;
        }

        @Override
        public void close() {
            this.buffer.close();
        }
    }
}
