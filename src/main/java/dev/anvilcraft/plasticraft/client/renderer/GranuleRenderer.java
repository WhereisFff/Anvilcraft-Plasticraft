package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mojang.serialization.MapCodec;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** 按青金石半成品顶面的五粒布局制作手持模型，切边宽度、厚度和透光率随材料变化。 */
public final class GranuleRenderer implements SpecialModelRenderer<GranuleRenderer.Bead> {
    private static final float UNIT = 1f / 32;

    public enum Unbaked implements SpecialModelRenderer.Unbaked<Bead> {
        INSTANCE;

        public static final MapCodec<Unbaked> CODEC = MapCodec.unit(INSTANCE);

        @Override
        public SpecialModelRenderer<Bead> bake(BakingContext context) {
            return new GranuleRenderer();
        }

        @Override
        public MapCodec<Unbaked> type() {
            return CODEC;
        }
    }

    public record Bead(Cut cut, int color) {
    }

    @Override
    public @Nullable Bead extractArgument(ItemStack stack) {
        var material = PlasticMaterial.fromGranule(stack).orElse(null);
        if (material == null) {
            return null;
        }
        var cut = switch (material) {
            case UNIVERSAL -> Cut.UNIVERSAL;
            case CLEAR -> Cut.CLEAR;
            case ELASTIC -> Cut.ELASTIC;
            case ENGINEERING -> Cut.ENGINEERING;
            case HEAT_RESISTANT -> Cut.HEAT_RESISTANT;
        };
        return new Bead(cut, PlasticPaletteTintManager.INSTANCE.tint(material, PlasticMeltColor.get(stack)));
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        output.accept(new Vector3f(0.5f - 5 * UNIT, 0.5f, 0.5f - 5 * UNIT));
        output.accept(new Vector3f(0.5f + 5 * UNIT, 0.5f + 2.5f * UNIT, 0.5f + 5 * UNIT));
    }

    @Override
    public void submit(@Nullable Bead bead, PoseStack pose, SubmitNodeCollector collector, int light, int overlay,
                       boolean foil, int outlineColor) {
        if (bead == null) {
            return;
        }
        Cut cut = bead.cut;
        var type = cut.alpha < 255 ? ClearPlasticRenderTypes.item(cut.texture) : RenderTypes.entitySolid(cut.texture);
        var roll = GranuleRoll.HAND.orElse(GranuleRoll.Frame.STILL);
        collector.submitCustomGeometry(pose, type,
            (transform, vertices) -> cut.render(transform, vertices, bead.color, light, overlay, roll));
    }

    enum Cut {
        UNIVERSAL(PlasticMaterial.UNIVERSAL, 1f, 0.12f, 255),
        CLEAR(PlasticMaterial.CLEAR, 1.12f, 0.28f, 155),
        ELASTIC(PlasticMaterial.ELASTIC, 0.84f, 0.23f, 215),
        ENGINEERING(PlasticMaterial.ENGINEERING, 1.08f, 0.07f, 255),
        HEAT_RESISTANT(PlasticMaterial.HEAT_RESISTANT, 1.2f, 0.32f, 255);

        private final Identifier texture;
        private final int alpha;
        private final Grain[] grains;

        Cut(PlasticMaterial material, float thickness, float bevel, int alpha) {
            this.texture = AnvilcraftPlasticraft.of("textures/entity/" + material.key() + "_bead.png");
            this.alpha = alpha;
            this.grains = new Grain[]{
                grain(-1.96f, -1.25f, 2.72f, 2.22f, 1.42f * thickness, bevel),
                grain(1.73f, -1.14f, 3.02f, 2.68f, 1.1f * thickness, bevel),
                grain(-0.25f, 1.6f, 2.62f, 2.18f, 1.62f * thickness, bevel),
                grain(-2.87f, 1.34f, 1.58f, 1.42f, 0.83f * thickness, bevel),
                grain(2.6f, 1.78f, 1.66f, 1.44f, 0.91f * thickness, bevel)
            };
        }

        void render(PoseStack.Pose pose, VertexConsumer output, int tint, int light, int overlay, GranuleRoll.Frame roll) {
            var palm = pose.copy();
            palm.translate(0.5f, 0.5f, 0.5f);
            palm.rotate(Axis.YP.rotation(roll.angle()));
            var local = palm.copy();
            var normal = new Vector3f();
            for (Grain grain : this.grains) {
                local.set(palm);
                grain.place(local, roll);
                for (Face face : grain.faces) {
                    local.transformNormal(face.normal, normal);
                    int color = this.reflection(tint, normal, face.band);
                    face.emit(local, output, normal, color, light, overlay);
                }
            }
        }

