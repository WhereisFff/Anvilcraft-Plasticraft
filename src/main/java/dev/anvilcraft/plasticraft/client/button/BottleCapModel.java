package dev.anvilcraft.plasticraft.client.button;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.button.ButtonMount;
import dev.anvilcraft.plasticraft.button.MountedBottleCap;
import dev.anvilcraft.plasticraft.button.MountedButtonBlock;
import dev.anvilcraft.plasticraft.client.renderer.EntityStickerRenderer;
import dev.anvilcraft.plasticraft.client.renderer.PlasticRenderGeometry;
import dev.anvilcraft.plasticraft.client.renderer.UniversalPlasticItemRenderer;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderTransforms;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.AbstractPlasticEntityItem;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

final class BottleCapModel {
    private static final UniversalPlasticItemRenderer RENDERER = new UniversalPlasticItemRenderer();

    private BottleCapModel() {
    }

    static boolean supports(MountedButtonBlock block) {
        return block.material().item().value() instanceof AbstractPlasticEntityItem<?>;
    }

    static UniversalPlasticItemRenderer.Appearance appearance(ItemStackTemplate material) {
        var source = RENDERER.extractArgument(material.create());
        return new UniversalPlasticItemRenderer.Appearance(PlasticEntityRenderTransforms.canonicalize(source.state()), source.data(),
            source.outlet(), source.resin(), source.ink(), source.modes());
    }

    static AABB bounds(UniversalPlasticItemRenderer.Appearance appearance) {
        var body = UniversalPlasticItemRenderer.bounds(appearance);
        var stickers = UniversalPlasticItemRenderer.stickers(appearance);
        var ink = stickers == null ? null : stickers.bounds();
        return ink == null ? body : body.minmax(ink);
    }

    static MountedBlockProjection.Fit fit(MountedButtonBlock block) {
        var fit = MountedBlockProjection.Fit.fromMount(ButtonMount.forPlastic(block));
        var material = block.material();
        boolean molded = material.has(PlasticraftDataComponents.MOLDED_PLASTIC.get());
        if (!molded && !material.has(PlasticraftDataComponents.ENTITY_STICKERS.get())) {
            return fit;
        }
        var appearance = appearance(material);
        AABB rendered;
        if (molded) {
            rendered = bounds(appearance);
        } else {
            var stickers = UniversalPlasticItemRenderer.stickers(appearance);
            var ink = stickers == null ? null : stickers.bounds();
            if (ink == null) {
                return fit;
            }
            rendered = ink;
        }
        var pose = modelPose(fit, PlasticEntityOrientation.fromLegacyState(block.state()));
        var bounds = new AABB.Builder();
        bounds.include(new Vector3f((float) rendered.minX, (float) rendered.minY, (float) rendered.minZ).mulPosition(pose.last().pose()));
        bounds.include(new Vector3f((float) rendered.maxX, (float) rendered.maxY, (float) rendered.maxZ).mulPosition(pose.last().pose()));
        return new MountedBlockProjection.Fit(fit.anchor(), fit.scale(), fit.bounds().minmax(bounds.build()));
    }

    static MountedBlockProjection.Frame geometry(UniversalPlasticItemRenderer.Appearance appearance, @Nullable MountedButtonBlock block,
                                                 Direction facing, boolean world) {
        var fit = block == null ? null : MountedBlockProjection.Fit.fromMount(ButtonMount.forPlastic(block));
        var orientation = block == null ? PlasticEntityOrientation.DEFAULT : PlasticEntityOrientation.fromLegacyState(block.state());
        var up = MountedBlockView.rotation(facing).inverse().rotate(Direction.UP).getUnitVec3();
        Direction fluidUp = Direction.getApproximateNearest((float) up.dot(orientation.orthogonalAxis().getUnitVec3()),
            (float) up.dot(orientation.attachmentFace().getUnitVec3()), (float) up.dot(orientation.longAxis().getUnitVec3()));
        return frame(fit, orientation, UniversalPlasticItemRenderer.stickers(appearance), world,
            (pose, geometry, light, overlay) -> RENDERER.renderBody(appearance, pose, geometry, light, overlay, fluidUp));
    }

    @FunctionalInterface
    interface Body {
        void render(PoseStack pose, PlasticRenderGeometry geometry, int light, int overlay);
    }

    static MountedBlockProjection.Frame frame(MountedBlockProjection.@Nullable Fit fit, PlasticEntityOrientation orientation,
                                              EntityStickerRenderer.@Nullable Surface stickers, boolean world, Body body) {
        var local = modelPose(fit, orientation);
        return (pose, collector, camera, light, overlay, outline) -> {
            var geometry = world ? new PlasticRenderGeometry() : PlasticRenderGeometry.forItem(collector);
            body.render(local, geometry, light, overlay);
            if (stickers != null) {
                var depth = world ? new PlasticRenderGeometry() : null;
                stickers.render(local, geometry, depth, light, overlay);
                if (depth != null) {
                    depth.submit(pose, collector, camera);
                }
            }
            geometry.submit(pose, collector, camera);
        };
    }

    static void applyBottlePose(PoseStack pose, PlasticEntityOrientation orientation, float progress, Vec3 origin) {
        pose.translate(MountedBottleCap.mountPoint(orientation.attachmentFace(), progress));
        PlasticEntityRenderTransforms.rotate(pose, orientation);
        pose.translate(-origin.x, -origin.y, -origin.z);
    }

    static PoseStack modelPose(MountedBlockProjection.@Nullable Fit fit, PlasticEntityOrientation orientation) {
        var local = new PoseStack();
        if (fit != null) {
            fit.apply(local);
            local.translate(0.5, 0.5, 0.5);
            PlasticEntityRenderTransforms.rotate(local, orientation);
            local.translate(-0.5, -0.5, -0.5);
        }
        return local;
    }
}
