package dev.anvilcraft.plasticraft.client.button;

import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.anvilcraft.plasticraft.button.ButtonDisplayPower;
import dev.anvilcraft.plasticraft.button.ButtonMount;
import dev.anvilcraft.plasticraft.button.MountedButtonBlock;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.block.power.consumer.SmartBlockPlacerBlock;
import dev.dubhe.anvilcraft.block.utility.redstone.BigRedButtonBlock;
import dev.dubhe.anvilcraft.client.renderer.blockentity.SmartBlockPlacerRenderer.ArmRenderState;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/** 记录安装方块的按压动量和供电期间的机械臂动作。 */
public final class MountedButtonAnimation {
    private static final Map<BigRedButtonBlockEntity, MountedButtonAnimation> BUTTONS = new WeakHashMap<>();
    private static final float SQUASH_TICKS = 4.5f;
    private static final float REBOUND_TICKS = 6.5f;
    private @Nullable DataComponentMap indexedComponents;
    private @Nullable Direction indexedFacing;
    private @Nullable AABB indexedBounds;
    private long danceTicks;
    private boolean powered;
    private float squashStart;
    private float squashTarget;
    private float squashTangent;
    private float squashAge = REBOUND_TICKS;

    private MountedButtonAnimation(BigRedButtonBlockEntity button) {
        this.squashStart = button.getBlockState().getValue(BigRedButtonBlock.PRESSED) ? 1 : 0;
        this.squashTarget = this.squashStart;
    }

    static MountedButtonAnimation get(BigRedButtonBlockEntity button) {
        return BUTTONS.computeIfAbsent(button, MountedButtonAnimation::new);
    }

    public static void tick(BigRedButtonBlockEntity button, Level level, BlockState state) {
        if (MountedButtonBlock.get(button.components()) == null) {
            remove(button);
            return;
        }
        var animation = get(button);
        Direction facing = state.getValue(BigRedButtonBlock.FACING);
        boolean powered = ButtonDisplayPower.get(button).isDisplayPowered();
        if (animation.indexedComponents != button.components() || animation.indexedFacing != facing || animation.powered != powered) {
            animation.updatePickBounds(button, level, facing);
        }
        animation.powered = powered;
        if (powered) {
            animation.danceTicks++;
        }
        animation.advance(state.getValue(BigRedButtonBlock.PRESSED) ? 1 : 0);
    }

    public static void remove(BigRedButtonBlockEntity button) {
        var animation = BUTTONS.remove(button);
        if (animation != null && animation.indexedBounds != null && button.getLevel() != null) {
            ButtonOverhangPicking.update(button.getLevel(), button.getBlockPos(), animation.indexedBounds, null);
        }
    }

    double danceTime(float partialTick) {
        return this.danceTicks - (this.powered ? 1d - partialTick : 0);
    }

    static ArmRenderState dancingPose(double tick) {
        float lower = Mth.lerp((Mth.sin((float) (tick / 4 % (2 * Math.PI))) + 1) / 2, -45, 15);
        float upper = Mth.lerp((Mth.sin((float) (tick / 8 % (2 * Math.PI))) + 1) / 4, -45, 95);
        return new ArmRenderState((float) (tick * 10 % 360), lower, upper + 22.5f, -lower + 22.5f, 0, false);
    }

    static AABB dancingBounds(BlockState state) {
        return state.getValue(SmartBlockPlacerBlock.UPSIDE_DOWN) ? new AABB(-1, -2.1, -1, 2, 1, 2)
            : new AABB(-1, 0, -1, 2, 3.1, 2);
    }

    private void advance(float target) {
        float duration = this.squashDuration();
        this.squashAge = Math.min(this.squashAge + 1, duration);
        if (this.squashTarget != target) {
            float t = this.squashAge / duration;
            float position = this.squashProgress(0);
            float slope = Mth.HALF_PI * Mth.sin(Mth.PI * t);
            if (this.squashTarget == 0) {
                slope += 16 * t * (1 - t) * (1 - 2 * t);
            }
            // 两段行程耗时不同，先还原每刻速度，使改向时砧帽仍延续原来的动量。
            float velocity = ((this.squashTarget - this.squashStart) * slope
                + this.squashTangent * (1 - t) * (1 - 3 * t)) / duration;
            this.squashStart = position;
            this.squashTarget = target;
            this.squashTangent = velocity * this.squashDuration();
            this.squashAge = 0;
        }
    }

    private void updatePickBounds(BigRedButtonBlockEntity button, Level level, Direction facing) {
        this.indexedComponents = button.components();
        this.indexedFacing = facing;
        ButtonMount mount = ButtonCaps.mount(level, button.getBlockPos());
        AABB bounds = null;
        if (mount != null) {
            AABB envelope = mount.outline(facing, false).bounds().minmax(mount.outline(facing, true).bounds());
            if (envelope.minX < 0 || envelope.minY < 0 || envelope.minZ < 0
                || envelope.maxX > 1 || envelope.maxY > 1 || envelope.maxZ > 1) {
                bounds = envelope.move(button.getBlockPos());
            }
        }
        ButtonOverhangPicking.update(level, button.getBlockPos(), this.indexedBounds, bounds);
        this.indexedBounds = bounds;
    }

    float squashProgress(float partialTick) {
        float t = (this.squashAge + partialTick) / this.squashDuration();
        if (t >= 1) {
            return this.squashTarget;
        }
        float weight = (1 - Mth.cos(Mth.PI * t)) * 0.5f;
        if (this.squashTarget == 0) {
            // 释放行程越过原高一次，首尾切线均为零，长按和松开后的静止轮廓仍然准确。
            float arc = t * (1 - t);
            weight += 8 * arc * arc;
        }
        return Mth.lerp(weight, this.squashStart, this.squashTarget) + this.squashTangent * t * (1 - t) * (1 - t);
    }

    private float squashDuration() {
        return this.squashTarget == 0 ? REBOUND_TICKS : SQUASH_TICKS;
    }
}
