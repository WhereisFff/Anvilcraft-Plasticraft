package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.init.PlasticraftParticles;
import dev.anvilcraft.plasticraft.mixin.VillagerExperienceAccessor;
import dev.anvilcraft.plasticraft.network.GasEnvironmentPacket;
import dev.anvilcraft.plasticraft.recipe.GasEnvironment.Volume;
import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.init.block.ModFluidTags;
import dev.dubhe.anvilcraft.init.block.ModFluids;
import dev.dubhe.anvilcraft.init.item.ModItemTags;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** 汇总同一锅在同一游戏刻的实际排气，所有世界效果都查询交叠处胜出的环境。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID)
public final class EscapingVaporEffects {
    private static final Map<ServerLevel, EscapingVaporEffects> LEVELS = new WeakHashMap<>();
    private final Map<Source, Cloud> clouds = new HashMap<>();
    private final Long2ObjectOpenHashMap<List<Cloud>> chunks = new Long2ObjectOpenHashMap<>();
    private boolean dirty;
    private static final int ABSORPTION_MB_PER_TICK = 1;
    private static final String PLAYER_REMAINDER = "anvilcraftplasticraft_player_gaseous_experience_remainder";
    private static final String VILLAGER_REMAINDER = "anvilcraftplasticraft_villager_gaseous_experience_remainder";
    private static final int VILLAGER_XP_COST = 256;

    private EscapingVaporEffects() {
    }

    private record Source(BlockPos pos, GasEnvironment gas) {
    }

    private static final class Cloud {
        private Volume volume;
        private @Nullable Volume sent;
        private long tick;
        private @Nullable BlockPos flame;

        private Cloud(Volume volume, long tick) {
            this.volume = volume;
            this.tick = tick;
        }
    }

    static void release(ServerLevel level, BlockPos source, BlockPos center, GasEnvironment gas, int amount) {
        long time = level.getGameTime();
        var field = LEVELS.computeIfAbsent(level, ignored -> new EscapingVaporEffects());
        var key = new Source(source.immutable(), gas);
        var cloud = field.clouds.get(key);
        if (cloud == null) {
            field.dirty = true;
            field.clouds.put(key, new Cloud(new Volume(center.immutable(), gas, amount), time));
            return;
        }
        if (cloud.tick == time) {
            amount = (int) Math.min(Integer.MAX_VALUE, (long) amount + cloud.volume.rate());
        }
        if (amount != cloud.volume.rate() || !center.equals(cloud.volume.center())) {
            var updated = new Volume(center.immutable(), gas, amount);
            field.dirty |= !center.equals(cloud.volume.center()) || updated.radius() != cloud.volume.radius();
            cloud.volume = updated;
        }
        cloud.tick = time;
    }

    static @Nullable GasEnvironment at(ServerLevel level, BlockPos pos) {
        var cloud = strongest(level, pos);
        return cloud == null ? null : cloud.volume.gas();
    }

    private static @Nullable Cloud strongest(ServerLevel level, BlockPos pos) {
        var field = LEVELS.get(level);
        if (field == null) {
            return null;
        }
        if (field.dirty) {
            field.indexChunks();
        }
        var nearby = field.chunks.get(ChunkPos.asLong(pos));
        if (nearby == null) {
            return null;
        }
        Cloud winner = null;
        for (var cloud : nearby) {
            if (cloud.volume.covers(pos) && (winner == null || cloud.volume.outranks(winner.volume))) {
                winner = cloud;
            }
        }
        return winner;
    }

    private void indexChunks() {
        chunks.clear();
        for (var cloud : clouds.values()) {
            var center = cloud.volume.center();
            int r = cloud.volume.radius();
            for (int x = (center.getX() - r) >> 4; x <= (center.getX() + r) >> 4; x++) {
                for (int z = (center.getZ() - r) >> 4; z <= (center.getZ() + r) >> 4; z++) {
                    chunks.computeIfAbsent(ChunkPos.asLong(x, z), ignored -> new ArrayList<>()).add(cloud);
                }
            }
        }
        dirty = false;
    }

    @SubscribeEvent
    public static void sendChunk(ChunkWatchEvent.Sent event) {
        var field = LEVELS.get(event.getLevel());
        if (field == null) {
            return;
        }
        for (var pos : event.getChunk().getBlockEntities().keySet()) {
            for (var gas : GasEnvironment.values()) {
                var cloud = field.clouds.get(new Source(pos, gas));
                if (cloud != null && cloud.sent != null) {
                    PacketDistributor.sendToPlayer(event.getPlayer(),
                        new GasEnvironmentPacket(pos, cloud.sent.center(), gas, cloud.sent.rate()));
                }
            }
        }
    }

    // 实体先于锅的方块实体更新。上刻排气保留到本刻全部锅处理结束，避免每刻出现判定空档。
    @SubscribeEvent
    public static void afterServerTick(ServerTickEvent.Post event) {
        if (LEVELS.isEmpty()) {
            return;
        }
        for (var level : event.getServer().getAllLevels()) {
            var field = LEVELS.get(level);
            if (field != null) {
                field.finishTick(level);
            }
        }
    }

