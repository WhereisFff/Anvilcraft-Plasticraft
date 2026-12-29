package dev.anvilcraft.plasticraft.client.button;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.lib.v2.cube.client.SelectionPart;
import dev.anvilcraft.lib.v2.cube.geometry.SelectionGeometry;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.button.ButtonCap;
import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.anvilcraft.plasticraft.button.ButtonDisplayPower;
import dev.anvilcraft.plasticraft.button.ButtonMount;
import dev.anvilcraft.plasticraft.button.ChromaticButtonMode;
import dev.anvilcraft.plasticraft.button.MountedBottleCap;
import dev.anvilcraft.plasticraft.button.MountedButtonBlock;
import dev.anvilcraft.plasticraft.client.event.ButtonWheels;
import dev.anvilcraft.plasticraft.client.renderer.StickerRenderTarget;
import dev.anvilcraft.plasticraft.client.selection.PlasticSelectionGeometry;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.block.BigRedButtonBlock;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.client.selection.ModelCubeGeometry;
import dev.dubhe.anvilcraft.client.selection.ModelSelectionRenderer;
import dev.dubhe.anvilcraft.init.block.ModBlockEntities;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.mixin.accessor.ModelBakeryAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ModelEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class BigRedButtonBlockEntityRenderer implements BlockEntityRenderer<BigRedButtonBlockEntity>,
    ModelSelectionRenderer<BigRedButtonBlockEntity> {
    static final ModelResourceLocation BASE = ModelResourceLocation.standalone(AnvilCraft.of("block/big_red_button_base"));
    private static final ModelResourceLocation GRADIENT = cap("_rgb_gradient");
    private final Map<BigRedButtonBlockEntity, Bounds> boundsCache = new WeakHashMap<>();

    private record Bounds(PlasticEntityOrientation orientation, @Nullable BottleCapModel bottle, Vec3 origin,
                          MountedBlockProjection.@Nullable Fit fit, float extra, AABB box) {
    }

    private static final Map<ModelResourceLocation, SelectionPart> CAP_OUTLINES = new HashMap<>();
    private static final Map<StringRepresentable, ModelResourceLocation> CAPS = new HashMap<>();
    private static final Map<Direction, Matrix4f> INVERSE_ROTATIONS = new EnumMap<>(Direction.class);
    private static final Map<Direction, Matrix4f> ROTATIONS = new EnumMap<>(Direction.class);

    static {
        for (var color : DyeColor.values()) {
            CAPS.put(color, cap(color == DyeColor.RED ? "" : "_" + color.getSerializedName()));
        }
        for (var cap : ButtonCap.values()) {
            if (cap == ButtonCap.RGB || cap.isHammerCap()) {
                CAPS.put(cap, cap("_" + cap.getSerializedName()));
            }
        }
        for (var facing : Direction.values()) {
            int x = facing == Direction.UP ? 0 : facing == Direction.DOWN ? 180 : 90;
            int y = facing.getAxis().isVertical() ? 0 : (int) facing.toYRot() + 180;
            ROTATIONS.put(facing, new Matrix4f().rotationY(-y * Mth.DEG_TO_RAD).rotateX(-x * Mth.DEG_TO_RAD));
            INVERSE_ROTATIONS.put(facing, new Matrix4f(ROTATIONS.get(facing)).invert());
        }
    }

    public BigRedButtonBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    private static ModelResourceLocation cap(String suffix) {
        return ModelResourceLocation.standalone(AnvilcraftPlasticraft.of("block/big_red_button_cap" + suffix));
    }

    static ModelResourceLocation chromaticModel(MountedButtonBlock block) {
        return block.mode() == ChromaticButtonMode.GRADIENT ? GRADIENT : CAPS.get(ButtonCap.RGB);
    }

    static Direction localDirection(Direction facing, Direction direction) {
        return Direction.rotate(INVERSE_ROTATIONS.get(facing), direction);
    }

    static Matrix4f rotation(Direction facing) {
        return ROTATIONS.get(facing);
    }

    public static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(BASE);
        event.register(GRADIENT);
        CAPS.values().forEach(event::register);
    }

    public static void reload(ModelEvent.BakingCompleted event) {
        MountedBlockProjection.clear();
        CAP_OUTLINES.clear();
        var models = ((ModelBakeryAccessor) event.getModelBakery()).getTopLevelModels();
        for (var id : CAPS.values()) {
            cacheOutline(id, models.get(id));
        }
        cacheOutline(GRADIENT, models.get(GRADIENT));
    }

    private static void cacheOutline(ModelResourceLocation id, @Nullable UnbakedModel raw) {
        if (raw instanceof BlockModel model) {
            var shapes = ModelCubeGeometry.decode(model.getElements());
            if (!shapes.isEmpty()) {
                CAP_OUTLINES.put(id, new SelectionPart(new SelectionGeometry(shapes), new Matrix4f().scaling(1 / ModelCubeGeometry.SCALE)));
            }
        }
    }

    public static void registerRenderer() {
        BlockEntityRenderers.register(ModBlockEntities.BIG_RED_BUTTON.get(), BigRedButtonBlockEntityRenderer::new);
    }

    static RenderType modelLayer(StickerRenderTarget target) {
        return target == StickerRenderTarget.WORLD ? RenderType.cutout() : Sheets.cutoutBlockSheet();
    }

    static void model(ModelResourceLocation id, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
                      StickerRenderTarget target) {
        var client = Minecraft.getInstance();
        client.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(modelLayer(target)), null,
            client.getModelManager().getModel(id), 1, 1, 1, light, overlay);
    }

    private record Cap(PlasticEntityOrientation orientation, @Nullable MountedButtonBlock mounted, @Nullable BottleCapModel bottle,
                       Vec3 origin, float progress, @Nullable ModelResourceLocation model) {
        boolean squashes() {
            return this.mounted != null && !this.mounted.state().is(ModBlocks.CHROMATIC_STONE.get());
        }

        void pose(PoseStack pose, float progress) {
            if (this.bottle != null) {
                BottleCapModel.pose(pose, this.orientation, progress, this.origin);
                return;
            }
            pose.translate(0.5, 0.5, 0.5);
            pose.mulPose(rotation(this.orientation.attachmentFace()));
            pose.translate(-0.5, -0.5, -0.5);
            if (this.squashes()) {
                float width = Mth.lerp(progress, 1, ButtonCap.PRESSED_WIDTH_SCALE);
                pose.translate(0.5, ButtonMount.FLOOR, 0.5);
                pose.scale(width, Mth.lerp(progress, 1, ButtonCap.PRESSED_HEIGHT_SCALE), width);
                pose.translate(-0.5, -ButtonMount.FLOOR, -0.5);
            } else {
                pose.translate(0, -progress * 2 / 16, 0);
            }
        }
    }

    private static Cap state(DataComponentMap data, @Nullable BigRedButtonBlockEntity button, float tick) {
        Direction face = button == null ? Direction.UP : button.getBlockState().getValue(BigRedButtonBlock.FACING);
        var mounted = button == null ? MountedButtonBlock.get(data) : ButtonWheels.previewMountedBlock(button);
        if (button != null && mounted != null) {
            mounted = mounted.withGridPower(ButtonDisplayPower.get(button).isDisplayPowered());
        }
        var material = ButtonCaps.plastic(data);
        if (material != null) {
            var bottle = BottleCapModel.get(material);
            var cap = button == null ? null : MountedBottleCap.get(button);
            Vec3 origin = cap != null && cap.installed() ? cap.modelOrigin() : bottle.origin;
            return new Cap(MountedBottleCap.orientation(face, data), null, bottle, origin, cap == null ? 0 : cap.progress(tick), null);
        }
        var variant = data.get(PlasticraftDataComponents.BUTTON_CAP.get());
        var model = mounted != null || ButtonCaps.isBare(data) ? null :
            CAPS.get(variant == null ? data.getOrDefault(DataComponents.BASE_COLOR, DyeColor.RED) : variant);
        float progress = button == null ? 0 : mounted != null && !mounted.state().is(ModBlocks.CHROMATIC_STONE.get())
            ? MountedButtonAnimation.get(button).squashProgress(tick) : button.getPressProgress(tick);
        return new Cap(new PlasticEntityOrientation(face, 0), mounted, null, Vec3.ZERO, progress, model);
    }

    @Override
    public void render(BigRedButtonBlockEntity button, float tick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        renderCap(button.components(), button, tick, pose, buffers, light, overlay, false, StickerRenderTarget.WORLD);
    }

    static void renderCap(DataComponentMap data, @Nullable BigRedButtonBlockEntity button, float tick, PoseStack pose,
                          MultiBufferSource buffers, int light, int overlay, boolean orthographic, StickerRenderTarget target) {
        var cap = state(data, button, tick);
        pose.pushPose();
        try {
            cap.pose(pose, cap.progress);
            if (cap.bottle != null) {
                cap.bottle.render(pose, buffers, light, overlay, cap.orientation.localDirection(Direction.UP),
                    orthographic, target);
            } else if (cap.mounted != null) {
                var projection = MountedBlockProjection.get(cap.mounted, button);
                var local = projection.localPose();
                cap.pose(local, cap.progress);
                Double dance = button != null && cap.mounted.state().is(ModBlocks.SMART_BLOCK_PLACER.get())
                    ? MountedButtonAnimation.get(button).danceTime(tick) : null;
                projection.render(tick, pose, buffers, light, overlay, cap.orientation.attachmentFace(), dance, orthographic, target);
            } else if (cap.model != null) {
                model(cap.model, pose, buffers, light, overlay, target);
            }
        } finally {
            pose.popPose();
        }
    }

    @Override
    public void collectPreviewModels(BigRedButtonBlockEntity button, float tick, PoseStack pose, ModelConsumer consumer) {
        var cap = state(button.components(), button, tick);
        pose.pushPose();
        try {
            cap.pose(pose, cap.progress);
            if (cap.model != null) {
                consumer.accept(cap.model, pose);
            } else if (cap.mounted != null && !cap.squashes()) {
                consumer.accept(chromaticModel(cap.mounted), pose);
            } else if (cap.mounted != null) {
                MountedBlockProjection.get(cap.mounted, button).selectionModels(pose, consumer);
            }
        } finally {
            pose.popPose();
        }
    }

    @Override
    public void collectSelectionParts(BigRedButtonBlockEntity button, float tick, List<SelectionPart> output) {
        var cap = state(button.components(), button, tick);
        var pose = new PoseStack();
        cap.pose(pose, cap.progress);
        SelectionPart part;
        if (cap.bottle != null) {
            var geometry = cap.bottle.data.geometry();
            part = PlasticSelectionGeometry.get(geometry).selection(PlasticEntityOrientation.DEFAULT);
            var origin = geometry.entityOrigin();
            pose.translate(origin.x, origin.y, origin.z);
        } else if (cap.mounted != null && cap.squashes()) {
            var projection = MountedBlockProjection.get(cap.mounted, button);
            part = projection.entityOutline();
            if (part == null) {
                projection.selectionParts(pose, output);
                return;
            }
        } else {
            part = CAP_OUTLINES.get(cap.mounted == null ? cap.model : chromaticModel(cap.mounted));
            if (part == null) {
                return;
            }
        }
        part.apply(pose);
        output.add(new SelectionPart(part.geometry(), pose.last().pose()));
    }

    @Override
    public AABB getRenderBoundingBox(BigRedButtonBlockEntity button) {
        var cap = state(button.components(), button, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        var fit = cap.mounted == null ? null : MountedBlockProjection.get(cap.mounted, button).fit();
        float extra = cap.progress < 0 || cap.progress > 1 ? cap.progress : 0;
        var previous = this.boundsCache.get(button);
        if (previous != null && previous.orientation.equals(cap.orientation) && previous.bottle == cap.bottle
            && previous.fit == fit && previous.origin.equals(cap.origin) && previous.extra == extra) {
            return previous.box;
        }
        var bounds = new AABB(button.getBlockPos());
        int samples = cap.bottle == null && fit == null ? 0 : extra == 0 ? 2 : 3;
        for (int i = 0; i < samples; i++) {
            var pose = new PoseStack();
            cap.pose(pose, i == 2 ? cap.progress : i);
            bounds = bounds.minmax(transform(cap.bottle != null ? cap.bottle.bounds : fit.bounds(), pose).move(button.getBlockPos()));
            if (cap.mounted != null && cap.mounted.state().is(ModBlocks.SMART_BLOCK_PLACER.get())) {
                fit.apply(pose);
                bounds = bounds.minmax(transform(MountedButtonAnimation.dancingBounds(cap.mounted.state()), pose)
                    .move(button.getBlockPos()));
            }
        }
        this.boundsCache.put(button, new Bounds(cap.orientation, cap.bottle, cap.origin, fit, extra, bounds));
        return bounds;
    }

    static AABB transform(AABB box, PoseStack pose) {
        var low = new Vector3f();
        var high = new Vector3f();
        pose.last().pose().transformAab((float) box.minX, (float) box.minY, (float) box.minZ,
            (float) box.maxX, (float) box.maxY, (float) box.maxZ, low, high);
        return new AABB(low.x, low.y, low.z, high.x, high.y, high.z);
    }
}
