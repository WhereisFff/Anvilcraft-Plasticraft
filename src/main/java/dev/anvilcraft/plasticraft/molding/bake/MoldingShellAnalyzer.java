package dev.anvilcraft.plasticraft.molding.bake;

import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import org.jspecify.annotations.Nullable;

import java.util.AbstractList;
import java.util.BitSet;
import java.util.List;
import java.util.Set;

/** 对制造网格执行带一圈 padding 的六邻接密封与内腔分析。 */
public final class MoldingShellAnalyzer {
    private static final MoldingFaceDirection[] DIRECTIONS = MoldingFaceDirection.values();

    private MoldingShellAnalyzer() {
    }

    public static MoldingFunctionalAnalysis analyze(
        MoldingVolumeMask volume,
        Set<MoldingBarrierFace> barriers
    ) {
        int paddedCellCount = (volume.sizeX() + 2) * (volume.sizeY() + 2) * (volume.sizeZ() + 2);
        BitSet exterior = new BitSet(paddedCellCount);
        floodExterior(volume, barriers, exterior);
        BitSet cavity = new BitSet(volume.cellCount());
        for (int y = 0; y < volume.sizeY(); y++) {
            for (int x = 0; x < volume.sizeX(); x++) {
                for (int z = 0; z < volume.sizeZ(); z++) {
                    if (!volume.get(x, y, z) && !isExterior(volume, x, y, z, exterior)) {
                        cavity.set(volume.indexOf(x, y, z));
                    }
                }
            }
        }
        int count = 0;
        boolean decoration = false;
        if (!cavity.isEmpty()) {
            int[] labels = new int[volume.cellCount()];
            count = labelCavities(volume, barriers, cavity, labels);
            decoration = hasDecoration(volume, barriers, cavity, labels);
        }
        return new MoldingFunctionalAnalysis(
            MoldingVolumeMask.fromLongArray(volume.sizeX(), volume.sizeY(), volume.sizeZ(), cavity.toLongArray()),
            count,
            cavity.cardinality(),
            volume.volume(),
            decoration
        ).withCauldronShape(MoldingCauldronShapeAnalyzer.analyze(volume, barriers, exterior));
    }

    static List<MoldingCavity> cavities(
        MoldingVolumeMask volume, Set<MoldingBarrierFace> barriers, MoldingFunctionalAnalysis analysis
    ) {
        if (analysis.cavityCount() == 0) {
            return List.of();
        }
        BitSet cells = analysis.cavityMask().copyBits();
        int[] labels = new int[volume.cellCount()];
        int count = labelCavities(volume, barriers, cells, labels);
        IntArrayList[] groups = new IntArrayList[count];
        for (int index = cells.nextSetBit(0); index >= 0; index = cells.nextSetBit(index + 1)) {
            int group = labels[index] - 1;
            if (groups[group] == null) {
                groups[group] = new IntArrayList(1);
            }
            groups[group].add(index);
        }
        // 单个腔室展开为全局索引位图，未访问的腔室仅占用实际格子对应的稀疏索引。
        return new AbstractList<>() {
            @Override
            public int size() {
                return groups.length;
            }

            @Override
            public MoldingCavity get(int index) {
                BitSet bits = new BitSet();
                for (int cell : groups[index]) {
                    bits.set(cell);
                }
                var bounds = MoldingVolumeMask.fromLongArray(
                    volume.sizeX(), volume.sizeY(), volume.sizeZ(), bits.toLongArray()
                ).bounds().orElseThrow();
                return new MoldingCavity(bits, bounds.minX(), bounds.minY(), bounds.minZ(),
                    bounds.maxX() + 1, bounds.maxY() + 1, bounds.maxZ() + 1);
            }
        };
    }

    static void floodExterior(
        MoldingVolumeMask volume,
        Set<MoldingBarrierFace> barriers,
        BitSet exterior
    ) {
        floodExterior(volume, barriers, exterior, null);
    }

    static void floodExterior(
        MoldingVolumeMask volume, Set<MoldingBarrierFace> barriers, BitSet exterior, MoldingFaceDirection.@Nullable Axis fixed
    ) {
        int sizeX = volume.sizeX() + 2;
        int sizeZ = volume.sizeZ() + 2;
        IntArrayFIFOQueue queue = new IntArrayFIFOQueue();
        // 固定一轴时，各截面的外围彼此隔开，分别从填充层的角落出发。
        int step = fixed == null ? 1 : switch (fixed) {
            case X -> sizeZ;
            case Y -> sizeX * sizeZ;
            case Z -> 1;
        };
        int count = fixed == null ? 1 : switch (fixed) {
            case X -> sizeX;
            case Y -> volume.sizeY() + 2;
            case Z -> sizeZ;
        };
        for (int i = 0; i < count; i++) {
            queue.enqueue(i * step);
            exterior.set(i * step);
        }
        while (!queue.isEmpty()) {
            int cell = queue.dequeueInt();
            int x = cell / sizeZ % sizeX - 1;
            int y = cell / (sizeX * sizeZ) - 1;
            int z = cell % sizeZ - 1;
            for (MoldingFaceDirection direction : DIRECTIONS) {
                int nx = x + direction.stepX();
                int ny = y + direction.stepY();
                int nz = z + direction.stepZ();
                if (direction.axis() == fixed || !inPaddedBounds(volume, nx, ny, nz)) {
                    continue;
                }
                int next = paddedIndex(volume, nx, ny, nz);
                if (!exterior.get(next) && !volume.get(nx, ny, nz) && !blocked(volume, barriers, x, y, z, direction)) {
                    exterior.set(next);
                    queue.enqueue(next);
                }
            }
        }
    }

