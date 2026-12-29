package dev.anvilcraft.plasticraft.client.button;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.button.ButtonMaterial;
import dev.anvilcraft.plasticraft.button.MountedBottleCap;
import dev.anvilcraft.plasticraft.button.MountedButtonBlock;
import dev.anvilcraft.plasticraft.client.renderer.EntityStickerRenderer;
import dev.anvilcraft.plasticraft.client.renderer.StickerFrames;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.MoldedPlasticDemoItemStacks;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BottleCapModelTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void copiedCapsReuseTheModelAndDyedCapsKeepTheirOwnAppearance() {
        var red = MoldedPlasticDemoItemStacks.product(PlasticMaterial.UNIVERSAL, MoldingProductTypes.BOTTLE_CAP_ID, DyeColor.RED).orElseThrow();
        var blue = MoldedPlasticDemoItemStacks.product(PlasticMaterial.UNIVERSAL, MoldingProductTypes.BOTTLE_CAP_ID, DyeColor.BLUE).orElseThrow();
        var material = new ButtonMaterial(red);
        var copy = new ButtonMaterial(red.copy());
        var model = BottleCapModel.get(material);
        assertSame(model, BottleCapModel.get(copy));
        assertNotSame(model, BottleCapModel.get(new ButtonMaterial(blue)));
    }

    @Test
    void bothMountsDistinguishTheNestedStickerColors() {
        var state = PlasticMaterial.UNIVERSAL.productBlock().defaultBlockState();
        var stack = state.getBlock().asItem().getDefaultInstance();
        var stickers = PlasticraftDataComponents.ENTITY_STICKERS.get();
        stack.set(stickers, List.of(StickerFrames.ink(0xFFFF2200)));
        var red = new ButtonMaterial(stack);
        stack.set(stickers, List.of(StickerFrames.ink(0xFF2222FF)));
        var blue = new ButtonMaterial(stack);
        assertNotEquals(red, blue);
        assertNotEquals(new MountedButtonBlock(state, red), new MountedButtonBlock(state, blue));
    }

    @Test
    void bothMountPosesSubmitStickerVerticesForOpaqueAndClearMaterials() {
        var fit = new MountedBlockProjection.Fit(new Vec3(0.5, 0, 0.5), 0.25, new AABB(0, 0, 0, 1, 1, 1));
        for (var material : List.of(PlasticMaterial.UNIVERSAL, PlasticMaterial.CLEAR)) {
            var stack = material.productBlock().asItem().getDefaultInstance();
            stack.set(PlasticraftDataComponents.ENTITY_STICKERS.get(), List.of(StickerFrames.ink(0xFFFF3300)));
            var mounted = Objects.requireNonNull(MountedStickers.from(stack, null, material.isTransparent()));
            var pass = mounted.transparent() ? EntityStickerRenderer.Pass.GLASS_ITEM : EntityStickerRenderer.Pass.OPAQUE_HOST;
            var surface = StickerFrames.surface(pass, mounted.sheets());
            for (boolean bottle : new boolean[]{true, false}) {
                var pose = new PoseStack();
                pose.translate(0, -3, -2);
                if (bottle) {
                    BottleCapModel.pose(pose, PlasticEntityOrientation.DEFAULT, 0, new Vec3(0.5, 0, 0.5));
                } else {
                    fit.apply(pose, PlasticEntityOrientation.fromLongAxis(Direction.UP, Direction.WEST));
                }
                for (boolean world : new boolean[]{true, false}) {
                    var submitted = StickerFrames.submit(surface, pose, world);
                    String label = "瓶盖=" + bottle + "，世界=" + world + "，材质=" + material;
                    assertTrue(submitted.shellVertices() > 0, label);
                    assertEquals(world && material.isTransparent(), submitted.depthVertices() > 0, label);
                }
            }
        }
    }

    @Test
    void bottleSurfaceFollowsTravelOnEveryMountFace() {
        var origin = new Vec3(2, 0.25, -1);
        var surface = origin.add(0, 0.375, 0.25);
        var plane = new EntitySticker.Plane(Vec3.atLowerCornerOf(Direction.UP.getNormal()), surface.y);
        var point = plane.project(surface);
        var vertex = plane.point(point.u(), point.v());
        for (Direction facing : Direction.values()) {
            for (Direction heading : Direction.Plane.HORIZONTAL) {
                var orientation = PlasticEntityOrientation.forPlacement(facing, heading);
                for (float progress : new float[]{0, 0.5f, 1}) {
                    var pose = new PoseStack();
                    BottleCapModel.pose(pose, orientation, progress, origin);
                    Vec3 expected = MountedBottleCap.mountPoint(facing, progress).relative(facing, 0.375)
                        .relative(orientation.longAxis(), 0.25);
                    assertPosition(expected, transform(pose, vertex));
                }
            }
        }
    }

    @Test
    void fittedProductRotatesAroundItsActualFoot() {
        var foot = new Vec3(0.5, -1, 0.5);
        var fit = new MountedBlockProjection.Fit(foot, 0.25, new AABB(0, 0, 0, 1, 1, 1));
        var top = foot.add(0, 1, 0);
        var plane = new EntitySticker.Plane(Vec3.atLowerCornerOf(Direction.UP.getNormal()), top.y);
        var point = plane.project(top.add(0, 0, 0.5));
        var vertex = plane.point(point.u(), point.v());
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            var pose = new PoseStack();
            fit.apply(pose, PlasticEntityOrientation.fromLongAxis(Direction.UP, facing));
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
