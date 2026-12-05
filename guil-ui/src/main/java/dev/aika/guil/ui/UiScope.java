package dev.aika.guil.ui;

/** State and cleanup facilities available while an {@link Element} is mounted. */
public interface UiScope {
    <T> State<T> useState(T initialValue);

    void onDispose(Runnable cleanup);
}
