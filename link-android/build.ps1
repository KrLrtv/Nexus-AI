param([string]$sdk=$env:ANDROID_HOME,[string]$jdk=$env:JAVA_HOME,[string]$python='python',[string]$proposal='')
$ErrorActionPreference='Stop'
$p=$PSScriptRoot;$b=Join-Path $p ("build-"+[guid]::NewGuid().ToString("N"))
$original=$p
New-Item -ItemType Directory -Path "$b/stage" -Force|Out-Null
Copy-Item "$p/app","$p/checks","$p/GatewayCheck.java" -Destination "$b/stage" -Recurse
$p="$b/stage"
$a="$p/app/src/main/java/app/nexus/lab"
$java="$jdk/bin/java";$bt="$sdk/build-tools/34.0.0";$android="$sdk/platforms/android-35/android.jar";$py='python'
New-Item -ItemType Directory -Path "$b/json" -Force|Out-Null
$platform=if(Test-Path "$sdk/sources/android-35/org/json"){"android-35"}else{"android-37.0"}
foreach($file in Get-ChildItem "$sdk/sources/$platform/org/json/*.java"){
 $body=(Get-Content $file.FullName -Encoding utf8 -Raw) -replace '(?m)^import (static )?(android|libcore)\..*$', '' -replace '@(NonNull|Nullable|UnsupportedAppUsage|SystemApi)(\([^)]*\))?', ''
 [IO.File]::WriteAllText("$b/json/$($file.Name)",$body)
}
$json=(Get-ChildItem $b/json/*.java).FullName
$files=(Get-ChildItem "$a/*.java" |Where-Object {$_.BaseName -notin 'Vault','MainActivity','Sandbox','Voice','Night','Bridge','Start'}).FullName
$checks=(Get-ChildItem "$p/checks/*.java").FullName
& "$jdk/bin/javac" -encoding UTF-8 -d "$b/tests" $json $files $checks
if($LASTEXITCODE){throw 'compile tests'}
$target="$a/Builtins.java"
$extra=@()
if($proposal){$extra+=@((Resolve-Path -LiteralPath $proposal).Path)}
& $java -Xmx100m -cp "$b/tests" app.nexus.lab.Generate $target @extra
if($LASTEXITCODE){throw 'proposal rejected'}
$diff=@()
foreach($dir in @('app','checks','GatewayCheck.java')){
 foreach($f in Get-ChildItem "$p/$dir" -File -Recurse){
   $relative=[IO.Path]::GetRelativePath($p,$f.FullName)
   if((Get-FileHash $f.FullName).Hash -ne (Get-FileHash (Join-Path $original $relative)).Hash){$diff+=$f.FullName}
 }
}
if($diff.Count -ne 1 -or $diff[0] -ne (Get-Item $target).FullName){throw 'unexpected source change'}
& "$jdk/bin/javac" -encoding UTF-8 -cp "$b/tests" -d "$b/tests" $target
if($LASTEXITCODE){throw 'generated source'}
foreach($cmd in "Tests new","Tests","Restart new","Restart","NetworkCheck","SimCheck new","SimCheck","SceneCheck","NextCheck","BenchCheck","WorkshopCheck","ReaderCheck","DeveloperCheck"){
 $cls=$cmd.Split()[0];$arglist=@();if($cmd.Contains(" ")){$arglist+=@('new')}
 & $java -Xmx100m -cp "$b/tests" "app.nexus.lab.$cls" $b @arglist
 if($LASTEXITCODE){throw $cmd}
}
$main="$p/app/src/main"
New-Item -ItemType Directory -Force "$b/nextclasses","$b/dex"|Out-Null
& "$bt/aapt2" compile --dir "$main/res" -o "$b/res.zip"
if($LASTEXITCODE){throw 'aapt'}
(Get-Content -Raw -Encoding utf8 "$main/AndroidManifest.xml").Replace('<manifest ','<manifest package="app.nexus.lab" ')|Set-Content "$b/AndroidManifest.xml" -Encoding utf8
& "$bt/aapt2" link -I $android -o "$b/base.apk" --manifest "$b/AndroidManifest.xml" --min-sdk-version 26 --target-sdk-version 35 --version-code 7 --version-name 1.5 "$b/res.zip"
if($LASTEXITCODE){throw 'link'}
$mobile="$main/java/app/nexus/mobile"
$gateway=(Get-ChildItem "$mobile/*.java"|Where-Object {$_.BaseName -in 'Gateway','Protocol','Legacy','Remotes','AudioFormat20'}).FullName
& "$jdk/bin/javac" -encoding UTF-8 -cp "$b/tests" -d "$b/tests" $gateway "$p/GatewayCheck.java"
if($LASTEXITCODE){throw 'gateway compile'}
& $java -cp "$b/tests" app.nexus.mobile.GatewayCheck
if($LASTEXITCODE){throw 'gateway test'}
$src=(Get-ChildItem "$main/java" -Recurse -Filter *.java).FullName
& "$jdk/bin/javac" -encoding UTF-8 -source 8 -target 8 -g:none -Xlint:-options -bootclasspath $android -classpath "$bt/core-lambda-stubs.jar" -d "$b/nextclasses" $src
if($LASTEXITCODE){throw 'javac'}
$env:TZ="UTC"
& "$jdk/bin/jar" cf "$b/nextclasses.jar" -C "$b/nextclasses" .
& $java -cp "$sdk/build-tools/36.0.0/lib/d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $android --output "$b/dex" "$b/nextclasses.jar"
if($LASTEXITCODE){throw 'D8'}
& $python -c "import zipfile; z=zipfile.ZipFile(r'$b/base.apk','a');z.write(r'$b/dex/classes.dex','classes.dex',zipfile.ZIP_DEFLATED);z.close()"
if($LASTEXITCODE){throw 'package'}
& "$bt/zipalign" -f -p 4 "$b/base.apk" "$b/aligned.apk"
if($LASTEXITCODE){throw 'align'}

& "$bt/zipalign" -c 4 "$b/aligned.apk"
if($LASTEXITCODE){throw 'align'}
[ordered]@{status='awaiting_review';changed='Builtins.java';source_sha256=(Get-FileHash $target).Hash;unsigned_sha256=(Get-FileHash "$b/aligned.apk").Hash;device_tested=$false;published=$false}|ConvertTo-Json|Set-Content "$b/report.json" -Encoding utf8
if(!$LASTEXITCODE){
 $dest=Join-Path $original 'candidate'
 New-Item -ItemType Directory -Force $dest|Out-Null
 Copy-Item "$b/aligned.apk" "$dest/NEXUS-unsigned.apk"
 Copy-Item "$b/report.json","$target" -Destination $dest
}
Write-Output "Unsigned: $b/aligned.apk"
