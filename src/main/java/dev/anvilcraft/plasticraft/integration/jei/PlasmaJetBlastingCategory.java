package dev.anvilcraft.plasticraft.integration.jei;

import dev.anvilcraft.lib.v2.util.predicate.ChanceItemStack;
import dev.anvilcraft.lib.v2.util.predicate.ItemIngredientPredicate;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.recipe.CondenserGas;
import dev.anvilcraft.plasticraft.recipe.CondenserTowerProcess;
import dev.anvilcraft.plasticraft.recipe.PlasmaJetBlastingRecipe;
import dev.dubhe.anvilcraft.block.LargeCauldronBlock;
import dev.dubhe.anvilcraft.block.state.Cube3x3PartHalf;
import dev.dubhe.anvilcraft.client.support.RenderSupport;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.integration.jei.util.JeiFluidUtil;
import dev.dubhe.anvilcraft.integration.jei.util.JeiRecipeUtil;
import dev.dubhe.anvilcraft.integration.jei.util.JeiRenderHelper;
import mezz.jei.api.gui.ITickTimer;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeHolderType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;

/** 喷流灼烧配方的 JEI 页面：展示大锅下方普通或强化等离子喷流、动态蒸汽与气化速率。 */
public final class PlasmaJetBlastingCategory implements IRecipeCategory<RecipeHolder<PlasmaJetBlastingRecipe>> {
    public static final int WIDTH = 168;
    public static final int HEIGHT = 84;
    private static final String INPUT_FLUID = "input_fluid";
    private static final String OUTPUT_FLUID = "output_fluid";
    private static final int WIDGETS_WIDTH = 96;
    private static final int WIDGETS_HEIGHT = 64;
    private static final int PLASMA_FRAME_COUNT = 4;
    private static final int PLASMA_WIDTH = 24;
    private static final int PLASMA_HEIGHT = 28;
    private static final int PLASMA_X = 72;
    private static final int PLASMA_Y = 37;
    private static final int CAULDRON_CENTER_X = 84;
    private static final int CAULDRON_CENTER_Y = 26;
    private static final int SINGLE_LEFT_FRAME_X = 12;
    private static final int SINGLE_RIGHT_FRAME_X = 132;
    private static final int SINGLE_FRAME_Y = 19;
    private static final int SINGLE_LEFT_SLOT_X = 15;
    private static final int SINGLE_RIGHT_SLOT_X = 135;
    private static final int SINGLE_SLOT_Y = 22;
    private static final int AMOUNT_TEXT_Y = 50;
    private static final int RATE_TEXT_Y = 71;
    private static final int BADGE_ICON_SIZE = 7;
    private static final int BADGE_ICON_GAP = 3;
    private static final int COLOR_AMOUNT_TEXT = 0xFFE8F1FA;
    private static final int COLOR_NORMAL_RATE = 0xFFFFC857;
    private static final int COLOR_ENHANCED_RATE = 0xFF7CEEFF;
    private static final int ACCENT_NORMAL = 0xFFE07828;
    private static final int ACCENT_ENHANCED = 0xFF3CC8FF;

    private final IDrawable icon;
    private final IDrawable background;
    private final IDrawable slot;
    private final IDrawable vaporSlot;
    private final IDrawable vaporCollar;
    private final IDrawable tankCollar;
    private final IDrawable amountPill;
    private final IDrawable conduitExtension;
    private final IDrawable normalGlow;
    private final IDrawable enhancedGlow;
    private final IDrawable normalBadgeIcon;
    private final IDrawable enhancedBadgeIcon;
    private final IDrawable[] normalChevrons;
    private final IDrawable[] enhancedChevrons;
    private final IDrawable[] normalShortChevrons;
    private final IDrawable[] enhancedShortChevrons;
    private final IDrawable[] plasmaJets;
    private final IDrawable[] enhancedPlasmaJets;
    private final ITickTimer animationTimer;
    private final VaporDrawableSet vaporDrawables;
    private final BlockState largeCauldron;

