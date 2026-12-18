param([string]$Tools = "$PSScriptRoot\..\work")
$ErrorActionPreference = 'Stop'
$Tools = [IO.Path]::GetFullPath($Tools)
New-Item -ItemType Directory -Force -Path $Tools | Out-Null
function Get-ToolFile($Name,$Url,$Hash) {
    $path = Join-Path $Tools $Name
    if (!(Test-Path $path)) {
        & curl.exe -fsSL --retry 3 $Url -o $path
        if ($LASTEXITCODE) {throw "Download failed: $Name"}
    }
    if ((Get-FileHash $path).Hash -ne $Hash) {throw "SHA256 mismatch: $Name"}
}
Get-ToolFile java.zip 'https://download.java.net/java/GA/jdk21.0.2/f2283984656d49d69e91c558476027ac/13/GPL/openjdk-21.0.2_windows-x64_bin.zip' B6C17E747AE78CDD6DE4D7532B3164B277DAEE97C007D3EAA2B39CCA99882664
Get-ToolFile platform.zip 'https://dl.google.com/android/repository/platform-36_r02.zip' 37607369A28C5B640B3A7998868D45898EBCB777565A0E85F9ACF36F29631D2E
Get-ToolFile r8.jar 'https://storage.googleapis.com/r8-releases/raw/8.10.21/r8.jar' C81E2C4CD0C4AA91AE7920D523BD33EF93B16E68BA02D4932BB4E9AB688928FE
$jdk="$Tools\jdk-21.0.2\bin"
$sdk="$Tools\android-36\android.jar"
function Invoke-Checked($Exe) {
    & $Exe @args
    if ($LASTEXITCODE) {throw "$Exe failed with $LASTEXITCODE"}
}
if (!(Test-Path "$jdk\javac.exe")) {Invoke-Checked tar.exe -xf "$Tools\java.zip" -C $Tools}
if (!(Test-Path $sdk)) {Invoke-Checked tar.exe -xf "$Tools\platform.zip" -C $Tools android-36/android.jar}
$tmp=Join-Path $Tools ([guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path "$tmp\classes","$tmp\dex","$tmp\stage" | Out-Null
Push-Location $PSScriptRoot
try {
    $files=(Get-ChildItem src/*.java,stubs/*.java).FullName
    Invoke-Checked "$jdk\javac.exe" --release 11 -encoding UTF-8 -cp $sdk -d "$tmp\classes" @files
    Invoke-Checked "$jdk\jar.exe" cf "$tmp\app.jar" -C "$tmp\classes" detox
    Invoke-Checked "$jdk\jar.exe" cf "$tmp\stubs.jar" -C "$tmp\classes" android
    Invoke-Checked "$jdk\javac.exe" --release 11 -cp "$tmp\classes" -d "$tmp\classes" test/BudgetTest.java test/GateTest.java
    Invoke-Checked "$jdk\java.exe" -cp "$tmp\classes" detox.BudgetTest
    Invoke-Checked "$jdk\java.exe" -cp "$tmp\classes" detox.GateTest $tmp
    Invoke-Checked "$jdk\java.exe" -cp "$Tools\r8.jar" com.android.tools.r8.D8 --release --min-api 36 --lib $sdk --classpath "$tmp\stubs.jar" --output "$tmp\dex" "$tmp\app.jar"
    Invoke-Checked "$jdk\jar.exe" cMf "$tmp\stage\detox.jar" -C "$tmp\dex" classes.dex
    Copy-Item module/* "$tmp\stage"
    foreach ($f in Get-ChildItem "$tmp\stage\*.sh","$tmp\stage\module.prop") {
        [IO.File]::WriteAllText($f.FullName,([IO.File]::ReadAllText($f.FullName).Replace([string][char]13,'')),[Text.UTF8Encoding]::new($false))
    }
    Invoke-Checked "$jdk\jar.exe" cMf "$tmp\module.zip" -C "$tmp\stage" .
    Invoke-Checked "$jdk\java.exe" test/Verify.java "$tmp\module.zip" "$tmp\stage\detox.jar"
    Copy-Item "$tmp\stage\detox.jar" ./detox.jar -Force
    Copy-Item "$tmp\module.zip" ./TikTok_Detox_v3.0.zip -Force
    Get-FileHash ./TikTok_Detox_v3.0.zip | Format-List Hash
} finally { Pop-Location }
