package dev.anvilcraft.plasticraft.client.gui.floating;

import net.minecraft.client.gui.navigation.ScreenRectangle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** 以来源在预览中的投影决定左右和上下顺序，三列共用同一缩放比例。 */
final class WindowGroup {
    private static final int MARGIN = 4;
    private static final int ROW_GAP = 9;

    private WindowGroup() {
    }

    record Tile(int width, int height, ScreenRectangle anchor) {
        int centerX() {
            return this.anchor.left() + this.anchor.width() / 2;
        }

        int centerY() {
            return this.anchor.top() + this.anchor.height() / 2;
        }
    }

    static List<WindowBounds> arrange(int width, int height, WindowBounds parent, WindowBounds source, List<Tile> tiles) {
        List<Tile> all = new ArrayList<>(tiles);
        all.addFirst(new Tile(parent.width(), parent.height(), new ScreenRectangle(parent.width() / 2, parent.height() / 2, 0, 0)));
        List<Integer> ordered = new ArrayList<>();
        for (int i = 1; i < all.size(); i++) {
            ordered.add(i);
        }
        ordered.sort(Comparator.comparingInt((Integer i) -> all.get(i).centerX()).thenComparingInt(i -> all.get(i).centerY()));
        // 中列最多在预览上下各放一个窗口，避免同列窗口把外侧元件的连线完全挡住。
        int sideCount = (ordered.size() - 1) / 2;
        if (ordered.size() % 2 == 0 && ordered.size() <= 4) {
            sideCount++;
        }
        List<Integer> left = ordered.subList(0, sideCount);
        List<Integer> right = ordered.subList(ordered.size() - sideCount, ordered.size());
        List<Integer> center = new ArrayList<>(ordered.subList(sideCount, ordered.size() - sideCount));
        var columns = List.of(left, center, right);
        for (var column : columns) {
            column.sort(Comparator.comparingInt(i -> all.get(i).centerY()));
        }
        center.add(center.size() == 1 && all.get(center.getFirst()).centerY() < parent.height() / 2 ? 1 : center.size() / 2, 0);
        if (tiles.size() == 1) {
            columns = tiles.getFirst().centerX() < parent.width() / 2 ? List.of(List.of(1), List.of(0)) : List.of(List.of(0), List.of(1));
        }
        int gap = Math.clamp(width / 18, 24, 36);
        int gaps = (columns.size() - 1) * gap;
        int totalWidth = columns.stream().mapToInt(column -> columnWidth(column, all)).sum();
        int maxHeight = columns.stream().mapToInt(column -> columnHeight(column, all)).max().orElseThrow();
        double fit = Math.min(1, Math.min((width - 2d * MARGIN - gaps) / totalWidth, (height - 2d * MARGIN) / maxHeight));
        double scale = 0;
        double x = 0;
        int prefix = 0;
        // 分别尝试把来源槽放在组外和两个列间隙中。先留出完整的物品框，再求可用的最大比例。
        for (int split = 0; split <= columns.size(); split++) {
            int before = Math.max(0, split - 1) * gap;
            int after = Math.max(0, columns.size() - split - 1) * gap;
            double candidate = fit;
            if (prefix > 0) {
                candidate = Math.min(candidate, (source.x() - MARGIN - before - 2) / prefix);
            }
            if (prefix < totalWidth) {
                candidate = Math.min(candidate, (width - source.x() - source.width() * source.scale() - MARGIN - after - 2)
                    / (totalWidth - prefix));
            }
            if (candidate > scale || candidate == scale && split == 1) {
                scale = candidate;
                double gapCenter = prefix * scale + before + (split == 0 ? -gap / 2d : gap / 2d);
                double preferred = source.centerX() - gapCenter;
                x = Math.clamp(preferred, MARGIN, Math.max(MARGIN, width - totalWidth * scale - gaps - MARGIN));
            }
            if (split < columns.size()) {
                prefix += columnWidth(columns.get(split), all);
            }
        }
        double half = Math.min(height / 2d, maxHeight * scale / 2 + MARGIN);
        double preferredY = source.centerY() + (source.centerY() > height / 2d ? -36 : 36);
        double y = Math.clamp(preferredY, half, height - half);
        List<WindowBounds> result = new ArrayList<>(Collections.nCopies(all.size(), parent));
        for (var column : columns) {
            int columnWidth = columnWidth(column, all);
            int columnHeight = columnHeight(column, all);
            // 大量元件展开时，中列给斜向连线留出空间。
            int extra = column == center && center.size() > 1 && tiles.size() > 4 ? (maxHeight - columnHeight) / 2 : 0;
            double top = y - (columnHeight + extra) * scale / 2;
            for (int index : column) {
                Tile tile = all.get(index);
                result.set(index, new WindowBounds(x + (columnWidth - tile.width) * scale / 2, top, tile.width, tile.height, scale));
                top += (tile.height + ROW_GAP + extra / Math.max(1d, column.size() - 1)) * scale;
            }
            x += columnWidth * scale + gap;
        }
        return result;
    }

    private static int columnWidth(List<Integer> column, List<Tile> all) {
        return column.stream().mapToInt(i -> all.get(i).width).max().orElseThrow();
    }

    private static int columnHeight(List<Integer> column, List<Tile> all) {
        return column.stream().mapToInt(i -> all.get(i).height).sum() + (column.size() - 1) * ROW_GAP;
    }
}
