param(
    [string]$JdkPath = $env:JAVA_HOME,
    [switch]$Gui,
    [switch]$SkipTests
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)
$OutputEncoding = [Console]::OutputEncoding
if (-not $JdkPath) {
    $candidate = Get-ChildItem -LiteralPath "$env:USERPROFILE\.jdks" -Directory -ErrorAction SilentlyContinue |
        Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName 'bin\javac.exe') } |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1
    if ($candidate) {
        $JdkPath = $candidate.FullName
    }
}
if (-not $JdkPath -or -not (Test-Path -LiteralPath (Join-Path $JdkPath 'bin\javac.exe'))) {
    $javacOnPath = Get-Command javac -ErrorAction SilentlyContinue
    if ($javacOnPath) {
        $JdkPath = Split-Path (Split-Path $javacOnPath.Source)
    }
}
if (-not $JdkPath -or -not (Test-Path -LiteralPath (Join-Path $JdkPath 'bin\javac.exe'))) {
    throw 'Укажите путь к JDK 17 или новее: .\live-stats.ps1 -JdkPath C:\path\to\jdk'
}

$jars = @(
    @{ Name = 'rxjava-3.1.10.jar'; Url = 'https://repo.maven.apache.org/maven2/io/reactivex/rxjava3/rxjava/3.1.10/rxjava-3.1.10.jar' },
    @{ Name = 'reactive-streams-1.0.4.jar'; Url = 'https://repo.maven.apache.org/maven2/org/reactivestreams/reactive-streams/1.0.4/reactive-streams-1.0.4.jar' }
)

Push-Location $PSScriptRoot
try {
    Write-Host 'Модуль 2: скачиваем RxJava при необходимости.'
    New-Item -ItemType Directory -Force -Path 'lib' | Out-Null
    $ProgressPreference = 'SilentlyContinue'
    foreach ($jar in $jars) {
        $target = Join-Path 'lib' $jar.Name
        if (-not (Test-Path -LiteralPath $target)) {
            Invoke-WebRequest -UseBasicParsing -Uri $jar.Url -OutFile $target
        }
    }

    Write-Host 'Компилируем основной код и проверки модуля 2.'
    New-Item -ItemType Directory -Force -Path 'out' | Out-Null
    $sources = Get-ChildItem -Path 'src\main\java', 'src\test\java' -Recurse -Filter '*.java' |
        Select-Object -ExpandProperty FullName
    $classpath = (@('out') + ($jars | ForEach-Object { Join-Path 'lib' $_.Name })) -join ';'
    & (Join-Path $JdkPath 'bin\javac.exe') --release 17 -encoding UTF-8 -cp $classpath -d out $sources
    if ($LASTEXITCODE -ne 0) { throw 'Не удалось скомпилировать проект' }

    if (-not $SkipTests) {
        Write-Host 'Запускаем LiveStatsTest.'
        & (Join-Path $JdkPath 'bin\java.exe') '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' `
            -cp $classpath ru.music.live.LiveStatsTest
        if ($LASTEXITCODE -ne 0) { throw 'Проверки модуля 2 завершились с ошибкой' }
    }

    if ($Gui) {
        Write-Host 'Запускаем StreamingApp (GUI).'
        & (Join-Path $JdkPath 'bin\java.exe') '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' `
            -cp $classpath ru.music.live.StreamingApp
        if ($LASTEXITCODE -ne 0) { throw 'Не удалось запустить GUI' }
    } else {
        Write-Host 'Готово. Для GUI: .\live-stats.ps1 -Gui'
    }
} finally {
    Pop-Location
}