    private void finishTick(ServerLevel level) {
        long time = level.getGameTime();
        dirty |= clouds.entrySet().removeIf(entry -> {
            var cloud = entry.getValue();
            var source = entry.getKey();
            var volume = cloud.volume;
            boolean active = cloud.tick == time && volume.radius() > 0;
            if (active ? !volume.equals(cloud.sent) : cloud.sent != null) {
                PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(source.pos()),
                    new GasEnvironmentPacket(source.pos(), volume.center(), source.gas(), active ? volume.rate() : 0));
                cloud.sent = active ? volume : null;
            }
            return !active;
        });
        if (clouds.isEmpty()) {
            LEVELS.remove(level);
            return;
        }
        for (var cloud : clouds.values()) {
            Volume volume = cloud.volume;
            if (volume.gas() == GasEnvironment.WATER) {
                extinguish(level, volume);
            } else if (cloud.flame != null) {
                if (volume.covers(cloud.flame) && GasEnvironment.OIL.contains(level, cloud.flame)) {
                    emitFlames(level, cloud.flame);
                } else {
                    cloud.flame = null;
                }
            }
        }
    }

    @SubscribeEvent
    public static void amplifyExperience(PlayerXpEvent.XpChange event) {
        event.setAmount(amplify(event.getEntity(), event.getAmount()));
    }

    public static int amplify(Player player, int points) {
        // 禁止无限经验液时，释放再吸收也不能通过经验雾增殖经验。
        if (points <= 0 || player.isSpectator() || !(player.level() instanceof ServerLevel level)
            || ModFluids.EXP_FLUID.is(ModFluidTags.CANNOT_BE_INFINITE)
            || !GasEnvironment.EXPERIENCE.contains(level, player.blockPosition())) {
            return points;
        }
        // 两次等概率抽取形成 1:2:3:2:1 的权重。随机舍入让单点经验也能获得等比例收益。
        var random = player.getRandom();
        int quarters = random.nextInt(3) + random.nextInt(3);
        long bonus = ((long) points * quarters + random.nextInt(4)) / 4;
        return (int) Math.min(Integer.MAX_VALUE, points + bonus);
    }

    public static void tickEntity(Entity entity) {
        if (!(entity.level() instanceof ServerLevel level) || !LEVELS.containsKey(level)) {
            return;
        }
        if (!entity.isOnFire() && !(entity instanceof Player) && !(entity instanceof Villager) && !(entity instanceof ItemEntity)) {
            return;
        }
        GasEnvironment gas = at(level, entity.blockPosition());
        if (gas == GasEnvironment.WATER && entity.isOnFire()) {
            entity.clearFire();
        } else if (gas == GasEnvironment.EXPERIENCE && entity.isAlive()) {
            if (entity instanceof Player player && !player.isSpectator()) {
                absorbExperience(player);
            } else if (entity instanceof Villager villager) {
                trainVillager(level, villager);
            }
        } else if (gas == GasEnvironment.OIL) {
            tryIgniteOilVapor(entity);
        }
    }

    private static void absorbExperience(Player player) {
        // 按桶容量保留不足一点的经验，避免逐刻取整丢失收益。
        var data = player.getPersistentData();
        int total = data.getInt(PLAYER_REMAINDER) + ABSORPTION_MB_PER_TICK * AnvilCraft.CONFIG.world.expFluidXpPerBlock;
        data.putInt(PLAYER_REMAINDER, total % FluidType.BUCKET_VOLUME);
        if (total >= FluidType.BUCKET_VOLUME) {
            player.giveExperiencePoints(total / FluidType.BUCKET_VOLUME);
        }
    }

    private static void trainVillager(ServerLevel level, Villager villager) {
        var info = villager.getVillagerData();
        if (villager.isBaby() || info.getProfession() == VillagerProfession.NONE
            || info.getProfession() == VillagerProfession.NITWIT || !VillagerData.canLevelUp(info.getLevel())) {
            return;
        }
        var data = villager.getPersistentData();
        int total = data.getInt(VILLAGER_REMAINDER) + ABSORPTION_MB_PER_TICK;
        data.putInt(VILLAGER_REMAINDER, total % VILLAGER_XP_COST);
        if (total >= VILLAGER_XP_COST) {
            villager.setVillagerXp(villager.getVillagerXp() + total / VILLAGER_XP_COST);
            if (villager.getVillagerXp() >= VillagerData.getMaxXpPerLevel(info.getLevel())) {
                ((VillagerExperienceAccessor) villager).plasticraft$increaseMerchantCareer();
            }
        }
    }

    private static boolean burning(BlockState state) {
        return state.getBlock() instanceof BaseFireBlock || state.is(BlockTags.FIRE)
            || state.getBlock() instanceof CampfireBlock && state.getValue(BlockStateProperties.LIT)
            || AbstractCandleBlock.isLit(state);
    }

    private static void extinguish(ServerLevel level, Volume volume) {
        int r = volume.radius();
        var min = volume.center().offset(-r, -r, -r);
        var max = volume.center().offset(r, r, r);
        // 先查看已加载区段的调色板，跳过没有火源的区域，避免气体使邻近区块加载。
        for (int x = min.getX() >> 4; x <= max.getX() >> 4; x++) {
            for (int z = min.getZ() >> 4; z <= max.getZ() >> 4; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                int bottom = Math.max(0, chunk.getSectionIndex(min.getY()));
                int top = Math.min(chunk.getSections().length - 1, chunk.getSectionIndex(max.getY()));
                for (int i = bottom; i <= top; i++) {
                    var section = chunk.getSection(i);
                    if (section.hasOnlyAir() || !section.maybeHas(EscapingVaporEffects::burning)) {
                        continue;
                    }
                    int y = chunk.getSectionYFromSectionIndex(i) << 4;
                    for (var pos : BlockPos.betweenClosed(
                        Math.max(min.getX(), x << 4), Math.max(min.getY(), y), Math.max(min.getZ(), z << 4),
                        Math.min(max.getX(), (x << 4) + 15), Math.min(max.getY(), y + 15), Math.min(max.getZ(), (z << 4) + 15)
                    )) {
                        var state = chunk.getBlockState(pos);
                        if (!state.isAir() && burning(state) && GasEnvironment.WATER.contains(level, pos)) {
                            extinguishBlock(level, pos.immutable(), state);
                        }
                    }
                }
            }
        }
    }

    private static void extinguishBlock(ServerLevel level, BlockPos pos, BlockState state) {
        if (AbstractCandleBlock.isLit(state)) {
            AbstractCandleBlock.extinguish(null, state, level, pos);
            return;
        }
        if (state.getBlock() instanceof CampfireBlock) {
            CampfireBlock.dowse(null, level, pos, state);
            level.setBlockAndUpdate(pos, state.setValue(BlockStateProperties.LIT, false));
        } else {
            level.removeBlock(pos, false);
        }
        level.playSound(null, pos, SoundEvents.GENERIC_EXTINGUISH_FIRE, SoundSource.BLOCKS, 1, 1);
    }

    public static boolean isOilVaporIgnited(ServerLevel level, BlockPos sourcePos) {
        var field = LEVELS.get(level);
        var cloud = field == null ? null : field.clouds.get(new Source(sourcePos, GasEnvironment.OIL));
        return cloud != null && cloud.flame != null && GasEnvironment.OIL.contains(level, cloud.flame);
    }

    public static boolean igniteOilVapor(ServerLevel level, Vec3 position) {
        var cloud = strongest(level, BlockPos.containing(position));
        if (cloud == null || cloud.flame != null || cloud.volume.gas() != GasEnvironment.OIL) {
            return false;
        }
        cloud.flame = BlockPos.containing(position);
        emitFlames(level, cloud.flame);
        return true;
    }

    private static void emitFlames(ServerLevel level, BlockPos pos) {
        Vec3 center = Vec3.atBottomCenterOf(pos);
        level.sendParticles(PlasticraftParticles.GASEOUS_OIL_FLAME.get(),
            center.x, center.y + 0.03, center.z, 0, 0.34, 1, level.getRandom().nextDouble(), 1);
    }

    public static void rightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        ItemStack stack = event.getItemStack();
        boolean flintAndSteel = stack.is(Items.FLINT_AND_STEEL);
        boolean fireCharge = stack.is(Items.FIRE_CHARGE);
        if (!flintAndSteel && !fireCharge || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (!igniteOilVapor(level, event.getHitVec().getLocation())) {
            return;
        }

        Player player = event.getEntity();
        if (flintAndSteel) {
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
        } else if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        level.playSound(
            null,
            event.getPos(),
            flintAndSteel ? SoundEvents.FLINTANDSTEEL_USE : SoundEvents.FIRECHARGE_USE,
            SoundSource.BLOCKS,
            1,
            1
        );
        level.gameEvent(player, GameEvent.BLOCK_CHANGE, event.getHitVec().getLocation());
        event.setCancellationResult(InteractionResult.CONSUME);
        event.setCanceled(true);
    }

    private static void tryIgniteOilVapor(Entity entity) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        ItemEntity item = entity instanceof ItemEntity itemEntity ? itemEntity : null;
        boolean consumedStarter = item != null && item.getItem().is(ModItemTags.FIRE_STARTER);
        boolean reusableStarter = item != null && item.getItem().is(ModItemTags.UNBROKEN_FIRE_STARTER);
        if (!entity.isOnFire() && !consumedStarter && !reusableStarter) {
            return;
        }
        if (!igniteOilVapor(level, entity.position()) || !consumedStarter || item == null) {
            return;
        }
        item.getItem().shrink(1);
        if (item.getItem().isEmpty()) {
            item.discard();
        }
    }
}
