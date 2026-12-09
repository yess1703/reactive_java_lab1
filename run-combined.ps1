param(
    [ValidateSet('run', 'test', 'combined-ui-test', 'package')][string]$Action = 'run',
    [string]$JdkPath = $env:JAVA_HOME,
    [switch]$SkipBuild
)
$ErrorActionPreference = 'Stop'
$entry = @(
    (Join-Path $PSScriptRoot 'final-project/run.ps1'),
    (Join-Path $PSScriptRoot 'combined-project/final-project/run.ps1')
) | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
if (-not $entry) { throw 'Не найдена общая сборка final-project. Нужна ветка integration/catalog-statistics.' }
$options = @{ Action = $Action; Statistics = $true; SkipBuild = $SkipBuild }
if ($JdkPath) { $options.JdkPath = $JdkPath }
& $entry @options
