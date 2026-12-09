package ru.music.api;

public enum Genre {
    POP("Поп"), ROCK("Рок"), JAZZ("Джаз"), CLASSICAL("Классика"),
    ELECTRONIC("Электронная музыка"), HIP_HOP("Хип-хоп");
    private final String label;
    Genre(String label) { this.label = label; }
    @Override public String toString() { return label; }
}
