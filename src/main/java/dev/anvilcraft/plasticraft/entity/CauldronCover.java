package dev.anvilcraft.plasticraft.entity;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.entity.adhesive.EntityBondManager;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexCollisionResolver;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexShape;
import dev.anvilcraft.plasticraft.entity.physics.PlasticEntityPhysics;
import dev.anvilcraft.plasticraft.init.PlasticraftAttachments;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;

/** 玩家当前顶着的倒扣锅。遮蔽只在锅沿贴地时生效，独立于原版药水和隐身标记。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID)
public record CauldronCover(int potId, boolean hidden) {
    public static final StreamCodec<RegistryFriendlyByteBuf, CauldronCover> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, CauldronCover::potId, ByteBufCodecs.BOOL, CauldronCover::hidden, CauldronCover::new
    );

    static void attach(Player player, int potId) {
        player.setData(PlasticraftAttachments.CAULDRON_COVER, new CauldronCover(potId, false));
    }

    static void detach(Player player, int potId) {
        var cover = player.getExistingDataOrNull(PlasticraftAttachments.CAULDRON_COVER);
        if (cover != null && cover.potId == potId) {
            player.removeData(PlasticraftAttachments.CAULDRON_COVER);
        }
    }

    public static boolean isHidden(Player player) {
        var cover = player.getExistingDataOrNull(PlasticraftAttachments.CAULDRON_COVER);
        return cover != null && cover.hidden;
    }

    static boolean hidesPlayer(Player player, int potId) {
        var cover = player.getExistingDataOrNull(PlasticraftAttachments.CAULDRON_COVER);
        return cover != null && cover.potId == potId && cover.hidden;
    }

    public static Pose adjustPose(Player player, Pose pose) {
        var cover = player.getExistingDataOrNull(PlasticraftAttachments.CAULDRON_COVER);
        if (cover == null) {
            return pose;
        }
        if (!(player.level().getEntity(cover.potId) instanceof AbstractCauldronPlasticEntity pot)
            || EntityBondManager.hasBonds(pot)
            || !pot.carriesOnHead(player, player.getBoundingBox())) {
            if (!player.level().isClientSide()) {
                detach(player, cover.potId);
            }
            return pose;
        }
        boolean hide = (pose == Pose.CROUCHING || pose == Pose.SWIMMING && !player.isSwimming())
            && player.isShiftKeyDown() && player.onGround()
            && !player.isPassenger() && !player.getAbilities().flying && !player.isSpectator();
        double drop = pot.getBoundingBox().minY - player.getY();
        if (hide && (!cover.hidden || Math.abs(drop) > PlasticEntityPhysics.FACE_EPSILON)) {
            AABB prone = player.getDimensions(Pose.SWIMMING).makeBoundingBox(player.position()).move(0, drop, 0);
            hide = drop >= -PlasticEntityPhysics.FACE_EPSILON && pot.openingContains(prone)
                && !PlasticConvexCollisionResolver.intersects(
                    PlasticConvexShape.box(prone.deflate(PlasticEntityPhysics.FACE_EPSILON)),
                    pot.plasticraft$getCollisionBox().convexComponents()
                )
                && pot.moveForPose(player, -drop);
        }
        if (!player.level().isClientSide() && cover.hidden != hide) {
            player.setData(PlasticraftAttachments.CAULDRON_COVER, new CauldronCover(cover.potId, hide));
            if (hide) {
                forgetTarget(player);
            }
        }
        return hide ? Pose.SWIMMING : pose;
    }

    @SubscribeEvent
    public static void preventRetargeting(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof Player player && isHidden(player)) {
            event.setCanceled(true);
        }
    }

    private static void forgetTarget(Player player) {
        for (Mob mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(48))) {
            var brain = mob.getBrain();
            boolean attacking = mob.getTargetUnchecked() == player || brain.isMemoryValue(MemoryModuleType.ATTACK_TARGET, player);
            if (attacking) {
                mob.setTarget(null);
                brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
                brain.eraseMemory(MemoryModuleType.WALK_TARGET);
                mob.getNavigation().stop();
            }
            if (mob.getLastHurtByMob() == player) {
                mob.setLastHurtByMob(null);
            }
            if (brain.isMemoryValue(MemoryModuleType.HURT_BY_ENTITY, player)) {
                brain.eraseMemory(MemoryModuleType.HURT_BY_ENTITY);
                brain.eraseMemory(MemoryModuleType.HURT_BY);
            }
            if (brain.isMemoryValue(MemoryModuleType.ANGRY_AT, player.getUUID())) {
                brain.eraseMemory(MemoryModuleType.ANGRY_AT);
            }
            if (mob instanceof NeutralMob neutral) {
                var angryAt = neutral.getPersistentAngerTarget();
                if (angryAt != null && angryAt.matches(player)) {
                    neutral.setPersistentAngerTarget(null);
                    neutral.setPersistentAngerEndTime(NeutralMob.NO_ANGER_END_TIME);
                }
            }
            if (mob instanceof Warden warden) {
                warden.clearAnger(player);
                if (brain.isMemoryValue(MemoryModuleType.ROAR_TARGET, player)) {
                    brain.eraseMemory(MemoryModuleType.ROAR_TARGET);
                }
            }
        }
    }
}
