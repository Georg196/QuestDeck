$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root

# --- Android SDK: an ASCII-path junction (C:\QuestDeck\sdk) to the SDK on Desktop,
# because aapt2 does not handle Cyrillic paths in some arguments.
$sdk = Join-Path $root 'sdk'
if (-not (Test-Path (Join-Path $sdk 'build-tools'))) {
    $found = $null
    foreach ($desk in (Get-ChildItem "$env:USERPROFILE\Desktop" -Directory -ErrorAction SilentlyContinue)) {
        $candidate = Join-Path $desk.FullName 'android-sdk'
        if (Test-Path (Join-Path $candidate 'build-tools')) { $found = $candidate; break }
    }
    if (-not $found) { throw 'Android SDK not found (expected Desktop\\*\\android-sdk)' }
    New-Item -ItemType Junction -Path $sdk -Target $found | Out-Null
}
$bt = Join-Path $sdk 'build-tools\34.0.0'
$androidJar = Join-Path $sdk 'platforms\android-34\android.jar'
$lambdaStub = Join-Path $bt 'core-lambda-stubs.jar'
if (-not (Test-Path $androidJar)) { throw "android.jar not found: $androidJar" }

$jdk = $env:JAVA_HOME
if (-not $jdk -or -not (Test-Path (Join-Path $jdk 'bin\javac.exe'))) {
    $jdk = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot'
}
$javac = Join-Path $jdk 'bin\javac.exe'
$keytool = Join-Path $jdk 'bin\keytool.exe'
$jar = Join-Path $jdk 'bin\jar.exe'
if (-not (Test-Path $javac)) { throw "javac not found: $javac" }

Write-Host "SDK: $sdk"
Write-Host "JDK: $jdk"

# --- clean
foreach ($d in 'out', 'dist') {
    if (Test-Path $d) { Remove-Item $d -Recurse -Force }
}
New-Item -ItemType Directory -Force -Path 'out\gen', 'out\classes', 'out\dex', 'dist' | Out-Null

# --- resources
& (Join-Path $bt 'aapt2.exe') compile --dir 'app\res' -o 'out\res.zip'
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile failed' }

& (Join-Path $bt 'aapt2.exe') link -o 'out\base.apk' -I $androidJar --manifest 'app\AndroidManifest.xml' `
    --java 'out\gen' 'out\res.zip' --min-sdk-version 26 --target-sdk-version 34 --auto-add-overlay
if ($LASTEXITCODE -ne 0) { throw 'aapt2 link failed' }

# --- sources
$sources = @()
$sources += (Get-ChildItem 'app\src' -Recurse -Filter *.java | ForEach-Object { $_.FullName })
$sources += (Get-ChildItem 'out\gen' -Recurse -Filter *.java | ForEach-Object { $_.FullName })
& $javac -nowarn -Xlint:-options -source 8 -target 8 -bootclasspath "$androidJar;$lambdaStub" -classpath $androidJar `
    -encoding UTF-8 -d 'out\classes' $sources
if ($LASTEXITCODE -ne 0) { throw 'javac failed' }

# --- dex
$classes = Get-ChildItem 'out\classes' -Recurse -Filter *.class | ForEach-Object { $_.FullName }
& (Join-Path $bt 'd8.bat') --release --min-api 26 --lib $androidJar --output 'out\dex' $classes
if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }

# --- add classes.dex to APK
& $jar -u -M -f 'out\base.apk' -C 'out\dex' 'classes.dex'
if ($LASTEXITCODE -ne 0) { throw 'jar update failed' }

# --- bundle YAAS engine (rclone arm64 native lib) and YAAS config assets
$stage = 'out\stage'
New-Item -ItemType Directory -Force -Path "$stage\lib\arm64-v8a", "$stage\assets" | Out-Null
Copy-Item 'app\native\arm64-v8a\librclone.so' "$stage\lib\arm64-v8a\librclone.so" -Force
Copy-Item 'app\assets\*' "$stage\assets" -Force
& $jar -u -f 'out\base.apk' -C $stage '.'
if ($LASTEXITCODE -ne 0) { throw 'jar assets update failed' }

# --- align + sign
& (Join-Path $bt 'zipalign.exe') -f -p 4 'out\base.apk' 'out\aligned.apk'
if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

$keystore = Join-Path $root 'questdeck.keystore'
if (-not (Test-Path $keystore)) {
    & $keytool -genkeypair -keystore $keystore -alias questdeck -keyalg RSA -keysize 2048 -validity 20000 `
        -storepass questdeck -keypass questdeck -dname 'CN=QuestDeck' | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'keytool failed' }
}

& (Join-Path $bt 'apksigner.bat') sign --ks $keystore --ks-pass 'pass:questdeck' --key-pass 'pass:questdeck' `
    --out 'dist\QuestDeck.apk' 'out\aligned.apk'
if ($LASTEXITCODE -ne 0) { throw 'apksigner failed' }

# Verify the signature right away (a corrupted/partially written APK otherwise fails only at adb install).
& (Join-Path $bt 'apksigner.bat') verify 'dist\QuestDeck.apk'
if ($LASTEXITCODE -ne 0) {
    Write-Host 'apksigner verify failed, re-signing once more...'
    & (Join-Path $bt 'apksigner.bat') sign --ks $keystore --ks-pass 'pass:questdeck' --key-pass 'pass:questdeck' `
        --out 'dist\QuestDeck.apk' 'out\aligned.apk'
    if ($LASTEXITCODE -ne 0) { throw 'apksigner re-sign failed' }
    & (Join-Path $bt 'apksigner.bat') verify 'dist\QuestDeck.apk'
    if ($LASTEXITCODE -ne 0) { throw 'apksigner verify failed after re-sign' }
}

$size = (Get-Item 'dist\QuestDeck.apk').Length
Write-Host ("Built dist\QuestDeck.apk ({0:N0} bytes)" -f $size)
