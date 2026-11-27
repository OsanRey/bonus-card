$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path -Parent $PSScriptRoot
$taskOutput = Join-Path $taskRoot 'build/barcode-tests'
$taskGradleHome = $env:GRADLE_USER_HOME
if (-not $taskGradleHome) {
    $taskGradleHome = Join-Path $env:USERPROFILE '.gradle'
}
$taskCache = Join-Path $taskGradleHome 'caches/modules-2/files-2.1/com.google.zxing/core/3.5.3'
$taskZxing = Get-ChildItem -LiteralPath $taskCache -Recurse -Filter 'core-3.5.3.jar' -File -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $taskZxing) { throw 'Build the Android app first to download the ZXing dependency' }
New-Item -ItemType Directory -Force $taskOutput | Out-Null
$taskJavac = 'javac'
$taskJava = 'java'
if ($env:JAVA_HOME) {
    $taskJavac = Join-Path $env:JAVA_HOME 'bin/javac.exe'
    $taskJava = Join-Path $env:JAVA_HOME 'bin/java.exe'
}
& $taskJavac -encoding UTF-8 --release 17 -cp $taskZxing.FullName -d $taskOutput (Join-Path $taskRoot 'app/src/main/java/ru/bonuscard/wallet/BarcodeCodec.java') (Join-Path $taskRoot 'tests/BarcodeCodecTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Barcode test compilation failed' }
& $taskJava -cp "$taskOutput;$($taskZxing.FullName)" ru.bonuscard.wallet.BarcodeCodecTest (Join-Path $taskRoot 'build/barcode-samples')
if ($LASTEXITCODE -ne 0) { throw 'Barcode tests failed' }
