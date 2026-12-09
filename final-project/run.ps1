param(
    [ValidateSet('run', 'test', 'ui-test', 'combined-ui-test', 'package')][string]$Action = 'run',
    [string]$JdkPath = $env:JAVA_HOME,
    [switch]$SkipBuild,
    [switch]$Statistics
)
$ErrorActionPreference = 'Stop'
if (-not $JdkPath) {
    $candidates = @(
        Get-ChildItem -Path (Join-Path $PSScriptRoot '.tools/jdk*') -Directory -ErrorAction SilentlyContinue
        Get-ChildItem -LiteralPath (Join-Path $env:USERPROFILE '.jdks') -Directory -ErrorAction SilentlyContinue
    )
    foreach ($candidate in $candidates) {
        $release = Join-Path $candidate.FullName 'release'
        if ((Test-Path -LiteralPath $release) -and (Test-Path -LiteralPath (Join-Path $candidate.FullName 'bin/javac.exe'))) {
            $version = [regex]::Match((Get-Content -LiteralPath $release -Raw), 'JAVA_VERSION="(\d+)').Groups[1].Value
            if ($version -and [int]$version -ge 21) { $JdkPath = $candidate.FullName; break }
        }
    }
}
if (-not $JdkPath) { throw 'Нужен JDK 21+: задайте JAVA_HOME или параметр -JdkPath.' }
if (-not (Test-Path -LiteralPath (Join-Path $JdkPath 'bin/javac.exe'))) { throw 'Укажите JDK, а не JRE: не найден bin/javac.exe.' }
$releaseFile = Join-Path $JdkPath 'release'
if (-not (Test-Path -LiteralPath $releaseFile)) { throw 'Не найден release-файл JDK.' }
$majorVersion = [regex]::Match((Get-Content -LiteralPath $releaseFile -Raw), 'JAVA_VERSION="(\d+)').Groups[1].Value
if (-not $majorVersion -or [int]$majorVersion -lt 21) { throw 'Нужен JDK 21 или новее. Текущий JAVA_HOME указывает на старую Java.' }
$env:JAVA_HOME = $JdkPath
$java = Join-Path $JdkPath 'bin/java.exe'
if (-not (Test-Path -LiteralPath $java)) { throw 'Путь к JDK неверен.' }
Push-Location $PSScriptRoot
try {
    $mavenArgs = @('verify')
    if ($Statistics -or $Action -eq 'combined-ui-test') { $mavenArgs += '-Pstatistics' }
    # Reuse an existing workspace cache/settings when supplied, without changing user configuration.
    if (Test-Path -LiteralPath '.tools/m2') { $mavenArgs += "-Dmaven.repo.local=$PSScriptRoot/.tools/m2" }
    if (Test-Path -LiteralPath '.tools/settings.xml') { $mavenArgs += @('-s', (Join-Path $PSScriptRoot '.tools/settings.xml')) }
    if (-not $SkipBuild) {
        & (Join-Path $PSScriptRoot 'mvnw.cmd') @mavenArgs
        if ($LASTEXITCODE -ne 0) { throw 'Сборка или тесты завершились с ошибкой.' }
    } elseif (-not (Test-Path -LiteralPath 'app/target/app-1.0.0.jar')) {
        throw 'Готовая сборка не найдена: запустите без -SkipBuild.'
    }
    if ($Action -in @('test', 'package')) { return }
    $entry = if ($Action -eq 'ui-test') { 'ru.music.app.UiSmokeLauncher' } elseif ($Action -eq 'combined-ui-test') { 'ru.music.app.CombinedUiSmokeLauncher' } else { 'ru.music.app.Launcher' }
    $cp = 'app/target/app-1.0.0.jar;app/target/lib/*'
    if ($Statistics -or $Action -eq 'combined-ui-test') { $cp = 'app/target/app-1.0.0.jar;app/target/lib-statistics/*' }
    if (($Statistics -or $Action -eq 'combined-ui-test') -and -not (Test-Path -LiteralPath 'app/target/lib-statistics/statistics-adapter-1.0.0.jar')) {
        throw 'Общая сборка не найдена: запустите с -Statistics без -SkipBuild.'
    }
    if ($Action -in @('ui-test', 'combined-ui-test')) { $cp = 'app/target/test-classes;' + $cp }
    & $java '-Dfile.encoding=UTF-8' '-Dprism.order=sw' -cp $cp $entry
    if ($LASTEXITCODE -ne 0) { throw 'Приложение завершилось с ошибкой.' }
} finally { Pop-Location }
