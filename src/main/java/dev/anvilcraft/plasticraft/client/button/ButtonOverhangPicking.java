package dev.anvilcraft.plasticraft.client.button;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.SetMultimap;
import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.anvilcraft.plasticraft.compat.sable.InteractionSpace;
import dev.dubhe.anvilcraft.block.BigRedButtonBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Stream;

/** 将越过宿主格的帽登记到它占用的区段，准星射线可以从侧面直接命中它。 */
public final class ButtonOverhangPicking {
    private static final Set<BlockPos> CANDIDATES = new HashSet<>();
    private static final Map<Level, Caps> LEVELS = new WeakHashMap<>();

    private ButtonOverhangPicking() {
    }

    public static void update(Level level, BlockPos pos, @Nullable AABB previous, @Nullable AABB next) {
        if (previous != null) {
            var index = LEVELS.get(level);
            if (index != null) {
                sections(previous).forEach(section -> index.sections.remove(section, pos));
                if (index.sections.isEmpty()) {
                    LEVELS.remove(level);
                }
            }
        }
        if (next != null) {
            var index = LEVELS.computeIfAbsent(level, ignored -> new Caps());
            sections(next).forEach(section -> index.sections.put(section, pos));
            Vec3 center = Vec3.atCenterOf(pos);
            // 船体边界只包含宿主方块，越界安装物的最远角也必须落入船体查询范围。
            double x = Math.max(center.x - next.minX, next.maxX - center.x);
            double y = Math.max(center.y - next.minY, next.maxY - center.y);
            double z = Math.max(center.z - next.minZ, next.maxZ - center.z);
            index.radius = Math.max(index.radius, Math.sqrt(x * x + y * y + z * z));
        }
    }

    public static HitResult pick(HitResult original, Entity camera, double range, float partialTick) {
        Level level = camera.level();
        var index = LEVELS.get(level);
        if (index == null) {
            return original;
        }
        Vec3 eye = InteractionSpace.eye(camera, partialTick);
        var source = InteractionSpace.at(level, eye, partialTick);
        Vec3 start = source.world(eye);
        Vec3 end = source.world(eye.add(camera.getViewVector(partialTick).scale(range)));
        double distance = Math.min(range * range, start.distanceToSqr(InteractionSpace.world(level, original.getLocation(), partialTick)));
        CANDIDATES.clear();
        for (var space : InteractionSpace.intersecting(level, new AABB(start, end).inflate(index.radius), partialTick)) {
            Vec3 from = space.local(start).scale(1d / 16);
            Vec3 to = space.local(end).scale(1d / 16);
            BlockGetter.traverseBlocks(from, to, CANDIDATES, (found, cell) -> {
                found.addAll(index.sections.get(SectionPos.of(cell.getX(), cell.getY(), cell.getZ())));
                return null;
            }, found -> null);
        }
        HitResult nearest = original;
        for (BlockPos pos : CANDIDATES) {
            var state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof BigRedButtonBlock)) {
                continue;
            }
            var space = InteractionSpace.at(level, Vec3.atCenterOf(pos), partialTick);
            BlockHitResult hit = ButtonCaps.clipCap(state, level, pos, space.local(start), space.local(end));
            if (hit == null || new AABB(pos).inflate(1E-6).contains(hit.getLocation())) {
                continue;
            }
            double hitDistance = start.distanceToSqr(space.world(hit.getLocation()));
            if (hitDistance < distance) {
                distance = hitDistance;
                nearest = hit;
            }
        }
        return nearest;
    }

    private static Stream<SectionPos> sections(AABB area) {
        return SectionPos.betweenClosedStream(
            Mth.floor(area.minX) >> 4, Mth.floor(area.minY) >> 4, Mth.floor(area.minZ) >> 4,
            Mth.floor(area.maxX) >> 4, Mth.floor(area.maxY) >> 4, Mth.floor(area.maxZ) >> 4
        );
    }

    private static final class Caps {
        private final SetMultimap<SectionPos, BlockPos> sections = HashMultimap.create();
        private double radius;
    }
}
