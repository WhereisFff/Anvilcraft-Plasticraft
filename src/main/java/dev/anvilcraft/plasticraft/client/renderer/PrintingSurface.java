package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.client.molding.scene.ModelAtlasLayout;
import dev.anvilcraft.plasticraft.item.DyeableMaterial;
import dev.anvilcraft.plasticraft.molding.bake.BakedMoldingModel;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.machine.MeltLayers;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrintedGeometry;
import dev.anvilcraft.plasticraft.molding.machine.PrintingPalette;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.FaceUv;
import dev.anvilcraft.plasticraft.molding.model.MoldingTextures;
import dev.anvilcraft.plasticraft.molding.product.MoldedFinish;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import net.minecraft.world.item.DyeColor;

import java.util.ArrayList;
import java.util.List;

/** 施工中的外表面只在进度变化时重建。色层高度与出件共用，动画换帧不影响几何。 */
public final class PrintingSurface {
    private final MeltLayers layers;
    private final MoldingTextures textures;
    private final ModelAtlasLayout atlas;
    private final PrintingPalette palette;
    private final List<MoldedFinish.Band> bands;
    private int progress = -1;
    private List<Part> parts = List.of();

    public PrintingSurface(EditableMoldingModel model, BakedMoldingModel baked, MeltLayers layers, boolean creative) {
        this.layers = layers;
        var geometry = MoldingModelBaker.createManufacturedGeometry(model, 1);
        var recipe = creative ? PrintingPalette.FULL : PrintingPalette.fromBatch(layers);
        boolean printed = recipe != PrintingPalette.MELT && !geometry.printFaces().isEmpty();
        this.textures = printed ? model.textures() : MoldingTextures.EMPTY;
        this.atlas = ModelAtlasLayout.of(this.textures);
        this.palette = printed ? recipe : PrintingPalette.FULL;
        this.bands = printed ? List.of() : MoldedFinish.layered(layers, baked, geometry, baked.analysis().volume()).bands();
    }

    public MeltLayers layers() {
        return this.layers;
    }

    public MoldingAtlas texture() {
        return MoldingAtlas.get(this.textures, this.palette, false);
    }

    public List<Part> parts(int completed, MoldingPrintedGeometry geometry, long translucentImages) {
        if (this.progress == completed) {
            return this.parts;
        }
        var opaque = new FloatArrayList();
        var translucent = new FloatArrayList();
        var plain = new FloatArrayList();
        for (var triangle : geometry.surfaceTriangles()) {
            this.addTriangle(opaque, translucent, plain, translucentImages, triangle, false);
            if (triangle.doubleSided()) {
                this.addTriangle(opaque, translucent, plain, translucentImages, triangle, true);
            }
        }
        for (var triangle : geometry.capTriangles()) {
            this.addTriangle(opaque, translucent, plain, translucentImages, triangle, false);
        }
        List<Part> next = new ArrayList<>();
        if (!opaque.isEmpty()) {
            next.add(new Part(opaque.toFloatArray(), 0xFFFFFF, false));
        }
        if (!plain.isEmpty()) {
            if (this.bands.isEmpty()) {
                var dye = this.layers.isEmpty() ? DyeColor.WHITE : this.layers.color(0);
                next.add(new Part(plain.toFloatArray(), DyeableMaterial.tint(dye), false));
            } else {
                float[] vertices = plain.toFloatArray();
                float bottom = Float.NEGATIVE_INFINITY;
                for (var band : this.bands) {
                    float top = band == this.bands.getLast() ? Float.POSITIVE_INFINITY : band.top();
                    float[] cut = MeltMesh.slice(vertices, bottom, top);
                    if (cut.length > 0) {
                        next.add(new Part(cut, DyeableMaterial.tint(band.color()), false));
                    }
                    bottom = top;
                }
            }
        }
        if (!translucent.isEmpty()) {
            next.add(new Part(translucent.toFloatArray(), 0xFFFFFF, true));
        }
        this.parts = List.copyOf(next);
        this.progress = completed;
        return this.parts;
    }

    private void addTriangle(
        FloatArrayList opaque, FloatArrayList translucent, FloatArrayList plain, long translucentImages,
        MoldingPrintedGeometry.PrintedTriangle triangle, boolean back
    ) {
        var projection = triangle.projection();
        FaceUv face = projection == null || this.textures.isEmpty() ? FaceUv.PLAIN : back ? projection.back() : projection.front();
        if (face.equals(FaceUv.HIDDEN)) {
            return;
        }
        var output = face.texture() < 0 ? plain : (translucentImages & 1L << face.texture()) == 0 ? opaque : translucent;
        int sign = back ? -1 : 1;
        for (int corner = 0; corner < 4; corner++) {
            var vertex = switch (corner) {
                case 0 -> back ? triangle.third() : triangle.first();
                case 1 -> triangle.second();
                default -> back ? triangle.first() : triangle.third();
            };
            float x = projection == null ? 0 : projection.x(vertex);
            float y = projection == null ? 0 : projection.y(vertex);
            output.add((float) vertex.x());
            output.add((float) vertex.y());
            output.add((float) vertex.z());
            output.add((float) triangle.normal().x() * sign);
            output.add((float) triangle.normal().y() * sign);
            output.add((float) triangle.normal().z() * sign);
            output.add(this.atlas.u(face.texture(), face.u(x, y)));
            output.add(this.atlas.v(face.texture(), face.v(x, y)));
        }
    }

    /** 每四个顶点组成一个待绘制面，顶点包含坐标、法线和图集 UV。 */
    public record Part(float[] vertices, int tint, boolean translucent) {
    }
}
