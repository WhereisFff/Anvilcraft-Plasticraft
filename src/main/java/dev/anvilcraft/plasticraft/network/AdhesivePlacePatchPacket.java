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

/** 请求在指定方块面留下一个等待粘合的高粘性树脂胶点。 */
public record AdhesivePlacePatchPacket(
    InteractionHand hand,
    BlockHitResult hit,
    boolean free
) implements IServerboundPacket {
    public static final Type<AdhesivePlacePatchPacket> TYPE = IPacket.type(
        AnvilcraftPlasticraft.of("adhesive_place_patch")
    );
    public static final StreamCodec<FriendlyByteBuf, AdhesivePlacePatchPacket> STREAM_CODEC = StreamCodec.of(
        (buffer, packet) -> {
            buffer.writeEnum(packet.hand);
            BlockHitResult.STREAM_CODEC.encode(buffer, packet.hit);
            buffer.writeBoolean(packet.free);
        },
        buffer -> new AdhesivePlacePatchPacket(buffer.readEnum(InteractionHand.class), BlockHitResult.STREAM_CODEC.decode(buffer), buffer.readBoolean())
    );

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
        if (actual.getType() != HitResult.Type.BLOCK || !actual.getBlockPos().equals(hit.getBlockPos())
            || actual.getDirection() != hit.getDirection() || actual.getLocation().distanceToSqr(hit.getLocation()) > 1e-5) {
            return;
        }
        AdhesiveBondingService.placePatch(player, hand, actual.getBlockPos(), actual.getDirection(),
            SurfaceAdhesiveService.offset(actual, free));
    }
}
