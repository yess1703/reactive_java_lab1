package ru.music.api;

public record AudioFeatures(int bpm, double energy, double danceability) {
    public AudioFeatures {
        if (bpm < 40 || bpm > 220 || !Double.isFinite(energy) || energy < 0 || energy > 1
                || !Double.isFinite(danceability) || danceability < 0 || danceability > 1)
            throw new IllegalArgumentException("Некорректные аудиохарактеристики");
    }
}
