# Интеграция каталога и статистики

Профиль Maven statistics подключает готовый адаптер к модулю Лики из PR №2. Используются её LiveStatsPanel и LiveStatisticsAggregator; LiveStatsService дополнен внешним источником и защитой жизненного цикла. Общая сборка проверяется отдельно от каталога.

Запуск: `run.ps1 -Statistics`. Проверка: `run.ps1 -Action combined-ui-test`. Команды, различия контрактов и результаты находятся в [combined-check.md](combined-check.md). Отдельная статистика с собственным генератором сохраняется через live-stats.ps1 в корне репозитория.

Ниже описан общий контракт для независимой разработки дополнительных модулей. StatisticsProvider уже реализован в statistics-adapter.

Разделение: Дарья реализует каталог; Лика — статистику, чарты и дашборд. Контракт реализован в shared-api. Плеер и плейлисты в эту договорённость не входят.

## Потоки данных

FeatureContext содержит:

- catalog(): Observable<CatalogSnapshot>. Сразу отдаёт последний снимок, затем обновления. tracks содержит весь каталог независимо от поиска и фильтров; снимки неизменяемы.
- listenings(): Observable<ListeningEvent>. Только новые события без истории. Явное нажатие «Учебное прослушивание» даёт одно событие. Это моделируемое действие без аудио.

CatalogSnapshot: sessionId, phase, tracks, message. Фазы: IDLE, LOADING, READY, STOPPED, ERROR. Новый запуск даёт новую сессию. Ключ трека: sessionId + track.id. При смене сессии каталог заменяется; историю событий статистика хранит отдельно.

ListeningEvent: eventId, catalogSessionId, track, occurredAt (Instant). Трек содержит genre и artist.country. Повторное нажатие создаёт новый eventId. Загрузка, выделение строки и фильтрация не создают прослушиваний.

Для распределения каталога пересчитывай снимок: нельзя складывать каждый полный снимок в накопитель, иначе появятся дубли. Для статистики прослушиваний накапливай события. До подписки история не воспроизводится. При обычном запуске все модули подписываются до пользовательских действий; сохранение между запусками — ответственность статистики.

## Контракт вкладки

Создай Maven-модуль с зависимостью ru.music:shared-api:1.0.0 и своими необходимыми библиотеками. Внутренние классы catalog импортировать не нужно. app вызывает view/start/close в FX-потоке. start и close должны быть идемпотентны и не ждать фоновых операций.

```java
public final class StatisticsProvider implements ru.music.api.FeatureModuleProvider {
    public ru.music.api.FeatureModule create(ru.music.api.FeatureContext context) {
        return new StatisticsModule(context);
    }
}
```

StatisticsModule реализует FeatureModule: id(), title(), view(), start(), close(). Например id="statistics", title="Статистика". Для реакции на открытие вкладки есть необязательный onShown(); app вызывает его в FX-потоке. Адаптер статистики после завершения переключения вкладки ставит полную перерисовку LiveStatsPanel в очередь EDT. Это нужно для Swing-контента, созданного в скрытой вкладке: одних обновлений компонентов недостаточно для корректного изображения SwingNode.

Добавь src/main/resources/META-INF/services/ru.music.api.FeatureModuleProvider с полным именем провайдера, например ru.music.statistics.StatisticsProvider.

## Обработка и ресурсы

catalog приходит из обработки; событие прослушивания — из UI. До агрегации используй observeOn вычислительного scheduler; до изменения JavaFX — scheduler на Platform.runLater. Подписки храни в CompositeDisposable и освобождай в close. Не применяй blockingGet, sleep и синхронное чтение файлов в цепочке.

Пример направления: context.listenings().observeOn(Schedulers.computation()).scan(...).observeOn(Schedulers.from(Platform::runLater)).subscribe(...). Накопитель, окна обновления, сохранение и графики относятся к твоему модулю. Изменяемый накопитель нельзя одновременно отдавать UI и изменять; публикуй неизменяемый снимок.

## Подключение

1. Разрабатывай с собственными BehaviorSubject<CatalogSnapshot> и PublishSubject<ListeningEvent>, создавая FeatureContext без catalog и app.
2. Добавь свой Maven-модуль в parent и его зависимость в app/pom.xml. Это изменения сборки; Java-код каталога и app для регистрации не меняется.
3. Maven скопирует jar в app/target/lib. ServiceLoader обнаружит провайдер и добавит вкладку.
4. Используй общий CSS: heading, muted, surface, primary-button, error-label, section-label. Theme подключён к Scene один раз.
5. Проверь полную загрузку, новую сессию, ошибку с частичными данными, два события одного трека и отсутствие дублей от фильтрации.
6. Проверь закрытие: после dispose графики не обновляются и потоки завершаются.

Базовая сборка не содержит второго модуля; каталог полностью работает самостоятельно. shared-api позволяет компилировать и тестировать статистику без catalog. Собственную аналитику, историю и чарты проверяет Лика.
