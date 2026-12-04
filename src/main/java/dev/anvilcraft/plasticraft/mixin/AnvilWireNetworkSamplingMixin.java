package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport;
import dev.anvilcraft.plasticraft.entity.redstone.PlasticWireInputs;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Slice;

/** 建网时登记支撑格，在上游屏蔽整网输出期间采样支撑输入。 */
@Mixin(targets = "dev.dubhe.anvilcraft.block.RedstoneWireNetworkManager$LevelNetworks")
abstract class AnvilWireNetworkSamplingMixin {
    @Shadow
    @Final
    private ServerLevel level;
    @Shadow
    @Final
    private Long2ObjectOpenHashMap<?> byWire;

    @ModifyExpressionValue(
        method = "buildNetwork",
        at = @At(value = "FIELD", target = "Ldev/dubhe/anvilcraft/block/RedstoneWireBlock;"
            + "ATTACHMENT:Lnet/minecraft/world/level/block/state/properties/DirectionProperty;")
    )
    private DirectionProperty plasticraft$indexSupport(
        DirectionProperty property, @Local BlockPos pos, @Local(ordinal = 0) BlockState state
    ) {
        Direction attachment = state.getValue(property);
        if (PlasticFaceSupport.hasAdjacent(this.level, pos, attachment)) {
            BlockPos support = pos.relative(attachment);
            if (PlasticFaceSupport.conducts(this.level, support)) {
                ((PlasticWireInputs) this.byWire.get(pos.asLong())).plasticraft$addSupport(support);
            }
        }
        return property;
    }

    @ModifyVariable(
        method = "recompute",
        ordinal = 0,
        slice = @Slice(from = @At(value = "INVOKE", target = "Ljava/lang/ThreadLocal;set(Ljava/lang/Object;)V", ordinal = 0)),
        at = @At(value = "CONSTANT", args = "intValue=0", ordinal = 0)
    )
    private int plasticraft$sampleSupport(int power, @Coerce Object network) {
        // 在上游屏蔽网络输出之后、开始采样开放端口之前读取两种支撑输入。
        return Math.max(power, ((PlasticWireInputs) network).plasticraft$sampleSupports(this.level));
    }

    @ModifyVariable(
        method = "recompute",
        ordinal = 1,
        slice = @Slice(from = @At(value = "INVOKE", target = "Ljava/lang/ThreadLocal;set(Ljava/lang/Object;)V", ordinal = 0)),
        at = @At(value = "CONSTANT", args = "intValue=0", ordinal = 0, shift = At.Shift.AFTER)
    )
    private int plasticraft$readNonDustSupport(int power, @Coerce Object network) {
        // 紧接采样写回非粉线强度，随后上游分别累积端口输入。
        return Math.max(power, ((PlasticWireInputs) network).plasticraft$nonDustSupportPower());
    }
}
