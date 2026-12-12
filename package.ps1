# Craft Launcher 打包脚本（Windows，纯单文件）
# 用法：powershell -ExecutionPolicy Bypass -File .\package.ps1
# 产物：
#   dist\CraftLauncher-<ver>-single.exe     自带 Java 运行时的纯单文件 exe（首次运行解压到 %LOCALAPPDATA%）
#   dist\CraftLauncher-<ver>-standalone.jar 可直接 java -jar 运行的单文件 jar（需要本机 JDK 21）

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$build = Join-Path $root 'build'
$dist = Join-Path $root 'dist'
$work = Join-Path $build 'package'

# 1. 构建
if (-not $env:JAVA_HOME -or -not (Test-Path (Join-Path $env:JAVA_HOME 'bin\jpackage.exe'))) {
    $env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot'
}
$gradle = 'C:\Users\T2932\.gradle\wrapper\dists\gradle-9.9.1-bin\dol8b552jwt4yhd7ihm3iahwb\gradle-9.9.1\bin\gradle.bat'
if (-not (Test-Path $gradle)) { $gradle = Join-Path $root 'gradlew.bat' }
& $gradle -p $root clean build standaloneJar --no-daemon --console=plain | Out-Host

$standaloneJar = Get-ChildItem (Join-Path $build 'libs') -Filter '*-standalone.jar' |
    Sort-Object LastWriteTime | Select-Object -Last 1
if (-not $standaloneJar) { throw '找不到 standalone jar，构建失败' }
$version = ($standaloneJar.BaseName -split '-')[1]
$moduleJar = Get-ChildItem (Join-Path $build 'libs') -Filter '*.jar' |
    Where-Object { $_.Name -notlike '*-standalone.jar' } |
    Sort-Object LastWriteTime | Select-Object -Last 1
if (-not $moduleJar) { throw '找不到应用 jar，构建失败' }
Write-Host "==> version=$version jar=$($standaloneJar.Name)"

# 2. 依赖（JavaFX / Gson）从 Gradle 缓存取
$cache = Join-Path $env:USERPROFILE '.gradle\caches\modules-2\files-2.1'
function Find-Dep([string] $group, [string] $artifact, [string] $ver, [string] $classifier) {
    $pattern = if ($classifier) { "$artifact-$ver-$classifier.jar" } else { "$artifact-$ver.jar" }
    $found = Get-ChildItem (Join-Path $cache $group) -Recurse -Filter $pattern -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if (-not $found) { throw ("找不到依赖 {0}:{1}:{2}:{3}" -f $group, $artifact, $ver, $classifier) }
    return $found.FullName
}
$fxVersion = '21.0.8'
$deps = @(
    (Find-Dep 'org.openjfx' 'javafx-base' $fxVersion 'win'),
    (Find-Dep 'org.openjfx' 'javafx-graphics' $fxVersion 'win'),
    (Find-Dep 'org.openjfx' 'javafx-controls' $fxVersion 'win'),
    (Find-Dep 'com.google.code.gson' 'gson' '2.11.0' '')
)
$modulePath = (@($deps) + $moduleJar.FullName) -join ';'

# 3. 图标（256x256 .ico）
New-Item -ItemType Directory -Force -Path $work | Out-Null
$iconPath = Join-Path $work 'icon.ico'
if (-not (Test-Path $iconPath)) {
    Add-Type -AssemblyName System.Drawing
    $size = 256
    $bmp = New-Object System.Drawing.Bitmap $size, $size
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.Clear([System.Drawing.Color]::Transparent)
    $path = New-Object System.Drawing.Drawing2D.GraphicsPath
    $r = 56
    $path.AddArc(16, 16, $r, $r, 180, 90)
    $path.AddArc($size - 16 - $r, 16, $r, $r, 270, 90)
    $path.AddArc($size - 16 - $r, $size - 16 - $r, $r, $r, 0, 90)
    $path.AddArc(16, $size - 16 - $r, $r, $r, 90, 90)
    $path.CloseFigure()
    $g.FillPath((New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(255, 47, 172, 102))), $path)
    $font = New-Object System.Drawing.Font 'Segoe UI Black', 132, ([System.Drawing.FontStyle]::Bold), ([System.Drawing.GraphicsUnit]::Pixel)
    $fmt = New-Object System.Drawing.StringFormat
    $fmt.Alignment = [System.Drawing.StringAlignment]::Center
    $fmt.LineAlignment = [System.Drawing.StringAlignment]::Center
    $g.DrawString('C', $font, (New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::White)),
        (New-Object System.Drawing.RectangleF 0, 8, $size, $size), $fmt)
    $g.Dispose()
    $pngPath = Join-Path $work 'icon.png'
    $bmp.Save($pngPath, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    $png = [System.IO.File]::ReadAllBytes($pngPath)
    $ms = New-Object System.IO.MemoryStream
    $bw = New-Object System.IO.BinaryWriter $ms
    $bw.Write([UInt16]0); $bw.Write([UInt16]1); $bw.Write([UInt16]1)
    $bw.Write([Byte]0); $bw.Write([Byte]0); $bw.Write([Byte]0); $bw.Write([Byte]0)
    $bw.Write([UInt16]1); $bw.Write([UInt16]32)
    $bw.Write([UInt32]$png.Length); $bw.Write([UInt32]22)
    $bw.Write($png)
    $bw.Flush()
    [System.IO.File]::WriteAllBytes($iconPath, $ms.ToArray())
    $bw.Dispose(); $ms.Dispose()
}

