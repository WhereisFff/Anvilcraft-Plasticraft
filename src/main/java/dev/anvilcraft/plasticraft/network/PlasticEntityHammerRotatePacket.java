package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.codec.StreamCodecUtil;
import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.dubhe.anvilcraft.item.tool.AnvilHammerItem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** 铁砧锤轮盘同时指定塑料实体的附着面和面内角度。 */
public record PlasticEntityHammerRotatePacket(
    int entityId,
    InteractionHand hand,
    byte orientation
) implements IServerboundPacket {
    public static final Type<PlasticEntityHammerRotatePacket> TYPE = IPacket.type(
        AnvilcraftPlasticraft.of("plastic_entity_hammer_rotate")
    );
    public static final StreamCodec<ByteBuf, PlasticEntityHammerRotatePacket> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT,
        PlasticEntityHammerRotatePacket::entityId,
        StreamCodecUtil.enumStreamCodec(InteractionHand.class),
        PlasticEntityHammerRotatePacket::hand,
        ByteBufCodecs.BYTE,
        PlasticEntityHammerRotatePacket::orientation,
        PlasticEntityHammerRotatePacket::new
    );

    @Override
    public Type<PlasticEntityHammerRotatePacket> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        Entity target = player.level().getEntity(this.entityId);
        if (!PlasticEntityOrientation.isValidPacked(this.orientation)
            || !(target instanceof AbstractPlasticEntity plasticEntity)
            || !target.isAlive()
            || !plasticEntity.supportsAnvilHammerOrientationMenu()
            || !player.isWithinEntityInteractionRange(target, 0.0D)
            || !(player.getItemInHand(this.hand).getItem() instanceof AnvilHammerItem)) {
            return;
        }
        plasticEntity.plasticraft$rotateWithHammer(player, this.hand, PlasticEntityOrientation.unpack(this.orientation));
    }
}
