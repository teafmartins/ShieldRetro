param([Parameter(Mandatory=$true)][string]$ShieldIP,[string]$Apk="$PSScriptRoot\..\app\build\outputs\apk\debug\app-debug.apk",[string]$CoreDirectory="")
$ErrorActionPreference='Stop'
function Run-Adb { & adb @args; if($LASTEXITCODE -ne 0){throw "ADB failed: $args"} }
if(!(Test-Path $Apk)){throw "Build APK first: $Apk"}
Run-Adb connect "${ShieldIP}:5555"
Run-Adb -s "${ShieldIP}:5555" install -r $Apk
if($CoreDirectory){
  Run-Adb -s "${ShieldIP}:5555" shell run-as net.shieldretro mkdir -p files/cores
  Get-ChildItem $CoreDirectory -Filter '*.so' | ForEach-Object {
    if($_.Name -notmatch '^[a-zA-Z0-9_.-]+$'){throw "Invalid core filename"}
    # Transfer to shell temp then copy as app using run-as stdin (binary-safe via adb shell cp from readable temp).
    $tmp="/data/local/tmp/shieldretro-$($_.Name)"
    Run-Adb -s "${ShieldIP}:5555" push $_.FullName $tmp
    Run-Adb -s "${ShieldIP}:5555" shell chmod 644 $tmp
    Run-Adb -s "${ShieldIP}:5555" shell "run-as net.shieldretro cp $tmp files/cores/$($_.Name)"
    Run-Adb -s "${ShieldIP}:5555" shell rm $tmp
  }
}
Run-Adb -s "${ShieldIP}:5555" shell am start -n net.shieldretro/.MainActivity
