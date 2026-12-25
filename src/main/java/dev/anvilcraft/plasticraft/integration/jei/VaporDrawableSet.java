package dev.anvilcraft.plasticraft.integration.jei;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.recipe.CondenserGas;
import mezz.jei.api.gui.ITickTimer;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.helpers.IGuiHelper;
import net.minecraft.client.gui.GuiGraphics;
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
        ResourceLocation canonical = CondenserGas.canonicalize(gas);
        IDrawable[] frames = this.water;
        if (CondenserGas.GASEOUS_OIL.equals(canonical) || CondenserGas.GASEOUS_HIGH_HEAT_FUEL.equals(canonical)
            || CondenserGas.GASEOUS_PLASTIC_OIL.equals(canonical)) {
            frames = this.oil;
        } else if (CondenserGas.GASEOUS_EXPERIENCE.equals(canonical)) {
            frames = this.experience;
        }
        frames[this.frameTimer.getValue()].draw(graphics, x, y);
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
