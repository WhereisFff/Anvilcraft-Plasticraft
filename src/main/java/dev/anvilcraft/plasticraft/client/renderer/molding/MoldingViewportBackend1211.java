package dev.anvilcraft.plasticraft.client.renderer.molding;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorDrawPhase;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorDrawState;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorSceneMesh;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorScenePart;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorVertex;
import dev.anvilcraft.plasticraft.client.molding.scene.PrintingViewportScene;
import dev.anvilcraft.plasticraft.client.molding.scene.ViewportFrame;
import dev.anvilcraft.plasticraft.client.renderer.MoldingAtlas;
import dev.anvilcraft.plasticraft.client.renderer.blockentity.Plastic3DPrintingComponentRenderer;
import dev.anvilcraft.plasticraft.client.renderer.blockentity.PlasticMoldingChamberRenderer;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrinterMotion;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.jspecify.annotations.Nullable;
import org.joml.Matrix4fStack;
import org.joml.Vector3d;

import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** 仅适用于 1.21.1 的 TextureTarget 与 VertexBuffer 后端。 */
public final class MoldingViewportBackend1211 implements MoldingViewportBackend {
    private static final int BLOCK_BUFFER_CAPACITY = 786432;
    @Nullable
    private static ShaderInstance surfaceShader;
    @Nullable
    private static ShaderInstance outlineShader;
    private @Nullable MoldingAtlas surfaceTexture;
    private final Map<EditorDrawPhase, CachedBuffer> buffers = new EnumMap<>(EditorDrawPhase.class);
    private final MoldingViewportCompositor1211 compositor = new MoldingViewportCompositor1211();
    private final ByteBufferBuilder blockBuffer = new ByteBufferBuilder(BLOCK_BUFFER_CAPACITY);
    private final ByteBufferBuilder translucentBuffer = new ByteBufferBuilder(Sheets.translucentCullBlockSheet().bufferSize());
    private final MultiBufferSource.BufferSource blockBuffers = MultiBufferSource.immediateWithBuffers(
        new java.util.LinkedHashMap<>(Map.of(Sheets.translucentCullBlockSheet(), this.translucentBuffer)), this.blockBuffer
    );
    private final MultiBufferSource modelBuffers = type -> this.blockBuffers.getBuffer(
        type == Sheets.translucentItemSheet() ? Sheets.translucentCullBlockSheet() : type
    );
    private final MoldingViewportTargetLifecycle<TextureTarget> targetLifecycle =
        new MoldingViewportTargetLifecycle<>(new MoldingViewportTargetLifecycle.Adapter<>() {
            @Override
            public TextureTarget create(int width, int height) {
                TextureTarget target = new TextureTarget(width, height, true, Minecraft.ON_OSX);
                target.setFilterMode(GlConst.GL_LINEAR);
                return target;
            }

            @Override
            public void resize(TextureTarget target, int width, int height) {
                target.resize(width, height, Minecraft.ON_OSX);
                target.setFilterMode(GlConst.GL_LINEAR);
            }

            @Override
            public void release(TextureTarget target) {
                target.destroyBuffers();
            }
        });
    private EditorSceneMesh uploadedMesh;
    private boolean closed;

    public MoldingViewportBackend1211() {
        MoldingViewportResources.INSTANCE.register(this);
    }

    /** 资源重载时由游戏替换着色器，视口只持有本轮注册成功的实例。 */
    public static void registerShaders(RegisterShadersEvent event) {
        try {
            var resources = event.getResourceProvider();
            event.registerShader(
                new ShaderInstance(resources, AnvilcraftPlasticraft.of("molding_surface"), DefaultVertexFormat.POSITION_TEX_COLOR),
                loaded -> surfaceShader = loaded
            );
            event.registerShader(
                new ShaderInstance(resources, AnvilcraftPlasticraft.of("molding_outline"), DefaultVertexFormat.POSITION_TEX_COLOR),
                loaded -> outlineShader = loaded
            );
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to load the molding viewport shaders", exception);
        }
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
        setClearColor(frame.clearColor());
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        try {
            ShaderInstance shader = Objects.requireNonNull(
                GameRenderer.getPositionColorShader(),
                "Position-color shader is unavailable"
            );
            drawScene(frame, shader, true);
            if (frame.controllerState() != null || frame.printingScene() != null) {
                renderOpaqueBlockModels(frame, target);
            }
            drawScene(frame, shader, false);
        } finally {
            VertexBuffer.unbind();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        }
    }

