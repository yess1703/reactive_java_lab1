package ru.music.integration;

import ru.music.api.ListeningEvent;
import ru.music.live.PlayEvent;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Mapping is owned by one statistics subscription, never shared across threads. */
public final class LegacyEventMapper {
    private record Key(UUID session, long track) { }
    private final Map<Key, Long> identities = new HashMap<>();
    private long nextId;
    public PlayEvent map(ListeningEvent event) {
        var source = event.track();
        long id = identities.computeIfAbsent(new Key(event.catalogSessionId(), source.id()), ignored -> ++nextId);
        var artist = new ru.music.Artist(id, source.artist().name(), source.artist().country());
        var album = new ru.music.Album(id, source.album().title(), source.album().releaseDate(), artist);
        var features = source.audioFeatures();
        var track = new ru.music.Track(id, source.title(), source.durationSeconds(), 0,
                album.releaseDate(), ru.music.Genre.valueOf(source.genre().name()),
                new ru.music.AudioFeatures(features.bpm(), features.energy(), features.danceability()),
                source.tags(), album);
        return new PlayEvent(track, event.occurredAt().toEpochMilli());
    }
}
