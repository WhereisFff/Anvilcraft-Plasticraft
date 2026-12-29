package dev.anvilcraft.plasticraft.client.renderer.molding;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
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
import dev.anvilcraft.plasticraft.client.renderer.PlasticRenderGeometry;
import dev.anvilcraft.plasticraft.client.renderer.blockentity.Plastic3DPrintingComponentRenderer;
import dev.anvilcraft.plasticraft.client.renderer.blockentity.PlasticMoldingChamberRenderer;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrinterMotion;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.DebugPrimitiveRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** 在离屏颜色与深度附件中绘制成型视口，按阶段缓存静态顶点。 */
public final class MoldingViewportRenderer implements MoldingViewportBackend {
    private final SubmitNodeStorage nodes = new SubmitNodeStorage();
    private @Nullable ViewportTransparency transparency;
    private int maxIndexCount;
    private @Nullable MoldingAtlas surfaceTexture;
    private final Map<EditorDrawPhase, CachedBuffer> buffers = new EnumMap<>(EditorDrawPhase.class);
    private static final RenderPipeline TRANSLUCENT_SURFACE;
    private static final Map<EditorDrawState, RenderPipeline> PIPELINES = new EnumMap<>(EditorDrawState.class);
    private static final VertexFormat EDGE = VertexFormat.builder(1)
        .addAttribute("StartPos", GpuFormat.RGB32_FLOAT)
        .addAttribute("EndPos", GpuFormat.RGB32_FLOAT)
        .addAttribute("Color", GpuFormat.RGBA8_UNORM)
        .build();
    private static final Map<OitStage, RenderPipeline> SURFACE_OIT = new EnumMap<>(OitStage.class);
    private static final Map<OitStage, RenderPipeline> EDGE_OIT = new EnumMap<>(OitStage.class);
    private static final RenderPipeline OUTLINES;
    private static final RenderPipeline SELECTION;
    private final ProjectionMatrixBuffer projection = new ProjectionMatrixBuffer("Plastic molding viewport");

