package dev.anvilcraft.plasticraft.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Objects;

/**
 * 可移动塑料制品共用的离散朝向和放置几何。
 * 附着面是被点击面的外法线：模型局部向上方向沿此外法线，
 * 模型底部则指回支撑方块。
 *
 * @param attachmentFace 被点击的面，也是模型局部向上方向对应的世界方向
 * @param quarterTurn    绕模型局部向上方向顺时针旋转的四分之一圈数，归一化到 {@code [0, 3]}
 */
public record PlasticEntityOrientation(Direction attachmentFace, int quarterTurn) {
    public static final Codec<PlasticEntityOrientation> CODEC = Codec.BYTE.comapFlatMap(
        packed -> isValidPacked(packed) ? DataResult.success(unpack(packed)) : DataResult.error(() -> "Invalid plastic orientation"),
        PlasticEntityOrientation::pack
    );
    public static final StreamCodec<ByteBuf, PlasticEntityOrientation> STREAM_CODEC =
        ByteBufCodecs.BYTE.map(PlasticEntityOrientation::unpack, PlasticEntityOrientation::pack);

    public static final PlasticEntityOrientation DEFAULT = new PlasticEntityOrientation(Direction.UP, 0);
    public static final double ATTACHMENT_INSET = 0.0D;

    private static final int FACE_MASK = 0b111;
    private static final int TURN_SHIFT = 3;
    private static final int TURN_MASK = 0b11;
    private static final int PACKED_MASK = FACE_MASK | (TURN_MASK << TURN_SHIFT);
    private static final double HIT_CENTER_EPSILON = 1.0E-7D;
    /** 朝向只有 24 种，解码走查表可以让实体每帧的朝向问询完全不产生分配。 */
    private static final PlasticEntityOrientation[] BY_PACKED = createPackedTable();

    public PlasticEntityOrientation {
        Objects.requireNonNull(attachmentFace, "attachmentFace");
        quarterTurn = Math.floorMod(quarterTurn, 4);
    }

    /**
     * 为玩家创建符合直觉的放置朝向。在地面和天花板上，此朝向与原版铁砧放置完全一致：
     * 长轴为玩家水平方向顺时针旋转后的方向。在墙面上，当屏幕右侧方向与墙面相切时使用该方向，
     * 否则长轴保持竖直。
     */
    public static PlasticEntityOrientation forPlacement(Direction attachmentFace, Player player) {
        Direction playerDirection = player == null ? Direction.NORTH : player.getDirection();
        return forPlacement(attachmentFace, playerDirection);
    }

    public static PlasticEntityOrientation forPlacement(
        Direction attachmentFace,
        Direction playerHorizontalDirection
    ) {
        Objects.requireNonNull(attachmentFace, "attachmentFace");
        Objects.requireNonNull(playerHorizontalDirection, "playerHorizontalDirection");

        Direction horizontalDirection = playerHorizontalDirection.getAxis() == Direction.Axis.Y
            ? Direction.NORTH
            : playerHorizontalDirection;
        Direction preferredLongAxis = horizontalDirection.getClockWise();
        if (preferredLongAxis.getAxis() == attachmentFace.getAxis()) {
            preferredLongAxis = Direction.UP;
        }
        return fromLongAxis(attachmentFace, preferredLongAxis);
    }

    /**
     * 以被点击面的两条对角线划分四个面内朝向，命中点靠近哪条边，模型长轴就朝向哪条边。
     * 正中心没有唯一分区，因此沿用玩家朝向作为稳定回退。
     */
    public static PlasticEntityOrientation forPlacement(BlockHitResult hit, Player player) {
        Objects.requireNonNull(hit, "hit");
        Direction attachmentFace = hit.getDirection();
        Vec3 faceOffset = hit.getLocation().subtract(Vec3.atCenterOf(hit.getBlockPos()));
        Direction zeroTurnAxis = zeroTurnLongAxis(attachmentFace);
        Direction quarterTurnAxis = rotateClockwise(attachmentFace, zeroTurnAxis);
        double zeroTurnOffset = componentAlong(faceOffset, zeroTurnAxis);
        double quarterTurnOffset = componentAlong(faceOffset, quarterTurnAxis);
        double zeroTurnDistance = Math.abs(zeroTurnOffset);
        double quarterTurnDistance = Math.abs(quarterTurnOffset);
        if (Math.max(zeroTurnDistance, quarterTurnDistance) <= HIT_CENTER_EPSILON) {
            return forPlacement(attachmentFace, player);
        }

        Direction longAxis = zeroTurnDistance >= quarterTurnDistance
            ? directionForOffset(zeroTurnAxis, zeroTurnOffset)
            : directionForOffset(quarterTurnAxis, quarterTurnOffset);
        return fromLongAxis(attachmentFace, longAxis);
    }

