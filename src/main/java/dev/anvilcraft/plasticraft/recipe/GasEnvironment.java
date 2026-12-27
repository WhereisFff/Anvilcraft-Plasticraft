package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.plasticraft.vapor.VaporTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

/** 冷凝配方区分具体气体，环境只按用途分类。客户端和服务端按流量和固定优先级确定交叠区域的环境。 */
public enum GasEnvironment {
    WATER,
    OIL,
    EXPERIENCE;

    public static @Nullable GasEnvironment of(@Nullable ResourceLocation gas) {
        ResourceLocation type = CondenserGas.canonicalize(gas);
        if (VaporTypes.isStandard(type)) {
            return CondenserGas.GASEOUS_WATER.equals(type) ? WATER : OIL;
        }
        if (CondenserGas.GASEOUS_EXPERIENCE.equals(type)) {
            return EXPERIENCE;
        }
        if (CondenserGas.GASEOUS_PLASTIC_OIL.equals(type)
            || CondenserGas.GASEOUS_HIGH_HEAT_FUEL.equals(type)) {
            return OIL;
        }
        return null;
    }

    public boolean contains(ServerLevel level, BlockPos pos) {
        return EscapingVaporEffects.at(level, pos) == this;
    }

    /** 每个出口每刻只有一份同类流量。低于首档时半径为零，出口格也不生效。 */
    public record Volume(BlockPos center, GasEnvironment gas, int rate) {
        public int radius() {
            return Integer.SIZE - Integer.numberOfLeadingZeros(rate / 5);
        }

        public boolean covers(BlockPos pos) {
            int range = radius();
            return range > 0 && Math.abs(center.getX() - pos.getX()) <= range
                && Math.abs(center.getY() - pos.getY()) <= range
                && Math.abs(center.getZ() - pos.getZ()) <= range;
        }

        public boolean outranks(@Nullable Volume other) {
            // 等流量时固定顺序，避免锅的更新次序使相交区域在两种环境之间闪烁。
            return other == null || rate > other.rate || rate == other.rate && gas.ordinal() < other.gas.ordinal();
        }
    }
}
