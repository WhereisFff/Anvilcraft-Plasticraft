package dev.anvilcraft.plasticraft.molding.product.storage;

import dev.dubhe.anvilcraft.saved.storage.BaseStorage;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/** 展示和取料可合并链接仓储，写入、解锁和合成网格仍归当前箱。 */
public interface CrateMaterials {
    UUID plasticraft$primaryId();

    void plasticraft$materials(List<BaseStorage<?>> sources, boolean crafting);

    @Nullable MoldedPlasticCrateStorage plasticraft$current();

    /** 每次合成单独保留来源，避免在另一个菜单里误用上次开箱的材料。 */
    interface Target {
        @Nullable MoldedPlasticCrateStorage plasticraft$current();
    }
}
