package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.entity.adhesive.AdhesiveBondingService;
import dev.anvilcraft.plasticraft.entity.adhesive.SurfaceAdhesiveService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 涂胶提交方块命中点，拆胶提交胶斑命中点和胶斑偏移，避免同步延迟导致误涂。 */
public record AdhesivePlacePatchPacket(
    InteractionHand hand,
    BlockHitResult hit,
    boolean free,
    @Nullable Vec3 removalOffset
) implements IServerboundPacket {
    public static final Type<AdhesivePlacePatchPacket> TYPE = IPacket.type(
        AnvilcraftPlasticraft.of("adhesive_place_patch")
    );
    public static final StreamCodec<FriendlyByteBuf, AdhesivePlacePatchPacket> STREAM_CODEC = StreamCodec.of(
        (buffer, packet) -> {
            buffer.writeEnum(packet.hand);
            BlockHitResult.STREAM_CODEC.encode(buffer, packet.hit);
            buffer.writeBoolean(packet.free);
            buffer.writeNullable(packet.removalOffset, Vec3.STREAM_CODEC);
        },
        buffer -> new AdhesivePlacePatchPacket(
            buffer.readEnum(InteractionHand.class), BlockHitResult.STREAM_CODEC.decode(buffer),
            buffer.readBoolean(), buffer.readNullable(Vec3.STREAM_CODEC)
        )
    );

    public AdhesivePlacePatchPacket(InteractionHand hand, BlockHitResult hit, boolean free) {
        this(hand, hit, free, null);
    }

    public AdhesivePlacePatchPacket(InteractionHand hand, SurfaceAdhesiveService.PatchHit target) {
        this(hand, new BlockHitResult(target.point(), target.patch().face(), target.pos(), false), false, target.patch().offset());
    }

    @Override
    public Type<AdhesivePlacePatchPacket> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        var eye = player.getEyePosition();
        var delta = hit.getLocation().subtract(eye);
        double reach = player.blockInteractionRange() + 0.01;
        if (!Double.isFinite(delta.lengthSqr()) || delta.lengthSqr() > reach * reach || player.isSpectator()) {
            return;
        }
        // 用服务端的方块轮廓重新求交，避免胶斑悬空或穿过遮挡。
        var actual = player.level().clip(new ClipContext(eye, hit.getLocation().add(delta.normalize().scale(0.01)),
            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        var target = SurfaceAdhesiveService.pick(player.level(), eye, actual.getLocation());
        if (this.removalOffset != null) {
            if (target != null && target.pos().equals(this.hit.getBlockPos()) && target.patch().face() == this.hit.getDirection()
                && target.patch().offset().equals(this.removalOffset) && target.point().distanceToSqr(this.hit.getLocation()) < 1e-5) {
                AdhesiveBondingService.reclaimPatch(player, this.hand, target);
            }
            return;
        }
        if (target != null || actual.getType() != HitResult.Type.BLOCK || !actual.getBlockPos().equals(hit.getBlockPos())
            || actual.getDirection() != hit.getDirection() || actual.getLocation().distanceToSqr(hit.getLocation()) > 1e-5) {
            return;
        }
        AdhesiveBondingService.placePatch(player, hand, actual.getBlockPos(), actual.getDirection(),
            SurfaceAdhesiveService.offset(actual, free));
    }
}
