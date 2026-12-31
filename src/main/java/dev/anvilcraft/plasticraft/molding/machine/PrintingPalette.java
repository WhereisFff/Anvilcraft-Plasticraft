package dev.anvilcraft.plasticraft.molding.machine;

import net.minecraft.world.item.DyeColor;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** 按一件制品的完整用量选择能供足的原色。已泵入组件的熔体也计入配额。 */
public enum PrintingPalette {
    FULL(DyeColor.RED, DyeColor.YELLOW, DyeColor.BLUE),
    RED_YELLOW(DyeColor.RED, DyeColor.YELLOW),
    RED_BLUE(DyeColor.RED, DyeColor.BLUE),
    YELLOW_BLUE(DyeColor.YELLOW, DyeColor.BLUE),
    MELT;

    private static final List<PrintingPalette> RECIPES = List.of(FULL, RED_YELLOW, RED_BLUE, YELLOW_BLUE);
    private final DyeColor[] colors;

    PrintingPalette(DyeColor... colors) {
        this.colors = colors;
    }

    public static MeltLayers pump(int cost, MeltLayers staging, MeltLayers batch, int transfer) {
        if (staging.amount() + batch.amount() < cost) {
            // 暂存槽装不下一整件时，先取三原色均分必需的部分，给随后送入的颜色保留份额。
            int share = cost / FULL.colors.length;
            for (DyeColor color : FULL.colors) {
                int index = staging.indexOf(color);
                if (index >= 0 && batch.amount(color) < share) {
                    int amount = Math.min(transfer, Math.min(staging.amountAt(index), share - batch.amount(color)));
                    return MeltLayers.EMPTY.add(staging.get(index), amount);
                }
            }
            return staging.first(transfer);
        }
        for (var recipe : RECIPES) {
            int[] needed = recipe.requirements(cost, staging, batch);
            if (needed == null) {
                continue;
            }
            MeltLayers result = MeltLayers.EMPTY;
            // 保留实际取料顺序，补料变化而退回分层打印时仍按已泵入的层序出件。
            for (int i = 0; i < staging.size() && result.amount() < transfer; i++) {
                int amount = Math.min(needed[staging.color(i).getId()], transfer - result.amount());
                if (amount > 0) {
                    result = result.add(staging.get(i), amount);
                }
            }
            return result;
        }
        return staging.first(transfer);
    }

    public static PrintingPalette fromBatch(MeltLayers batch) {
        for (var recipe : RECIPES) {
            if (recipe.requirements(batch.amount(), MeltLayers.EMPTY, batch) != null) {
                return recipe;
            }
        }
        return MELT;
    }

    private int @Nullable [] requirements(int cost, MeltLayers staging, MeltLayers batch) {
        if (cost < this.colors.length || staging.amount() + batch.amount() < cost) {
            return null;
        }
        int share = cost / this.colors.length;
        int extra = cost % this.colors.length;
        int accounted = 0;
        int[] needed = new int[MeltLayers.COLORS];
        for (DyeColor color : this.colors) {
            int loaded = batch.amount(color);
            accounted += loaded;
            if (loaded > share + 1 || loaded + staging.amount(color) < share) {
                return null;
            }
            if (loaded > share) {
                extra--;
            }
            needed[color.getId()] = Math.max(0, share - loaded);
        }
        if (accounted != batch.amount() || extra < 0) {
            return null;
        }
        // 整毫桶的余数只分配给尚未多取一份且库存足够的颜色。
        for (DyeColor color : this.colors) {
            if (extra == 0) {
                break;
            }
            if (batch.amount(color) <= share && staging.amount(color) > needed[color.getId()]) {
                needed[color.getId()]++;
                extra--;
            }
        }
        return extra == 0 ? needed : null;
    }
}
