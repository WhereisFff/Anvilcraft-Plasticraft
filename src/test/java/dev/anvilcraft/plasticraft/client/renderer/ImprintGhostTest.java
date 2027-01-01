package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Point;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPlacement;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTileSamples;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.nio.ByteOrder;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImprintGhostTest {
    @Test
    void pinnedMeshMatchesTheRotatedPrintOnEveryFace() {
        var print = new ImprintPlacement.Print(new ImprintPattern(3, 2, new int[]{-1, 0, 0, 0, 0, -2}), 37);
        var pos = new BlockPos(52, 2, -47);
        var camera = Vec3.atCenterOf(pos);
        for (var face : Direction.values()) {
            var frame = new ImprintPlacement.Frame(pos, face, 12, 4.75, 0.5);
            var mesh = ImprintGhost.Blocks.build(null, frame, print, ImprintPlacement.Preview.COMPLETE);
            var origin = ImprintTile.point(face, frame.x(), frame.y(), frame.depth());
            var actual = new Vec3(mesh.at(camera).transform().transformPosition(origin.toVector3f()));
            var first = print.ink().getFirst().vertices().getFirst();
            var expected = ImprintTile.point(face, frame.x() + first.u(), frame.y() + first.v(), frame.depth())
                .add(Vec3.atLowerCornerOf(pos)).subtract(camera);
            assertEquals(0, actual.distanceTo(expected), 1e-6);
        }
    }

    @Test
    void blockPreviewLeavesTheGapAcrossTheCellBoundary() {
        var frame = new ImprintPlacement.Frame(BlockPos.ZERO, Direction.UP, 15, 0, 1);
        var pattern = new ImprintPattern(3, 1, new int[]{-1, 0, 0x80448822});
        var first = ImprintTileSamples.tile(frame.pos(), frame.face(), false, PlasticMaterial.UNIVERSAL,
            List.of(new ImprintTile.Area(15, 0, 16, 1, pattern.argb(0, 0))));
        var second = ImprintTileSamples.tile(frame.pos().east(), frame.face(), false, PlasticMaterial.UNIVERSAL,
            List.of(new ImprintTile.Area(1, 0, 2, 1, pattern.argb(2, 0))));
        try (var memory = new ByteBufferBuilder(4096)) {
            var vertices = new BufferBuilder(memory, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_COLOR);
            var preview = new ImprintPlacement.Preview(true, Map.of(first.pos(), first.areas(), second.pos(), second.areas()));
            ImprintGhost.blocks(new PoseStack().last(), vertices, frame, new ImprintPlacement.Print(pattern, 0), preview);
            try (var mesh = vertices.buildOrThrow()) {
                var data = mesh.vertexBuffer().order(ByteOrder.nativeOrder());
                int stride = DefaultVertexFormat.POSITION_COLOR.getVertexSize();
                assertEquals(8, mesh.drawState().vertexCount());
                for (int i = 0; i < 8; i++) {
                    float x = data.getFloat(i * stride);
                    assertTrue(x <= 1 || x >= 17f / 16);
                    int alpha = Byte.toUnsignedInt(data.get(i * stride + 3 * Float.BYTES + 3));
                    assertTrue(alpha > 0 && alpha < pattern.argb(x <= 1 ? 0 : 2, 0) >>> 24);
                }
            }
        }
    }

    @Test
    void tiltedPixelsShareOneOuterRimAndKeepTheirAreaInThePreview() {
        var frame = new ImprintPlacement.Frame(BlockPos.ZERO, Direction.UP, 7, 7.5, 1);
        var print = new ImprintPlacement.Print(new ImprintPattern(2, 1, new int[]{-1, -2}), 1);
        var edges = ImprintRim.boundaries(print.ink(), List.of(), null);
        assertEquals(6, edges.size());
        assertTrue(edges.stream().allMatch(ImprintRim.Edge::slanted));
        try (var memory = new ByteBufferBuilder(4096)) {
            var vertices = new BufferBuilder(memory, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_COLOR);
            var preview = ImprintPlacement.Preview.INVALID;
            var pose = new PoseStack();
            pose.mulPose(ImprintGhost.Blocks.build(null, frame, print, preview).at(Vec3.ZERO).transform());
            ImprintGhost.blocks(pose.last(), vertices, frame, print, preview);
            try (var mesh = vertices.buildOrThrow()) {
                var data = mesh.vertexBuffer().order(ByteOrder.nativeOrder());
                int stride = DefaultVertexFormat.POSITION_COLOR.getVertexSize();
                float x = data.getFloat(3 * stride) - data.getFloat(0);
                float z = data.getFloat(3 * stride + 8) - data.getFloat(8);
                assertEquals(1, Math.toDegrees(Math.atan2(z, x)), 0.0001);
                assertEquals(1d / 16, Math.hypot(x, z), 1e-7);
            }
        }
    }

    @Test
    void entityPreviewKeepsTheClippedTriangleFacingOutward() {
        var plane = new EntitySticker.Plane(new Vec3(0, 0, 1), 0);
        var patch = new EntitySticker.Patch(-1, List.of(new Point(0, 0), new Point(1, 0), new Point(0, 1)));
        var pattern = new ImprintPattern(1, 1, new int[]{-1});
        try (var memory = new ByteBufferBuilder(4096)) {
            var vertices = new BufferBuilder(memory, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_COLOR);
            ImprintGhost.entity(new PoseStack().last(), vertices, plane, new Point(0, 0),
                new ImprintPlacement.Print(pattern, 0), List.of(patch));
            try (var mesh = vertices.buildOrThrow()) {
                var data = mesh.vertexBuffer().order(ByteOrder.nativeOrder());
                int stride = DefaultVertexFormat.POSITION_COLOR.getVertexSize();
                double area = 0;
                for (int i = 0; i < mesh.drawState().vertexCount(); i++) {
                    int a = i * stride;
                    int b = (i + 1) % 4 * stride;
                    area += data.getFloat(a) * data.getFloat(b + Float.BYTES) - data.getFloat(b) * data.getFloat(a + Float.BYTES);
                }
                assertEquals(0.5d, area / 2);
            }
        }
    }
}
