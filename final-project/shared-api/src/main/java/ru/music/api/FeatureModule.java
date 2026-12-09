package ru.music.api;

import javafx.scene.Parent;

/** Called on the JavaFX thread; start/close must be idempotent and nonblocking. */
public interface FeatureModule extends AutoCloseable {
    String id();
    String title();
    Parent view();
    void start();
    /** Called on the JavaFX thread when the user opens this module's tab. */
    default void onShown() { }
    @Override void close();
}
