package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.recipe.ExperienceTimeWarpRecipe;
import dev.dubhe.anvilcraft.integration.jei.category.ProceduralProcessCategory;
import dev.dubhe.anvilcraft.recipe.anvil.procedural.ProceduralProcessRecipe;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在序列图上方标出经验环境所约束的步骤。 */
@Mixin(ProceduralProcessCategory.class)
abstract class ProceduralProcessCategoryMixin {
    @Inject(
        method = "draw(Lnet/minecraft/world/item/crafting/RecipeHolder;Lmezz/jei/api/gui/ingredient/IRecipeSlotsView;"
            + "Lnet/minecraft/client/gui/GuiGraphicsExtractor;DD)V",
        at = @At("TAIL")
    )
    private void plasticraft$showEnvironment(
        RecipeHolder<ProceduralProcessRecipe> holder,
        IRecipeSlotsView slots,
        GuiGraphicsExtractor graphics,
        double mouseX,
        double mouseY,
        CallbackInfo callback
    ) {
        var steps = holder.value().steps();
        for (int index = 0; index < steps.size(); index++) {
            if (steps.get(index).getContent() instanceof ExperienceTimeWarpRecipe) {
                var label = Component.translatable("jei.anvilcraftplasticraft.experience_step", index + 1);
                var font = Minecraft.getInstance().font;
                float scale = Math.min(0.8f, 138f / Math.max(1, font.width(label)));
                graphics.pose().pushMatrix();
                graphics.pose().translate(ProceduralProcessCategory.WIDTH / 2f, 0);
                graphics.pose().scale(scale, scale);
                graphics.centeredText(font, label, 0, 0, 0xFFB3FF6A);
                graphics.pose().popMatrix();
                return;
            }
        }
    }
}