    private void drawScene(ViewportFrame frame, ShaderInstance shader, boolean solid) {
        for (EditorDrawPhase phase : EditorDrawPhase.values()) {
            CachedBuffer cached = this.buffers.get(phase);
            if (cached == null) {
                continue;
            }
            boolean translucent = !solid && phase == EditorDrawPhase.MANUFACTURING_SURFACE
                && this.surfaceTexture != null && this.surfaceTexture.translucent();
            boolean opaque = phase.drawState() == EditorDrawState.OPAQUE || phase.drawState() == EditorDrawState.DOUBLE_SIDED;
            if (opaque != solid && !translucent) {
                continue;
            }
            ShaderInstance program = shader;
            if (phase == EditorDrawPhase.MANUFACTURING_SURFACE || phase.outline()) {
                program = Objects.requireNonNull(phase.outline() ? outlineShader : surfaceShader, "Molding viewport shader is unavailable");
                var parameters = cached.part.shaderParameters(frame.transform());
                if (translucent) {
                    parameters.z = -1;
                }
                Objects.requireNonNull(program.getUniform("EditorData"), "Missing EditorData uniform").set(parameters);
            }
            if (phase == EditorDrawPhase.MANUFACTURING_SURFACE && this.surfaceTexture != null) {
                RenderSystem.setShaderTexture(0, this.surfaceTexture.id());
            }
            configure(translucent ? EditorDrawState.TRANSLUCENT : phase.drawState());
            if (translucent) {
                RenderSystem.enableCull();
            }
            cached.buffer.bind();
            cached.buffer.drawWithShader(
                frame.transform().viewMatrix(),
                frame.transform().projectionMatrix(),
                program
            );
        }
    }

    @Override
    public void compose(GuiGraphics graphics, int x, int y, int width, int height) {
        requireOpen();
        TextureTarget target = this.targetLifecycle.target();
        if (target != null) this.compositor.compose(graphics, target, x, y, width, height);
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
        MoldingViewportResources.INSTANCE.unregister(this);
    }

    private void setClearColor(int color) {
        float red = (float) ((color >> 16) & 0xFF) / 255.0F;
        float green = (float) ((color >> 8) & 0xFF) / 255.0F;
        float blue = (float) (color & 0xFF) / 255.0F;
        float alpha = (float) ((color >>> 24) & 0xFF) / 255.0F;
        Objects.requireNonNull(this.targetLifecycle.target()).setClearColor(red, green, blue, alpha);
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

    private void renderOpaqueBlockModels(ViewportFrame frame, TextureTarget target) {
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        RenderSystem.backupProjectionMatrix();
        modelView.pushMatrix();
        try {
            RenderSystem.setProjectionMatrix(
                frame.transform().projectionMatrix(),
                VertexSorting.DISTANCE_TO_ORIGIN
            );
            modelView.identity();
            RenderSystem.applyModelViewMatrix();
            PoseStack pose = new PoseStack();
            pose.mulPose(frame.transform().viewMatrix());
            if (frame.controllerState() != null) renderController(frame, pose);
            if (frame.printingScene() != null) renderPrinterOpaque(frame, pose);
            this.blockBuffers.endBatch();
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            target.bindWrite(false);
        }
    }

    private void renderController(ViewportFrame frame, PoseStack rootPose) {
        PoseStack pose = copyPose(rootPose);
        Vector3d controllerOrigin = Objects.requireNonNull(frame.controllerOrigin());
        pose.translate(controllerOrigin.x, controllerOrigin.y, controllerOrigin.z);
        pose.scale(16.0F, 16.0F, 16.0F);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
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
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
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
            this.modelBuffers,
            scene.packedLight(),
            Minecraft.getInstance().getBlockRenderer()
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
            modelOrigin.add(movement), LightTexture.FULL_BLOCK, RenderType.cutout()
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
        ModelResourceLocation location,
        MoldingVec3 origin,
        int packedLight,
        RenderType renderType
    ) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(location);
        PoseStack pose = copyPose(rootPose);
        pose.translate(origin.x(), origin.y(), origin.z());
        pose.scale(16.0F, 16.0F, 16.0F);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(
            pose.last(),
            this.blockBuffers.getBuffer(renderType),
            scene.chamberState(),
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
        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind();
        try {
            buffer.upload(builder.buildOrThrow());
            return new CachedBuffer(part, fingerprint, buffer);
        } catch (RuntimeException exception) {
            buffer.close();
            throw exception;
        } finally {
            VertexBuffer.unbind();
        }
    }

    private static void configure(EditorDrawState drawState) {
        switch (drawState) {
            case OPAQUE -> {
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(true);
                RenderSystem.enableCull();
                RenderSystem.disableBlend();
            }
            case DOUBLE_SIDED -> {
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(true);
                RenderSystem.disableCull();
                RenderSystem.disableBlend();
            }
            case TRANSLUCENT -> {
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(false);
                RenderSystem.disableCull();
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
            }
            case ALWAYS_VISIBLE -> {
                RenderSystem.disableDepthTest();
                RenderSystem.depthMask(false);
                RenderSystem.disableCull();
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
            }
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
        private final VertexBuffer buffer;

        private CachedBuffer(EditorScenePart part, long fingerprint, VertexBuffer buffer) {
            this.part = part;
            this.fingerprint = fingerprint;
            this.buffer = buffer;
        }

        @Override
        public void close() {
            this.buffer.close();
        }
    }
}
