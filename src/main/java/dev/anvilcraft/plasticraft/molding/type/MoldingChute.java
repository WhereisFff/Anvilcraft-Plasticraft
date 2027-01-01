package dev.anvilcraft.plasticraft.molding.type;

import dev.anvilcraft.plasticraft.molding.bake.BakedMoldingModel;
import dev.anvilcraft.plasticraft.molding.bake.MoldingFunctionalAnalysis;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintCodec;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import net.minecraft.resources.ResourceLocation;

/** 溜槽的九格缓存与管腔体积无关，管腔只决定哪些开口能够互通。 */
public final class MoldingChute implements MoldingProductType {
    @Override
    public ResourceLocation id() {
        return MoldingProductTypes.CHUTE_ID;
    }

    @Override
    public String translationKey() {
        return "screen.anvilcraftplasticraft.molding.type.chute";
    }

    @Override
    public MoldingTypeValidation validate(MoldingFunctionalAnalysis analysis) {
        return analysis.chutePorts().size() >= 2 ? MoldingTypeValidation.valid(0) : MoldingTypeValidation.invalid("chute_disconnected");
    }

    @Override
    public MoldingTypeValidation validate(EditableMoldingModel model, BakedMoldingModel baked) {
        var analysis = baked.functionalAnalysis();
        if (!MoldingProductTypes.isChute(model.requestedType()) && !baked.budgetExceeded()) {
            analysis = MoldingModelBaker.bake(model.withRequestedType(this.id())).functionalAnalysis();
        }
        return this.validate(analysis);
    }

    public static EditableMoldingModel defaultModel() {
        return MoldingBlueprintCodec.loadDemoModel("chute.json");
    }
}
