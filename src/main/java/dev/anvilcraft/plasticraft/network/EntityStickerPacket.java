package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.imprint.EntityStickerTarget;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 客户端只指定宿主、平面和切向偏移，双方命中同一平面时才允许修改。 */
public record EntityStickerPacket(int entityId, @Nullable BlockPos anchor, InteractionHand hand, EntitySticker.Plane plane,
                                 double offsetRight, double offsetDown, boolean snap, boolean scrape) implements IServerboundPacket {
    public static final Type<EntityStickerPacket> TYPE = IPacket.type(AnvilcraftPlasticraft.of("entity_sticker"));
    public static final StreamCodec<FriendlyByteBuf, EntityStickerPacket> STREAM_CODEC = StreamCodec.of(
        (buffer, packet) -> {
            buffer.writeVarInt(packet.entityId);
            buffer.writeNullable(packet.anchor, (buf, pos) -> buf.writeBlockPos(pos));
            buffer.writeEnum(packet.hand);
            Vec3.STREAM_CODEC.encode(buffer, packet.plane.normal());
            buffer.writeDouble(packet.plane.depth());
            buffer.writeDouble(packet.offsetRight);
            buffer.writeDouble(packet.offsetDown);
            buffer.writeBoolean(packet.snap);
            buffer.writeBoolean(packet.scrape);
        },
        buffer -> new EntityStickerPacket(buffer.readVarInt(), buffer.readNullable(buf -> buf.readBlockPos()),
            buffer.readEnum(InteractionHand.class), new EntitySticker.Plane(Vec3.STREAM_CODEC.decode(buffer), buffer.readDouble()),
            buffer.readDouble(), buffer.readDouble(), buffer.readBoolean(), buffer.readBoolean())
    );

    @Override
    public Type<EntityStickerPacket> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        if (player.getItemInHand(hand).is(ItemTags.AXES) != scrape) {
            return;
        }
        var level = player.level();
        if (anchor == null) {
            if (level.getEntity(entityId) instanceof AbstractPlasticEntity plastic) {
                new EntityStickerTarget(plastic, null).use(player, hand, offsetRight, offsetDown, snap, plane);
            }
        } else if (level.hasChunkAt(anchor) && level.getBlockEntity(anchor) instanceof BondedEntityBlockEntity block
            && block.getOrCreateRenderEntity() instanceof AbstractPlasticEntity plastic) {
            new EntityStickerTarget(plastic, block).use(player, hand, offsetRight, offsetDown, snap, plane);
        }
    }
}
