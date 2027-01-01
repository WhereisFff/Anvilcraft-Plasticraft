package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.item.MoldedPlasticDemoItemStacks;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.ChuteMode;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.type.MoldingChute;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChutePortRendererTest {
    @Test
    void wideRimKeepsAnOpenChannelAndReversesTheCentralArrowsTogether() {
        var material = PlasticMaterial.UNIVERSAL;
        Fluids.EMPTY.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        material.melt().builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        material.productBlock().asItem().builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        var stack = MoldedPlasticDemoItemStacks.product(material, MoldingProductTypes.CHUTE_ID).orElseThrow();
        var data = MoldedPlasticData.get(stack).orElseThrow();
        assertTrue(data.finish().print().isEmpty());
        var ports = data.chutePorts();
        assertEquals(2, ports.size());
        assertTrue(ports.getLast().opening().getXsize() > ports.getFirst().opening().getXsize());
        var middle = data.surfaceBounds().getCenter();
        assertTrue(data.geometry().convexShapes().stream().noneMatch(shape -> shape.contains(middle, 0)));
        var down = render(data, ChutePortRenderer.itemModes(data, List.of()));
        var up = render(data, ChutePortRenderer.itemModes(data, List.of(ChuteMode.INPUT, ChuteMode.OUTPUT)));
        assertEquals(8, down.size());
        assertEquals(down.size(), up.size());
        var rim = data.geometry().convexShapes().stream().map(shape -> shape.bounds())
            .filter(box -> box.maxY == data.surfaceBounds().maxY).findFirst().orElseThrow();
        double shaftMiddle = (data.surfaceBounds().minY + rim.minY) / 2;
        assertEquals(shaftMiddle, down.stream().mapToDouble(face -> center(face).y).average().orElseThrow(), 1e-6);
        for (int i = 0; i < down.size(); i++) {
            var face = down.get(i);
            assertTrue(direction(face).y < 0);
            assertTrue(direction(up.get(i)).y > 0);
            assertTrue(face.vertices().stream().allMatch(vertex -> vertex.position().y <= rim.minY));
            assertEquals(face.vertices().getFirst().position(), up.get(i).vertices().getFirst().position());
        }
    }

    @Test
    void tiltedAndThinWallsShowTheFlowOnAllFourSides() {
        var tube = straightTube();
        var transform = new MoldingTransform(MoldingVec3.ZERO, new MoldingVec3(0, 0, 45), MoldingVec3.ONE, new MoldingVec3(24, 24, 24));
        var tilted = tube.withElements(tube.elements().stream().map(wall -> new MoldingElement(wall.id(), wall.name(),
            wall.groupId(), wall.from(), wall.to(), transform, true, false)).toList());
        var thin = tube.withElements(List.of(
            wall(0, 0, 0, 0, 16, 10), wall(10, 0, 0, 10, 16, 10),
            wall(0, 0, 0, 10, 16, 0), wall(0, 0, 10, 10, 16, 10)
        ));
        for (var model : List.of(tilted, thin)) {
            var data = manufacture(model);
            var outlet = data.chutePorts().getFirst();
            var faces = render(data, List.of(ChuteMode.OUTPUT, ChuteMode.INPUT));
            assertEquals(8, faces.size());
            for (var face : faces) {
                assertTrue(direction(face).dot(outlet.normal()) > 0.99);
                var vertices = face.vertices();
                var a = vertices.getFirst();
                var edge = vertices.get(1).position().subtract(a.position());
                assertTrue(edge.cross(vertices.getLast().position().subtract(a.position())).dot(a.normal()) > 0);
            }
        }
    }

    @Test
    void tubeSegmentsKeepBothArrowsAtWallSeams() {
        var tube = straightTube();
        for (var cuts : List.of(List.of(21, 27, 32), IntStream.rangeClosed(17, 32).boxed().toList())) {
            var walls = new ArrayList<MoldingElement>();
            for (var part : tube.elements()) {
                int y = 16;
                for (int end : cuts) {
                    walls.add(MoldingElement.cube(part.name(), new MoldingVec3(part.from().x(), y, part.from().z()),
                        new MoldingVec3(part.to().x(), end, part.to().z())));
                    y = end;
                }
            }
            var data = manufacture(tube.withElements(walls));
            var faces = render(data, List.of(ChuteMode.OUTPUT, ChuteMode.INPUT));
            assertEquals(8, faces.size());
            assertEquals(8, faces.stream().map(ChutePortRendererTest::center).distinct().count());
        }
    }

    @Test
    void parallelPortsDoNotStackArrowsOnSharedEndWalls() {
        var walls = new ArrayList<>(List.of(
            wall(0, 0, 0, 32, 16, 2), wall(0, 0, 10, 32, 16, 12),
            wall(0, 0, 2, 2, 16, 10), wall(30, 0, 2, 32, 16, 10)
        ));
        for (int y : List.of(0, 14)) {
            walls.add(wall(12, y, 2, 20, y + 2, 10));
        }
        var data = manufacture(MoldingChute.defaultModel().withElements(walls));
        var faces = render(data, List.of(ChuteMode.INPUT, ChuteMode.OUTPUT, ChuteMode.OVERFLOW, ChuteMode.INPUT));
        assertEquals(4, data.chutePorts().size());
        assertEquals(8, faces.stream().filter(face -> Math.abs(face.vertices().getFirst().normal().z) > 0.99).count());
        assertEquals(faces.size(), faces.stream().map(ChutePortRendererTest::center).distinct().count());
    }

    @Test
    void eachBranchFollowsItsOwnMode() {
        var model = MoldingChute.defaultModel().withElements(List.of(
            wall(0, 0, 0, 24, 8, 1), wall(0, 0, 7, 24, 8, 8), wall(0, 0, 1, 24, 1, 7),
            wall(0, 7, 1, 9, 8, 7), wall(15, 7, 1, 24, 8, 7),
            wall(8, 8, 0, 16, 14, 1), wall(8, 8, 7, 16, 14, 8),
            wall(8, 8, 1, 9, 14, 7), wall(15, 8, 1, 16, 14, 7)
        ));
        var data = manufacture(model);
        var modes = List.of(ChuteMode.INPUT, ChuteMode.OUTPUT, ChuteMode.OVERFLOW);
        var faces = render(data, modes);
        assertEquals(3, data.chutePorts().size());
        assertEquals(3, faces.stream().map(face -> face.vertices().getLast().v()).distinct().count());
        var first = faces.getFirst().vertices();
        double size = first.getFirst().position().distanceTo(first.get(1).position());
        for (var face : faces) {
            var a = face.vertices().getFirst().position();
            assertEquals(size, a.distanceTo(face.vertices().get(1).position()), 1e-6);
            assertEquals(size, a.distanceTo(face.vertices().getLast().position()), 1e-6);
        }
        for (int i = 0; i < modes.size(); i++) {
            var port = data.chutePorts().get(i);
            var flow = port.normal().scale(modes.get(i) == ChuteMode.INPUT ? -1 : 1);
            var branch = faces.stream().filter(face -> {
                var offset = center(face).subtract(data.surfaceBounds().getCenter());
                return offset.dot(port.normal()) > 0 && Math.abs(face.vertices().getFirst().normal().z) > 0.99
                    && Math.abs(direction(face).dot(port.normal())) > 0.99;
            }).toList();
            assertEquals(2, branch.size(), port.face().toString());
            for (var face : branch) {
                assertTrue(direction(face).dot(flow) > 0.99);
                assertTrue(center(face).subtract(port.center()).dot(port.normal()) < 0);
            }
        }
    }

    private static Vec3 center(StickerLayers.Polygon face) {
        return face.vertices().getFirst().position().lerp(face.vertices().get(2).position(), 0.5);
    }

    private static Vec3 direction(StickerLayers.Polygon face) {
        var a = face.vertices().getFirst();
        var d = face.vertices().getLast();
        return a.position().subtract(d.position()).scale(d.v() - a.v()).normalize();
    }

    private static List<StickerLayers.Polygon> render(MoldedPlasticData data, List<ChuteMode> modes) {
        var batch = new PlasticRenderGeometry.Batch(RenderTypes.entitySolid(TextureAtlas.LOCATION_BLOCKS), 0);
        ChutePortRenderer.render(data, modes, new PoseStack(), type -> batch, 0);
        var faces = new ArrayList<StickerLayers.Polygon>();
        batch.collectPolygons(faces, null, batch.type);
        return faces;
    }

    private static MoldedPlasticData manufacture(EditableMoldingModel model) {
        Fluids.EMPTY.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        var melt = PlasticMaterial.UNIVERSAL.melt();
        melt.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        var baked = MoldingModelBaker.bake(model);
        int amount = baked.analysis().minimumMeltMillibuckets();
        return MoldedPlasticData.manufacture(model, baked, new FluidStack(melt, amount), amount);
    }

    private static EditableMoldingModel straightTube() {
        return MoldingChute.defaultModel().withElements(List.of(
            wall(18, 16, 18, 30, 32, 20), wall(18, 16, 28, 30, 32, 30),
            wall(18, 16, 20, 20, 32, 28), wall(28, 16, 20, 30, 32, 28)
        ));
    }

    private static MoldingElement wall(int x, int y, int z, int endX, int endY, int endZ) {
        return MoldingElement.cube("管壁", new MoldingVec3(x, y, z), new MoldingVec3(endX, endY, endZ));
    }
}