# 4. 应用镜像（自带 Java 运行时）→ 作为单文件 exe 的内嵌负载
Remove-Item $dist -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $dist | Out-Null
$imageDir = Join-Path $work 'appimage'
Remove-Item $imageDir -Recurse -Force -ErrorAction SilentlyContinue
$jpackage = Join-Path $env:JAVA_HOME 'bin\jpackage.exe'
& $jpackage --type app-image --name CraftLauncher --app-version $version --vendor 'CraftLauncher' `
    --description 'Minecraft Launcher' --dest $imageDir --module-path $modulePath `
    --module 'com.craftlauncher/com.craftlauncher.Launcher' `
    --java-options '-Dfile.encoding=UTF-8' --icon $iconPath
if ($LASTEXITCODE -ne 0) { throw 'jpackage app-image 失败' }

# 5. 单文件 exe：.NET 启动桩 + 内嵌 zip（首次运行解压到 %LOCALAPPDATA%\CraftLauncher\app-<ver>）
$payload = Join-Path $work 'payload.zip'
if (Test-Path $payload) { Remove-Item $payload -Force }
Compress-Archive -Path (Join-Path $imageDir 'CraftLauncher') -DestinationPath $payload -CompressionLevel Optimal
Write-Host ("==> payload MB=" + [math]::Round((Get-Item $payload).Length / 1MB, 1))

$stubSource = Join-Path $root 'packaging\LaunchStub.cs'
$stubBuild = Join-Path $work 'LaunchStub.cs'
$stubText = [System.IO.File]::ReadAllText($stubSource, [System.Text.Encoding]::UTF8).TrimStart([char]0xFEFF)
$stubText = [System.Text.RegularExpressions.Regex]::Replace(
    $stubText,
    'private const string Version = "[^"]*";',
    ('private const string Version = "' + $version + '";'))
[System.IO.File]::WriteAllText($stubBuild, $stubText, (New-Object System.Text.UTF8Encoding($true)))

$cscCandidates = @(
    'C:\Windows\Microsoft.NET\Framework64\v4.0.30319\csc.exe',
    'C:\Windows\Microsoft.NET\Framework\v4.0.30319\csc.exe'
)
$csc = $cscCandidates | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $csc) { throw '找不到 .NET Framework 的 csc.exe，无法编译单文件启动桩' }
$singleExe = Join-Path $dist "CraftLauncher-$version-single.exe"
& $csc /nologo /target:winexe /platform:anycpu /optimize+ /codepage:65001 /win32icon:"$iconPath" `
    /out:"$singleExe" /resource:"$payload",payload.zip `
    /r:System.dll /r:System.Windows.Forms.dll /r:System.IO.Compression.dll /r:System.IO.Compression.FileSystem.dll `
    "$stubBuild" | Out-Host
if ($LASTEXITCODE -ne 0) { throw 'csc 编译单文件启动桩失败' }

# 6. 可直接 java -jar 的单文件 jar
$standaloneOut = Join-Path $dist "CraftLauncher-$version-standalone.jar"
Copy-Item $standaloneJar.FullName $standaloneOut -Force

# 7. 清理中间产物
Remove-Item $imageDir -Recurse -Force -ErrorAction SilentlyContinue
Remove-Item $payload -Force -ErrorAction SilentlyContinue
Remove-Item $stubBuild -Force -ErrorAction SilentlyContinue

Write-Host ''
Get-ChildItem $dist | Select-Object Name, @{Name = 'MB'; Expression = { [math]::Round($_.Length / 1MB, 1) } } | Format-Table -AutoSize
Write-Host '==> 完成'
exit 0
