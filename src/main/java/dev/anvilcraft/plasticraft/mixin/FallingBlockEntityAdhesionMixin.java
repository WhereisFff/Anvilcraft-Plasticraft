package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.adhesive.AdhesiveFallingBlockBehavior;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFallingBlockSupport;
import dev.anvilcraft.plasticraft.recipe.CauldronImpactRecipeProcessor;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import javax.annotation.Nullable;

/** 粘附期间由树脂系统接管普通下落方块的位置和生命周期。 */
@Mixin(value = FallingBlockEntity.class, priority = 1100)
abstract class FallingBlockEntityAdhesionMixin {
    @Unique
    private boolean plasticraft$settledImpact;

    @Shadow
    public boolean dropItem;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void plasticraft$holdAdhesiveControlledFallingBlock(CallbackInfo callback) {
        FallingBlockEntity entity = (FallingBlockEntity) (Object) this;
        this.plasticraft$settledImpact = false;
        if (AdhesiveFallingBlockBehavior.beforeTick(entity)) callback.cancel();
    }

    @Inject(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
            shift = At.Shift.AFTER
        )
    )
    private void plasticraft$detectBondedLanding(CallbackInfo callback) {
        FallingBlockEntity entity = (FallingBlockEntity) (Object) this;
        AdhesiveFallingBlockBehavior.afterMovement(entity);
    }

    @WrapOperation(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;onGround()Z"
        )
    )
    private boolean plasticraft$acceptPlasticEntityLanding(
        FallingBlockEntity entity,
        Operation<Boolean> original
    ) {
        return switch (PlasticFallingBlockSupport.resolveLanding(entity)) {
            case LAND -> true;
            case BOUNCE -> false;
            case BREAK -> {
                Block block = entity.getBlockState().getBlock();
                BlockPos pos = entity.blockPosition();
                ItemLike drop = entity.level() instanceof ServerLevel level ? this.plasticraft$impactDrop(entity, level, block) : block;
                entity.discard();
                if (this.dropItem && entity.level().getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
                    entity.callOnBrokenAfterFall(block, pos);
                    if (drop != null) {
                        entity.spawnAtLocation(drop);
                    }
                }
                yield false;
            }
            case NONE -> original.call(entity);
        };
    }

    @WrapOperation(
        method = "tick",
        at = @At(value = "INVOKE", target = """
            Lnet/minecraft/world/entity/item/FallingBlockEntity;spawnAtLocation(\
            Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/entity/item/ItemEntity;""")
    )
    private @Nullable ItemEntity plasticraft$dropAfterImpact(
        FallingBlockEntity entity, ItemLike item, Operation<ItemEntity> original
    ) {
        ItemLike drop = entity.onGround() && entity.isRemoved() && entity.level() instanceof ServerLevel level ? this.plasticraft$impactDrop(entity, level, item) : item;
        return drop == null ? null : original.call(entity, drop);
    }

    @Unique
    private @Nullable ItemLike plasticraft$impactDrop(FallingBlockEntity entity, ServerLevel level, ItemLike item) {
        this.plasticraft$settledImpact = true;
        BlockState state = entity.getBlockState();
        if (!state.is(BlockTags.ANVIL) || !CauldronImpactRecipeProcessor.processFallingImpact(level, entity)
            || state.is(ModBlocks.ROYAL_ANVIL)) {
            return item;
        }
        BlockState damaged = AnvilBlock.damage(state);
        return damaged == null ? null : damaged.getBlock();
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void plasticraft$resetAdhesiveLifetime(CallbackInfo callback) {
        FallingBlockEntity entity = (FallingBlockEntity) (Object) this;
        if (!this.plasticraft$settledImpact && entity.isRemoved() && entity.onGround() && entity.level() instanceof ServerLevel level
            && entity.getBlockState().is(BlockTags.ANVIL)) {
            // 禁止实体掉落时，放置失败的铁砧仍然可以加工接触的锅。
            CauldronImpactRecipeProcessor.processFallingImpact(level, entity);
        }
        AdhesiveFallingBlockBehavior.afterTick(entity);
    }

    @Redirect(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"
        )
    )
    private boolean plasticraft$retainBondAfterLanding(
        Level level,
        BlockPos pos,
        BlockState state,
        int flags
    ) {
        FallingBlockEntity entity = (FallingBlockEntity) (Object) this;
        List<AbstractPlasticEntity> plasticSupports = state.getBlock() instanceof FallingBlock
            ? PlasticFallingBlockSupport.findSupports(level, pos, entity)
            : List.of();
        boolean placed = level.setBlock(pos, state, flags);
        if (placed && level instanceof ServerLevel serverLevel) {
            AdhesiveFallingBlockBehavior.afterLanding(serverLevel, entity, pos);
            if (state.getBlock() instanceof FallingBlock fallingBlock && !plasticSupports.isEmpty()) {
                for (AbstractPlasticEntity support : plasticSupports) {
                    support.plasticraft$recordSupportedFallingBlock(pos);
                }
                serverLevel.scheduleTick(pos, fallingBlock, 2);
            }
        }
        return placed;
    }

    @Redirect(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = """
                Lnet/minecraft/world/level/block/FallingBlock;isFree(\
                Lnet/minecraft/world/level/block/state/BlockState;)Z"""
        )
    )
    private boolean plasticraft$acceptAlignedPlasticEntitySupport(BlockState state) {
        boolean free = FallingBlock.isFree(state);
        if (!free) return false;
        FallingBlockEntity entity = (FallingBlockEntity) (Object) this;
        return !PlasticFallingBlockSupport.hasSupport(entity.level(), entity.blockPosition(), entity);
    }
}
