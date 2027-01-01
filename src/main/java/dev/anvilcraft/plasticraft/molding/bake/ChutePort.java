package dev.anvilcraft.plasticraft.molding.bake;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.UnaryOperator;

/** 管口由同一平面上相接的矩形组成，保留凹口的实心区域和斜管的真实朝向。 */
public record ChutePort(Direction face, List<Section> sections) {
    public static final int MAX_PARTS = MoldingModelBaker.MAX_COLLISION_BOXES;
    public static final Codec<ChutePort> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Direction.CODEC.fieldOf("face").forGetter(ChutePort::face),
        Section.CODEC.listOf(1, MAX_PARTS).fieldOf("sections").forGetter(ChutePort::sections)
    ).apply(instance, ChutePort::new));
    private static final StreamCodec<ByteBuf, ChutePort> STREAM_CODEC = StreamCodec.composite(
        Direction.STREAM_CODEC, ChutePort::face,
        Section.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_PARTS)), ChutePort::sections,
        ChutePort::new
    );

    public static final StreamCodec<ByteBuf, List<ChutePort>> LIST_STREAM_CODEC = STREAM_CODEC.apply(ByteBufCodecs.list(MAX_PARTS));

    public ChutePort {
        sections = List.copyOf(sections);
        if (sections.isEmpty() || sections.size() > MAX_PARTS) {
            throw new IllegalArgumentException("Invalid chute opening");
        }
    }

    public ChutePort(Direction face, AABB opening) {
        this(face, List.of(Section.of(face, opening)));
    }

    public Vec3 normal() {
        return this.sections.getFirst().normal();
    }

    public AABB opening() {
        AABB bounds = this.sections.getFirst().bounds();
        for (int i = 1; i < this.sections.size(); i++) {
            bounds = bounds.minmax(this.sections.get(i).bounds());
        }
        return bounds;
    }

    /** 凹口的外接盒中心可能位于管壁上，投影连线与掉落物应从实际开口内发出。 */
    public Vec3 center() {
        if (this.sections.size() == 1) {
            return this.sections.getFirst().center;
        }
        Vec3 middle = this.opening().getCenter();
        Vec3 center = this.sections.getFirst().center;
        for (var section : this.sections) {
            if (section.center.distanceToSqr(middle) < center.distanceToSqr(middle)) {
                center = section.center;
            }
        }
        return center;
    }

    public ChutePort transform(Direction direction, UnaryOperator<Vec3> transform) {
        return new ChutePort(direction, this.sections.stream().map(section -> section.transform(transform)).toList());
    }

    /** 两根半轴的叉积指向管外，尺寸和坐标均以方块为单位。 */
    public record Section(Vec3 center, Vec3 u, Vec3 v) {
        private static final Codec<Section> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Vec3.CODEC.fieldOf("center").forGetter(Section::center),
            Vec3.CODEC.fieldOf("u").forGetter(Section::u),
            Vec3.CODEC.fieldOf("v").forGetter(Section::v)
        ).apply(instance, Section::new));
        private static final StreamCodec<ByteBuf, Vec3> VECTOR = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, Vec3::x, ByteBufCodecs.DOUBLE, Vec3::y, ByteBufCodecs.DOUBLE, Vec3::z, Vec3::new
        );
        private static final StreamCodec<ByteBuf, Section> STREAM_CODEC = StreamCodec.composite(
            VECTOR, Section::center, VECTOR, Section::u, VECTOR, Section::v, Section::new
        );

        public Section {
            // NBT 会把负零读成正零，向量相等性却区分二者。
            center = center.add(Vec3.ZERO);
            u = u.add(Vec3.ZERO);
            v = v.add(Vec3.ZERO);
            double area = u.cross(v).lengthSqr();
            if (!Double.isFinite(center.lengthSqr() + u.lengthSqr() + v.lengthSqr() + area) || area <= 0) {
                throw new IllegalArgumentException("Invalid chute opening surface");
            }
        }

        static Section of(Direction face, AABB area) {
            Vec3 horizontal = Vec3.atLowerCornerOf((face.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST).getNormal());
            Vec3 vertical = Vec3.atLowerCornerOf(face.getNormal()).cross(horizontal);
            Vec3 half = area.getMaxPosition().subtract(area.getCenter());
            return new Section(area.getCenter(), horizontal.scale(Math.abs(half.dot(horizontal))),
                vertical.scale(Math.abs(half.dot(vertical))));
        }

        public Vec3 normal() {
            // 小于一个像素的截面也有确定方向，Vec3.normalize 会把过小的叉积归零。
            Vec3 cross = this.u.cross(this.v);
            return cross.scale(1 / cross.length());
        }

        public AABB bounds() {
            Vec3 radius = new Vec3(Math.abs(this.u.x) + Math.abs(this.v.x), Math.abs(this.u.y) + Math.abs(this.v.y),
                Math.abs(this.u.z) + Math.abs(this.v.z));
            return new AABB(this.center.subtract(radius), this.center.add(radius));
        }

        private Section transform(UnaryOperator<Vec3> transform) {
            Vec3 point = transform.apply(this.center);
            return new Section(point, transform.apply(this.center.add(this.u)).subtract(point),
                transform.apply(this.center.add(this.v)).subtract(point));
        }
    }
}