    public PlasmaJetBlastingCategory(IGuiHelper helper) {
        this.icon = helper.createDrawableItemStack(ModBlocks.LARGE_CAULDRON.asStack());
        this.background = helper.drawableBuilder(
            AnvilcraftPlasticraft.of("textures/gui/jei/plasma_jet_blasting_bg.png"),
            0,
            0,
            WIDTH,
            HEIGHT
        ).setTextureSize(WIDTH, HEIGHT).build();
        this.slot = JeiRenderHelper.getSlotDefault(helper);
        Identifier widgets = AnvilcraftPlasticraft.of("textures/gui/jei/jei_widgets.png");
        this.vaporCollar = widget(helper, widgets, 0, 0, 24, 24);
        this.tankCollar = widget(helper, widgets, 24, 0, 24, 24);
        this.amountPill = widget(helper, widgets, 48, 0, 44, 13);
        this.conduitExtension = widget(helper, widgets, 48, 13, 8, 10);
        this.vaporSlot = widget(helper, widgets, 58, 13, 18, 18);
        this.normalBadgeIcon = widget(helper, widgets, 18, 24, BADGE_ICON_SIZE, BADGE_ICON_SIZE);
        this.enhancedBadgeIcon = widget(helper, widgets, 25, 24, BADGE_ICON_SIZE, BADGE_ICON_SIZE);
        this.normalGlow = widget(helper, widgets, 44, 36, 26, 26);
        this.enhancedGlow = widget(helper, widgets, 70, 36, 26, 26);
        this.normalChevrons = createFlowFrames(helper, widgets, 14, 12);
        this.enhancedChevrons = createFlowFrames(helper, widgets, 28, 12);
        this.normalShortChevrons = createFlowFrames(helper, widgets, 15, 10);
        this.enhancedShortChevrons = createFlowFrames(helper, widgets, 29, 10);
        this.plasmaJets = createPlasmaFrames(helper, "plasma_jets.png");
        this.enhancedPlasmaJets = createPlasmaFrames(helper, "plasma_jets_blue.png");
        this.animationTimer = helper.createTickTimer(16, PLASMA_FRAME_COUNT - 1, false);
        this.vaporDrawables = new VaporDrawableSet(helper);
        this.largeCauldron = ModBlocks.LARGE_CAULDRON.getDefaultState()
            .setValue(LargeCauldronBlock.HALF, Cube3x3PartHalf.MID_CENTER);
    }

