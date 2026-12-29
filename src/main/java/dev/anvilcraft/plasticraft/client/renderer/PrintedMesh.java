package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.client.molding.scene.ModelAtlasLayout;
import dev.anvilcraft.plasticraft.molding.bake.MoldingConvexHull;
import dev.anvilcraft.plasticraft.molding.bake.MoldingQuad;
import dev.anvilcraft.plasticraft.molding.model.FaceUv;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPrint;
import it.unimi.dsi.fastutil.floats.FloatArrayList;

import java.util.List;

/** 只在制品首次绘制时解析源模型的逐面映射。薄片两面独立，弹性内芯跟随各自凸体缩小。 */
record PrintedMesh(float[] volume, float[] sheets, float[] core) {
    private static final int QUAD_SIZE = 4 * 8;

    static PrintedMesh create(MoldedPrint print, List<MoldingQuad> quads, List<MoldingConvexHull> elasticHulls, long images) {
        var atlas = ModelAtlasLayout.of(print.textures());
        var volume = new FloatArrayList();
        var sheets = new FloatArrayList();
        var core = new FloatArrayList();
        int side = 0;
        int volumeFace = 0;
        MoldingVec3 center = MoldingVec3.ZERO;
        for (var quad : quads) {
            var face = print.faces().get(side++);
            if (quad.doubleSided()) {
                write(sheets, quad, face, atlas, false, images);
                write(sheets, quad, print.faces().get(side++), atlas, true, images);
                continue;
            }
            int first = volume.size();
            write(volume, quad, face, atlas, false, images);
            // 完整打印的实体立方体均有六个物理面，即使某个面不参与绘制也占一个位置。
            if (!elasticHulls.isEmpty()) {
                if (volumeFace % 6 == 0) {
                    var hull = elasticHulls.get(volumeFace / 6);
                    center = MoldingVec3.ZERO;
                    for (var vertex : hull.vertices()) {
                        center = center.add(vertex);
                    }
                    center = center.scale(1 / (16f * hull.vertices().size()));
                }
                for (int i = first; i < volume.size(); i += 8) {
                    core.add((float) (0.75 * volume.getFloat(i) + 0.25 * center.x()));
                    core.add((float) (0.75 * volume.getFloat(i + 1) + 0.25 * center.y()));
                    core.add((float) (0.75 * volume.getFloat(i + 2) + 0.25 * center.z()));
                    core.addElements(core.size(), volume.elements(), i + 3, 5);
                }
            }
            volumeFace++;
        }
        return new PrintedMesh(volume.toFloatArray(), sheets.toFloatArray(), core.toFloatArray());
    }

    static float[] plainVertices(float[] vertices, List<MoldingQuad> quads, List<FaceUv> faces, boolean sheets) {
        int side = 0;
        int offset = 0;
        var result = new FloatArrayList();
        for (var quad : quads) {
            int count = quad.doubleSided() ? 2 : 1;
            if (quad.doubleSided() == sheets) {
                for (int i = 0; i < count; i++) {
                    if (faces.get(side + i).equals(FaceUv.PLAIN)) {
                        result.addElements(result.size(), vertices, offset, QUAD_SIZE);
                    }
                    offset += QUAD_SIZE;
                }
            }
            side += count;
        }
        return result.toFloatArray();
    }

    private static void write(FloatArrayList target, MoldingQuad quad, FaceUv face, ModelAtlasLayout atlas, boolean back, long images) {
        if (face.texture() < 0 || (images & 1L << face.texture()) == 0) {
            return;
        }
        int sign = back ? -1 : 1;
        for (int i = 0; i < 4; i++) {
            var vertex = switch (back ? 3 - i : i) {
                case 0 -> quad.first();
                case 1 -> quad.second();
                case 2 -> quad.third();
                default -> quad.fourth();
            };
            target.add((float) vertex.x() / 16);
            target.add((float) vertex.y() / 16);
            target.add((float) vertex.z() / 16);
            target.add((float) quad.normal().x() * sign);
            target.add((float) quad.normal().y() * sign);
            target.add((float) quad.normal().z() * sign);
            target.add(atlas.u(face.texture(), face.u(i)));
            target.add(atlas.v(face.texture(), face.v(i)));
        }
    }
}
