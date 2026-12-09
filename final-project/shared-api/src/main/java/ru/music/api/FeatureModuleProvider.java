package ru.music.api;

/** Implement and register via META-INF/services to add an independent module. */
public interface FeatureModuleProvider {
    FeatureModule create(FeatureContext context);
}