    @Override
    public IRecipeHolderType<PlasmaJetBlastingRecipe> getRecipeType() {
        return PlasticraftJeiPlugin.PLASMA_JET_BLASTING;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("gui.anvilcraftplasticraft.category.plasma_jet_blasting");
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

    @Override
    public void setRecipe(
        IRecipeLayoutBuilder builder,
        RecipeHolder<PlasmaJetBlastingRecipe> holder,
        IFocusGroup focuses
    ) {
        PlasmaJetBlastingRecipe recipe = holder.value();
        boolean singleInput = isSingleSlotInput(recipe);
        boolean splitInputColumns = !recipe.getInputItems().isEmpty() && recipe.hasFluidInput();
        for (int index = 0; index < recipe.getInputItems().size(); index++) {
            ItemIngredientPredicate ingredient = recipe.getInputItems().get(index);
            Position position = itemPosition(
                true,
                recipe.getInputItems().size(),
                index,
                splitInputColumns,
                singleInput
            );
            builder.addSlot(RecipeIngredientRole.INPUT, position.x() + 1, position.y() + 1)
                .addItemStacks(Arrays.stream(ingredient.getItems()).map(ItemStackTemplate::create).toList());
        }
        if (recipe.hasFluidInput()) {
            Position position = fluidPosition(true, splitInputColumns, singleInput);
            JeiFluidUtil.addInputSlot(
                builder,
                INPUT_FLUID,
                position.x() + 1,
                position.y() + 1,
                16,
                16,
                recipe.getHasCauldron()
            );
        }

        boolean singleOutput = isSingleSlotOutput(recipe);
        boolean splitOutputColumns = !recipe.getResultItems().isEmpty() && recipe.hasFluidOutput();
        for (int index = 0; index < recipe.getResultItems().size(); index++) {
            ChanceItemStack result = recipe.getResultItems().get(index);
            Position position = itemPosition(
                false,
                recipe.getResultItems().size(),
                index,
                splitOutputColumns,
                singleOutput
            );
            ItemStack stack = result.stack().create();
            if (result.count() instanceof ConstantValue) {
                stack.setCount(result.getMaxCount());
            }
            IRecipeSlotBuilder resultSlot = builder.addSlot(
                RecipeIngredientRole.OUTPUT,
                position.x() + 1,
                position.y() + 1
            ).add(stack);
            JeiRecipeUtil.addTooltips(resultSlot, result.getMaxCount(), result.count());
        }
        // 虚拟气体输出没有可注册的流体槽位，由 draw 阶段用动态蒸汽图标绘制。
        if (!recipe.getHasCauldron().transforms().isEmpty()) {
            Position position = fluidPosition(false, splitOutputColumns, singleOutput);
            JeiFluidUtil.addOutputSlots(
                builder,
                OUTPUT_FLUID,
                position.x() + 1,
                position.y() + 1,
                16,
                16,
                recipe.getHasCauldron()
            );
        }
    }

    @Override
    public void createRecipeExtras(
        IRecipeExtrasBuilder builder,
        RecipeHolder<PlasmaJetBlastingRecipe> holder,
        IFocusGroup focuses
    ) {
        JeiFluidUtil.suppressHoverOverlays(builder);
    }

    @Override
    public void draw(
        RecipeHolder<PlasmaJetBlastingRecipe> holder,
        IRecipeSlotsView recipeSlotsView,
        GuiGraphicsExtractor graphics,
        double mouseX,
        double mouseY
    ) {
        PlasmaJetBlastingRecipe recipe = holder.value();
        boolean enhanced = PlasticraftJeiPlugin.isEnhancedRecipe(holder);
        boolean singleInput = isSingleSlotInput(recipe);
        boolean singleOutput = isSingleSlotOutput(recipe);
        boolean splitInputColumns = !recipe.getInputItems().isEmpty() && recipe.hasFluidInput();
        boolean splitOutputColumns = !recipe.getResultItems().isEmpty() && recipe.hasFluidOutput();
        int frame = this.animationTimer.getValue();

        this.background.draw(graphics, 0, 0);
        this.drawInputSide(graphics, recipe, singleInput, splitInputColumns, enhanced, frame);
        this.drawOutputSide(graphics, recipe, singleOutput, splitOutputColumns, enhanced, frame);
        this.drawPlasmaStage(graphics, enhanced, frame);

        Font font = Minecraft.getInstance().font;
        if (singleInput && recipe.hasFluidInput()) {
            Component inputAmount = Component.literal(recipe.getHasCauldron().consume() + " mB");
            graphics.centeredText(font, inputAmount, 24, AMOUNT_TEXT_Y, COLOR_AMOUNT_TEXT);
        }
        if (singleOutput) {
            PlasmaJetBlastingRecipe.GasOutput gas = recipe.gasOutput().orElse(null);
            if (gas != null) {
                Component gasAmount = Component.literal(gas.amount() + " mB");
                graphics.centeredText(font, gasAmount, 144, AMOUNT_TEXT_Y, COLOR_AMOUNT_TEXT);
            } else if (recipe.hasFluidOutput()) {
                Component fluidAmount = Component.literal(recipe.getHasCauldron().produce() + " mB");
                graphics.centeredText(font, fluidAmount, 144, AMOUNT_TEXT_Y, COLOR_AMOUNT_TEXT);
            }
        }
        this.drawRateBadge(graphics, font, enhanced);
    }

    @Override
    public void getTooltip(
        ITooltipBuilder tooltip,
        RecipeHolder<PlasmaJetBlastingRecipe> holder,
        IRecipeSlotsView recipeSlotsView,
        double mouseX,
        double mouseY
    ) {
        PlasmaJetBlastingRecipe recipe = holder.value();
        boolean enhanced = PlasticraftJeiPlugin.isEnhancedRecipe(holder);
        boolean singleInput = isSingleSlotInput(recipe);
        boolean singleOutput = isSingleSlotOutput(recipe);
        boolean splitInputColumns = !recipe.getInputItems().isEmpty() && recipe.hasFluidInput();
        boolean splitOutputColumns = !recipe.getResultItems().isEmpty() && recipe.hasFluidOutput();
        if (recipe.hasFluidInput()) {
            Position position = fluidPosition(true, splitInputColumns, singleInput);
            if (insideSlotOrCollar(position, singleInput, mouseX, mouseY)) {
                tooltip.add(Component.literal(recipe.getHasCauldron().consume() + " mB"));
                return;
            }
        }
        PlasmaJetBlastingRecipe.GasOutput gas = recipe.gasOutput().orElse(null);
        if (gas != null) {
            Position position = fluidPosition(false, splitOutputColumns, singleOutput);
            if (insideSlotOrCollar(position, singleOutput, mouseX, mouseY)) {
                tooltip.add(virtualFluidName(gas.id()));
                VaporDrawableSet.addEnvironment(tooltip, gas.id());
                if (CondenserGas.isGas(gas.id())) {
                    addVaporizationRate(tooltip, recipe, enhanced);
                } else {
                    tooltip.add(Component.literal(gas.amount() + " mB"));
                }
                return;
            }
        } else if (recipe.hasFluidOutput()) {
            Position position = fluidPosition(false, splitOutputColumns, singleOutput);
            if (insideSlotOrCollar(position, singleOutput, mouseX, mouseY)) {
                tooltip.add(Component.literal(recipe.getHasCauldron().produce() + " mB"));
                return;
            }
        }
        boolean insideJetArea = mouseX >= 56 && mouseX < 112 && mouseY >= 36 && mouseY < 66;
        boolean insideRateBadge = mouseX >= 51 && mouseX < 117 && mouseY >= 68 && mouseY < 81;
        if (insideJetArea || insideRateBadge) {
            tooltip.add(Component.translatable(
                enhanced
                    ? "jei.anvilcraftplasticraft.plasma_jet.enhanced"
                    : "jei.anvilcraftplasticraft.plasma_jet.normal"
            ));
            addVaporizationRate(tooltip, recipe, enhanced);
        }
    }

    private static void addVaporizationRate(ITooltipBuilder tooltip, PlasmaJetBlastingRecipe recipe, boolean enhanced) {
        tooltip.add(Component.translatable("jei.anvilcraftplasticraft.vaporization_rate", vaporizationRate(enhanced)));
        if (recipe.gasOutput().isPresent() && CondenserTowerProcess.isDirectVaporizationRecipe(recipe)) {
            tooltip.add(Component.translatable("jei.anvilcraftplasticraft.small_container_limit",
                CondenserTowerProcess.SMALL_CONTAINER_LIMIT));
        }
    }

    private void drawInputSide(
        GuiGraphicsExtractor graphics,
        PlasmaJetBlastingRecipe recipe,
        boolean singleInput,
        boolean splitInputColumns,
        boolean enhanced,
        int frame
    ) {
        if (singleInput) {
            this.conduitExtension.draw(graphics, 36, 26);
            this.tankCollar.draw(graphics, SINGLE_LEFT_FRAME_X, SINGLE_FRAME_Y);
            if (recipe.hasFluidInput()) {
                this.amountPill.draw(graphics, 2, 47);
            }
            (enhanced ? this.enhancedChevrons : this.normalChevrons)[frame].draw(graphics, 40, 29);
            return;
        }
        for (int index = 0; index < recipe.getInputItems().size(); index++) {
            Position position = itemPosition(true, recipe.getInputItems().size(), index, splitInputColumns, false);
            this.slot.draw(graphics, position.x(), position.y());
        }
        if (recipe.hasFluidInput()) {
            Position position = fluidPosition(true, splitInputColumns, false);
            this.slot.draw(graphics, position.x(), position.y());
        }
        (enhanced ? this.enhancedShortChevrons : this.normalShortChevrons)[frame].draw(graphics, 45, 29);
    }

    private void drawOutputSide(
        GuiGraphicsExtractor graphics,
        PlasmaJetBlastingRecipe recipe,
        boolean singleOutput,
        boolean splitOutputColumns,
        boolean enhanced,
        int frame
    ) {
        PlasmaJetBlastingRecipe.GasOutput gas = recipe.gasOutput().orElse(null);
        if (singleOutput) {
            this.conduitExtension.draw(graphics, 124, 26);
            (gas != null ? this.vaporCollar : this.tankCollar).draw(graphics, SINGLE_RIGHT_FRAME_X, SINGLE_FRAME_Y);
            if (gas != null || recipe.hasFluidOutput()) {
                this.amountPill.draw(graphics, 122, 47);
            }
            (enhanced ? this.enhancedChevrons : this.normalChevrons)[frame].draw(graphics, 116, 29);
            if (gas != null) {
                this.vaporDrawables.draw(graphics, gas.id(), SINGLE_RIGHT_SLOT_X + 1, SINGLE_SLOT_Y + 1);
            }
            return;
        }
        for (int index = 0; index < recipe.getResultItems().size(); index++) {
            Position position = itemPosition(false, recipe.getResultItems().size(), index, splitOutputColumns, false);
            this.slot.draw(graphics, position.x(), position.y());
        }
        if (recipe.hasFluidOutput()) {
            Position position = fluidPosition(false, splitOutputColumns, false);
            (gas != null ? this.vaporSlot : this.slot).draw(graphics, position.x(), position.y());
            if (gas != null) {
                this.vaporDrawables.draw(graphics, gas.id(), position.x() + 1, position.y() + 1);
            }
        }
        (enhanced ? this.enhancedShortChevrons : this.normalShortChevrons)[frame].draw(graphics, 113, 29);
    }

    private void drawPlasmaStage(GuiGraphicsExtractor graphics, boolean enhanced, int frame) {
        (enhanced ? this.enhancedGlow : this.normalGlow).draw(graphics, 71, 38);
        (enhanced ? this.enhancedPlasmaJets : this.plasmaJets)[frame].draw(graphics, PLASMA_X, PLASMA_Y);
        graphics.fill(53, 69, 115, 70, enhanced ? ACCENT_ENHANCED : ACCENT_NORMAL);
        graphics.nextStratum();
        RenderSupport.renderBlockAt(graphics, this.largeCauldron, CAULDRON_CENTER_X, CAULDRON_CENTER_Y, 6.2f);
    }

    private void drawRateBadge(GuiGraphicsExtractor graphics, Font font, boolean enhanced) {
        Component rate = Component.literal(vaporizationRate(enhanced) + " mB/gt");
        int totalWidth = BADGE_ICON_SIZE + BADGE_ICON_GAP + font.width(rate);
        int startX = 84 - totalWidth / 2;
        IDrawable badgeIcon = enhanced ? this.enhancedBadgeIcon : this.normalBadgeIcon;
        badgeIcon.draw(graphics, startX, 71);
        graphics.text(
            font,
            rate,
            startX + BADGE_ICON_SIZE + BADGE_ICON_GAP,
            RATE_TEXT_Y,
            enhanced ? COLOR_ENHANCED_RATE : COLOR_NORMAL_RATE,
            true
        );
    }

    private static int vaporizationRate(boolean enhanced) {
        return enhanced
            ? CondenserTowerProcess.ENHANCED_VAPORIZATION_PER_JET
            : CondenserTowerProcess.VAPORIZATION_PER_JET;
    }

    private static Component virtualFluidName(Identifier id) {
        return Component.translatable("jei.anvilcraftplasticraft.gas." + id.getPath());
    }

    private static boolean isSingleSlotInput(PlasmaJetBlastingRecipe recipe) {
        int itemCount = recipe.getInputItems().size();
        return (itemCount == 0 && recipe.hasFluidInput()) || (itemCount == 1 && !recipe.hasFluidInput());
    }

    private static boolean isSingleSlotOutput(PlasmaJetBlastingRecipe recipe) {
        int itemCount = recipe.getResultItems().size();
        return (itemCount == 0 && recipe.hasFluidOutput()) || (itemCount == 1 && !recipe.hasFluidOutput());
    }

    private static boolean insideSlotOrCollar(
        Position position,
        boolean singleCollar,
        double mouseX,
        double mouseY
    ) {
        int x = singleCollar ? position.x() - 3 : position.x();
        int y = singleCollar ? position.y() - 3 : position.y();
        int size = singleCollar ? 24 : 18;
        return mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size;
    }

    private static Position itemPosition(
        boolean input,
        int count,
        int index,
        boolean splitColumns,
        boolean singleSlot
    ) {
        if (singleSlot) {
            return new Position(input ? SINGLE_LEFT_SLOT_X : SINGLE_RIGHT_SLOT_X, SINGLE_SLOT_Y);
        }
        int x = input ? (splitColumns ? 5 : 15) : (splitColumns ? 126 : 135);
        return new Position(x, slotRow(count, index));
    }

    private static Position fluidPosition(
        boolean input,
        boolean splitColumns,
        boolean singleSlot
    ) {
        if (singleSlot) {
            return new Position(input ? SINGLE_LEFT_SLOT_X : SINGLE_RIGHT_SLOT_X, SINGLE_SLOT_Y);
        }
        int x = input ? (splitColumns ? 24 : 15) : (splitColumns ? 145 : 135);
        return new Position(x, SINGLE_SLOT_Y);
    }

    private static int slotRow(int count, int index) {
        if (count <= 1) {
            return SINGLE_SLOT_Y;
        }
        if (count == 2) {
            return 14 + index * 20;
        }
        return 6 + index * 20;
    }

    private static IDrawable widget(IGuiHelper helper, Identifier widgets, int u, int v, int width, int height) {
        return helper.drawableBuilder(widgets, u, v, width, height)
            .setTextureSize(WIDGETS_WIDTH, WIDGETS_HEIGHT)
            .build();
    }

    private static IDrawable[] createFlowFrames(IGuiHelper helper, Identifier widgets, int u, int width) {
        IDrawable[] frames = new IDrawable[PLASMA_FRAME_COUNT];
        for (int index = 0; index < PLASMA_FRAME_COUNT; index++) {
            frames[index] = widget(helper, widgets, u, 36 + index * 4, width, 4);
        }
        return frames;
    }

    private static IDrawable[] createPlasmaFrames(IGuiHelper helper, String texture) {
        Identifier location = AnvilcraftPlasticraft.of("textures/gui/jei/" + texture);
        IDrawable[] frames = new IDrawable[PLASMA_FRAME_COUNT];
        for (int index = 0; index < PLASMA_FRAME_COUNT; index++) {
            frames[index] = helper.drawableBuilder(
                location,
                0,
                index * PLASMA_HEIGHT,
                PLASMA_WIDTH,
                PLASMA_HEIGHT
            ).setTextureSize(PLASMA_WIDTH, PLASMA_HEIGHT * PLASMA_FRAME_COUNT).build();
        }
        return frames;
    }

    private record Position(int x, int y) {
    }
}
