package dev.anvilcraft.plasticraft.block;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** 记录一个真实方块六个面上的裸胶、方块粘合和实体粘合。 */
public record BlockAdhesionState(
    Identifier blockId,
    int patchMask,
    int blockBondMask,
    int entityBondMask,
    int invisibleMask,
    Map<Direction, Vec3> offsets
) {
    private static final String TAG_BLOCK = "Block";
    private static final String TAG_PATCHES = "Patches";
    private static final String TAG_BLOCK_BONDS = "BlockBonds";
    private static final String TAG_ENTITY_BONDS = "EntityBonds";
    private static final String TAG_INVISIBLE = "Invisible";
    private static final int FACE_MASK = 0x3F;

    public BlockAdhesionState {
        Objects.requireNonNull(blockId, "blockId");
        patchMask &= FACE_MASK;
        blockBondMask &= FACE_MASK;
        entityBondMask &= FACE_MASK;
        // 裸胶被方块粘合占用后不再作为可再放胶面，但已粘上的实体可以和后来方块化的邻接结构共存。
        patchMask &= ~blockBondMask;
        int occupied = patchMask | blockBondMask | entityBondMask;
        invisibleMask &= occupied;
        if (!offsets.isEmpty()) {
            var active = new EnumMap<Direction, Vec3>(Direction.class);
            offsets.forEach((face, offset) -> {
                if ((occupied & bit(face)) != 0 && !offset.equals(Vec3.ZERO)) {
                    active.put(face, offset);
                }
            });
            offsets = Map.copyOf(active);
        } else {
            offsets = Map.of();
        }
    }

    public BlockAdhesionState(Identifier blockId, int patchMask, int blockBondMask, int entityBondMask) {
        this(blockId, patchMask, blockBondMask, entityBondMask, 0, Map.of());
    }

    public static BlockAdhesionState empty(BlockState state) {
        return new BlockAdhesionState(BuiltInRegistries.BLOCK.getKey(state.getBlock()), 0, 0, 0);
    }

    public boolean matches(BlockState state) {
        return this.blockId.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    public boolean hasPatch(Direction face) {
        return (this.patchMask & bit(face)) != 0;
    }

    public boolean hasBlockBond(Direction face) {
        return (this.blockBondMask & bit(face)) != 0;
    }

    public boolean hasEntityBond(Direction face) {
        return (this.entityBondMask & bit(face)) != 0;
    }

    public boolean hasAdhesive(Direction face) {
        return ((this.patchMask | this.blockBondMask | this.entityBondMask) & bit(face)) != 0;
    }

    public boolean isInvisible(Direction face) {
        return (this.invisibleMask & bit(face)) != 0;
    }

    public boolean hasAnyBond() {
        return (this.blockBondMask | this.entityBondMask) != 0;
    }

    public boolean isEmpty() {
        return (this.patchMask | this.blockBondMask | this.entityBondMask) == 0;
    }

    public Vec3 offset(Direction face) {
        return this.offsets.getOrDefault(face, Vec3.ZERO);
    }

    private Map<Direction, Vec3> withOffset(Direction face, Vec3 offset) {
        if (this.offset(face).equals(offset)) {
            return this.offsets;
        }
        var updated = new EnumMap<Direction, Vec3>(Direction.class);
        updated.putAll(this.offsets);
        updated.put(face, offset);
        return updated;
    }

    public BlockAdhesionState withPatch(Direction face, Vec3 offset) {
        int bit = bit(face);
        if ((this.blockBondMask & bit) != 0) {
            return this;
        }
        return new BlockAdhesionState(
            this.blockId,
            this.patchMask | bit,
            this.blockBondMask,
            this.entityBondMask,
            this.invisibleMask,
            this.withOffset(face, offset)
        );
    }

    public BlockAdhesionState withoutPatch(Direction face) {
        return new BlockAdhesionState(
            this.blockId,
            this.patchMask & ~bit(face),
            this.blockBondMask,
            this.entityBondMask,
            this.invisibleMask,
            this.offsets
        );
    }

    public BlockAdhesionState withBlockBond(Direction face, Vec3 offset) {
        int bit = bit(face);
        return new BlockAdhesionState(
            this.blockId,
            this.patchMask & ~bit,
            this.blockBondMask | bit,
            this.entityBondMask,
            this.invisibleMask,
            this.withOffset(face, offset)
        );
    }

    public BlockAdhesionState withoutBlockBond(Direction face) {
        return new BlockAdhesionState(
            this.blockId,
            this.patchMask,
            this.blockBondMask & ~bit(face),
            this.entityBondMask,
            this.invisibleMask,
            this.offsets
        );
    }

    public BlockAdhesionState withEntityBond(Direction face) {
        int bit = bit(face);
        return new BlockAdhesionState(
            this.blockId,
            this.patchMask,
            this.blockBondMask,
            this.entityBondMask | bit,
            this.invisibleMask,
            this.offsets
        );
    }

    public BlockAdhesionState withoutEntityBond(Direction face) {
        return new BlockAdhesionState(
            this.blockId,
            this.patchMask,
            this.blockBondMask,
            this.entityBondMask & ~bit(face),
            this.invisibleMask,
            this.offsets
        );
    }

    public BlockAdhesionState withInvisible(Direction face) {
        if (!this.hasAdhesive(face)) return this;
        return new BlockAdhesionState(
            this.blockId,
            this.patchMask,
            this.blockBondMask,
            this.entityBondMask,
            this.invisibleMask | bit(face),
            this.offsets
        );
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG_BLOCK, this.blockId.toString());
        tag.putByte(TAG_PATCHES, (byte) this.patchMask);
        tag.putByte(TAG_BLOCK_BONDS, (byte) this.blockBondMask);
        tag.putByte(TAG_ENTITY_BONDS, (byte) this.entityBondMask);
        tag.putByte(TAG_INVISIBLE, (byte) this.invisibleMask);
        this.offsets.forEach((face, offset) -> {
            String key = face.getSerializedName();
            tag.putDouble(key + "X", offset.x);
            tag.putDouble(key + "Y", offset.y);
            tag.putDouble(key + "Z", offset.z);
        });
        return tag;
    }

    public static BlockAdhesionState load(CompoundTag tag) {
        Identifier blockId = Identifier.tryParse(tag.getStringOr(TAG_BLOCK, ""));
        if (blockId == null) blockId = BuiltInRegistries.BLOCK.getDefaultKey();
        var offsets = new EnumMap<Direction, Vec3>(Direction.class);
        for (Direction face : Direction.values()) {
            String key = face.getSerializedName();
            if (tag.contains(key + "X")) {
                offsets.put(face, new Vec3(
                    tag.getDoubleOr(key + "X", 0),
                    tag.getDoubleOr(key + "Y", 0),
                    tag.getDoubleOr(key + "Z", 0)
                ));
            }
        }
        return new BlockAdhesionState(
            blockId,
            tag.getByteOr(TAG_PATCHES, (byte) 0),
            tag.getByteOr(TAG_BLOCK_BONDS, (byte) 0),
            tag.getByteOr(TAG_ENTITY_BONDS, (byte) 0),
            tag.getByteOr(TAG_INVISIBLE, (byte) 0),
            offsets
        );
    }

    private static int bit(Direction face) {
        return 1 << face.get3DDataValue();
    }
}
