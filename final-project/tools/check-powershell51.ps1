param(
    [string]$RepoRoot = (Split-Path (Split-Path $PSScriptRoot -Parent) -Parent),
    [string]$AdditionalPath
)
$ErrorActionPreference = 'Stop'
if ($PSVersionTable.PSVersion.Major -ne 5) {
    throw 'Run this regression check with Windows PowerShell 5.1 (powershell.exe).'
}
$root = [IO.Path]::GetFullPath($RepoRoot)
$paths = @(& git -C $root ls-files '*.ps1')
if ($LASTEXITCODE -ne 0) { throw 'Cannot list repository PowerShell scripts.' }
$files = @($paths | ForEach-Object { Join-Path $root $_ }) + @($PSCommandPath)
if ($AdditionalPath) { $files += [IO.Path]::GetFullPath($AdditionalPath) }
$failed = 0
foreach ($file in ($files | Select-Object -Unique)) {
    $tokens = $null
    $parseErrors = $null
    [void][System.Management.Automation.Language.Parser]::ParseFile($file, [ref]$tokens, [ref]$parseErrors)
    if ($parseErrors.Count -gt 0) {
        $failed++
        foreach ($failure in $parseErrors) {
            Write-Output ("PS51_PARSE_FAIL {0}:{1}: {2}" -f $file, $failure.Extent.StartLineNumber, $failure.Message)
        }
    } else { Write-Output ("PS51_PARSE_OK {0}" -f $file) }
}
if ($failed -gt 0) { throw "Windows PowerShell 5.1 parsing failed for $failed script(s)." }
Write-Output 'PS51_ALL_SCRIPTS_OK'
