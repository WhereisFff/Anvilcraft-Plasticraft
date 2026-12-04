package dev.anvilcraft.plasticraft.molding.imprint;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/** 以未旋转模型的平面坐标保存裁片，同一张贴纸在物品和实体上共用一份数据。 */
public record EntitySticker(UUID sheetId, PlasticMaterial material, DyeColor color, Plane plane, List<Patch> patches) {
    public static final Codec<EntitySticker> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        UUIDUtil.CODEC.fieldOf("sheet").forGetter(EntitySticker::sheetId),
        ImprintTile.MATERIAL.fieldOf("material").forGetter(EntitySticker::material),
        DyeColor.CODEC.fieldOf("color").forGetter(EntitySticker::color),
        Plane.CODEC.fieldOf("plane").forGetter(EntitySticker::plane),
        Patch.CODEC.listOf().fieldOf("patches").forGetter(EntitySticker::patches)
    ).apply(instance, EntitySticker::new));

    public static final StreamCodec<ByteBuf, List<EntitySticker>> STREAM_CODEC = StreamCodec.composite(
        UUIDUtil.STREAM_CODEC, EntitySticker::sheetId,
        ByteBufCodecs.STRING_UTF8.map(key -> PlasticMaterial.fromKey(key).orElseThrow(), PlasticMaterial::key), EntitySticker::material,
        DyeColor.STREAM_CODEC, EntitySticker::color,
        Plane.STREAM_CODEC, EntitySticker::plane,
        Patch.STREAM_CODEC.apply(ByteBufCodecs.list()), EntitySticker::patches,
        EntitySticker::new
    ).apply(ByteBufCodecs.list()).map(List::copyOf, List::copyOf);

    public EntitySticker {
        patches = List.copyOf(patches);
    }

    public record Point(double u, double v) {
        private static final Codec<Point> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("u").forGetter(Point::u), Codec.DOUBLE.fieldOf("v").forGetter(Point::v)
        ).apply(instance, Point::new));
        private static final StreamCodec<ByteBuf, Point> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, Point::u, ByteBufCodecs.DOUBLE, Point::v, Point::new
        );
    }

    public record Patch(int color, List<Point> vertices) {
        private static final Codec<Patch> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("argb").forGetter(Patch::color), Point.CODEC.listOf(3, 4).fieldOf("vertices").forGetter(Patch::vertices)
        ).apply(instance, Patch::new));
        private static final StreamCodec<ByteBuf, Patch> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, Patch::color, Point.STREAM_CODEC.apply(ByteBufCodecs.list(4)), Patch::vertices, Patch::new
        );

        public Patch {
            if (vertices.size() < 3 || vertices.size() > 4) {
                throw new IllegalArgumentException("Invalid sticker polygon");
            }
            vertices = List.copyOf(vertices);
        }
    }

    public record Plane(Vec3 normal, double depth) {
        private static final Codec<Plane> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Vec3.CODEC.fieldOf("normal").forGetter(Plane::normal), Codec.DOUBLE.fieldOf("depth").forGetter(Plane::depth)
        ).apply(instance, Plane::new));
        public static final StreamCodec<ByteBuf, Plane> STREAM_CODEC = StreamCodec.composite(
            StreamCodec.composite(ByteBufCodecs.DOUBLE, Vec3::x, ByteBufCodecs.DOUBLE, Vec3::y,
                ByteBufCodecs.DOUBLE, Vec3::z, Vec3::new), Plane::normal, ByteBufCodecs.DOUBLE, Plane::depth, Plane::new
        );

        public Vec3 right() {
            if (Math.abs(normal.y) > 1 - 1e-8) {
                return new Vec3(1, 0, 0).subtract(normal.scale(normal.x)).normalize();
            }
            return new Vec3(normal.z, 0, -normal.x).normalize();
        }

        public Vec3 down() {
            return right().cross(normal);
        }

        public Point project(Vec3 point) {
            return new Point(point.dot(right()), point.dot(down()));
        }

        public Vec3 point(double u, double v) {
            return normal.scale(depth).add(right().scale(u)).add(down().scale(v));
        }

        public boolean matches(Plane other) {
            return normal.distanceToSqr(other.normal) < 1e-16 && Math.abs(depth - other.depth) < 1e-8;
        }
    }
}
