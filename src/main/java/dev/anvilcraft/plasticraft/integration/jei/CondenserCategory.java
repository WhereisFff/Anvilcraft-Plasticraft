package dev.anvilcraft.plasticraft.integration.jei;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.CondenserTowerBlock;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.recipe.CondenserRecipe;
import dev.anvilcraft.plasticraft.recipe.CondenserTowerProcess;
import dev.dubhe.anvilcraft.block.state.Cube3x3PartHalf;
import dev.dubhe.anvilcraft.client.support.RenderSupport;
import mezz.jei.api.gui.ITickTimer;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

/** 冷凝收集的 JEI 页面：左侧动态气体经导管进入分层冷凝塔并输出目标液体。 */
public final class CondenserCategory implements IRecipeCategory<RecipeHolder<CondenserRecipe>> {
    public static final int WIDTH = 168;
    public static final int HEIGHT = 84;
    private static final int WIDGETS_WIDTH = 96;
    private static final int WIDGETS_HEIGHT = 64;
    private static final int FLOW_FRAME_COUNT = 4;
    private static final int GAS_FRAME_X = 12;
    private static final int GAS_FRAME_Y = 19;
    private static final int GAS_ICON_X = 16;
    private static final int GAS_ICON_Y = 23;
    private static final int OUTPUT_SLOT_X = 136;
    private static final int OUTPUT_SLOT_Y = 23;
    private static final int AMOUNT_TEXT_Y = 50;
    private static final int LAYER_TEXT_Y = 71;
    private static final int LAYER_PIP_X = 59;
    private static final int LAYER_PIP_BASE_Y = 45;
    private static final int LAYER_PIP_STEP_Y = 13;
    private static final int TOWER_CENTER_X = 87;
    private static final int COLOR_INPUT_TEXT = 0xFFE8F1FA;
    private static final int COLOR_OUTPUT_TEXT = 0xFFD8F4FF;
    private static final int COLOR_LAYER_ONE = 0xFF9BE7FF;
    private static final int COLOR_LAYER_TWO = 0xFFFFD166;
    private static final int COLOR_LAYER_THREE = 0xFFFF9E64;
    private static final int ACCENT_LAYER_ONE = 0xFF42B8EB;
    private static final int ACCENT_LAYER_TWO = 0xFFE6A52E;
    private static final int ACCENT_LAYER_THREE = 0xFFE36B2C;

    private final IDrawable icon;
    private final IDrawable background;
    private final IDrawable[] flowChevrons;
    private final IDrawable[] layerPips;
    private final ITickTimer flowTimer;
    private final VaporDrawableSet vaporDrawables;
    private final BlockState tower;

    public CondenserCategory(IGuiHelper helper) {
        this.icon = helper.createDrawableItemStack(
            new ItemStack(PlasticraftBlocks.CONDENSER_TOWER)
        );
        this.background = helper.drawableBuilder(
            AnvilcraftPlasticraft.of("textures/gui/jei/condenser_bg.png"),
            0,
            0,
            WIDTH,
            HEIGHT
        ).setTextureSize(WIDTH, HEIGHT).build();
        ResourceLocation widgets = AnvilcraftPlasticraft.of("textures/gui/jei/jei_widgets.png");
        this.flowChevrons = createFlowFrames(helper, widgets);
        this.layerPips = createLayerPips(helper, widgets);
        this.flowTimer = helper.createTickTimer(20, FLOW_FRAME_COUNT - 1, false);
        this.vaporDrawables = new VaporDrawableSet(helper);
        this.tower = PlasticraftBlocks.CONDENSER_TOWER.getDefaultState()
            .setValue(CondenserTowerBlock.HALF, Cube3x3PartHalf.MID_CENTER);
    }

