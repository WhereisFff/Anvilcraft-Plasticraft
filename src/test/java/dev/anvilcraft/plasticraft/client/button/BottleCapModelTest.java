package dev.anvilcraft.plasticraft.client.button;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.button.MountedBottleCap;
import dev.anvilcraft.plasticraft.button.MountedButtonBlock;
import dev.anvilcraft.plasticraft.client.renderer.EntityStickerRenderer;
import dev.anvilcraft.plasticraft.client.renderer.StickerFrames;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BottleCapModelTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void iconIdentityIncludesNestedStickerComponentsOnBothMounts() {
        var stickers = PlasticraftDataComponents.ENTITY_STICKERS.get();
        var state = PlasticMaterial.UNIVERSAL.productBlock().defaultBlockState();
        var first = new ItemStackTemplate(state.getBlock().asItem(),
            DataComponentPatch.builder().set(stickers, List.of(StickerFrames.ink(0xFFFF2200))).build());
        var second = new ItemStackTemplate(state.getBlock().asItem(),
            DataComponentPatch.builder().set(stickers, List.of(StickerFrames.ink(0xFF2222FF))).build());
        assertNotEquals(MountedButtonItemModel.identity(first, null), MountedButtonItemModel.identity(second, null));
        assertNotEquals(MountedButtonItemModel.identity(null, new MountedButtonBlock(state, first)),
            MountedButtonItemModel.identity(null, new MountedButtonBlock(state, second)));
    }

    @Test
    void bothMountsSubmitStickerVerticesInWorldAndItemModels() {
        var fit = new MountedBlockProjection.Fit(new Vec3(0.5, 0, 0.5), 0.25, new AABB(0, 0, 0, 1, 1, 1));
        for (var pass : new EntityStickerRenderer.Pass[]{EntityStickerRenderer.Pass.OPAQUE_HOST, EntityStickerRenderer.Pass.GLASS_ITEM}) {
            var surface = StickerFrames.surface(pass);
            for (boolean world : new boolean[]{true, false}) {
                for (boolean bottle : new boolean[]{true, false}) {
                    var pose = new PoseStack();
                    pose.translate(0, -3, -2);
                    if (bottle) {
                        BottleCapModel.applyBottlePose(pose, PlasticEntityOrientation.DEFAULT, 0, new Vec3(0.5, 0, 0.5));
                    }
                    var orientation = PlasticEntityOrientation.fromLongAxis(Direction.UP, Direction.WEST);
                    var frame = BottleCapModel.frame(bottle ? null : fit, orientation, surface, world,
                        (local, geometry, light, overlay) -> {});
                    var submitted = StickerFrames.submit(frame, pose);
                    String label = "瓶盖=" + bottle + "，世界=" + world + "，贴纸材质=" + pass;
                    assertTrue(submitted.vertices() > 0, label);
                    if (pass == EntityStickerRenderer.Pass.GLASS_ITEM) {
                        assertTrue(submitted.deferred(), label);
                        assertEquals(world, submitted.depth(), label);
                    }
                }
            }
        }
    }

    @Test
    void bottleStickerFollowsSurfaceAndTravelOnEveryMountFace() {
        var origin = new Vec3(2, 0.25, -1);
        var surface = origin.add(0, 0.375, 0.25);
        var plane = new EntitySticker.Plane(Direction.UP.getUnitVec3(), surface.y);
        var point = plane.project(surface);
        var vertex = plane.point(point.u(), point.v());
        for (Direction facing : Direction.values()) {
            for (Direction heading : Direction.Plane.HORIZONTAL) {
                var orientation = PlasticEntityOrientation.forPlacement(facing, heading);
                for (float progress : new float[]{0, 0.5f, 1}) {
                    var pose = new PoseStack();
                    BottleCapModel.applyBottlePose(pose, orientation, progress, origin);
                    Vec3 expected = MountedBottleCap.mountPoint(facing, progress).relative(facing, 0.375)
                        .relative(orientation.longAxis(), 0.25);
                    assertPosition(expected, transform(pose, vertex));
                }
            }
        }
    }

    @Test
    void fittedProductRotatesStickerAndCentersItsActualFoot() {
        var foot = new Vec3(0.5, -1, 0.5);
        var fit = new MountedBlockProjection.Fit(foot, 0.25, new AABB(0, 0, 0, 1, 1, 1));
        var top = foot.add(0, 1, 0);
        var plane = new EntitySticker.Plane(Direction.UP.getUnitVec3(), top.y);
        var point = plane.project(top.add(0, 0, 0.5));
        var vertex = plane.point(point.u(), point.v());
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            var pose = BottleCapModel.modelPose(fit, PlasticEntityOrientation.fromLongAxis(Direction.UP, facing));
            var bottom = transform(pose, foot);
            assertEquals(0.5, bottom.x, 1e-6);
            assertEquals(0.5, bottom.z, 1e-6);
            var expected = bottom.add(0, 0.25, 0).relative(facing, 0.125);
            assertPosition(expected, transform(pose, vertex));
        }
    }

    private static Vec3 transform(PoseStack pose, Vec3 vertex) {
        return new Vec3(pose.last().pose().transformPosition(vertex.toVector3f()));
    }

    private static void assertPosition(Vec3 expected, Vec3 actual) {
        assertEquals(0, expected.distanceTo(actual), 1e-6);
    }
}
