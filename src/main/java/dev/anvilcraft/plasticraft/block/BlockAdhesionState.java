package dev.anvilcraft.plasticraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** 方块直接粘合按面记录。自由涂胶只在支撑方块保存胶斑，接触方块记录支撑方块的相对位置。 */
public record BlockAdhesionState(
    ResourceLocation blockId,
    int blockBondMask,
    int entityBondMask,
    int invisibleMask,
    int anchors,
    List<ResinPatch> patches
) {
    private static final Direction[] FACES = Direction.values();

    public BlockAdhesionState {
        invisibleMask &= blockBondMask | entityBondMask;
        patches = List.copyOf(patches);
    }

    public static BlockAdhesionState empty(BlockState state) {
        return new BlockAdhesionState(BuiltInRegistries.BLOCK.getKey(state.getBlock()), 0, 0, 0, 0, List.of());
    }

    public boolean matches(BlockState state) {
        return this.blockId.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    public @Nullable ResinPatch patch(Direction face, Vec3 offset) {
        for (var patch : this.patches) {
            if (patch.face() == face && patch.offset().equals(offset)) {
                return patch;
            }
        }
        return null;
    }

    /** 保留可用的裸胶查询，已经被正面方块占据的胶斑仍参与其它位置的接触判定。 */
    public boolean hasPatch(Direction face) {
        for (var patch : this.patches) {
            if (patch.face() == face && !patch.touches(face)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasDirectBond(Direction face) {
        return (this.blockBondMask & bit(face)) != 0;
    }

    public boolean hasBlockBond(Direction face) {
        return this.hasDirectBond(face)
            || ((this.anchors | this.contacts()) & ResinPatch.bit(face.getStepX(), face.getStepY(), face.getStepZ())) != 0;
    }

    public boolean hasDirectEntityBond(Direction face) {
        return (this.entityBondMask & bit(face)) != 0;
    }

    public boolean hasEntityBond(Direction face) {
        if (this.hasDirectEntityBond(face)) {
            return true;
        }
        for (var patch : this.patches) {
            if (patch.face() == face && !patch.entities().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public boolean hasDirectAdhesive(Direction face) {
        return ((this.blockBondMask | this.entityBondMask) & bit(face)) != 0;
    }

    public boolean isInvisible(Direction face) {
        return (this.invisibleMask & bit(face)) != 0;
    }

    public boolean hasBlockBonds() {
        return (this.blockBondMask | this.anchors) != 0 || this.contacts() != 0;
    }

    public boolean hasAnyBond() {
        if (this.entityBondMask != 0 || this.hasBlockBonds()) {
            return true;
        }
        for (var patch : this.patches) {
            if (!patch.entities().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public boolean isEmpty() {
        return (this.blockBondMask | this.entityBondMask | this.anchors) == 0 && this.patches.isEmpty();
    }

    int contacts() {
        int mask = 0;
        for (var patch : this.patches) {
            mask |= patch.contacts();
        }
        return mask;
    }

    public boolean linksTo(BlockPos from, BlockPos to) {
        return (this.neighborMask() & ResinPatch.bit(from, to)) != 0;
    }

    private int neighborMask() {
        int mask = this.anchors | this.contacts();
        for (Direction face : FACES) {
            if (this.hasDirectBond(face)) {
                mask |= ResinPatch.bit(face.getStepX(), face.getStepY(), face.getStepZ());
            }
        }
        return mask;
    }

    public List<BlockPos> neighbors(BlockPos pos) {
        int mask = this.neighborMask();
        if (mask == 0) {
            return List.of();
        }
        var result = new ArrayList<BlockPos>(Integer.bitCount(mask));
        for (; mask != 0; mask &= mask - 1) {
            result.add(ResinPatch.neighbor(pos, mask));
        }
        return result;
    }

    BlockAdhesionState withAnchors(int mask) {
        return new BlockAdhesionState(this.blockId, this.blockBondMask, this.entityBondMask, this.invisibleMask, mask, this.patches);
    }

    BlockAdhesionState withPatches(List<ResinPatch> updated) {
        return new BlockAdhesionState(this.blockId, this.blockBondMask, this.entityBondMask, this.invisibleMask, this.anchors, updated);
    }

    BlockAdhesionState withBlockBond(Direction face, boolean bonded) {
        int mask = bonded ? this.blockBondMask | bit(face) : this.blockBondMask & ~bit(face);
        return new BlockAdhesionState(this.blockId, mask, this.entityBondMask, this.invisibleMask, this.anchors, this.patches);
    }

    BlockAdhesionState withEntityBond(Direction face, boolean bonded) {
        int mask = bonded ? this.entityBondMask | bit(face) : this.entityBondMask & ~bit(face);
        return new BlockAdhesionState(this.blockId, this.blockBondMask, mask, this.invisibleMask, this.anchors, this.patches);
    }

    BlockAdhesionState withInvisible(Direction face) {
        return new BlockAdhesionState(this.blockId, this.blockBondMask, this.entityBondMask,
            this.invisibleMask | bit(face), this.anchors, this.patches);
    }

    public CompoundTag save() {
        var tag = new CompoundTag();
        tag.putString("Block", this.blockId.toString());
        tag.putByte("BlockBonds", (byte) this.blockBondMask);
        tag.putByte("EntityBonds", (byte) this.entityBondMask);
        tag.putByte("Invisible", (byte) this.invisibleMask);
        if (this.anchors != 0) {
            tag.putInt("Anchors", this.anchors);
        }
        if (!this.patches.isEmpty()) {
            tag.put("Patches", ResinPatch.CODEC.encodeStart(NbtOps.INSTANCE, this.patches).getOrThrow());
        }
        return tag;
    }

    public static BlockAdhesionState load(CompoundTag tag) {
        return new BlockAdhesionState(
            ResourceLocation.parse(tag.getString("Block")),
            tag.getByte("BlockBonds"),
            tag.getByte("EntityBonds"),
            tag.getByte("Invisible"),
            tag.getInt("Anchors"),
            tag.contains("Patches") ? ResinPatch.CODEC.parse(NbtOps.INSTANCE, tag.get("Patches")).getOrThrow() : List.of()
        );
    }

    private static int bit(Direction face) {
        return 1 << face.get3DDataValue();
    }
}
