package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.init.PlasticraftAttachments;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;

/** 只同步放置角度，方块和实体的贴放仍由服务端读取手中印品。 */
public record ImprintRotationPacket(int degrees) implements IServerboundPacket {
    public static final Type<ImprintRotationPacket> TYPE = IPacket.type(AnvilcraftPlasticraft.of("imprint_rotation"));
    public static final StreamCodec<ByteBuf, ImprintRotationPacket> STREAM_CODEC =
        ByteBufCodecs.VAR_INT.map(ImprintRotationPacket::new, ImprintRotationPacket::degrees);

    @Override
    public Type<ImprintRotationPacket> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        if (this.degrees >= 0 && this.degrees < 360) {
            player.setData(PlasticraftAttachments.IMPRINT_ROTATION, this.degrees);
        }
    }
}