    @Override
    public RecipeType<RecipeHolder<CondenserRecipe>> getRecipeType() {
        return PlasticraftJeiPlugin.CONDENSER;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("gui.anvilcraftplasticraft.category.condenser");
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public @Nullable IDrawable getIcon() {
        return this.icon;
    }

    // 按毫桶回收的配方在 JEI 中显示首层满速工作一刻的量。
    private static int displayBatches(CondenserRecipe recipe) {
        return recipe.towerLevel() == 1 && recipe.consume() == 1 && recipe.produce() == 1 ? CondenserTowerProcess.CONDENSATION_RATE : 1;
    }

    @Override
    public void setRecipe(
        IRecipeLayoutBuilder builder,
        RecipeHolder<CondenserRecipe> holder,
        IFocusGroup focuses
    ) {
        CondenserRecipe recipe = holder.value();
        Fluid fluid = BuiltInRegistries.FLUID.get(recipe.fluid());
        if (fluid == null || fluid == Fluids.EMPTY) {
            return;
        }
        builder.addSlot(RecipeIngredientRole.OUTPUT, OUTPUT_SLOT_X, OUTPUT_SLOT_Y)
            .addFluidStack(fluid, displayBatches(recipe) * recipe.produce());
        // JEI 分别索引流体与物品，补充桶的检索入口，同时保留实际流体产量的显示。
        ItemStack bucket = new ItemStack(fluid.getBucket());
        if (!bucket.isEmpty()) {
            builder.addInvisibleIngredients(RecipeIngredientRole.OUTPUT).addItemStack(bucket);
        }
    }

    @Override
    public void createRecipeExtras(
        IRecipeExtrasBuilder builder,
        RecipeHolder<CondenserRecipe> holder,
        IFocusGroup focuses
    ) {
    }

    @Override
    public void draw(
        RecipeHolder<CondenserRecipe> holder,
        IRecipeSlotsView recipeSlotsView,
        GuiGraphics graphics,
        double mouseX,
        double mouseY
    ) {
        this.background.draw(graphics, 0, 0);
        IDrawable chevron = this.flowChevrons[this.flowTimer.getValue()];
        chevron.draw(graphics, 40, 29);
        chevron.draw(graphics, 116, 29);
        CondenserRecipe recipe = holder.value();
        int towerLevel = recipe.towerLevel();
        int tierIndex = Math.clamp(towerLevel - 1, 0, this.layerPips.length - 1);
        this.layerPips[tierIndex].draw(graphics, LAYER_PIP_X, LAYER_PIP_BASE_Y - tierIndex * LAYER_PIP_STEP_Y);
        graphics.fill(53, 69, 115, 70, layerAccentColor(towerLevel));
        this.vaporDrawables.draw(graphics, recipe.gas(), GAS_ICON_X, GAS_ICON_Y);

        graphics.flush();
        this.drawTowerStack(graphics, towerLevel);

        int batches = displayBatches(recipe);
        Font font = Minecraft.getInstance().font;
        graphics.drawCenteredString(font, Component.literal(batches * recipe.consume() + " mB"), 24, AMOUNT_TEXT_Y, COLOR_INPUT_TEXT);
        graphics.drawCenteredString(font, Component.literal(batches * recipe.produce() + " mB"), 144, AMOUNT_TEXT_Y, COLOR_OUTPUT_TEXT);
        Component layerLabel = Component.translatable("jei.anvilcraftplasticraft.condenser.layer", towerLevel);
        graphics.drawCenteredString(font, layerLabel, 84, LAYER_TEXT_Y, layerTextColor(towerLevel));
    }

    @Override
    public void getTooltip(
        ITooltipBuilder tooltip,
        RecipeHolder<CondenserRecipe> holder,
        IRecipeSlotsView recipeSlotsView,
        double mouseX,
        double mouseY
    ) {
        CondenserRecipe recipe = holder.value();
        if (mouseX >= GAS_FRAME_X && mouseX < GAS_FRAME_X + 24
            && mouseY >= GAS_FRAME_Y && mouseY < GAS_FRAME_Y + 24) {
            tooltip.add(Component.translatable("jei.anvilcraftplasticraft.gas." + recipe.gas().getPath()));
            tooltip.add(Component.literal(displayBatches(recipe) * recipe.consume() + " mB"));
            if (recipe.towerLevel() == 1) {
                tooltip.add(Component.translatable("jei.anvilcraftplasticraft.condenser.rate", CondenserTowerProcess.CONDENSATION_RATE));
            }
            VaporDrawableSet.addEnvironment(tooltip, recipe.gas());
            return;
        }
        boolean insideChamber = mouseX >= 56 && mouseX < 112 && mouseY >= 4 && mouseY < 66;
        boolean insideBadge = mouseX >= 51 && mouseX < 117 && mouseY >= 68 && mouseY < 81;
        if (insideChamber || insideBadge) {
            tooltip.add(Component.translatable(
                "jei.anvilcraftplasticraft.condenser.layer_tooltip",
                recipe.towerLevel()
            ));
        }
    }

    private void drawTowerStack(GuiGraphics graphics, int towerLevel) {
        int visibleLayers = Math.clamp(towerLevel, 1, 3);
        if (visibleLayers == 1) {
            RenderSupport.renderBlock(graphics, this.tower, TOWER_CENTER_X, 36, 10, 7f, RenderSupport.SINGLE_BLOCK);
            return;
        }
        if (visibleLayers == 2) {
            RenderSupport.renderBlock(graphics, this.tower, TOWER_CENTER_X, 45f, 10, 5.4f, RenderSupport.SINGLE_BLOCK);
            RenderSupport.renderBlock(graphics, this.tower, TOWER_CENTER_X, 31f, 10, 5.4f, RenderSupport.SINGLE_BLOCK);
            return;
        }
        RenderSupport.renderBlock(graphics, this.tower, TOWER_CENTER_X, 49f, 10, 4.5f, RenderSupport.SINGLE_BLOCK);
        RenderSupport.renderBlock(graphics, this.tower, TOWER_CENTER_X, 37.3f, 10, 4.5f, RenderSupport.SINGLE_BLOCK);
        RenderSupport.renderBlock(graphics, this.tower, TOWER_CENTER_X, 25.6f, 10, 4.5f, RenderSupport.SINGLE_BLOCK);
    }

    private static int layerTextColor(int towerLevel) {
        if (towerLevel <= 1) {
            return COLOR_LAYER_ONE;
        }
        if (towerLevel == 2) {
            return COLOR_LAYER_TWO;
        }
        return COLOR_LAYER_THREE;
    }

    private static int layerAccentColor(int towerLevel) {
        if (towerLevel <= 1) {
            return ACCENT_LAYER_ONE;
        }
        if (towerLevel == 2) {
            return ACCENT_LAYER_TWO;
        }
        return ACCENT_LAYER_THREE;
    }

    private static IDrawable[] createFlowFrames(IGuiHelper helper, ResourceLocation widgets) {
        IDrawable[] frames = new IDrawable[FLOW_FRAME_COUNT];
        for (int index = 0; index < FLOW_FRAME_COUNT; index++) {
            frames[index] = helper.drawableBuilder(
                widgets,
                0,
                36 + index * 4,
                12,
                4
            ).setTextureSize(WIDGETS_WIDTH, WIDGETS_HEIGHT).build();
        }
        return frames;
    }

    private static IDrawable[] createLayerPips(IGuiHelper helper, ResourceLocation widgets) {
        IDrawable[] pips = new IDrawable[3];
        for (int index = 0; index < pips.length; index++) {
            pips[index] = helper.drawableBuilder(
                widgets,
                index * 6,
                24,
                6,
                7
            ).setTextureSize(WIDGETS_WIDTH, WIDGETS_HEIGHT).build();
        }
        return pips;
    }
}
