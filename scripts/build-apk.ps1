# Build signed release APK -> release\SleepTimer-<version>.apk (ASCII only: PowerShell 5.1)
$ErrorActionPreference = 'Continue'
Set-Location (Split-Path $PSScriptRoot)
$env:JAVA_TOOL_OPTIONS = '-Djdk.net.unixdomain.tmpdir=C:\tmp'
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
New-Item -ItemType Directory -Force C:\tmp, release | Out-Null
$kp = 'C:\Projects\SleepTimer_key\keystore.properties'
$args2 = @()
Get-Content $kp | ForEach-Object { if ($_ -match '^(\w+)=(.*)$') { $args2 += "-P$($Matches[1])=$($Matches[2])" } }
$p = @{}; Get-Content version.properties | ForEach-Object { if ($_ -match '^(\w+)=(.*)$') { $p[$Matches[1]] = $Matches[2] } }
$name = $p['VERSION_NAME']
.\gradlew.bat --offline -q testDebugUnitTest assembleRelease @args2
if ($LASTEXITCODE -ne 0) { throw 'Build failed' }
$apk = "release\SleepTimer-$name.apk"
Copy-Item app\build\outputs\apk\release\app-release.apk $apk -Force
$f = Get-Item $apk
"APK: $apk  size=$($f.Length)  sha256=$((Get-FileHash $apk -Algorithm SHA256).Hash)"
$bt = Get-ChildItem "$env:ANDROID_HOME\build-tools" | Sort-Object Name | Select-Object -Last 1
& "$($bt.FullName)\apksigner.bat" verify --print-certs $apk | Select-Object -First 3
& "$($bt.FullName)\aapt2.exe" dump badging $apk | Select-String 'package:|native-code'