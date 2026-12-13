package dev.aika.guil.minecraft.fabric;

import dev.aika.guil.Size;
import dev.aika.guil.ui.TextMeasurer;
import dev.aika.guil.ui.UiHost;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiTheme;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import java.util.Objects;

/**
 * {@link UiHost} backed by a Minecraft client instance.
 *
 * <p>Text is measured with the client font, feedback plays the vanilla button click, and the
 * clipboard is bridged to {@link Minecraft#keyboardHandler} so copy and paste behave like native
 * widgets.</p>
 */
public record MinecraftUiHost(Minecraft minecraft, UiTheme theme) implements UiHost {
    public MinecraftUiHost {
        Objects.requireNonNull(minecraft, "minecraft must not be null");
        Objects.requireNonNull(theme, "theme must not be null");
    }

    @Override
    public TextMeasurer textMeasurer() {
        return text -> new Size(minecraft.font.width(text), minecraft.font.lineHeight);
    }

    @Override
    public void onFeedback(Feedback feedback, UiNode node) {
        if (feedback == Feedback.BUTTON_CLICK || feedback == Feedback.CHECKBOX_TOGGLE || feedback == Feedback.TAB_SELECT) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    @Override
    public String clipboardText() {
        KeyboardHandler keyboardHandler = minecraft.keyboardHandler;
        return keyboardHandler == null ? null : keyboardHandler.getClipboard();
    }

    @Override
    public void clipboardText(String value) {
        KeyboardHandler keyboardHandler = minecraft.keyboardHandler;
        // Vanilla ignores empty clipboard writes; mirror that instead of clearing the system clipboard.
        if (keyboardHandler != null && value != null && !value.isEmpty()) {
            keyboardHandler.setClipboard(value);
        }
    }
}
