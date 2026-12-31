package dev.aika.guil.examples.fabric;

import dev.aika.guil.Align;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.Justify;
import dev.aika.guil.ui.AnimatedDouble;
import dev.aika.guil.ui.AnimatedOverlay;
import dev.aika.guil.ui.Easing;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.Keyframes;
import dev.aika.guil.ui.Motion;
import dev.aika.guil.ui.MotionPreference;
import dev.aika.guil.ui.Presence;
import dev.aika.guil.ui.State;
import dev.aika.guil.ui.Transition;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiState;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.time.Duration;
import java.util.List;

final class AnimationDemoScreen extends DemoScreen {
    private static final int TEXT = 0xFFFFFFFF;
    private static final int BAR_TRACK = 0xFF3B1512;
    private static final int BAR_FILL = 0xFFE5483C;
    private static final int BUTTON_BG = 0xFF2F4A5A;
    private static final int BUTTON_HOVER_BG = 0xFF3E6B82;
    private static final int BUTTON_FOCUS_BG = 0xFF3A6478;
    private static final int BUTTON_PRESSED_BG = 0xFF223847;
    private static final int PANEL_BG = 0xFF1E2E3A;

    private static final int PANEL_WIDTH = 170;
    private static final int PANEL_HEIGHT = 110;

    private AnimatedOverlay overlay;

    AnimationDemoScreen(Screen parent) {
        super(parent, Component.literal("Animation"));
    }

    @Override
    protected Element createContent(int width, int height) {
        return scope -> {
            State<Integer> insideCount = scope.state(0);
            State<Double> health = scope.state(100.0);
            AnimatedDouble hp = scope.animated(100.0, Motion.spring(Duration.ofMillis(650), 0.75));

            // Lazy handle: only move/open from later input callbacks, never during mount.
            overlay = scope.animatedModal(
                () -> panelContent(insideCount),
                panelX(),
                panelY(),
                Presence.builder()
                    .enter(Motion.tween(Duration.ofMillis(260), Easing.EASE_OUT),
                        visual -> visual.opacity(0.0).scale(0.88).translateY(10.0))
                    .exit(Motion.tween(Duration.ofMillis(200), Easing.EASE_IN),
                        visual -> visual.opacity(0.0).scale(0.92).translateY(6.0))
                    .build());

            UiNode bar = Ui.custom(context -> {
                var bounds = context.visibleBounds();
                if (bounds.isEmpty()) return;
                context.canvas().fillRect(bounds.left(), bounds.top(), bounds.right(), bounds.bottom(), BAR_TRACK);
                int fillWidth = (int) Math.round(bounds.width() * clamp01(hp.get() / 100.0));
                if (fillWidth > 0) {
                    context.canvas().fillRect(bounds.left(), bounds.top(), bounds.left() + fillWidth, bounds.bottom(), BAR_FILL);
                }
            }).style(style -> style.widthPercent(72).height(14));

            return Ui.column(
                Ui.text("Animation").style(style -> style.textColor(TEXT)),
                Ui.cycleButton(List.of(MotionPreference.values()), mode -> "Motion: " + mode)
                    .onChange(mode -> runtime().motionPreference(mode)),
                bar,
                Ui.text(hp, value -> String.valueOf(Math.round(clampHp(value))))
                    .style(style -> style.textColor(TEXT))
                    .bindVisual(hp, (value, visual) -> visual.scale(1.0 + 0.15 * clamp01(value / 100.0))),
                Ui.row(
                    animatedButton("Damage", () -> changeHealth(health, hp, -25.0)),
                    animatedButton("Heal", () -> changeHealth(health, hp, 25.0)),
                    animatedButton("Keys", () -> {
                        health.set(100.0);
                        hp.play(Keyframes.of(
                            Keyframes.at(Duration.ofMillis(500), 15.0),
                            Keyframes.at(Duration.ofMillis(1000), 85.0),
                            Keyframes.at(Duration.ofMillis(1400), 100.0)));
                    }),
                    animatedButton("Snap", () -> {
                        health.set(100.0);
                        hp.snapTo(100.0);
                    }),
                    Ui.button("Panel")
                        .onClick(() -> {
                            AnimatedOverlay current = overlay;
                            if (current != null) {
                                current.moveTo(panelX(), panelY());
                                current.open(true);
                            }
                        })
                        .style(style -> style.backgroundColor(BUTTON_BG).textColor(TEXT))
                ).style(style -> style.flexWrap(FlexWrap.WRAP).gap(6).justifyContent(Justify.CENTER))
            ).style(style -> style.fill().padding(10).gap(8)
                .alignItems(Align.CENTER).justifyContent(Justify.CENTER));
        };
    }

    @Override
    protected void init() {
        super.init();
        overlay.moveTo(panelX(), panelY());
    }

    private UiNode panelContent(State<Integer> insideCount) {
        return Ui.column(
            Ui.text("Panel").style(style -> style.textColor(TEXT)),
            Ui.text(insideCount, value -> "Inside: " + value).style(style -> style.textColor(TEXT)),
            Ui.button("Inside")
                .onClick(() -> insideCount.set(insideCount.get() + 1))
                .style(style -> style.backgroundColor(BUTTON_BG).textColor(TEXT).fillWidth()),
            Ui.button("Close")
                .onClick(() -> {
                    AnimatedOverlay current = overlay;
                    if (current != null) current.open(false);
                })
                .style(style -> style.backgroundColor(BUTTON_BG).textColor(TEXT).fillWidth())
        ).style(style -> style.width(PANEL_WIDTH).padding(10).gap(8).backgroundColor(PANEL_BG));
    }

    private UiNode animatedButton(String label, Runnable action) {
        Motion scale = Motion.spring(Duration.ofMillis(270), 0.16);
        Motion color = Motion.tween(Duration.ofMillis(160), Easing.EASE_OUT);
        return Ui.button(label)
            .onClick(action)
            .style(style -> style.backgroundColor(BUTTON_BG).textColor(TEXT))
            .visualWhen(UiState.HOVERED, visual -> visual.scale(1.06).backgroundColor(BUTTON_HOVER_BG))
            .visualWhen(UiState.FOCUSED, visual -> visual.scale(1.03).backgroundColor(BUTTON_FOCUS_BG))
            .visualWhen(UiState.PRESSED, visual -> visual.scale(0.94).translateY(1.0).backgroundColor(BUTTON_PRESSED_BG))
            .transition(Transition.of(Transition.Property.SCALE, scale)
                .and(Transition.Property.TRANSLATE_Y, scale)
                .and(Transition.Property.BACKGROUND_COLOR, color));
    }

    private static void changeHealth(State<Double> health, AnimatedDouble displayed, double delta) {
        double target = clampHp(health.get() + delta);
        health.set(target);
        displayed.animateTo(target);
    }

    private int panelX() {
        return Math.max(0, (width - PANEL_WIDTH) / 2);
    }

    private int panelY() {
        return Math.max(0, (height - PANEL_HEIGHT) / 2);
    }

    private static double clampHp(double value) {
        return Math.max(0.0, Math.min(100.0, value));
    }

    private static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
