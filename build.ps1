# Сборка Radio AZ на этой машине
# Всё уже установлено: JDK 21, Android SDK 35, Gradle 8.9.

$env:JAVA_HOME = 'C:\AI\tools\jdk21'
$env:ANDROID_HOME = 'C:\AI\tools\android-sdk'
$env:ANDROID_SDK_ROOT = 'C:\AI\tools\android-sdk'
# ВАЖНО: C:\Users\YUSIF\AppData\Local\Temp был удалён, поэтому Gradle падает с
# "java.io.tmpdir is set to a directory that doesn't exist". Подменяем TMP.
$env:TMP = 'C:\AI\RadioApp\.tmp'
$env:TEMP = 'C:\AI\RadioApp\.tmp'
New-Item -ItemType Directory -Force -Path $env:TMP | Out-Null

Set-Location C:\AI\RadioApp
& 'C:\AI\tools\gradle89\bin\gradle.bat' --no-daemon $args
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

if (Test-Path 'app\build\outputs\apk\debug\app-debug.apk') {
    Write-Host ''
    Write-Host 'APK: C:\AI\RadioApp\app\build\outputs\apk\debug\app-debug.apk' -ForegroundColor Green
}
