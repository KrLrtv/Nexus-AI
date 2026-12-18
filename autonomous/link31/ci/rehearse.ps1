param([string]$sdk=$env:ANDROID_HOME,[string]$jdk=$env:JAVA_HOME,[string]$python='python',[switch]$reuse)
$ErrorActionPreference='Stop'
$p=Split-Path $PSScriptRoot
$java="$jdk/bin/java.exe";$bt="$sdk/build-tools/34.0.0"
$out=Join-Path $p ("rehearsal-"+[guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path "$out/checks","$out/controller" -Force|Out-Null
if(!$reuse){
  $repairLog=& "$p/build.ps1" -sdk $sdk -jdk $jdk -python $python -repair
  $base=Split-Path ($repairLog[-1].Substring(10))
  & $java -cp "$base/tests" app.nexus.lab.ReleaseCheck prepare "$p/plan.json"
  if($LASTEXITCODE){throw 'plan'}
  $lines=& "$p/build.ps1" -sdk $sdk -jdk $jdk -python $python -proposal "$p/plan.json"
  $candidate=Split-Path ($lines[-1].Substring(10))
  Set-Content "$p/repair.path" $base;Set-Content "$p/candidate.path" $candidate
}
$base=(Get-Content "$p/repair.path" -Raw).Trim()
$candidate=(Get-Content "$p/candidate.path" -Raw).Trim()
$expected=(Get-Content "$p/plan.json" -Raw -Encoding utf8|ConvertFrom-Json)
$files=@{}
foreach($step in "create","offline","restore","repair"){
  $tree=if($step -eq 'repair'){$base}else{$candidate}
  & $java -Xmx100m -cp "$tree/tests" app.nexus.lab.SystemCycle $step $out
  if($LASTEXITCODE){throw "system cycle $step"}
}
foreach($pair in @("3.1:candidate:32","3.1R:repair:33")){
 $label,$mode,$code=$pair.Split(':')
 $dir=if($mode -eq "candidate"){$candidate}else{$base}
 $report=Get-Content "$dir/report.json" -Raw|ConvertFrom-Json
 if($report.version -ne $code -or $report.published -or $report.status -ne 'awaiting_review' -or (Get-FileHash "$dir/aligned.apk").Hash -ne $report.unsigned_sha256){throw 'bad report'}
 $hash=[Convert]::ToBase64String([Convert]::FromHexString($report.source_sha256))
 if(($mode -eq 'candidate' -and $hash -ne $expected.result) -or ($mode -eq 'repair' -and $hash -ne $expected.base)){throw 'bad source hash'}
 & $java -cp "$dir/tests" app.nexus.lab.ReleaseCheck $mode "$out/world.test"
 if($LASTEXITCODE){throw 'state'}
 $files[$label]="$dir/aligned.apk"
}
& "$jdk/bin/javac.exe" -encoding UTF-8 -d "$out/checks" "$p/recovery/Gate.java" "$p/recovery/Check.java"
if($LASTEXITCODE){throw 'gate compile'}
& $java -cp "$out/checks" app.nexus.recovery.Check
if($LASTEXITCODE){throw 'policy'}
$env:SIM_PASS=[guid]::NewGuid().ToString("N")
try{
 & "$jdk/bin/keytool.exe" -genkeypair -alias simulation -keyalg RSA -keysize 2048 -validity 2 -dname "CN=NEXUS simulation only" -keystore "$out/test.p12" -storepass:env SIM_PASS
 if($LASTEXITCODE){throw 'key'}
 function Sign-RehearsalPackage([string]$inputFile,[string]$resultFile){
  & $java --enable-native-access=ALL-UNNAMED -jar "$bt/lib/apksigner.jar" sign --ks "$out/test.p12" --ks-pass env:SIM_PASS --v4-signing-enabled false --out $resultFile $inputFile
  if($LASTEXITCODE){throw 'simulation signing'}
  $lines=& $java --enable-native-access=ALL-UNNAMED -jar "$bt/lib/apksigner.jar" verify --print-certs $resultFile
  if($LASTEXITCODE -or !(($lines -join [Environment]::NewLine) -match 'Signer #1 certificate SHA-256 digest: ([a-f0-9]{64})')){throw 'verify'}
  return $Matches[1]
 }
 $cert=Sign-RehearsalPackage $files['3.1'] "$out/NEXUS-Link-3.1.apk"
 if($cert -ne (Sign-RehearsalPackage $files['3.1R'] "$out/NEXUS-Link-3.1R.apk")){throw 'signer'}
 $trust=(Get-Content "$p/recovery/Gate.java" -Raw)
 if(!($trust -match 'CERT="([a-f0-9]{64})"') -or $Matches[1] -eq $cert){throw 'unexpected trusted signer'}
 $prod=$Matches[1]
 foreach($f in Get-ChildItem "$p/recovery/*" -File){
    $body=[IO.File]::ReadAllText($f.FullName).Replace($prod,$cert)
    [IO.File]::WriteAllText("$out/controller/$($f.Name)",$body)
 }
 $log=& "$out/controller/build.ps1" -packages $out -sdk $sdk -jdk $jdk -python $python
 $built=$log[-1]
 if($cert -ne (Sign-RehearsalPackage "$built/aligned.apk" "$out/controller-test.apk")){throw 'controller'}
 $b=[IO.File]::ReadAllBytes("$out/NEXUS-Link-3.1.apk");$b[4096]=$b[4096] -bxor 1
 [IO.File]::WriteAllBytes("$out/broken.test",$b)
 & $java --enable-native-access=ALL-UNNAMED -jar "$bt/lib/apksigner.jar" verify "$out/broken.test" 2>$null
 if(!$LASTEXITCODE){throw 'tamper accepted'}
 [ordered]@{status='awaiting_owner_review';simulation=$true;production_signed=$false;published=$false;device_tested=$false;base=$expected.base;candidate=$expected.result;modules=$expected.add;version=32;recovery=33;candidate_sha256=(Get-FileHash $files['3.1']).Hash;repair_sha256=(Get-FileHash $files['3.1R']).Hash;tampered_package_rejected=$true}|ConvertTo-Json -Depth 6|Set-Content "$out/review.json" -Encoding utf8
 Write-Output "PASS signed trial, recovery controller, tamper rejection. Review $out/review.json"
}finally{
 $env:SIM_PASS=$null
 if(Test-Path -LiteralPath "$out/test.p12"){Remove-Item -LiteralPath "$out/test.p12"}
}
