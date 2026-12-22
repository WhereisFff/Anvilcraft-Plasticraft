package dev.anvilcraft.plasticraft.client.gui;

import com.mojang.blaze3d.platform.InputConstants;

/** 将原始鼠标键号转换为容器操作编号，转交原版控件的鼠标事件保留原键号。 */
public final class ContainerButton {
    private ContainerButton() {
    }

    public static int fromMouse(int button) {
        return switch (button) {
            case InputConstants.MOUSE_BUTTON_LEFT -> 0;
            case InputConstants.MOUSE_BUTTON_RIGHT -> 1;
            case InputConstants.MOUSE_BUTTON_MIDDLE -> 2;
            default -> button;
        };
    }
}
