package dev.anvilcraft.plasticraft.client.button;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.button.ButtonMaterial;
import dev.anvilcraft.plasticraft.button.MountedBottleCap;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.item.MoldedPlasticDemoItemStacks;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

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
    void bottleSurfaceFollowsTravelOnEveryMountFace() {
        var origin = new Vec3(2, 0.25, -1);
        var vertex = origin.add(0, 0.375, 0);
        for (Direction facing : Direction.values()) {
            for (float progress : new float[]{0, 0.5f, 1}) {
                var pose = new PoseStack();
                BottleCapModel.pose(pose, facing, progress, origin);
                Vec3 expected = MountedBottleCap.mountPoint(facing, progress).relative(facing, 0.375);
                assertPosition(expected, transform(pose, vertex));
            }
        }
    }

    @Test
    void fittedProductRotatesAroundItsActualFoot() {
        var foot = new Vec3(0.5, -1, 0.5);
        var fit = new MountedBlockProjection.Fit(foot, 0.25, new AABB(0, 0, 0, 1, 1, 1));
        var top = foot.add(0, 1, 0);
        var vertex = top.add(0, 0, 0.5);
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
