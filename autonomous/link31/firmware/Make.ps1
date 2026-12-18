param([Parameter(Mandatory)][string]$Image,[Parameter(Mandatory)][string]$Key,[Parameter(Mandatory)][string]$Destination)
$ErrorActionPreference='Stop'
$bytes=[IO.File]::ReadAllBytes((Resolve-Path $Image).Path)
if($bytes.Length -lt 1024 -or $bytes.Length -gt 0x1f0000 -or $bytes[0] -ne 233){throw 'Not a valid size or image'}
$version=[int]((Get-Content "$PSScriptRoot/Nexus20/Version.h" -Raw).Trim().Split(" ")[-1])
$ec=[Security.Cryptography.ECDsa]::Create()
$private=ConvertTo-SecureString (Get-Content $Key -Raw).Trim()
$ec.ImportPkcs8PrivateKey([Convert]::FromBase64String([Net.NetworkCredential]::new('', $private).Password),[ref]$null)
if([Convert]::ToHexString($ec.ExportSubjectPublicKeyInfo()) -ne [Convert]::ToHexString([IO.File]::ReadAllBytes("$PSScriptRoot/verify.der"))){throw 'key mismatch'}
$h=[byte[]]::new(144)
[Text.Encoding]::ASCII.GetBytes('NXOTA001M5StickCPlus2').CopyTo($h,0)
[BitConverter]::GetBytes([int]0x8201).CopyTo($h,24)
[BitConverter]::GetBytes($version).CopyTo($h,28)
[BitConverter]::GetBytes([int]$bytes.Length).CopyTo($h,32)
[Security.Cryptography.SHA256]::HashData($bytes).CopyTo($h,36)
do{
 $sig=$ec.SignData([byte[]]$h[0..67],[Security.Cryptography.HashAlgorithmName]::SHA256,[Security.Cryptography.DSASignatureFormat]::Rfc3279DerSequence)
}while($sig.Length -lt 68 -or $sig.Length -gt 72)
$h[68]=$sig.Length;$sig.CopyTo($h,69)
$ec.Dispose()
[IO.File]::WriteAllBytes($Destination,[byte[]]($h+$bytes))
