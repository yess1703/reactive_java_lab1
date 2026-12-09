package ru.music.integration;

import ru.music.api.*;

public final class StatisticsProvider implements FeatureModuleProvider {
    @Override public FeatureModule create(FeatureContext context) { return new StatisticsModule(context); }
}
