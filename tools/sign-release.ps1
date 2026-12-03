# Signs the APK and Play bundle. Run under the same Windows account on future releases.
[CmdletBinding()]
param(
    [string]$SigningDirectory = (Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'HwpDocxMobileEditor\signing'),
    [string]$BuildTools = (Join-Path $env:ANDROID_HOME 'build-tools\36.0.0')
)
$ErrorActionPreference = 'Stop'
$project = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$pkg = Join-Path $project 'app\build\outputs\apk\release\app-release-unsigned.apk'
$bundle = Join-Path $project 'app\build\outputs\bundle\release\app-release.aab'
foreach ($inputFile in @($pkg,$bundle)) { if (!(Test-Path -LiteralPath $inputFile)) { throw "Build first: $inputFile" } }
$dist = Join-Path $project 'dist'
[void][IO.Directory]::CreateDirectory($dist)
[void][IO.Directory]::CreateDirectory($SigningDirectory)
$store = Join-Path $SigningDirectory 'release.p12'
$passfile = Join-Path $SigningDirectory 'password.dpapi'
$hasKey = Test-Path -LiteralPath $store
if ($hasKey -ne (Test-Path -LiteralPath $passfile)) { throw 'Incomplete signing key pair. Restore the original key backup.' }
if (!$hasKey) {
    $bytes = New-Object byte[] 48
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    $env:MOBILE_EDITOR_SIGN_PASS = [Convert]::ToBase64String($bytes)
    $secure = ConvertTo-SecureString $env:MOBILE_EDITOR_SIGN_PASS -AsPlainText -Force
} else {
    $secure = ConvertTo-SecureString (Get-Content -LiteralPath $passfile -Raw)
    $env:MOBILE_EDITOR_SIGN_PASS = [Net.NetworkCredential]::new('', $secure).Password
}
function Assert-Tool([string]$stage) { if ($LASTEXITCODE -ne 0) { throw "$stage failed ($LASTEXITCODE)" } }
try {
    if (!$hasKey) {
        [IO.File]::WriteAllText($passfile,(ConvertFrom-SecureString $secure))
        & (Join-Path $env:JAVA_HOME 'bin\keytool.exe') -genkeypair -alias mobile-editor -keyalg RSA -keysize 3072 -sigalg SHA256withRSA -validity 12000 -storetype PKCS12 -keystore $store -storepass:env MOBILE_EDITOR_SIGN_PASS -dname 'CN=HWP and DOCX Mobile Editor'
        Assert-Tool 'keytool'
    }
    $metadataPath = Join-Path (Split-Path $pkg) 'output-metadata.json'
    $metadata = Get-Content -LiteralPath $metadataPath -Raw | ConvertFrom-Json
    $version = $metadata.elements[0].versionName
    if ($version -notmatch '^\d+\.\d+\.\d+$') { throw 'Unexpected release version in APK metadata.' }
    $apk = Join-Path $dist "hwp-docx-mobile-editor-$version.apk"
    $aab = Join-Path $dist "hwp-docx-mobile-editor-$version.aab"
    & (Join-Path $BuildTools 'zipalign.exe') -c -p 4 $pkg
    Assert-Tool 'zipalign'
    & (Join-Path $BuildTools 'apksigner.bat') sign --ks $store --ks-key-alias mobile-editor --ks-pass env:MOBILE_EDITOR_SIGN_PASS --v4-signing-enabled false --out $apk $pkg
    Assert-Tool 'APK signing'
    & (Join-Path $BuildTools 'apksigner.bat') verify --verbose --print-certs $apk
    Assert-Tool 'APK verification'
    & (Join-Path $env:JAVA_HOME 'bin\jarsigner.exe') -keystore $store -storepass:env MOBILE_EDITOR_SIGN_PASS -signedjar $aab $bundle mobile-editor
    Assert-Tool 'AAB signing'
    & (Join-Path $env:JAVA_HOME 'bin\jarsigner.exe') -verify $aab
    Assert-Tool 'AAB verification'
    $line = (Get-FileHash -Algorithm SHA256 -LiteralPath $apk).Hash.ToLowerInvariant() + '  ' + [IO.Path]::GetFileName($apk)
    [IO.File]::WriteAllText((Join-Path $dist 'SHA256SUMS.txt'), $line + [char]10, [Text.Encoding]::ASCII)
} finally {
    Remove-Item Env:MOBILE_EDITOR_SIGN_PASS -ErrorAction SilentlyContinue
    $secure.Dispose()
}
