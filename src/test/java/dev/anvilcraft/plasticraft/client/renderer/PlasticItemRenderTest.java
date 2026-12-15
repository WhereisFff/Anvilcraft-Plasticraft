package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlasticItemRenderTest {
    @Test
    void guiFacesFollowDisplayRotationAndKeepCoplanarOrder() {
        var batch = new PlasticRenderGeometry.Batch(RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS), 0);
        // 正交旋转后 X 轴决定远近。两张中间面重合，用不同纹理坐标区分先后。
        for (int x : new int[]{0, -1, 1, 0}) {
            float u = batch.vertexCount();
            batch.addVertex(x, 0, 0).setUv(u, 0);
            batch.addVertex(x, 1, 0).setUv(u, 1);
            batch.addVertex(x, 1, 1).setUv(u + 1, 1);
            batch.addVertex(x, 0, 1).setUv(u + 1, 0);
        }

        var view = new Matrix4f().rotateY((float) Math.PI / 2);
        assertEquals(List.of(8f, 0f, 12f, 4f), textureOrder(batch, view));
        assertEquals(List.of(4f, 0f, 12f, 8f), textureOrder(batch, view.invert()));
        assertEquals(List.of(0f, 4f, 8f, 12f), textureOrder(batch, new Matrix4f()));
    }

    @Test
    void clippedSlopeBlendsBehindTheNearFace() {
        var glass = RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS);
        var input = new PlasticRenderGeometry.Batch(glass, 0);
        // 贴纸位于 z=0。完整斜面的中心更近，裁切后留在贴纸后方的部分更远。
        for (boolean slope : new boolean[]{false, true}) {
            float left = slope ? -2 : -0.5f;
            float right = slope ? 10 : -0.5f;
            float u = slope ? 1 : 0;
            input.addVertex(0, 0, left).setUv(u, 0);
            input.addVertex(1, 0, right).setUv(u, 0);
            input.addVertex(1, 1, right).setUv(u, 1);
            input.addVertex(0, 1, left).setUv(u, 1);
        }
        var faces = new ArrayList<StickerLayers.Polygon>();
        input.collectPolygons(faces, null, glass);
        var behind = new ArrayList<StickerLayers.Polygon>();
        for (var face : faces) {
            face.split(new Vec3(0, 0, 1), 0, behind, new ArrayList<>(), new ArrayList<>());
        }
        var clipped = new PlasticRenderGeometry.Batch(glass, 0);
        for (var face : behind) {
            face.emit(new PoseStack().last(), clipped, new Vector3f(), new Vector3f());
        }
        assertEquals(List.of(0f, 1f), textureOrder(input, new Matrix4f()));
        assertEquals(List.of(1f, 0f), textureOrder(clipped, new Matrix4f()));
    }

    private static List<Float> textureOrder(PlasticRenderGeometry.Batch mesh, Matrix4f transform) {
        var pose = new PoseStack();
        pose.mulPose(transform);
        var output = new PlasticRenderGeometry.Batch(mesh.type, 0);
        mesh.emitSorted(pose.last(), output);
        var faces = new ArrayList<StickerLayers.Polygon>();
        output.collectPolygons(faces, null, mesh.type);
        return faces.stream().map(face -> face.vertices().getFirst().u()).toList();
    }
}
