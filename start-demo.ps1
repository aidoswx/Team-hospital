$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$javaCandidates = @()
if ($env:JAVA_HOME) { $javaCandidates += Join-Path $env:JAVA_HOME 'bin/java.exe' }
foreach ($jdkRoot in @('C:/Program Files/Java', 'C:/Program Files/Eclipse Adoptium', 'C:/Program Files/Microsoft')) {
    if (Test-Path -LiteralPath $jdkRoot) {
        $javaCandidates += Get-ChildItem -LiteralPath $jdkRoot -Directory -Filter '*jdk*' | Sort-Object Name -Descending | ForEach-Object { Join-Path $_.FullName 'bin/java.exe' }
    }
}
$javaExecutable = $null
foreach ($candidate in $javaCandidates) {
    if (-not (Test-Path -LiteralPath $candidate)) { continue }
    $versionOutput = & $candidate -version 2>&1 | Out-String
    if ($versionOutput -match 'version "(\d+)' -and [int]$Matches[1] -ge 25) {
        $javaExecutable = $candidate
        break
    }
}
if (-not $javaExecutable) {
    $javaCommand = Get-Command java -ErrorAction SilentlyContinue
    if ($javaCommand) {
        $versionOutput = & $javaCommand.Source -version 2>&1 | Out-String
        if ($versionOutput -match 'version "(\d+)' -and [int]$Matches[1] -ge 25) { $javaExecutable = $javaCommand.Source }
    }
}
if (-not $javaExecutable) { throw 'Java 25 LTS or later is required. Set JAVA_HOME to a compatible JDK installation.' }
$jarFile = Join-Path $PSScriptRoot 'damumed-1.0.0.jar'
if (-not (Test-Path -LiteralPath $jarFile)) { $jarFile = Join-Path $PSScriptRoot 'target/damumed-1.0.0.jar' }
if (-not (Test-Path -LiteralPath $jarFile)) { throw 'Run mvn package first, or place damumed-1.0.0.jar in this folder.' }
Write-Host 'Open http://127.0.0.1:8080 after the server starts. Press Ctrl+C to stop.'
& $javaExecutable -jar $jarFile --demo
exit $LASTEXITCODE
