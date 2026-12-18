param([string]$sdk=$env:ANDROID_HOME,[string]$jdk=$env:JAVA_HOME,[string]$python='python',[string]$proposal='',[switch]$repair)
$ErrorActionPreference='Stop'
$p=$PSScriptRoot;$b=Join-Path $p ("build-"+[guid]::NewGuid().ToString("N"))
$original=$p
New-Item -ItemType Directory -Path "$b/stage" -Force|Out-Null
Copy-Item "$p/app","$p/checks","$p/GatewayCheck.java" -Destination "$b/stage" -Recurse
$p="$b/stage"
$a="$p/app/src/main/java/app/nexus/lab"
$java="$jdk\bin\java.exe";$bt="$sdk\build-tools\34.0.0";$android="$sdk\platforms\android-35\android.jar";$py='python'
New-Item -ItemType Directory -Path "$b\json" -Force|Out-Null
foreach($file in Get-ChildItem "$sdk\sources\android-37.0\org\json\*.java"){
 $body=(Get-Content $file.FullName -Encoding utf8 -Raw) -replace '(?m)^import (static )?(android|libcore)\..*$', '' -replace '@(NonNull|Nullable|UnsupportedAppUsage|SystemApi)(\([^)]*\))?', ''
 [IO.File]::WriteAllText("$b\json\$($file.Name)",$body)
}
$json=(Get-ChildItem $b\json\*.java).FullName
$files=(Get-ChildItem "$a\*.java" |Where-Object {$_.BaseName -notin 'Vault','MainActivity','Sandbox','Voice','Night','Bridge','Start','StickLink','Controls','Updates','ApkProvider','Lab31'}).FullName
$checks=(Get-ChildItem "$p\checks\*.java").FullName
& "$jdk\bin\javac.exe" -encoding UTF-8 -d "$b\tests" $json $files $checks
if($LASTEXITCODE){throw 'compile tests'}
& $java -Xmx100m -cp "$b/tests" app.nexus.lab.Integration30 "$p/app/src/main/assets"
if($LASTEXITCODE){throw '3.0 integration'}
$target="$a/Builtins.java"
& $java -Xmx100m -cp "$b/tests" app.nexus.lab.CloudCycle
if($LASTEXITCODE){throw 'Gemini learning cycle'}
$extra=@()
if($proposal){$extra+=@((Resolve-Path -LiteralPath $proposal).Path)}
if($repair){
 if($proposal){throw 'repair must use unchanged sources'}
 $version=33;$label='3.1R'
}else{
 if(!$proposal){throw 'missing proposal'}
 $version=32;$label='3.1'
 & $java -Xmx100m -cp "$b/tests" app.nexus.lab.Generate $target @extra
}
if($LASTEXITCODE){throw 'proposal rejected'}
$diff=@()
foreach($dir in @('app','checks','GatewayCheck.java')){
 foreach($f in Get-ChildItem "$p/$dir" -File -Recurse){
   $relative=[IO.Path]::GetRelativePath($p,$f.FullName)
   if((Get-FileHash $f.FullName).Hash -ne (Get-FileHash (Join-Path $original $relative)).Hash){$diff+=$f.FullName}
 }
}
if($repair){if($diff.Count){throw 'repair changed'}}elseif($diff.Count -ne 1 -or $diff[0] -ne (Get-Item $target).FullName){throw 'unexpected source change'}
& "$jdk/bin/javac.exe" -encoding UTF-8 -cp "$b/tests" -d "$b/tests" $target
if($LASTEXITCODE){throw 'generated source'}
foreach($cmd in "Tests new","Tests","Restart new","Restart","NetworkCheck","SimCheck new","SimCheck","SceneCheck","NextCheck","BenchCheck","WorkshopCheck","ReaderCheck","DeveloperCheck","ProgramCheck","InvestigatorCheck","SensorCheck","DiscoveryCheck","CapabilitiesCheck","ExperienceCheck","NightCheck"){
 $cls=$cmd.Split()[0];$arglist=@();if($cmd.Contains(" ")){$arglist+=@('new')}
 & $java -Xmx100m -cp "$b\tests" "app.nexus.lab.$cls" $b @arglist
 if($LASTEXITCODE){throw $cmd}
}
$main="$p\app\src\main"
New-Item -ItemType Directory -Force "$b\nextclasses","$b\dex"|Out-Null
& "$bt\aapt2.exe" compile --dir "$main\res" -o "$b\res.zip"
if($LASTEXITCODE){throw 'aapt'}
(Get-Content -Raw -Encoding utf8 "$main\AndroidManifest.xml").Replace('<manifest ','<manifest package="app.nexus.lab" ')|Set-Content "$b\AndroidManifest.xml" -Encoding utf8
& "$bt\aapt2.exe" link -I $android -o "$b\base.apk" --manifest "$b\AndroidManifest.xml" --min-sdk-version 26 --target-sdk-version 35 --version-code $version --version-name $label -A "$main/assets" "$b\res.zip"
if($LASTEXITCODE){throw 'link'}
$mobile="$main/java/app/nexus/mobile"
$gateway=(Get-ChildItem "$mobile/*.java"|Where-Object {$_.BaseName -in 'Gateway','Protocol','Legacy','Remotes','AudioFormat20','Restore','Rehearsal','FlashArchive','EspRom','UsbProbe','UsbSetup','FreshCheck'}).FullName
& "$jdk/bin/javac.exe" -encoding UTF-8 -cp "$b/tests" -d "$b/tests" $gateway "$p/GatewayCheck.java" "$original/FreshCheck.java"
if($LASTEXITCODE){throw 'gateway compile'}
$mobileCheck="$b/NetworkCheck.java"
[IO.File]::WriteAllText($mobileCheck,([IO.File]::ReadAllText("$p/checks/NetworkCheck.java").Replace('app.nexus.lab','app.nexus.mobile')))
& "$jdk/bin/javac.exe" -encoding UTF-8 -cp "$b/tests" -d "$b/tests" "$mobile/Network.java" "$mobile/Protocol.java" $mobileCheck
if($LASTEXITCODE){throw 'mobile Gemini compile'}
& $java -Xmx100m -cp "$b/tests" app.nexus.mobile.NetworkCheck
if($LASTEXITCODE){throw 'mobile Gemini test'}
& $java -cp "$b/tests" app.nexus.mobile.GatewayCheck
if($LASTEXITCODE){throw 'gateway test'}
& $java -Xmx220m -cp "$b/tests" app.nexus.mobile.FreshCheck "$main/assets"
if($LASTEXITCODE){throw 'flash tests'}
$src=(Get-ChildItem "$main/java" -Recurse -Filter *.java).FullName
& "$jdk\bin\javac.exe" -encoding UTF-8 -source 8 -target 8 -g:none -Xlint:-options -bootclasspath $android -classpath "$bt\core-lambda-stubs.jar" -d "$b\nextclasses" $src
if($LASTEXITCODE){throw 'javac'}
& "$jdk\bin\jar.exe" cf "$b\nextclasses.jar" -C "$b\nextclasses" .
& $java -cp "$sdk\build-tools\36.0.0\lib\d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $android --output "$b\dex" "$b\nextclasses.jar"
if($LASTEXITCODE){throw 'D8'}
& $python -c "import zipfile; z=zipfile.ZipFile(r'$b\base.apk','a');z.write(r'$b\dex\classes.dex','classes.dex',zipfile.ZIP_DEFLATED);z.close()"
if($LASTEXITCODE){throw 'package'}
& "$bt\zipalign.exe" -f -p 4 "$b\base.apk" "$b\aligned.apk"
if($LASTEXITCODE){throw 'align'}

& "$bt\zipalign.exe" -c 4 "$b\aligned.apk"
if($LASTEXITCODE){throw 'align'}
[ordered]@{status='awaiting_review';version=$version;changed=$(if($repair){'none'}else{'Builtins.java'});source_sha256=(Get-FileHash $target).Hash;unsigned_sha256=(Get-FileHash "$b/aligned.apk").Hash;device_tested=$false;published=$false}|ConvertTo-Json|Set-Content "$b/report.json" -Encoding utf8
Write-Output "Unsigned: $b\aligned.apk"

