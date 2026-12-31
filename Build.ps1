# Builds Power Nap. Makes build\PowerNap_<version>-unsigned.apk, and also signs it
# when -KeyPass is given (the password for sleepwake-custom.keystore).
param([string]$KeyStore = (Join-Path $PSScriptRoot '..\sleepwake-custom.keystore'), [string]$KeyPass)
$ErrorActionPreference = 'Stop'
$sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$jbr = 'C:\Program Files\Android\Android Studio\jbr'
$env:JAVA_HOME = $jbr
$tools = Join-Path $sdk 'build-tools\36.0.0'
$jar = Join-Path $sdk 'platforms\android-35\android.jar'
function Invoke-Step([string]$Exe, [string[]]$Arguments) {
    & $Exe @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$(Split-Path -Leaf $Exe) failed ($LASTEXITCODE)" }
}
$version = ([xml](Get-Content -Raw (Join-Path $PSScriptRoot 'AndroidManifest.xml'))).manifest.versionName
$out = Join-Path $PSScriptRoot 'build'
$tmp = Join-Path $env:TEMP 'power-nap-build'
if (Test-Path -LiteralPath $tmp) { Remove-Item -LiteralPath $tmp -Recurse -Force }
New-Item -ItemType Directory -Force "$tmp\cls", $out | Out-Null
Invoke-Step "$tools\aapt2.exe" @('compile', '--dir', "$PSScriptRoot\res", '-o', "$tmp\res.zip")
Invoke-Step "$tools\aapt2.exe" @('link', '-I', $jar, '--manifest', "$PSScriptRoot\AndroidManifest.xml", '-o', "$tmp\a.apk", "$tmp\res.zip")
$src = Get-ChildItem "$PSScriptRoot\src" -Recurse -Filter *.java | ForEach-Object { $_.FullName }
Invoke-Step "$jbr\bin\javac.exe" (@('-nowarn', '-Xlint:-options', '-XDsuppressNotes', '--release', '8', '-cp', $jar, '-d', "$tmp\cls") + $src)
$classes = Get-ChildItem "$tmp\cls" -Recurse -Filter *.class | ForEach-Object { $_.FullName }
Invoke-Step "$jbr\bin\java.exe" (@('-cp', "$tools\lib\d8.jar", 'com.android.tools.r8.D8', '--release', '--lib', $jar, '--min-api', '28', '--output', $tmp) + $classes)
Push-Location $tmp
try { Invoke-Step "$jbr\bin\jar.exe" @('uf', 'a.apk', 'classes.dex') } finally { Pop-Location }
$unsigned = Join-Path $out "PowerNap_$version-unsigned.apk"
Invoke-Step "$tools\zipalign.exe" @('-f', '4', "$tmp\a.apk", $unsigned)
Write-Output "Built $unsigned"
if ($KeyPass) {
    $signed = Join-Path $out "PowerNap_$version.apk"
    $env:POWERNAP_KEYPASS = $KeyPass
    try { Invoke-Step "$tools\apksigner.bat" @('sign', '--v4-signing-enabled', 'false', '--ks', $KeyStore, '--ks-pass', 'env:POWERNAP_KEYPASS', '--out', $signed, $unsigned) }
    finally { Remove-Item Env:\POWERNAP_KEYPASS }
    Write-Output "Signed $signed"
}
