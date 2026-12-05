package dev.anvilcraft.plasticraft.compat.sable;

import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.entity.EntitySubLevelUtil;
import dev.ryanhcode.sable.companion.ClientSubLevelAccess;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.mixinterface.clip_overwrite.ClipContextExtension;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** 命中点保留宿主的存储坐标，射线长度和遮挡顺序统一在世界坐标中计算。 */
public class InteractionSpace {
    private static final InteractionSpace WORLD = new InteractionSpace();
    private static final List<InteractionSpace> WORLD_ONLY = List.of(WORLD);
    private static final boolean SABLE = ModList.get() != null && ModList.get().isLoaded("sable");

    private InteractionSpace() {
    }

    public static InteractionSpace at(Level level, Vec3 position, float partialTick) {
        return SABLE ? Ship.containing(level, position, partialTick) : WORLD;
    }

    public static List<InteractionSpace> intersecting(Level level, AABB bounds, float partialTick) {
        return SABLE ? Ship.intersections(level, bounds, partialTick) : WORLD_ONLY;
    }

    public static Vec3 eye(Entity entity, float partialTick) {
        return SABLE ? Ship.interpolatedEye(entity, partialTick) : entity.getEyePosition(partialTick);
    }

    public static Vec3 world(Level level, Vec3 position, float partialTick) {
        return at(level, position, partialTick).world(position);
    }

    public static boolean same(Level level, Vec3 first, Vec3 second) {
        return !SABLE || Ship.sameShip(level, first, second);
    }

    public static Vec3 spawnPosition(AbstractPlasticEntity entity, Vec3 position) {
        return SABLE ? SablePlacement.spawnPosition(entity, position) : position;
    }

    public static BlockHitResult clipLocal(Level level, ClipContext ray) {
        if (SABLE) {
            Ship.keepLocal(ray);
        }
        return level.clip(ray);
    }

    public Vec3 world(Vec3 position) {
        return position;
    }

    public Vec3 local(Vec3 position) {
        return position;
    }

    public @Nullable Vec3 detachedPosition(AbstractPlasticEntity entity) {
        return null;
    }

    /** 大坐标相减必须先于 float 转换，以保留预览中的格内偏移。 */
    public Matrix4f model(Vec3 origin, Vec3 camera) {
        Vec3 delta = world(origin).subtract(camera);
        return new Matrix4f().translation((float) delta.x, (float) delta.y, (float) delta.z);
    }

    private static final class Ship extends InteractionSpace {
        private final Pose3dc pose;

        private Ship(SubLevel ship, float partialTick) {
            this.pose = ship instanceof ClientSubLevelAccess client ? client.renderPose(partialTick) : ship.logicalPose();
        }

        static InteractionSpace containing(Level level, Vec3 position, float partialTick) {
            var ship = Sable.HELPER.getContaining(level, position);
            return ship == null ? WORLD : new Ship(ship, partialTick);
        }

        static List<InteractionSpace> intersections(Level level, AABB bounds, float partialTick) {
            var ships = Sable.HELPER.getAllIntersecting(level, new BoundingBox3d(bounds)).iterator();
            if (!ships.hasNext()) {
                return WORLD_ONLY;
            }
            List<InteractionSpace> spaces = new ArrayList<>();
            spaces.add(WORLD);
            while (ships.hasNext()) {
                spaces.add(new Ship(ships.next(), partialTick));
            }
            return spaces;
        }

        static Vec3 interpolatedEye(Entity entity, float partialTick) {
            return Sable.HELPER.getEyePositionInterpolated(entity, partialTick);
        }

        static boolean sameShip(Level level, Vec3 first, Vec3 second) {
            return Sable.HELPER.getContaining(level, first) == Sable.HELPER.getContaining(level, second);
        }

        static void keepLocal(ClipContext ray) {
            // Sable 重新投影时会新建 ClipContext，丢失调用方用于筛选贴纸宿主的 getBlockShape。
            ((ClipContextExtension) ray).sable$setDoNotProject(true);
        }

        @Override
        public Vec3 world(Vec3 position) {
            return pose.transformPosition(position);
        }

        @Override
        public Vec3 local(Vec3 position) {
            return pose.transformPositionInverse(position);
        }

        @Override
        public @Nullable Vec3 detachedPosition(AbstractPlasticEntity entity) {
            return EntitySubLevelUtil.shouldKick(entity) ? SablePlacement.projectPosition(entity, pose) : null;
        }

        @Override
        public Matrix4f model(Vec3 origin, Vec3 camera) {
            var scale = pose.scale();
            return super.model(origin, camera).rotate(new Quaternionf(pose.orientation()))
                .scale((float) scale.x(), (float) scale.y(), (float) scale.z());
        }
    }
}
