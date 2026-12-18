param([string]$cli='C:/Program Files/Arduino IDE/resources/app/lib/backend/resources/arduino-cli.exe')
$ErrorActionPreference='Stop'
$root=$PSScriptRoot
$env:ARDUINO_DIRECTORIES_DATA="$env:USERPROFILE/AppData/Local/Arduino15"
$env:ARDUINO_DIRECTORIES_USER="$env:USERPROFILE/Documents/Arduino"
$lib="$env:ARDUINO_DIRECTORIES_DATA/packages/esp32/tools/esp32-libs/3.3.13"
$platform="$env:ARDUINO_DIRECTORIES_DATA/packages/esp32/hardware/esp32/3.3.13"
foreach($dir in 'build','cache','out','tmp'){New-Item -ItemType Directory -Force "$root/$dir"|Out-Null}
$env:TMP="$root/tmp";$env:TEMP=$env:TMP;$env:ARDUINO_BUILD_CACHE_PATH="$root/cache"
# Retain SDK memory boundaries, radio, interrupt, raw memory and flash operations.
# Ordinary newlib calendar and buffered stream routines run from mapped flash.
$ld=Get-Content "$lib/ld/sections.ld" -Raw
$names='strptime|mktime|tzset_r|lcltime_r|gmtime_r|tzcalc_limits|gettzinfo|tzlock|asctime|ctime|fvwrite|findfp|fflush|refill|makebuf|stdio|fclose|wsetup|sccl|ungetc|fwalk|fwrite|wctomb_r|fputwc|rand|envlock|getenv_r|strtol|strtoul'
$match="\*libc\.a:libc_a-($names)\.\*"
$ld=$ld -replace "(?m)^\s*$match\(.*$","" -replace "$match ",""
if($ld -match $match){throw "Unexpected linker script"}
$local=$root.Replace('\','/')
[IO.File]::WriteAllText("$root/nexus.ld",$ld)
$flags=(Get-Content "$platform/platform.txt"|Where-Object {$_.StartsWith('compiler.c.elf.flags=')}).Substring('compiler.c.elf.flags='.Length)
$flags=$flags.Replace('"@{compiler.sdk.path}/flags/ld_scripts"',(Get-Content "$lib/flags/ld_scripts" -Raw).Trim().Replace('sections.ld',"$local/nexus.ld"))
if(!$flags.Contains('nexus.ld')){throw 'Wrong toolchain'}
& $cli compile -j 4 -b "esp32:esp32:m5stack_stickc_plus2:PSRAM=enabled,PartitionScheme=custom" --build-property "compiler.c.elf.flags=$flags" --build-path "$root/build" --output-dir "$root/out" "$root/Nexus20" *> "$root/compile.log"
if($LASTEXITCODE){Get-Content "$root/compile.log" -First 10;throw 'Firmware build'}
Get-Content "$root/compile.log" -Tail 4
if((Get-Item "$root/out/Nexus20.ino.bin").Length -gt 0x1f0000){throw 'OTA slot too small'}