    /** 根据期望长轴创建四种有效平面内旋转之一。 */
    public static PlasticEntityOrientation fromLongAxis(Direction attachmentFace, Direction longAxis) {
        Objects.requireNonNull(attachmentFace, "attachmentFace");
        Objects.requireNonNull(longAxis, "longAxis");
        if (attachmentFace.getAxis() == longAxis.getAxis()) {
            throw new IllegalArgumentException("Long axis must be perpendicular to the attachment face");
        }

        Direction candidate = zeroTurnLongAxis(attachmentFace);
        for (int turn = 0; turn < 4; turn++) {
            if (candidate == longAxis) {
                return new PlasticEntityOrientation(attachmentFace, turn);
            }
            candidate = rotateClockwise(attachmentFace, candidate);
        }
        throw new IllegalArgumentException("Long axis is not a cardinal direction in the attachment plane");
    }

    /** 迁移仅适用于地面的旧表示，其中水平朝向就是渲染后的长轴。 */
    public static PlasticEntityOrientation fromLegacyState(BlockState state) {
        if (state == null || !state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return DEFAULT;
        }
        return fromLongAxis(Direction.UP, state.getValue(BlockStateProperties.HORIZONTAL_FACING));
    }

    /** 将此朝向的水平部分映射给旧方块状态使用方。 */
    public BlockState applyToState(BlockState state) {
        Objects.requireNonNull(state, "state");
        Direction longAxis = this.longAxis();
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
            && longAxis.getAxis() != Direction.Axis.Y) {
            return state.setValue(BlockStateProperties.HORIZONTAL_FACING, longAxis);
        }
        return state;
    }

    /** 模型局部 Z 轴正方向对应的世界方向。 */
    public Direction longAxis() {
        Direction result = zeroTurnLongAxis(this.attachmentFace);
        for (int turn = 0; turn < this.quarterTurn; turn++) {
            result = rotateClockwise(this.attachmentFace, result);
        }
        return result;
    }

    /** 模型局部 X 轴正方向对应的世界方向。 */
    public Direction orthogonalAxis() {
        return cross(this.attachmentFace, this.longAxis());
    }

    /** 强调局部 X 轴是补全模型基底所用叉积结果的别名。 */
    public Direction crossAxis() {
        return this.orthogonalAxis();
    }

    /** 将模型局部六方向转换为当前朝向下的世界方向。 */
    public Direction worldDirection(Direction localDirection) {
        Objects.requireNonNull(localDirection, "localDirection");
        return switch (localDirection) {
            case EAST -> this.orthogonalAxis();
            case WEST -> this.orthogonalAxis().getOpposite();
            case UP -> this.attachmentFace;
            case DOWN -> this.attachmentFace.getOpposite();
            case SOUTH -> this.longAxis();
            case NORTH -> this.longAxis().getOpposite();
        };
    }

    /** 将世界六方向转换为当前朝向下对应的模型局部方向。 */
    public Direction localDirection(Direction worldDirection) {
        Objects.requireNonNull(worldDirection, "worldDirection");
        for (Direction localDirection : Direction.values()) {
            if (this.worldDirection(localDirection) == worldDirection) return localDirection;
        }
        throw new IllegalArgumentException("World direction does not map to a local face");
    }

    /**
     * 将 24 种朝向打包到五个位中。低三位是原版三维方向 ID，
     * 随后的两位是四分之一圈旋转数。
     */
    public byte pack() {
        return (byte) (this.attachmentFace.get3DDataValue() | (this.quarterTurn << TURN_SHIFT));
    }

    public static boolean isValidPacked(byte packed) {
        return packed >= 0 && packed < BY_PACKED.length && BY_PACKED[packed] != null;
    }

    /** 解码网络数据，遇到保留值或无效值时返回标准默认值。 */
    public static PlasticEntityOrientation unpack(byte packed) {
        return unpack(Byte.toUnsignedInt(packed));
    }

    public static PlasticEntityOrientation unpack(int packed) {
        if ((packed & ~PACKED_MASK) != 0) {
            return DEFAULT;
        }
        PlasticEntityOrientation orientation = BY_PACKED[packed];
        return orientation == null ? DEFAULT : orientation;
    }

    private static PlasticEntityOrientation[] createPackedTable() {
        PlasticEntityOrientation[] table = new PlasticEntityOrientation[PACKED_MASK + 1];
        for (Direction attachmentFace : Direction.values()) {
            for (int quarterTurn = 0; quarterTurn < 4; quarterTurn++) {
                PlasticEntityOrientation orientation =
                    new PlasticEntityOrientation(attachmentFace, quarterTurn);
                table[Byte.toUnsignedInt(orientation.pack())] = orientation;
            }
        }
        return table;
    }

    /**
     * 仅供尚未创建实体时生成一格实体的临时位置；实际放置必须改用实体几何。
     */
    public Vec3 entityPosition(BlockPos occupiedPos) {
        return entityPosition(occupiedPos, 1.0D, 1.0D);
    }

    /**
     * 仅保留给现有测试和一格实体构造器；X/Z 不等或偏心形状无法由 EntityDimensions 表达。
     */
    public Vec3 entityPosition(BlockPos occupiedPos, double width, double height) {
        Objects.requireNonNull(occupiedPos, "occupiedPos");
        if (!Double.isFinite(width) || !Double.isFinite(height) || width <= 0.0D || height <= 0.0D) {
            throw new IllegalArgumentException("Entity dimensions must be finite and positive");
        }
        double faceSize = this.attachmentFace.getAxis() == Direction.Axis.Y ? height : width;
        double attachmentInset = Math.max(0.0D, (1.0D - faceSize) * 0.5D);
        return Vec3.atCenterOf(occupiedPos)
            .add(
                -this.attachmentFace.getStepX() * attachmentInset,
                -this.attachmentFace.getStepY() * attachmentInset,
                -this.attachmentFace.getStepZ() * attachmentInset
            )
            .subtract(0.0D, height * 0.5D, 0.0D);
    }

    /** 返回一格构造辅助入口对应的方块单元中心。 */
    public Vec3 collisionCenter(BlockPos occupiedPos) {
        Objects.requireNonNull(occupiedPos, "occupiedPos");
        return Vec3.atCenterOf(occupiedPos).add(
            -this.attachmentFace.getStepX() * ATTACHMENT_INSET,
            -this.attachmentFace.getStepY() * ATTACHMENT_INSET,
            -this.attachmentFace.getStepZ() * ATTACHMENT_INSET
        );
    }

    private static Direction zeroTurnLongAxis(Direction attachmentFace) {
        return attachmentFace.getAxis() == Direction.Axis.Y ? Direction.SOUTH : Direction.UP;
    }

    private static Direction rotateClockwise(Direction axis, Direction direction) {
        return cross(direction, axis);
    }

    private static double componentAlong(Vec3 offset, Direction direction) {
        return offset.x * direction.getStepX()
            + offset.y * direction.getStepY()
            + offset.z * direction.getStepZ();
    }

    private static Direction directionForOffset(Direction positiveDirection, double offset) {
        return offset >= 0.0D ? positiveDirection : positiveDirection.getOpposite();
    }

    private static Direction cross(Direction first, Direction second) {
        int x = first.getStepY() * second.getStepZ() - first.getStepZ() * second.getStepY();
        int y = first.getStepZ() * second.getStepX() - first.getStepX() * second.getStepZ();
        int z = first.getStepX() * second.getStepY() - first.getStepY() * second.getStepX();
        Direction result = Direction.getNearest(x, y, z, null);
        if (result == null) {
            throw new IllegalArgumentException("Directions must be perpendicular");
        }
        return result;
    }
}
