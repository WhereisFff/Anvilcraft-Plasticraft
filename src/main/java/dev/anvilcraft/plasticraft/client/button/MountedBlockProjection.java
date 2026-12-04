package dev.anvilcraft.plasticraft.client.button;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.anvilcraft.lib.v2.cube.client.CubeSelection;
import dev.anvilcraft.lib.v2.cube.client.SelectionPart;
import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.button.ButtonMount;
import dev.anvilcraft.plasticraft.button.MountedButtonBlock;
import dev.anvilcraft.plasticraft.client.renderer.StickerRenderTarget;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderHelper;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderTransforms;
import dev.anvilcraft.plasticraft.client.selection.PlasticSelectionGeometry;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.AbstractPlasticEntityItem;
import dev.anvilcraft.plasticraft.item.DyeableMaterial;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.item.ResinAnvilItem;
import dev.dubhe.anvilcraft.block.SmartBlockPlacerBlock;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.client.renderer.blockentity.SmartBlockPlacerRenderer;
import dev.dubhe.anvilcraft.client.selection.ModelBlockSelection;
import dev.dubhe.anvilcraft.client.selection.ModelSelectionRenderer;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.util.VertexConsumerWithPose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class MountedBlockProjection {
    private static final Cache<MountedButtonBlock, MountedBlockProjection> ITEMS = CacheBuilder.newBuilder().maximumSize(64).build();
    private static final Map<BigRedButtonBlockEntity, MountedBlockProjection> HOSTS = new WeakHashMap<>();
    private static final List<MountedButtonBlock> ACTIVE = new ArrayList<>();
    private static final Direction[] FACES = Direction.values();
    private static @Nullable ClientLevel currentLevel;
    private static @Nullable MountedBlockProjection lastItem;
    private final MountedButtonBlock mounted;
    private final @Nullable MountedBlockView view;
    private final List<Part> parts = new ArrayList<>();
    private final RandomSource random = RandomSource.create();
    private final PoseStack local = new PoseStack();
    private final Fit fit;
    private final PoseStack capture = new PoseStack();
    private @Nullable Direction sampledFacing;
    private long sampledTick = Long.MIN_VALUE;
    private int sampledLight;
    private boolean sampledAmbient;
    private boolean sampledFancy;
    private final @Nullable BottleCapModel molded;
    private final boolean chromatic;
    private final @Nullable BlockState plastic;
    private final boolean translucent;
    private final @Nullable MountedStickers stickers;
    private final @Nullable SelectionPart entityOutline;
    private @Nullable List<SelectionPart> selection;

    public record Fit(Vec3 anchor, double scale, AABB bounds) {
        static Fit fromMount(ButtonMount mount) {
            return new Fit(mount.anchor(), mount.scale(), mount.bounds());
        }

        void apply(PoseStack pose, PlasticEntityOrientation orientation) {
            this.apply(pose);
            pose.translate(0.5, 0.5, 0.5);
            PlasticEntityRenderTransforms.rotate(pose, orientation);
            pose.translate(-0.5, -0.5, -0.5);
        }

        void apply(PoseStack pose) {
            pose.translate(0.5, ButtonMount.FLOOR, 0.5);
            pose.scale((float) this.scale, (float) this.scale, (float) this.scale);
            pose.translate(-this.anchor.x, -this.anchor.y, -this.anchor.z);
        }
    }

    private record Part(BlockPos pos, BlockPos offset, BlockState state, BakedModel model, ModelData data,
                        Map<RenderType, MountedWorldModel> surfaces, @Nullable BlockEntity entity, boolean visible) {
    }

    private MountedBlockProjection(MountedButtonBlock mounted, @Nullable BigRedButtonBlockEntity host, @Nullable ClientLevel level) {
        this.mounted = mounted;
        var stack = mounted.material().create();
        var plastic = stack.getItem() instanceof AbstractPlasticEntityItem<?> ? Block.byItem(stack.getItem()).defaultBlockState() : null;
        if (plastic != null) {
            plastic = plastic.trySetValue(DyeableMaterial.COLOR, PlasticMeltColor.get(stack))
                .trySetValue(AbstractPlasticEntityBlock.MAGNETIZED, PlasticItemData.isMagnetized(stack));
            plastic = PlasticEntityRenderTransforms.canonicalize(plastic);
        }
        this.plastic = plastic;
        this.translucent = plastic != null
            && (PlasticEntityRenderHelper.isTransparent(plastic) || stack.getItem() instanceof ResinAnvilItem);
        this.molded = stack.has(PlasticraftDataComponents.MOLDED_PLASTIC.get()) ? BottleCapModel.get(mounted.material()) : null;
        this.stickers = this.plastic == null || this.molded != null ? null : MountedStickers.from(stack, null, this.translucent);
        this.chromatic = mounted.state().is(ModBlocks.CHROMATIC_STONE.get());
        var mount = this.plastic != null ? ButtonMount.forPlastic(mounted)
            : level == null ? ButtonMount.forBlock(mounted.state()) : ButtonMount.forMounted(mounted, level.registryAccess());
        if (this.plastic != null || this.chromatic) {
            this.view = null;
            this.entityOutline = this.plastic == null ? null : PlasticSelectionGeometry.fromShape(mount.outline(Direction.UP, false));
            var shape = Fit.fromMount(mount);
            var rendered = this.molded != null ? this.molded.bounds : this.stickers == null ? null : this.stickers.bounds();
            if (rendered != null) {
                shape.apply(this.local, PlasticEntityOrientation.fromLegacyState(mounted.state()));
                shape = new Fit(shape.anchor(), shape.scale(),
                    shape.bounds().minmax(BigRedButtonBlockEntityRenderer.transform(rendered, this.local)));
            }
            this.fit = shape;
            return;
        }
        var origin = host == null ? BlockPos.ZERO : host.getBlockPos();
        Map<BlockPos, BlockState> states = new HashMap<>();
        mount.parts().forEach((offset, state) -> states.put(origin.offset(offset), state));
        this.view = level == null ? null : new MountedBlockView(level, origin, host != null, states, mounted);
        var footprint = new MountedModelFootprint();
        var dispatcher = Minecraft.getInstance().getBlockRenderer();
        var lookup = this.view == null ? EmptyBlockGetter.INSTANCE : this.view;
        mount.parts().forEach((offset, state) -> {
            BlockPos pos = origin.offset(offset);
            BakedModel model = dispatcher.getBlockModel(state);
            var data = this.view == null ? ModelData.EMPTY : model.getModelData(this.view, pos, state, this.view.getModelData(pos));
            long seed = state.getSeed(pos);
            this.random.setSeed(seed);
            var layers = model.getRenderTypes(state, this.random, data).asList();
            var delta = Vec3.atLowerCornerOf(offset).add(state.getOffset(lookup, pos));
            int culled = 0;
            for (var face : FACES) {
                if (!Block.shouldRenderFace(state, lookup, pos, face, pos.relative(face))) {
                    culled |= 1 << face.ordinal();
                }
            }
            final int hiddenFaces = culled;
            var surfaceModel = hiddenFaces == 0 ? model : new BakedModelWrapper<>(model) {
                @Override
                public List<BakedQuad> getQuads(@Nullable BlockState blockState, @Nullable Direction side, RandomSource random,
                                                ModelData modelData, @Nullable RenderType layer) {
                    return side != null && (hiddenFaces & (1 << side.ordinal())) != 0 ? List.of()
                        : super.getQuads(blockState, side, random, modelData, layer);
                }
            };
            boolean visible = false;
            if (state.getRenderShape() == RenderShape.MODEL) {
                for (var layer : layers) {
                    for (int index = 0; index <= FACES.length; index++) {
                        Direction face = index == FACES.length ? null : FACES[index];
                        if (face != null && (hiddenFaces & (1 << face.ordinal())) != 0) {
                            continue;
                        }
                        this.random.setSeed(seed);
                        for (var quad : model.getQuads(state, face, this.random, data, layer)) {
                            footprint.add(quad, delta);
                            visible = true;
                        }
                    }
                }
            }
            this.parts.add(new Part(pos, offset, state, surfaceModel, data, new LinkedHashMap<>(),
                this.view == null ? null : this.view.getBlockEntity(pos), visible));
        });
        this.fit = footprint.fit(mount);
        this.entityOutline = this.parts.stream().anyMatch(Part::visible) ? null
            : PlasticSelectionGeometry.fromShape(mount.outline(Direction.UP, false));
    }

    static MountedBlockProjection get(MountedButtonBlock block, @Nullable BigRedButtonBlockEntity host) {
        var level = Minecraft.getInstance().level;
        if (currentLevel != level) {
            clear();
            currentLevel = level;
        }
        if (host == null) {
            if (lastItem == null || lastItem.mounted != block) {
                lastItem = ITEMS.asMap().computeIfAbsent(block, key -> new MountedBlockProjection(key, null, level));
            }
            return lastItem;
        }
        var cached = HOSTS.get(host);
        if (cached == null || !block.equals(cached.mounted)) {
            cached = new MountedBlockProjection(block, host, level);
            HOSTS.put(host, cached);
        }
        return cached;
    }

    public static void clear() {
        ITEMS.invalidateAll();
        HOSTS.clear();
        currentLevel = null;
        lastItem = null;
        BottleCapModel.clear();
    }

    public static Fit fit(MountedButtonBlock block) {
        return get(block, null).fit;
    }

    Fit fit() {
        return this.fit;
    }

    @Nullable SelectionPart entityOutline() {
        return this.entityOutline;
    }

    void selectionParts(PoseStack pose, List<SelectionPart> output) {
        if (this.selection == null) {
            var lookup = this.view == null ? EmptyBlockGetter.INSTANCE : this.view;
            var parts = new ArrayList<SelectionPart>();
            var local = new PoseStack();
            this.fit.apply(local);
            for (var part : this.parts) {
                if (!part.visible) {
                    continue;
                }
                var shapes = CubeSelection.modelParts(part.state, part.pos);
                if (shapes == null || shapes.isEmpty()) {
                    shapes = ModelBlockSelection.multipartOutline(part.state);
                }
                var offset = part.state.getOffset(lookup, part.pos);
                local.pushPose();
                local.translate(part.offset.getX(), part.offset.getY(), part.offset.getZ());
                if (shapes.isEmpty()) {
                    var shape = part.state.getShape(lookup, part.pos);
                    if (!shape.isEmpty()) {
                        shapes = List.of(PlasticSelectionGeometry.fromShape(shape));
                    }
                } else {
                    local.translate(offset.x, offset.y, offset.z);
                }
                for (var shape : shapes) {
                    local.pushPose();
                    shape.apply(local);
                    parts.add(new SelectionPart(shape.geometry(), local.last().pose()));
                    local.popPose();
                }
                local.popPose();
            }
            this.selection = List.copyOf(parts);
        }
        for (var part : this.selection) {
            pose.pushPose();
            part.apply(pose);
            output.add(new SelectionPart(part.geometry(), pose.last().pose()));
            pose.popPose();
        }
    }

    void selectionModels(PoseStack pose, ModelSelectionRenderer.ModelConsumer consumer) {
        if (this.plastic != null) {
            return;
        }
        this.fit.apply(pose);
        var lookup = this.view == null ? EmptyBlockGetter.INSTANCE : this.view;
        for (var part : this.parts) {
            if (!part.visible) {
                continue;
            }
            pose.pushPose();
            try {
                var offset = part.state.getOffset(lookup, part.pos);
                pose.translate(part.offset.getX() + offset.x, part.offset.getY() + offset.y, part.offset.getZ() + offset.z);
                consumer.accept(BlockModelShaper.stateToModelLocation(part.state), pose);
            } finally {
                pose.popPose();
            }
        }
    }

    PoseStack localPose() {
        this.local.setIdentity();
        return this.local;
    }

    void render(float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
                Direction facing, @Nullable Double dance, boolean orthographic,
                StickerRenderTarget target) {
        if (ACTIVE.contains(this.mounted)) {
            return;
        }
        ACTIVE.add(this.mounted);
        pose.pushPose();
        try {
            if (this.chromatic) {
                BigRedButtonBlockEntityRenderer.model(BigRedButtonBlockEntityRenderer.chromaticModel(this.mounted),
                    pose, buffers, light, overlay, target);
                return;
            }
            var state = this.plastic;
            if (state != null) {
                var orientation = PlasticEntityOrientation.fromLegacyState(this.mounted.state());
                this.fit.apply(pose, orientation);
                Direction up = BigRedButtonBlockEntityRenderer.localDirection(facing, Direction.UP);
                if (this.molded != null) {
                    this.molded.render(pose, buffers, light, overlay, orientation.localDirection(up), orthographic, target);
                } else if (this.stickers != null) {
                    this.stickers.render(pose, buffers, light, overlay, orthographic, target,
                        (local, output) -> this.renderPlastic(state, local, output, light, overlay));
                } else {
                    this.renderPlastic(state, pose, buffers, light, overlay);
                }
                return;
            }
            this.fit.apply(pose);
            if (this.view != null) {
                this.fit.apply(this.local);
                this.view.prepare(this.local.last().pose(), facing, light);
                this.sampleSurfaces(facing, light);
            }
            for (var part : this.parts) {
                pose.pushPose();
                try {
                    pose.translate(part.offset.getX(), part.offset.getY(), part.offset.getZ());
                    this.renderPart(part, partialTick, pose, buffers, light, overlay, dance);
                } finally {
                    pose.popPose();
                }
            }
        } finally {
            pose.popPose();
            ACTIVE.removeLast();
        }
    }

    private void renderPlastic(BlockState state, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var dispatcher = Minecraft.getInstance().getBlockRenderer();
        if (this.translucent) {
            dispatcher.getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.translucentItemSheet()),
                state, dispatcher.getBlockModel(state), 1, 1, 1, light, overlay);
        } else {
            dispatcher.renderSingleBlock(state, pose, buffers, light, overlay);
        }
    }

    private void sampleSurfaces(Direction facing, int light) {
        long tick = this.view.getGameTime();
        boolean ambient = Minecraft.useAmbientOcclusion();
        boolean fancy = Minecraft.useFancyGraphics();
        if (this.sampledTick == tick && this.sampledLight == light && this.sampledAmbient == ambient && this.sampledFancy == fancy
            && this.sampledFacing == facing && this.view.sameSurfaceCells()) {
            return;
        }
        this.sampledTick = Long.MIN_VALUE;
        this.view.beginSurfaceSampling();
        try {
            this.captureSurfaces();
        } finally {
            this.view.endSurfaceSampling();
        }
        this.sampledFacing = facing;
        this.sampledLight = light;
        this.sampledTick = tick;
        this.sampledAmbient = ambient;
        this.sampledFancy = fancy;
    }

    private void captureSurfaces() {
        var dispatcher = Minecraft.getInstance().getBlockRenderer();
        for (var part : this.parts) {
            part.surfaces.values().forEach(MountedWorldModel::reset);
            if (part.visible) {
                this.random.setSeed(part.state.getSeed(part.pos));
                var layers = dispatcher.getBlockModel(part.state).getRenderTypes(part.state, this.random, part.data);
                for (var layer : layers) {
                    this.capture.setIdentity();
                    this.random.setSeed(part.state.getSeed(part.pos));
                    var surface = part.surfaces.computeIfAbsent(layer, key -> new MountedWorldModel());
                    this.view.sampleNeighbors(true);
                    try {
                        dispatcher.getModelRenderer().tesselateBlock(this.view, part.model, part.state, part.pos, this.capture,
                            surface, false, this.random, part.state.getSeed(part.pos), OverlayTexture.NO_OVERLAY, part.data, layer);
                    } finally {
                        this.view.sampleNeighbors(false);
                    }
                }
            }
            var fluid = part.state.getFluidState();
            if (!fluid.isEmpty()) {
                this.capture.setIdentity();
                var surface = part.surfaces.computeIfAbsent(ItemBlockRenderTypes.getRenderLayer(fluid), key -> new MountedWorldModel());
                dispatcher.renderLiquid(part.pos, this.view, new VertexConsumerWithPose(surface, this.capture.last(), part.pos),
                    part.state, fluid);
            }
        }
    }

    private void renderPart(Part part, float tick, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
                            @Nullable Double dance) {
        var client = Minecraft.getInstance();
        var dispatcher = client.getBlockRenderer();
        if (this.view == null) {
            if (!part.visible && part.offset.equals(BlockPos.ZERO) && part.state.hasBlockEntity()) {
                pose.translate(0.5, 0.5, 0.5);
                client.getItemRenderer().renderStatic(this.mounted.material().create(), ItemDisplayContext.NONE, light, overlay,
                    pose, buffers, null, 0);
            } else {
                dispatcher.renderSingleBlock(part.state, pose, buffers, light, overlay);
            }
            return;
        }
        for (var entry : part.surfaces.entrySet()) {
            entry.getValue().render(pose.last(), buffers.getBuffer(entry.getKey()));
        }
        if (part.entity != null) {
            var renderer = client.getBlockEntityRenderDispatcher().getRenderer(part.entity);
            int featureLight = LevelRenderer.getLightColor(this.view, part.pos);
            if (dance != null && (Object) renderer instanceof SmartBlockPlacerRenderer arm) {
                var direction = part.state.getValue(HorizontalDirectionalBlock.FACING);
                boolean inverted = part.state.getValue(SmartBlockPlacerBlock.UPSIDE_DOWN);
                pose.translate(0.5, 1.5, 0.5);
                if (inverted) {
                    pose.mulPose(Axis.XP.rotationDegrees(180));
                }
                float angle = (float) Math.atan2(-direction.getStepX(), inverted ? direction.getStepZ() : -direction.getStepZ());
                pose.mulPose(Axis.YP.rotation(angle));
                pose.translate(-0.5, inverted ? 0.5 : -1.5, -0.5);
                arm.renderDancingArm(dance, pose, buffers, featureLight, overlay);
            } else if (renderer != null) {
                renderer.render(part.entity, tick, pose, buffers, featureLight, overlay);
            }
        }
    }
}
