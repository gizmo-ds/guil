package dev.aika.guil.minecraft.fabric;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import dev.aika.guil.ui.TextLineLayout;
import dev.aika.guil.ui.TextMeasurer;
import dev.aika.guil.ui.TextSpan;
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
    public Direction defaultDirection() {
        return minecraft.font.isBidirectional() ? Direction.RTL : Direction.LTR;
    }

    @Override
    public TextMeasurer textMeasurer() {
        return new TextMeasurer() {
            @Override public Size measure(String text) {
                var font = minecraft.font;
                String drawn = MinecraftTextLine.needsShaping(text, font.isBidirectional())
                    ? font.bidirectionalShaping(text) : text;
                return new Size(font.width(drawn), font.lineHeight);
            }

            @Override public Size measure(TextSpan span) {
                var font = minecraft.font;
                return new Size(font.width(MinecraftText.styled(font, span)), font.lineHeight);
            }

            @Override public TextLineLayout layoutLine(String text, Direction direction) {
                var font = minecraft.font;
                return new MinecraftTextLine(text, font.isBidirectional(), font.getSplitter()::stringWidth);
            }
        };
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
