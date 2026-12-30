package dev.anvilcraft.plasticraft.init;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;

/** 同一材料的成型制品共用物品 ID，按实际放置的制品功能判定进度。 */
public final class PlaceMoldedProductTrigger extends SimpleCriterionTrigger<PlaceMoldedProductTrigger.Instance> {
    @Override
    public Codec<Instance> codec() {
        return Instance.CODEC;
    }

    public void trigger(ServerPlayer player, ResourceLocation type) {
        this.trigger(player, instance -> instance.product().isEmpty() || instance.product().get().equals(type));
    }

    public Criterion<Instance> anyProduct() {
        return this.createCriterion(new Instance(Optional.empty(), Optional.empty()));
    }

    public Criterion<Instance> product(ResourceLocation type) {
        return this.createCriterion(new Instance(Optional.empty(), Optional.of(type)));
    }

    public record Instance(Optional<ContextAwarePredicate> player, Optional<ResourceLocation> product) implements SimpleInstance {
        private static final Codec<Instance> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Instance::player),
            ResourceLocation.CODEC.optionalFieldOf("product").forGetter(Instance::product)
        ).apply(builder, Instance::new));
    }
}
