package dev.anvilcraft.plasticraft.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** 为自绘控件提供原版界面确认音与滑动刻度音。 */
public final class PlasticraftGuiSounds {
    private PlasticraftGuiSounds() {
    }

    public static void click() {
        click(0);
    }

    public static void click(int delayTicks) {
        play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f), delayTicks);
    }

    public static void tick(float pitch, float volume) {
        tick(pitch, volume, 0);
    }

    public static void tick(float pitch, float volume, int delayTicks) {
        play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, volume), delayTicks);
    }

    private static void play(SimpleSoundInstance sound, int delayTicks) {
        var sounds = Minecraft.getInstance().getSoundManager();
        if (delayTicks > 0) {
            sounds.playDelayed(sound, delayTicks);
        } else {
            sounds.play(sound);
        }
    }
}
