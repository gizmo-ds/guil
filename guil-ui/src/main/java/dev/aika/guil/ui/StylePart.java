package dev.aika.guil.ui;

import java.util.Objects;
import java.util.function.Supplier;

/** A painted region. Instance identity (including interaction state) is independent of the CSS name. */
public final class StylePart {
    @FunctionalInterface public interface HitTest { boolean contains(double x, double y); }

    private final UiNode owner;
    final String key;
    final String name;
    /** CSS type for theme painters when the part belongs to a virtual element, such as a scrollbar. */
    String virtualType;
    UiNode host;
    private HitTest hit;
    private int states;
    ComputedStyle computed;
    CssVariables variables = CssVariables.EMPTY;

    StylePart(UiNode owner, String name, String key) {
        this.owner = owner;
        this.name = name;
        this.key = key;
        host = owner;
    }

    // Real parts use their node's cascade, visuals and interaction state, not a virtual CSS key.
    static StylePart child(UiNode owner, String name, UiNode node) {
        StylePart part = new StylePart(owner, name, null);
        part.host = node;
        return part;
    }

    public String name() { return name; }
    public UiNode owner() { return owner; }
    public UiStyle style() { return key == null ? host.style() : owner.partStyle(key); }
    public ComputedStyle computedStyle() {
        if (key == null) return host.computedStyle();
        if (computed == null) computed = new ComputedStyle(owner, this);
        return computed;
    }
    UiStyle inheritedValues() {
        return style() != UiStyle.DEFAULT ? style() : CssStyleResolver.inheritedPart(owner, host.style());
    }
    public UiRect resolveBounds(UiRect area, int width, int height) {
        return ControlPart.center(style(), area, width, height);
    }
    public Visual visual(PaintContext context, UiRect bounds) {
        if (key == null) return host.visuals == null ? Visual.EMPTY : host.visuals.displayed;
        return CssEffects.part(owner, key, context.nanoTime(), bounds);
    }
    /** Automatic hit testing uses the same layout coordinates as the owner's input callbacks. */
    public StylePart bounds(Supplier<UiRect> bounds) {
        Objects.requireNonNull(bounds);
        return hitTest((x, y) -> bounds.get().contains(x, y));
    }
    public StylePart hitTest(HitTest test) {
        checkVirtual();
        hit = Objects.requireNonNull(test);
        if (owner.runtime != null) owner.runtime.invalidateHover();
        return this;
    }
    public boolean hovered() { return (states() & CssData.HOVER) != 0; }
    public boolean active() { return (states() & CssData.ACTIVE) != 0; }
    public boolean focused() { return (states() & CssData.FOCUS) != 0; }
    public boolean focusVisible() { return (states() & CssData.FOCUS_VISIBLE) != 0; }
    public void hovered(boolean on) {
        checkVirtual();
        if (hit != null) throw new IllegalStateException("Automatic part hit testing is enabled");
        change(CssData.HOVER, on);
    }
    public void active(boolean on) { checkVirtual(); change(CssData.ACTIVE, on); }
    public void focused(boolean on, boolean visible) {
        checkVirtual();
        int mask = CssData.FOCUS | CssData.FOCUS_VISIBLE | CssData.FOCUS_WITHIN;
        set((states & ~mask) | (on ? CssData.FOCUS | CssData.FOCUS_WITHIN | (visible ? CssData.FOCUS_VISIBLE : 0) : 0));
    }
    private void checkVirtual() {
        if (key == null) throw new IllegalStateException("The child node manages this part's state");
        owner.checkMutation();
    }
    int states() { return key == null ? host.cssStates() : states | (owner.cssStates() & (CssData.DISABLED | CssData.ENABLED)); }
    boolean acceptsPointer() {
        UiStyle s = style();
        return owner.isEnabled() && s.layoutStyle().display() != dev.aika.guil.Display.NONE
            && !"hidden".equals(s.property("visibility", String.class)) && !"none".equals(s.property("pointer-events", String.class));
    }
    void pointer(boolean inside, double x, double y) {
        if (hit == null) return;
        change(CssData.HOVER, inside && acceptsPointer() && hit.contains(x, y));
    }
    void captured(boolean on) {
        if (!on || hit != null && owner.activatesPart(this)) change(CssData.ACTIVE, on);
    }
    void clear() { set(0); }
    private void change(int bit, boolean on) { set(on ? states | bit : states & ~bit); }
    private void set(int next) {
        int changed = states ^ next;
        if (changed == 0) return;
        states = next;
        if (owner.runtime != null && owner.css.scope != null && (owner.css.scope.partStates & changed) != 0)
            CssStyleResolver.partChanged(this);
    }
}
