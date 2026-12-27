package dev.anvilcraft.plasticraft.integration.jei;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.recipe.GasEnvironment;
import mezz.jei.api.gui.ITickTimer;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.helpers.IGuiHelper;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

final class VaporDrawableSet {
    private static final int FRAME_COUNT = 4;
    private static final int FRAME_SIZE = 16;
    private static final int TEXTURE_HEIGHT = FRAME_SIZE * FRAME_COUNT;

    private final IDrawable[] water;
    private final IDrawable[] oil;
    private final IDrawable[] experience;
    private final ITickTimer frameTimer;

    VaporDrawableSet(IGuiHelper helper) {
        this.water = createFrames(helper, "steam.png");
        this.oil = createFrames(helper, "oil_steam.png");
        this.experience = createFrames(helper, "experience_steam.png");
        this.frameTimer = helper.createTickTimer(24, FRAME_COUNT - 1, false);
    }

    void draw(GuiGraphics graphics, ResourceLocation gas, int x, int y) {
        IDrawable[] frames = switch (GasEnvironment.of(gas)) {
            case OIL -> this.oil;
            case EXPERIENCE -> this.experience;
            case WATER -> this.water;
            case null -> this.water;
        };
        frames[this.frameTimer.getValue()].draw(graphics, x, y);
    }

    static void addEnvironment(ITooltipBuilder tooltip, ResourceLocation gas) {
        var environment = GasEnvironment.of(gas);
        if (environment == null) {
            return;
        }
        tooltip.add(Component.translatable(switch (environment) {
            case WATER -> "jei.anvilcraftplasticraft.environment.water";
            case OIL -> "jei.anvilcraftplasticraft.environment.oil";
            case EXPERIENCE -> "jei.anvilcraftplasticraft.environment.experience";
        }));
        tooltip.add(Component.translatable("jei.anvilcraftplasticraft.environment.range"));
    }

    private static IDrawable[] createFrames(IGuiHelper helper, String texture) {
        ResourceLocation location = AnvilcraftPlasticraft.of("textures/gui/jei/" + texture);
        IDrawable[] frames = new IDrawable[FRAME_COUNT];
        for (int index = 0; index < FRAME_COUNT; index++) {
            frames[index] = helper.drawableBuilder(
                location,
                0,
                index * FRAME_SIZE,
                FRAME_SIZE,
                FRAME_SIZE
            ).setTextureSize(FRAME_SIZE, TEXTURE_HEIGHT).build();
        }
        return frames;
    }
}
