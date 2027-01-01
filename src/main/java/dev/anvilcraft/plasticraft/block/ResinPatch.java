package dev.anvilcraft.plasticraft.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 胶斑的位置相对于涂胶面中心，移动整组方块时接触记录可以原样搬运。 */
public record ResinPatch(Direction face, Vec3 offset, int contacts, boolean invisible, Set<UUID> entities) {
    public static final double RADIUS = 4d / 16;
    private static final double DEPTH = 3d / 16;

    static final Codec<List<ResinPatch>> CODEC = RecordCodecBuilder.<ResinPatch>create(instance -> instance.group(
        Direction.CODEC.fieldOf("face").forGetter(ResinPatch::face),
        Vec3.CODEC.fieldOf("offset").forGetter(ResinPatch::offset),
        Codec.INT.optionalFieldOf("contacts", 0).forGetter(ResinPatch::contacts),
        Codec.BOOL.optionalFieldOf("invisible", false).forGetter(ResinPatch::invisible),
        UUIDUtil.CODEC.listOf().xmap(Set::copyOf, List::copyOf).optionalFieldOf("entities", Set.of()).forGetter(ResinPatch::entities)
    ).apply(instance, ResinPatch::new)).listOf();

    public ResinPatch {
        entities = Set.copyOf(entities);
    }

    public ResinPatch(Direction face, Vec3 offset) {
        this(face, offset, 0, false, Set.of());
    }

    public Vec3 center(BlockPos pos) {
        return Vec3.atCenterOf(pos).relative(this.face, 0.5).add(this.offset);
    }

    // 模型向涂胶面两侧各延伸三像素，跨过棱角的部分也能接触方块。
    public AABB bounds(BlockPos pos) {
        return AABB.ofSize(this.center(pos), this.face.getStepX() == 0 ? 2 * RADIUS : 2 * DEPTH,
            this.face.getStepY() == 0 ? 2 * RADIUS : 2 * DEPTH, this.face.getStepZ() == 0 ? 2 * RADIUS : 2 * DEPTH);
    }

    public AABB exposedBounds(BlockPos pos) {
        return this.bounds(pos).contract(-this.face.getStepX() * DEPTH, -this.face.getStepY() * DEPTH, -this.face.getStepZ() * DEPTH);
    }

    public boolean canEditContacts(ServerLevel level, Player player, BlockPos pos) {
        for (int mask = this.contacts; mask != 0; mask &= mask - 1) {
            var other = neighbor(pos, mask);
            if (!level.hasChunkAt(other) || !level.getWorldBorder().isWithinBounds(other) || !level.mayInteract(player, other)) {
                return false;
            }
        }
        return true;
    }

    public boolean touches(Direction direction) {
        return (this.contacts & bit(direction.getStepX(), direction.getStepY(), direction.getStepZ())) != 0;
    }

    ResinPatch withContacts(int mask) {
        return new ResinPatch(this.face, this.offset, mask, this.invisible, this.entities);
    }

    public ResinPatch hidden() {
        return new ResinPatch(this.face, this.offset, this.contacts, true, this.entities);
    }

    public ResinPatch withEntity(UUID id, boolean attached) {
        var updated = new HashSet<>(this.entities);
        if (attached) {
            updated.add(id);
        } else {
            updated.remove(id);
        }
        return new ResinPatch(this.face, this.offset, this.contacts, this.invisible, updated);
    }

    // 胶斑在每个轴上最多跨一格，用 3×3×3 邻域的位图表示相对位置，包含只在角上接触的方块。
    static int bit(BlockPos from, BlockPos to) {
        return bit(to.getX() - from.getX(), to.getY() - from.getY(), to.getZ() - from.getZ());
    }

    static int bit(int x, int y, int z) {
        return 1 << (13 + x + 3 * y + 9 * z);
    }

    static BlockPos neighbor(BlockPos pos, int mask) {
        int index = Integer.numberOfTrailingZeros(mask);
        return pos.offset(index % 3 - 1, index / 3 % 3 - 1, index / 9 - 1);
    }
}