    static int labelCavities(
        MoldingVolumeMask volume, Set<MoldingBarrierFace> barriers, BitSet cells, int[] labels
    ) {
        int count = 0;
        IntArrayFIFOQueue queue = new IntArrayFIFOQueue();
        for (int start = cells.nextSetBit(0); start >= 0; start = cells.nextSetBit(start + 1)) {
            if (labels[start] != 0) {
                continue;
            }
            labels[start] = ++count;
            queue.enqueue(start);
            while (!queue.isEmpty()) {
                int cell = queue.dequeueInt();
                int x = volume.xOf(cell);
                int y = volume.yOf(cell);
                int z = volume.zOf(cell);
                for (MoldingFaceDirection direction : DIRECTIONS) {
                    int nx = x + direction.stepX();
                    int ny = y + direction.stepY();
                    int nz = z + direction.stepZ();
                    if (!volume.containsCoordinate(nx, ny, nz)) {
                        continue;
                    }
                    int next = volume.indexOf(nx, ny, nz);
                    if (labels[next] == 0 && cells.get(next) && !blocked(volume, barriers, x, y, z, direction)) {
                        labels[next] = count;
                        queue.enqueue(next);
                    }
                }
            }
        }
        return count;
    }

    private static boolean hasDecoration(
        MoldingVolumeMask volume, Set<MoldingBarrierFace> barriers, BitSet cavity, int[] labels
    ) {
        // 沿法线穿过实体或薄面后回到同一腔，说明它是内饰。隔板的两侧属于不同的腔。
        for (int index = cavity.nextSetBit(0); index >= 0; index = cavity.nextSetBit(index + 1)) {
            int x = volume.xOf(index);
            int y = volume.yOf(index);
            int z = volume.zOf(index);
            for (MoldingFaceDirection direction : DIRECTIONS) {
                int nx = x + direction.stepX();
                int ny = y + direction.stepY();
                int nz = z + direction.stepZ();
                if (!volume.get(nx, ny, nz) && !blocked(volume, barriers, x, y, z, direction)) {
                    continue;
                }
                while (volume.get(nx, ny, nz)) {
                    nx += direction.stepX();
                    ny += direction.stepY();
                    nz += direction.stepZ();
                }
                if (volume.containsCoordinate(nx, ny, nz) && labels[volume.indexOf(nx, ny, nz)] == labels[index]) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean isExterior(MoldingVolumeMask volume, int x, int y, int z, BitSet exterior) {
        return inPaddedBounds(volume, x, y, z) && exterior.get(paddedIndex(volume, x, y, z));
    }

    static boolean blocked(
        MoldingVolumeMask volume,
        Set<MoldingBarrierFace> barriers,
        int x,
        int y,
        int z,
        MoldingFaceDirection direction
    ) {
        if (barriers.isEmpty()) {
            return false;
        }
        return switch (direction.axis()) {
            case X -> transitionCoordinate(x, direction.stepX(), volume.sizeX())
                && y >= 0 && y < volume.sizeY() && z >= 0 && z < volume.sizeZ()
                && barriers.contains(MoldingBarrierFace.between(x, y, z, direction));
            case Y -> transitionCoordinate(y, direction.stepY(), volume.sizeY())
                && x >= 0 && x < volume.sizeX() && z >= 0 && z < volume.sizeZ()
                && barriers.contains(MoldingBarrierFace.between(x, y, z, direction));
            case Z -> transitionCoordinate(z, direction.stepZ(), volume.sizeZ())
                && x >= 0 && x < volume.sizeX() && y >= 0 && y < volume.sizeY()
                && barriers.contains(MoldingBarrierFace.between(x, y, z, direction));
        };
    }

    private static boolean transitionCoordinate(int coordinate, int step, int size) {
        return coordinate >= 0 && coordinate < size
            || coordinate == -1 && step > 0
            || coordinate == size && step < 0;
    }

    private static boolean inPaddedBounds(MoldingVolumeMask volume, int x, int y, int z) {
        return x >= -1 && x <= volume.sizeX()
            && y >= -1 && y <= volume.sizeY()
            && z >= -1 && z <= volume.sizeZ();
    }

    private static int paddedIndex(MoldingVolumeMask volume, int x, int y, int z) {
        int paddedX = volume.sizeX() + 2;
        int paddedZ = volume.sizeZ() + 2;
        return ((y + 1) * paddedX + x + 1) * paddedZ + z + 1;
    }
}
