package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.compat.sable.InteractionSpace;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 将固定预览与准星的距离保存在当前面的切平面内。 */
final class ImprintAim {
    private @Nullable Level level;
    private @Nullable InteractionHand hand;
    private int slot;
    private @Nullable ItemStack sheet;
    private boolean altDown;
    private @Nullable BlockHitResult frozen;
    private @Nullable BlockHitResult lastResolved;
    private @Nullable Direction planeFace;
    private @Nullable Vec3 releasedAt;
    private Vec3 offset = Vec3.ZERO;

    void select(Level level, InteractionHand hand, int slot, ItemStack sheet) {
        if (level != this.level || hand != this.hand || slot != this.slot || this.sheet == null
            || !ItemStack.isSameItemSameComponents(this.sheet, sheet)) {
            this.clear();
            this.level = level;
            this.hand = hand;
            this.slot = slot;
            this.sheet = sheet.copyWithCount(1);
        }
    }

    void clear() {
        this.level = null;
        this.hand = null;
        this.sheet = null;
        this.altDown = false;
        this.clearTarget();
    }

    private void clearTarget() {
        this.frozen = null;
        this.lastResolved = null;
        this.planeFace = null;
        this.releasedAt = null;
        this.offset = Vec3.ZERO;
    }

    @Nullable BlockHitResult resolve(@Nullable BlockHitResult pointed, ImprintPattern pattern, boolean alt, boolean control,
                                     Vec3 eye, Vec3 look, double reach, float partialTick) {
        boolean pressed = alt && !this.altDown;
        this.altDown = alt;
        if (pressed) {
            this.frozen = this.lastResolved;
        }
        if (alt && this.frozen != null) {
            return this.frozen;
        }

        BlockHitResult reference = this.frozen != null ? this.frozen : this.lastResolved;
        if (reference != null && this.level != null) {
            if (pointed != null && !InteractionSpace.same(this.level, reference.getLocation(), pointed.getLocation())) {
                this.clearTarget();
            } else if (pointed == null && (this.frozen != null || this.releasedAt != null || this.offset.lengthSqr() > 0)) {
                var source = InteractionSpace.at(this.level, eye, partialTick);
                var target = InteractionSpace.at(this.level, reference.getLocation(), partialTick);
                Vec3 start = target.local(source.world(eye));
                Vec3 direction = target.local(source.world(eye.add(look))).subtract(start);
                pointed = projectRay(reference, start, direction, reach);
            }
        }
        if (pointed == null) {
            this.clearTarget();
            return null;
        }

        Direction face = pointed.getDirection();
        if (face != this.planeFace) {
            this.offset = Vec3.ZERO;
            this.planeFace = face;
            this.releasedAt = null;
        } else if (this.frozen != null) {
            this.offset = this.frozen.getLocation().subtract(pointed.getLocation()).with(face.getAxis(), 0);
            this.releasedAt = pointed.getLocation();
        }
        BlockHitResult previous = this.frozen != null ? this.frozen : this.lastResolved;
        this.frozen = null;
        Vec3 location = pointed.getLocation().add(this.offset);
        // 松键时准星可能已移到凹入的平行面。准星开始移动后再采用新面的深度。
        if (this.releasedAt != null && previous != null && this.releasedAt.equals(pointed.getLocation())) {
            location = location.with(face.getAxis(), previous.getLocation().get(face.getAxis()));
        } else {
            this.releasedAt = null;
        }
        if (!control) {
            location = snap(location, ImprintTile.right(face), pattern.width());
            location = snap(location, ImprintTile.down(face), pattern.height());
        }
        this.lastResolved = this.hitAt(pointed, location);
        if (alt) {
            this.frozen = this.lastResolved;
        }
        return this.lastResolved;
    }

    private static @Nullable BlockHitResult projectRay(BlockHitResult plane, Vec3 eye, Vec3 look, double reach) {
        Direction.Axis normal = plane.getDirection().getAxis();
        double speed = look.get(normal);
        if (Math.abs(speed) < 1e-8) {
            return null;
        }
        double depth = plane.getLocation().get(normal);
        double distance = (depth - eye.get(normal)) / speed;
        if (distance < 0 || distance > reach) {
            return null;
        }
        return new BlockHitResult(eye.add(look.scale(distance)).with(normal, depth), plane.getDirection(), plane.getBlockPos(), false);
    }

    private BlockHitResult hitAt(BlockHitResult pointed, Vec3 location) {
        // 整数格界同时属于两侧，优先保留准星命中侧，避免把边缘像素的锚点移入空气。
        Direction face = pointed.getDirection();
        BlockPos preferred = pointed.getBlockPos();
        if (this.lastResolved != null && face == this.lastResolved.getDirection() && location.equals(this.lastResolved.getLocation())) {
            preferred = this.lastResolved.getBlockPos();
        }
        Vec3 interior = location.with(face.getAxis(), Math.nextAfter(location.get(face.getAxis()),
            face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY));
        for (Direction.Axis axis : Direction.Axis.values()) {
            double at = location.get(axis);
            if (axis != face.getAxis() && at == Math.floor(at) && preferred.get(axis) < at) {
                interior = interior.with(axis, Math.nextDown(at));
            }
        }
        BlockPos host = BlockPos.containing(interior);
        // 交互包按宿主内的 float 坐标编码，预览使用同一精度。
        Vec3 local = location.subtract(Vec3.atLowerCornerOf(host));
        location = Vec3.atLowerCornerOf(host).add((float) local.x, (float) local.y, (float) local.z);
        return new BlockHitResult(location, face, host, pointed.isInside());
    }

    private static Vec3 snap(Vec3 point, Direction direction, int size) {
        double sign = direction.getAxisDirection().getStep();
        double corner = sign * point.get(direction.getAxis()) * ImprintTile.SIZE - size / 2d;
        double center = (Math.round(corner) + size / 2d) / ImprintTile.SIZE;
        return point.with(direction.getAxis(), sign * center);
    }
}
