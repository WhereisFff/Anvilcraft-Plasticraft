package dev.anvilcraft.plasticraft.entity;

import dev.anvilcraft.pigeonplus.event.LargeCauldronBrewingEventListener;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.dubhe.anvilcraft.api.IHasMultiBlock;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.block.LargeCauldronBlock;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import dev.dubhe.anvilcraft.block.multipart.AbstractMultiPartBlock;
import dev.dubhe.anvilcraft.entity.FallingGiantAnvilEntity;
import dev.dubhe.anvilcraft.event.giantanvil.GiantAnvilLandingEventListener;
import dev.dubhe.anvilcraft.event.giantanvil.shock.GiantAnvilShockEventListener;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.init.entity.ModEntities;
import dev.dubhe.anvilcraft.util.AnvilUtil;
import dev.dubhe.anvilcraft.util.BlockMiningEffect;
import dev.dubhe.anvilcraft.util.BreakBlockUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import java.util.List;

/** 将巨型塑料铁砧接入 AnvilCraft 的巨型落地能力。 */
public final class MoldedPlasticAnvilAbilities {
    private MoldedPlasticAnvilAbilities() {
    }

    /**
     * 巨型落地的冲击波与多方块判定按整次落地只执行一次，不随底面覆盖的格数重复。
     * 传入位置为底面中心格，即 AnvilCraft 巨型铁砧的底层格。
     */
    public static void handleLandingOnce(
        UniversalPlasticEntity entity,
        BlockPos centerPos,
        float fallDistance
    ) {
        if (!entity.isMoldedGiantAnvil()) {
            return;
        }
        AnvilEvent.GiantOnLand giantEvent = createGiantLanding(entity.level(), centerPos.above(), fallDistance);
        GiantAnvilLandingEventListener.handleMultiblock(giantEvent);
        GiantAnvilShockEventListener.onLand(giantEvent);
    }

    /** 航空级铁砧从事件实体读取支撑方向。用巨砧中层中心格构造落地来源，避免向世界额外生成巨砧。 */
    public static AnvilEvent.GiantOnLand createGiantLanding(Level level, BlockPos origin, float fallDistance) {
        var source = new FallingGiantAnvilEntity(ModEntities.FALLING_GIANT_ANVIL.get(), level);
        source.blockState = ModBlocks.GIANT_ANVIL.get().getModelHolderState(ModBlocks.GIANT_ANVIL.getDefaultState());
        source.setPos(Vec3.atBottomCenterOf(origin));
        source.setStartPos(origin);
        return new AnvilEvent.GiantOnLand(level, origin, source, fallDistance);
    }

    /** 返回该格的普通落砧事件是否已由大型炼药锅专用流程消费。 */
    public static boolean handleLanding(
        UniversalPlasticEntity entity,
        AnvilEvent.OnLand event
    ) {
        if (entity.isMoldedGiantAnvil() && handleLargeCauldronImpact(event)) return true;
        return handleStonecutterBreaking(entity, event);
    }

    private static boolean handleLargeCauldronImpact(AnvilEvent.OnLand event) {
        BlockPos hitPos = event.getPos().below();
        BlockState hitState = event.getLevel().getBlockState(hitPos);
        if (!(hitState.getBlock() instanceof LargeCauldronBlock)) return false;
        LargeCauldronBlockEntity cauldron = LargeCauldronBlockEntity.getMain(
            event.getLevel(),
            hitPos,
            hitState
        );
        if (cauldron == null || !cauldron.handleGiantAnvilImpact(event)) {
            return false;
        }
        // 鸽+ 会搜索落点下方的 3×3 区域，只转发中心格，避免边缘格命中相邻大锅。
        if (event.getPos().equals(cauldron.getBlockPos().above(2)) && ModList.get().isLoaded("anvilcraft_pigeon_plus")) {
            LargeCauldronBrewingEventListener.onAnvilLand(event);
        }
        return true;
    }

    private static boolean handleStonecutterBreaking(
        UniversalPlasticEntity entity,
        AnvilEvent.OnLand event
    ) {
        if (!(event.getLevel() instanceof ServerLevel level) || !entity.isMoldedAnvil()) return false;
        BlockPos breakPos = mainPartOf(level, event.getPos().below());
        BlockState state = level.getBlockState(breakPos);
        if (!hasStonecutterBelow(level, breakPos, state)) return false;
        if (state.getBlock().getExplosionResistance() >= 1200.0F) event.setAnvilDamage(true);
        if (state.getDestroySpeed(level, breakPos) < 0.0F) return true;

        BlockMiningEffect effect = miningEffect(entity);
        ItemStack tool = BreakBlockUtil.createTool(level, state, effect);
        state.spawnAfterBreak(level, breakPos, tool, false);
        if (state.getBlock() instanceof IHasMultiBlock multiBlock) {
            multiBlock.onRemove(level, breakPos, state);
        }
        List<ItemStack> drops = BreakBlockUtil.drop(level, breakPos, effect);
        AnvilUtil.dropItems(drops, level, breakPos.getCenter());
        level.setBlockAndUpdate(breakPos, Blocks.AIR.defaultBlockState());
        return true;
    }

    public static BlockMiningEffect miningEffect(UniversalPlasticEntity entity) {
        return entity.getMoldedData()
            .flatMap(data -> PlasticMaterial.fromMelt(data.material()))
            .map(material -> switch (material) {
                case ENGINEERING -> BlockMiningEffect.SILK_TOUCH;
                case HEAT_RESISTANT -> BlockMiningEffect.SMELTING;
                case UNIVERSAL, CLEAR, ELASTIC -> BlockMiningEffect.NORMAL;
            })
            .orElse(BlockMiningEffect.NORMAL);
    }

    private static BlockPos mainPartOf(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof AbstractMultiPartBlock<?> multiPartBlock) {
            BlockPos main = multiPartBlock.getMainPartPos(pos, state);
            if (level.getBlockState(main).is(multiPartBlock)) return main;
        }
        return pos;
    }

    private static boolean hasStonecutterBelow(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof AbstractMultiPartBlock<?> multiPartBlock) {
            return hasStonecutterBelowAnyPart(level, pos, state, multiPartBlock);
        }
        return level.getBlockState(pos.below()).is(Blocks.STONECUTTER);
    }

    private static <P extends Enum<P>> boolean hasStonecutterBelowAnyPart(
        ServerLevel level,
        BlockPos mainPos,
        BlockState mainState,
        AbstractMultiPartBlock<P> multiPartBlock
    ) {
        for (P part : multiPartBlock.getParts()) {
            BlockPos partPos = mainPos.offset(multiPartBlock.offsetFrom(mainState, part));
            if (level.getBlockState(partPos).is(multiPartBlock)
                && level.getBlockState(partPos.below()).is(Blocks.STONECUTTER)) {
                return true;
            }
        }
        return false;
    }
}
