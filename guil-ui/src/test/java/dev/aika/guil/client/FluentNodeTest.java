package dev.aika.guil.client;

import dev.aika.guil.ui.Button;
import dev.aika.guil.ui.CycleButton;
import dev.aika.guil.ui.Dropdown;
import dev.aika.guil.ui.FluentNode;
import dev.aika.guil.ui.IndicatorButton;
import dev.aika.guil.ui.Slider;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiRect;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FluentNodeTest {
    @Test
    void chainsPreserveControlAndOptionTypesAcrossPackages() {
        Slider slider = Ui.slider(0, 100).tooltip(() -> Ui.text("Volume")).step(5);
        assertEquals(5, slider.step());

        Button button = Ui.button("Before");
        Button styled = button.clip().style(style -> {}).visible(true).label("After");
        assertSame(button, styled);

        Dropdown<Integer> dropdown = Ui.dropdown(List.of(1, 2), Object::toString)
            .transformOrigin(0.5, 0.5).inputEnabled(true).selectedIndex(1);
        assertEquals(2, dropdown.selected());
        CycleButton<Integer> cycle = Ui.cycleButton(List.of(3, 4), Object::toString)
            .onHover(hovered -> {}).tooltipDelay(100).selectedIndex(0);
        assertEquals(3, cycle.selected());
        for (IndicatorButton trigger : List.of(dropdown.button(), cycle.button())) {
            assertEquals(UiRect.EMPTY, trigger.indicatorBounds());
        }
    }

    @Test
    void everySelfReturningOverloadUsesTheControlType() throws ReflectiveOperationException {
        Class<?> fluent = Button.class.getSuperclass();
        assertEquals(FluentNode.class, fluent);
        assertTrue(Modifier.isPublic(fluent.getModifiers()));
        for (Constructor<?> constructor : fluent.getDeclaredConstructors()) {
            int modifiers = constructor.getModifiers();
            assertFalse(Modifier.isPublic(modifiers) || Modifier.isProtected(modifiers));
        }
        Button button = Ui.button("Reflect");
        assertSame(button, Button.class.getMethod("clip").invoke(button));
        for (Method method : UiNode.class.getDeclaredMethods()) {
            if (!Modifier.isPublic(method.getModifiers()) || Modifier.isStatic(method.getModifiers())
                || method.getReturnType() != UiNode.class) continue;
            Method override = fluent.getMethod(method.getName(), method.getParameterTypes());
            if (method.getName().equals("parent") || method.getName().equals("mount")) {
                assertEquals(method, override);
            } else {
                assertEquals(fluent.getTypeParameters()[0], override.getGenericReturnType(), method.toString());
            }
        }
    }
}