    static {
        for (EditorDrawState state : EditorDrawState.values()) {
            boolean solid = isSolid(state);
            var builder = RenderPipelines.debugPrimitive(new RenderPipelines.DebugPrimitiveParameters(
                    DebugPrimitiveRenderPipelineVariant.QUADS, null)).toBuilder()
                .withLocation(AnvilcraftPlasticraft.of("pipeline/editor_" + state.name().toLowerCase(Locale.ROOT)))
                .withCull(state == EditorDrawState.OPAQUE)
                .withColorTargetState(solid ? ColorTargetState.DEFAULT : new ColorTargetState(BlendFunction.TRANSLUCENT));
            if (state == EditorDrawState.ALWAYS_VISIBLE) {
                builder.withDepthStencilState(Optional.empty());
            } else {
                builder.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, solid));
            }
            if (state == EditorDrawState.OPAQUE) {
                builder.withVertexShader(AnvilcraftPlasticraft.of("core/molding_surface"))
                    .withFragmentShader(AnvilcraftPlasticraft.of("core/molding_surface"))
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR);
            }
            PIPELINES.put(state, builder.build());
        }
        TRANSLUCENT_SURFACE = surfacePipeline(PIPELINES.get(EditorDrawState.TRANSLUCENT), "translucent");
        OUTLINES = edgePipeline(PIPELINES.get(EditorDrawState.TRANSLUCENT), "outline");
        SELECTION = edgePipeline(PIPELINES.get(EditorDrawState.ALWAYS_VISIBLE), "selection");
        for (OitStage stage : OitStage.values()) {
            var base = RenderPipelines.debugPrimitive(new RenderPipelines.DebugPrimitiveParameters(
                DebugPrimitiveRenderPipelineVariant.QUADS, stage));
            SURFACE_OIT.put(stage, surfacePipeline(base, stage.name().toLowerCase(Locale.ROOT)));
            EDGE_OIT.put(stage, edgePipeline(base, "outline_" + stage.name().toLowerCase(Locale.ROOT)));
        }
    }

    private static RenderPipeline surfacePipeline(RenderPipeline template, String name) {
        return template.toBuilder()
            .withLocation(AnvilcraftPlasticraft.of("pipeline/editor_surface_" + name))
            .withVertexShader(AnvilcraftPlasticraft.of("core/molding_surface"))
            .withFragmentShader(AnvilcraftPlasticraft.of("core/molding_surface"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withShaderDefine("MOLDING_TRANSLUCENT")
            .withCull(true)
            .build();
    }

    private static RenderPipeline edgePipeline(RenderPipeline template, String name) {
        return template.toBuilder()
            .withLocation(AnvilcraftPlasticraft.of("pipeline/editor_" + name))
            .withVertexShader(AnvilcraftPlasticraft.of("core/molding_outline"))
            .withVertexBinding(0, EDGE)
            .withCull(false)
            .build();
    }

    public static void register(RegisterRenderPipelinesEvent event) {
        PIPELINES.values().forEach(pipeline -> event.registerStaticPipeline(pipeline, RenderPassLayouts.COLOR_DEPTH));
        event.registerStaticPipeline(SELECTION, RenderPassLayouts.COLOR_DEPTH);
        event.registerDynamicPipelines((registrar, context) -> {
            registrar.registerOit(stage -> stage == null ? OUTLINES : EDGE_OIT.get(stage));
            registrar.registerOit(stage -> stage == null ? TRANSLUCENT_SURFACE : SURFACE_OIT.get(stage));
        });
    }

    private final MoldingViewportTargetLifecycle<TextureTarget> targetLifecycle =
        new MoldingViewportTargetLifecycle<>(new MoldingViewportTargetLifecycle.Adapter<>() {
            @Override
            public TextureTarget create(int width, int height) {
                return new TextureTarget("Plastic molding viewport", width, height, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
            }

            @Override
            public void resize(TextureTarget target, int width, int height) {
                releaseTransparency();
                target.resize(width, height);
            }

            @Override
            public void release(TextureTarget target) {
                releaseTransparency();
                target.destroyBuffers();
            }
        });
    private @Nullable EditorSceneMesh uploadedMesh;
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
        for (EditorScenePart part : mesh.parts()) {
            replacements.put(part.phase(), part);
        }
        this.buffers.entrySet().removeIf(entry -> {
            if (replacements.containsKey(entry.getKey())) {
                return false;
            }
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
            var uploaded = upload(replacement, fingerprint);
            this.buffers.put(entry.getKey(), uploaded);
            if (current != null) {
                current.close();
            }
        }
        this.maxIndexCount = this.buffers.values().stream().mapToInt(batch -> batch.indexCount).max().orElse(0);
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
        var gameRenderer = Minecraft.getInstance().gameRenderer;
        boolean oit = gameRenderer.useImprovedTransparency();
        if (oit && this.transparency == null) {
            this.transparency = new ViewportTransparency(target.width, target.height);
        } else if (!oit) {
            releaseTransparency();
        }
        this.nodes.setUseImprovedTransparency(oit);
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
            Objects.requireNonNull(target.getColorTexture()), ARGB.vector4fFromARGB32(frame.clearColor()),
            Objects.requireNonNull(target.getDepthTexture()), 0);
        RenderSystem.backupProjectionMatrix();
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        try {
            modelView.identity();
            var transform = frame.transform();
            Matrix4f projectionMatrix = reversedProjection(transform.projectionMatrix(),
                RenderSystem.getDevice().getDeviceInfo().isZZeroToOne());
            RenderSystem.setProjectionMatrix(this.projection.getBuffer(projectionMatrix),
                transform.perspective() ? ProjectionType.PERSPECTIVE : ProjectionType.ORTHOGRAPHIC);
            var view = transform.viewMatrix();
            var uniforms = new EnumMap<EditorDrawPhase, GpuBufferSlice>(EditorDrawPhase.class);
            var dynamic = RenderSystem.getDynamicUniforms();
            var base = dynamic.writeTransform(view, new Vector4f(1), new Vector3f(), new Matrix4f());
            for (var batch : this.buffers.values()) {
                var part = batch.part;
                uniforms.put(part.phase(), part.phase().outline() || part.hovered() != null
                    ? dynamic.writeTransform(view, new Vector4f(1), part.shaderParameters(transform), new Matrix4f()) : base);
            }
            PoseStack pose = new PoseStack();
            pose.mulPose(view);
            var models = new PlasticRenderGeometry();
            if (frame.controllerState() != null) {
                renderController(frame, pose, models);
            }
            if (frame.printingScene() != null) {
                renderPrinterOpaque(frame, pose, models);
            }
            models.submit(new PoseStack(), this.nodes, gameRenderer.gameRenderState().levelRenderState.cameraRenderState);
            var indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
            indices.requestIndexCount(this.maxIndexCount);
            try (var features = gameRenderer.featureRenderDispatcher().prepareFrame(this.nodes)) {
                indices.resizeToRequestedIndexCount();
                try (var pass = colorPass(target)) {
                    drawScene(pass, uniforms, EditorDrawState.OPAQUE, null);
                    drawScene(pass, uniforms, EditorDrawState.DOUBLE_SIDED, null);
                    features.executeSolid(pass);
                    if (this.transparency == null) {
                        features.executeTranslucent(pass);
                        drawScene(pass, uniforms, EditorDrawState.TRANSLUCENT, null);
                        drawScene(pass, uniforms, EditorDrawState.ALWAYS_VISIBLE, null);
                    }
                }
                if (this.transparency != null) {
                    this.transparency.render(target, (pass, stage) -> {
                        features.executeOit(stage, pass);
                        drawScene(pass, uniforms, EditorDrawState.TRANSLUCENT, stage);
                    });
                    try (var pass = colorPass(target)) {
                        drawScene(pass, uniforms, EditorDrawState.ALWAYS_VISIBLE, null);
                    }
                }
            }
        } finally {
            modelView.popMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    // 拾取与投影共用标准裁剪坐标，只在提交图形设备前反转深度。
    static Matrix4f reversedProjection(Matrix4f projection, boolean zeroToOne) {
        return zeroToOne
            ? new Matrix4f().translation(0, 0, 0.5f).scale(1, 1, -0.5f).mul(projection)
            : new Matrix4f().scaling(1, 1, -1).mul(projection);
    }

    private static RenderPass colorPass(TextureTarget target) {
        return RenderSystem.getDevice().createCommandEncoder().createRenderPass(
            () -> "Plastic molding viewport", RenderPassLayouts.COLOR_DEPTH,
            Objects.requireNonNull(target.getColorTextureView()), Objects.requireNonNull(target.getDepthTextureView()));
    }

    private static boolean isSolid(EditorDrawState state) {
        return state == EditorDrawState.OPAQUE || state == EditorDrawState.DOUBLE_SIDED;
    }

    private void drawScene(
        RenderPass pass, Map<EditorDrawPhase, GpuBufferSlice> uniforms, EditorDrawState state, @Nullable OitStage stage
    ) {
        var pipeline = stage == null ? PIPELINES.get(state) : RenderPipelines.debugPrimitive(
            new RenderPipelines.DebugPrimitiveParameters(DebugPrimitiveRenderPipelineVariant.QUADS, stage));
        var indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        for (var entry : this.buffers.entrySet()) {
            boolean translucent = state == EditorDrawState.TRANSLUCENT && entry.getKey() == EditorDrawPhase.MANUFACTURING_SURFACE
                && this.surfaceTexture != null && this.surfaceTexture.translucent();
            if (entry.getKey().drawState() != state && !translucent) {
                continue;
            }
            final var batch = entry.getValue();
            var active = switch (entry.getKey()) {
                case MANUFACTURING_SURFACE -> !translucent ? pipeline : stage == null ? TRANSLUCENT_SURFACE : SURFACE_OIT.get(stage);
                case SOURCE_OUTLINE -> stage == null ? OUTLINES : EDGE_OIT.get(stage);
                case SELECTION -> SELECTION;
                default -> pipeline;
            };
            pass.setPipeline(RenderSystem.getCompiledPipeline(active, pass.activeSubpass()));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", uniforms.get(entry.getKey()));
            if (entry.getKey() == EditorDrawPhase.MANUFACTURING_SURFACE && this.surfaceTexture != null) {
                var texture = Minecraft.getInstance().getTextureManager().getTexture(this.surfaceTexture.id());
                pass.setUniform("Sampler0", texture.textureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            }
            pass.setVertexBuffer(0, batch.buffer.slice());
            pass.setIndexBuffer(indices.getBuffer(), indices.type());
            int instances = entry.getKey().outline() ? batch.part.geometry().size() / 2 : 1;
            pass.drawIndexed(batch.indexCount, instances, 0, 0, 0);
        }
    }

    private void releaseTransparency() {
        if (this.transparency != null) {
            this.transparency.close();
            this.transparency = null;
        }
    }

    @Override
    public void compose(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        requireOpen();
        TextureTarget target = this.targetLifecycle.target();
        if (target != null) {
            graphics.blit(Objects.requireNonNull(target.getColorTextureView()),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR),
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

    private void renderController(ViewportFrame frame, PoseStack rootPose, PlasticRenderGeometry models) {
        PoseStack pose = copyPose(rootPose);
        Vector3d controllerOrigin = Objects.requireNonNull(frame.controllerOrigin());
        pose.translate(controllerOrigin.x, controllerOrigin.y, controllerOrigin.z);
        pose.scale(16.0F, 16.0F, 16.0F);
        PlasticBlockModel.render(
            frame.controllerState(),
            pose,
            type -> models.getBuffer(type == Sheets.translucentBlockItemSheet()
                ? RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS) : type),
            frame.controllerLight(),
            OverlayTexture.NO_OVERLAY
        );
    }

    private void renderPrinterOpaque(ViewportFrame frame, PoseStack rootPose, PlasticRenderGeometry models) {
        PrintingViewportScene scene = Objects.requireNonNull(frame.printingScene());
        Vector3d componentOrigin = scene.controllerOrigin().add(0.0D, 16.0D, 0.0D);
        PoseStack componentPose = copyPose(rootPose);
        componentPose.translate(componentOrigin.x, componentOrigin.y, componentOrigin.z);
        componentPose.scale(16.0F, 16.0F, 16.0F);
        PlasticBlockModel.render(
            scene.componentState(),
            componentPose,
            type -> models.getBuffer(type == Sheets.translucentBlockItemSheet()
                ? RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS) : type),
            scene.packedLight(),
            OverlayTexture.NO_OVERLAY
        );
        Plastic3DPrintingComponentRenderer.renderDynamicParts(
            scene.componentState(),
            scene.componentLayers(),
            componentPose,
            models,
            scene.packedLight()
        );

        renderPrinterModel(
            rootPose, models, PlasticMoldingChamberRenderer.PRINTER_GUI_MODEL,
            PlasticMoldingChamberRenderer.PRINTER_MODEL_ORIGIN,
            scene.packedLight(), RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS)
        );
        MoldingVec3 head = scene.headPosition();
        MoldingVec3 movement = head.subtract(MoldingPrinterMotion.DEFAULT_POSITION);
        MoldingVec3 modelOrigin = PlasticMoldingChamberRenderer.PRINTER_MODEL_ORIGIN;
        renderPrinterModel(
            rootPose, models, PlasticMoldingChamberRenderer.PRINTER_Y_MODEL,
            modelOrigin.add(new MoldingVec3(0.0D, movement.y(), 0.0D)),
            scene.packedLight(), RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS)
        );
        renderPrinterModel(
            rootPose, models, PlasticMoldingChamberRenderer.PRINTER_X_MODEL,
            modelOrigin.add(new MoldingVec3(movement.x(), movement.y(), 0.0D)),
            scene.packedLight(), RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS)
        );
        renderPrinterModel(
            rootPose, models, PlasticMoldingChamberRenderer.PRINTER_Z_MODEL,
            modelOrigin.add(movement), scene.packedLight(), RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS)
        );
        renderPrinterModel(
            rootPose, models, PlasticMoldingChamberRenderer.PRINTER_Z_EYE_MODEL,
            modelOrigin.add(movement), LightCoordsUtil.pack(15, 0), RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS)
        );
        renderPrinterModel(
            rootPose, models, PlasticMoldingChamberRenderer.PRINTER_DOOR_LEFT_MODEL,
            modelOrigin.add(new MoldingVec3(scene.doorProgress() * 16.0D, 0.0D, 0.0D)),
            scene.packedLight(), RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS)
        );
        renderPrinterModel(
            rootPose, models, PlasticMoldingChamberRenderer.PRINTER_DOOR_RIGHT_MODEL,
            modelOrigin.add(new MoldingVec3(scene.doorProgress() * -16.0D, 0.0D, 0.0D)),
            scene.packedLight(), RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS)
        );
    }

    private void renderPrinterModel(
        PoseStack rootPose,
        PlasticRenderGeometry models,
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
            models.getBuffer(renderType),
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
        var geometry = part.geometry();
        if (part.phase().outline()) {
            // 每个实例只上传两个端点和颜色，六个索引在所有边之间共享。
            ByteBuffer data = MemoryUtil.memAlloc(geometry.size() / 2 * EDGE.getVertexSize());
            try {
                for (int i = 0; i < geometry.size(); i += 2) {
                    EditorVertex a = geometry.get(i);
                    EditorVertex b = geometry.get(i + 1);
                    data.putFloat(a.x()).putFloat(a.y()).putFloat(a.z());
                    data.putFloat(b.x()).putFloat(b.y()).putFloat(b.z());
                    int color = a.color();
                    data.put((byte) (color >>> 16)).put((byte) (color >>> 8)).put((byte) color).put((byte) (color >>> 24));
                }
                GpuBuffer buffer = RenderSystem.getDevice().createBuffer(() -> "Molding " + part.phase(),
                    GpuBuffer.USAGE_VERTEX, data.flip());
                return new CachedBuffer(part, fingerprint, buffer, 6);
            } finally {
                MemoryUtil.memFree(data);
            }
        }
        boolean surface = part.phase() == EditorDrawPhase.MANUFACTURING_SURFACE;
        var format = surface ? DefaultVertexFormat.POSITION_TEX_COLOR : DefaultVertexFormat.POSITION_COLOR;
        try (var memory = new ByteBufferBuilder(geometry.size() * format.getVertexSize())) {
            var builder = new BufferBuilder(memory, PrimitiveTopology.QUADS, format);
            for (EditorVertex vertex : geometry) {
                var target = builder.addVertex(vertex.x(), vertex.y(), vertex.z());
                if (surface) {
                    target.setUv(vertex.u(), vertex.v());
                }
                target.setColor(vertex.color());
            }
            try (MeshData mesh = builder.buildOrThrow()) {
                GpuBuffer buffer = RenderSystem.getDevice().createBuffer(() -> "Molding " + part.phase(),
                    GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
                return new CachedBuffer(part, fingerprint, buffer, mesh.drawState().indexCount());
            }
        }
    }

    private static long fingerprint(EditorScenePart part) {
        long hash = 0xCBF29CE484222325L;
        hash = mix(hash, part.phase().ordinal());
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