        // 大面保留染料原色，掠过光源的倒角呈现窄高光。
        private int reflection(int tint, Vector3f normal, Band band) {
            float diffuse = Math.max(0, normal.dot(-0.6f, 0.68f, 0.42f));
            float shine = 0.06f * diffuse * diffuse;
            if (band == Band.BEVEL) {
                float key = Math.max(0, normal.dot(-0.37f, 0.14f, 0.918f));
                float fill = Math.max(0, normal.dot(0.77f, 0.53f, 0.35f));
                shine = (float) (0.08 + 0.36 * Math.pow(key, 14) + 0.24 * Math.pow(fill, 14));
            }
            int base = ARGB.scaleRGB(tint, 0.86f + 0.14f * diffuse);
            return ARGB.color(this.alpha + Math.round((255 - this.alpha) * shine), ARGB.srgbLerp(shine, base, -1));
        }
    }

    // 各面只取灰度条中相应色阶的中心，避免同一块像素图案被压缩到不同大小的切面上。
    private enum Band {
        TOP, BEVEL, SIDE, BASE;

        private final float u = (this.ordinal() + 0.5f) / 4;
    }

    private static Grain grain(float x, float z, float width, float depth, float height, float bevel) {
        var top = ring(width, depth, height, 1 - bevel);
        var shoulder = ring(width, depth, height * (1 - bevel), 1);
        var waist = ring(width, depth, height * bevel, 1);
        var bottom = ring(width, depth, 0, 1 - bevel);
        var faces = new ArrayList<Face>();
        faces.add(new Face(top[0], top[1], top[2], top[3], Band.TOP));
        faces.add(new Face(bottom[3], bottom[2], bottom[1], bottom[0], Band.BASE));
        for (int i = 0; i < 4; i++) {
            int next = (i + 1) % 4;
            faces.add(new Face(top[i], shoulder[i], shoulder[next], top[next], Band.BEVEL));
            faces.add(new Face(shoulder[i], waist[i], waist[next], shoulder[next], Band.SIDE));
            faces.add(new Face(waist[i], bottom[i], bottom[next], waist[next], Band.BASE));
        }
        return new Grain(x * UNIT, z * UNIT, depth * (1 - bevel) * UNIT / 2, (float) Math.atan2(x, z), List.copyOf(faces));
    }

    private static Vector3fc[] ring(float width, float depth, float height, float scale) {
        float x = width * scale * UNIT / 2;
        float z = depth * scale * UNIT / 2;
        float y = height * UNIT;
        return new Vector3fc[]{new Vector3f(-x, y, -z), new Vector3f(-x, y, z), new Vector3f(x, y, z), new Vector3f(x, y, -z)};
    }

    private record Grain(float x, float z, float baseDepth, float phase, List<Face> faces) {
        void place(PoseStack.Pose pose, GranuleRoll.Frame roll) {
            float sway = roll.amount() * (float) Math.sin(roll.angle() + this.phase);
            float tilt = 0.16f * roll.amount() * (float) Math.cos(roll.angle() + this.phase);
            // 绕底棱翘起，使每粒的最低点始终接触掌面。
            pose.translate(this.x + 0.1f * UNIT * sway, this.baseDepth * Math.abs((float) Math.sin(tilt)), this.z);
            pose.rotate(Axis.YP.rotation(0.08f * (float) Math.sin(this.phase) + 0.12f * sway));
            pose.rotate(Axis.XP.rotation(tilt));
        }
    }

    private record Face(Vector3fc a, Vector3fc b, Vector3fc c, Vector3fc d, Band band, Vector3fc normal) {
        Face(Vector3fc a, Vector3fc b, Vector3fc c, Vector3fc d, Band band) {
            this(a, b, c, d, band, new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a)).normalize());
        }

        void emit(PoseStack.Pose pose, VertexConsumer out, Vector3fc direction, int color, int light, int overlay) {
            this.vertex(pose, out, direction, color, light, overlay, this.a);
            this.vertex(pose, out, direction, color, light, overlay, this.b);
            this.vertex(pose, out, direction, color, light, overlay, this.c);
            this.vertex(pose, out, direction, color, light, overlay, this.d);
        }

        private void vertex(PoseStack.Pose pose, VertexConsumer out, Vector3fc normal, int color, int light, int overlay, Vector3fc point) {
            out.addVertex(pose, point).setColor(color).setUv(this.band.u, 0.5f).setOverlay(overlay).setLight(light)
                .setNormal(normal.x(), normal.y(), normal.z());
        }
    }
}
