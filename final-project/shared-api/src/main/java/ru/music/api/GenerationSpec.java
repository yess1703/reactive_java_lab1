package ru.music.api;

public record GenerationSpec(int count, long seed, long periodMillis, int failAfter) {
    public GenerationSpec {
        if (count < 0 || count > 5000 || periodMillis < 0 || periodMillis > 1000 || failAfter < -1)
            throw new IllegalArgumentException("Недопустимые параметры генерации");
    }
    public static GenerationSpec defaults() { return new GenerationSpec(400, 42, 10, -1); }
}
