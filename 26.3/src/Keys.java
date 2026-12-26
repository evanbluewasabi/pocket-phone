package dev.pocket;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.KeyEvent;

/**
 * Minecraft 26.3 reports SDL scancodes instead of GLFW key codes. The phone's apps
 * (and the web helper's virtual keys) are written against the GLFW numbers, so every
 * key event is translated here, once. Never compare KeyEvent.key() to a number elsewhere.
 */
final class Keys {
    private Keys() {}

    static int code(KeyEvent e) {
        int k = e.key();
        if (k >= InputConstants.KEY_A && k <= InputConstants.KEY_Z) return 'A' + k - InputConstants.KEY_A;
        if (k >= InputConstants.KEY_1 && k <= InputConstants.KEY_9) return '1' + k - InputConstants.KEY_1;
        return switch (k) {
            case InputConstants.KEY_0 -> '0';
            case InputConstants.KEY_SPACE -> 32;
            case InputConstants.KEY_ESCAPE -> 256;
            case InputConstants.KEY_RETURN -> 257;
            case InputConstants.KEY_TAB -> 258;
            case InputConstants.KEY_BACKSPACE -> 259;
            case InputConstants.KEY_DELETE -> 261;
            case InputConstants.KEY_RIGHT -> 262;
            case InputConstants.KEY_LEFT -> 263;
            case InputConstants.KEY_DOWN -> 264;
            case InputConstants.KEY_UP -> 265;
            case InputConstants.KEY_PAGEUP -> 266;
            case InputConstants.KEY_PAGEDOWN -> 267;
            case InputConstants.KEY_HOME -> 268;
            case InputConstants.KEY_END -> 269;
            case InputConstants.KEY_NUMPADENTER -> 335;
            case InputConstants.KEY_LALT -> 342;
            case InputConstants.KEY_RALT -> 346;
            default -> -1;
        };
    }
}
