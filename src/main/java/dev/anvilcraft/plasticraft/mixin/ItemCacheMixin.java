package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.lib.v2.recipe.cache.ItemCache;
import dev.anvilcraft.lib.v2.recipe.cache.item.ICacheElement;
import dev.anvilcraft.lib.v2.recipe.cache.item.ItemResourceHandlerCacheElement;
import dev.anvilcraft.plasticraft.entity.PlasticCauldron;
import dev.anvilcraft.plasticraft.recipe.CauldronImpactRecipeProcessor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** 实体锅配方始终按锅格缓存库存，不能让成型制品的动态外包围盒改变匹配范围。 */
@Mixin(ItemCache.class)
abstract class ItemCacheMixin {
    private static final Vec3 RECIPE_CELL_RANGE = new Vec3(1.0D, 1.0D, 1.0D);

    @Shadow
    @Final
    private Set<ICacheElement> inputs;

    @Shadow
    @Final
    private Set<ICacheElement> outputs;

    @Shadow
    private ItemResourceHandlerCacheElement handlerElement(ResourceHandler<ItemResource> handler, int slot, Vec3 pos, Vec3 range) {
        throw new AssertionError();
    }

    @Shadow
    private void associateOwner(Entity owner, Collection<ICacheElement> elements) {
        throw new AssertionError();
    }

    @Inject(
        method = "toElement(Ldev/anvilcraft/lib/v2/recipe/cache/ItemCache;Lnet/minecraft/world/entity/Entity;)Ljava/util/Map$Entry;",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void plasticraft$anchorActiveCauldron(
        ItemCache cache,
        Entity entity,
        CallbackInfoReturnable<Map.Entry<Set<ICacheElement>, Set<ICacheElement>>> cir
    ) {
        if (!(entity instanceof PlasticCauldron cauldron)
            || cauldron != plasticraft$activeTarget(cache)) {
            return;
        }
        cir.setReturnValue(plasticraft$cauldronElements(cache, cauldron));
    }

    @Inject(method = "grow", at = @At("TAIL"))
    private void plasticraft$includeActiveCauldron(
        Vec3 pos,
        Vec3 range,
        CallbackInfo ci
    ) {
        ItemCache cache = (ItemCache) (Object) this;
        PlasticCauldron cauldron = plasticraft$activeTarget(cache);
        if (cauldron == null) return;
        Map.Entry<Set<ICacheElement>, Set<ICacheElement>> elements = plasticraft$cauldronElements(cache, cauldron);
        this.associateOwner(cauldron.plasticraft$cauldronEntity(), elements.getKey());
        this.associateOwner(cauldron.plasticraft$cauldronEntity(), elements.getValue());
        this.inputs.addAll(elements.getKey());
        this.outputs.addAll(elements.getValue());
    }

    private static PlasticCauldron plasticraft$activeTarget(ItemCache cache) {
        PlasticCauldron target = CauldronImpactRecipeProcessor.activeRecipeTarget();
        if (target == null || target.isRemoved() || target.level() != cache.getLevel()) return null;
        return CauldronImpactRecipeProcessor.activeRecipeTargetCell() == null ? null : target;
    }

    private static Map.Entry<Set<ICacheElement>, Set<ICacheElement>> plasticraft$cauldronElements(
        ItemCache cache,
        PlasticCauldron cauldron
    ) {
        BlockPos cell = CauldronImpactRecipeProcessor.activeRecipeTargetCell();
        if (cell == null) return Map.entry(Set.of(), Set.of());
        Vec3 anchor = Vec3.atCenterOf(cell);
        Set<ICacheElement> inputs = new LinkedHashSet<>();
        Set<ICacheElement> outputs = new LinkedHashSet<>();
        // 复用砧库的物理槽索引与范围登记，让重复扩展范围仍共用同一份事务库存。
        ItemCacheMixin access = (ItemCacheMixin) (Object) cache;
        ResourceHandler<ItemResource> input = cauldron.getInput();
        for (int slot = 0; slot < input.size(); slot++) {
            inputs.add(access.handlerElement(input, slot, anchor, RECIPE_CELL_RANGE));
        }
        ResourceHandler<ItemResource> output = cauldron.getOutput();
        for (int slot = 0; slot < output.size(); slot++) {
            outputs.add(access.handlerElement(output, slot, anchor, RECIPE_CELL_RANGE));
        }
        return Map.entry(inputs, outputs);
    }
}
