# Publish release: commit, tag v<version>, push, GitHub Release with the APK. Notes are ASCII or read from -NotesFile.
param([string]$Notes = '')
$ErrorActionPreference = 'Continue'
Set-Location (Split-Path $PSScriptRoot)
$Repo = 'TimurNazmutdinov/SleepTimer'
$p = @{}; Get-Content version.properties | ForEach-Object { if ($_ -match '^(\w+)=(.*)$') { $p[$Matches[1]] = $Matches[2] } }
$name = $p['VERSION_NAME']
$apk = "release\SleepTimer-$name.apk"
if (-not (Test-Path $apk)) { throw "No $apk. Run scripts\build-apk.ps1 first." }
if (-not $Notes) { $Notes = "Version $name" }
git add -A
git diff --cached --quiet
if ($LASTEXITCODE -ne 0) { git commit -q -m "release v$name" }
git tag "v$name"
git push origin HEAD:main
git push origin "v$name"
$nf = Join-Path $env:TEMP 'sleep-notes.txt'
[IO.File]::WriteAllText($nf, $Notes, (New-Object Text.UTF8Encoding($false)))
gh release create "v$name" $apk --repo $Repo --title "v$name" --notes-file $nf
if ($LASTEXITCODE -ne 0) { throw 'gh release failed' }
Write-Host "Release v$name published."