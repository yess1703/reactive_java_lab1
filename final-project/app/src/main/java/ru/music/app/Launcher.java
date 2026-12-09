package ru.music.app;

/** Separate launcher supports the regular classpath as well as Maven JavaFX plugin. */
public final class Launcher {
    private Launcher() { }
    public static void main(String[] args) { javafx.application.Application.launch(MusicApplication.class, args); }
}
