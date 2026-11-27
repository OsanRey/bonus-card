$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path -Parent $PSScriptRoot
$taskOutput = Join-Path $taskRoot 'build/core-tests'
New-Item -ItemType Directory -Force $taskOutput | Out-Null
$taskJavac = 'javac'
$taskJava = 'java'
if ($env:JAVA_HOME) {
    $taskJavac = Join-Path $env:JAVA_HOME 'bin/javac.exe'
    $taskJava = Join-Path $env:JAVA_HOME 'bin/java.exe'
}
& $taskJavac -encoding UTF-8 --release 17 -d $taskOutput (Join-Path $taskRoot 'app/src/main/java/ru/bonuscard/wallet/Card.java') (Join-Path $taskRoot 'app/src/main/java/ru/bonuscard/wallet/CardAppearance.java') (Join-Path $taskRoot 'app/src/main/java/ru/bonuscard/wallet/HexColor.java') (Join-Path $taskRoot 'app/src/main/java/ru/bonuscard/wallet/Http.java') (Join-Path $taskRoot 'tests/CardMergeTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Java compilation failed' }
& $taskJava -cp $taskOutput ru.bonuscard.wallet.CardMergeTest
if ($LASTEXITCODE -ne 0) { throw 'Tests failed' }
