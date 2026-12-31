package dev.anvilcraft.plasticraft.event;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.AbstractPlasticEntityBlock;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.entity.PlasticCauldrons;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.adhesive.AdhesiveBondingService;
import dev.anvilcraft.plasticraft.init.PlasticraftTriggers;
import dev.anvilcraft.plasticraft.item.ResinAnvilHammerItem;
import dev.dubhe.anvilcraft.api.event.HammerChangeBlockEvent;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** 树脂铁砧锤在本体铁砧锤流程之外增加的无伤害击退行为。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID)
public final class ResinAnvilHammerEvents {
    private ResinAnvilHammerEvents() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void reboundAdhesiveOnRotate(HammerChangeBlockEvent event) {
        if (!event.isVerified()
            || !event.getOldState().hasProperty(AbstractPlasticEntityBlock.BONDED)
            || !event.getOldState().getValue(AbstractPlasticEntityBlock.BONDED)
            || !(event.getLevel().getBlockEntity(event.getPos()) instanceof BondedEntityBlockEntity bonded)
            || !bonded.isPlastic()
            || !bonded.startHammerDeflection(rotationTarget(bonded, event))) {
            return;
        }
        event.setVerified(false);
        if (event.getLevel() instanceof Level level) {
            level.playSound(
                null,
                event.getPos(),
                SoundEvents.HONEY_BLOCK_SLIDE,
                SoundSource.BLOCKS,
                1.0F,
                1.0F
            );
        }
    }

    private static PlasticEntityOrientation rotationTarget(
        BondedEntityBlockEntity bonded,
        HammerChangeBlockEvent event
    ) {
        PlasticEntityOrientation current = bonded.getPlasticOrientation();
        if (event.getState().hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            Direction longAxis = event.getState().getValue(BlockStateProperties.HORIZONTAL_FACING);
            if (longAxis.getAxis() != current.attachmentFace().getAxis()) {
                return PlasticEntityOrientation.fromLongAxis(current.attachmentFace(), longAxis);
            }
        }
        return new PlasticEntityOrientation(current.attachmentFace(), current.quarterTurn() + 1);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void incomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)
            || !player.isFallFlying()
            || !(player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof ResinAnvilHammerItem)
            || !event.getSource().is(DamageTypes.FLY_INTO_WALL)) {
            return;
        }
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void attackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        ItemStack hammer = player.getMainHandItem();
        if (!(hammer.getItem() instanceof ResinAnvilHammerItem)) return;

        knockbackFromView(event.getTarget(), player);
        player.resetAttackStrengthTicker();
        if (player.level().isClientSide()) return;

        if (PlasticCauldrons.isCauldron(event.getTarget())) {
            event.getTarget().hurt(player.damageSources().playerAttack(player), 0.0F);
            return;
        }

        ResinAnvilHammerItem.triggerAnvilImpact(
            player,
            player.level(),
            event.getTarget().blockPosition()
        );
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void leftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START
            || !(event.getItemStack().getItem() instanceof ResinAnvilHammerItem)) {
            return;
        }
        event.setCanceled(true);
        Player player = event.getEntity();
        ResinAnvilHammerItem.triggerAnvilImpact(player, event.getLevel(), event.getPos());
        recoilBehindView(player);
        if (player instanceof ServerPlayer serverPlayer) {
            PlasticraftTriggers.HAMMER_RECOIL.get().trigger(serverPlayer);
        }
        player.currentImpulseImpactPos = player.position();
        player.setIgnoreFallDamageFromCurrentImpulse(true, player.position());
    }

    /** 反冲沿完整视线的反方向，俯仰角也会影响最终的上下速度。 */
    private static void recoilBehindView(Player player) {
        Vec3 recoil = player.getLookAngle()
            .normalize()
            .scale(-ResinAnvilHammerItem.KNOCKBACK_STRENGTH);
        player.setDeltaMovement(player.getDeltaMovement().scale(0.5D).add(recoil));
        player.needsSync = true;
        player.syncVelocity = true;
    }

    /** 使用原版击退附魔的方向与强度换算：击退 V 对应 5 * 0.5。 */
    private static void knockbackFromView(Entity target, Player attacker) {
        if (target.level().isClientSide()) return;
        Entity knockbackTarget = AdhesiveBondingService.prepareKnockback(
            target,
            ResinAnvilHammerItem.KNOCKBACK_STRENGTH
        );
        float yaw = attacker.getYRot() * Mth.DEG_TO_RAD;
        double directionX = Mth.sin(yaw);
        double directionZ = -Mth.cos(yaw);
        AdhesiveBondingService.applyKnockback(
            knockbackTarget,
            ResinAnvilHammerItem.KNOCKBACK_STRENGTH,
            directionX,
            directionZ
        );
    }
}
