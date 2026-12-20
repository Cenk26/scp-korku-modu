# Olum ekranindaki masa, dosya, sekme, atac ve vaka panosu gorsellerini dossier_scene.html'den uretir (Edge gerekir).
# Kullanim:  .\tools\render_dossier.ps1            (hepsi)
#            .\tools\render_dossier.ps1 desk cover (yalnizca bunlar)
param([string[]] $Only)
Add-Type -AssemblyName System.Drawing
$edge = "${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe"
$page = 'file:///' + ((Join-Path $PSScriptRoot 'dossier_scene.html') -replace '\\', '/' -replace ' ', '%20')
$out = Resolve-Path (Join-Path $PSScriptRoot '..\src\main\resources\assets\scpkorku\textures\gui\dossier')
$tmp = Join-Path ([IO.Path]::GetTempPath()) ("dossier_" + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory $tmp | Out-Null

# ad, cizim genisligi, yuksekligi, dosyaya yazilan genislik, saydam mi
$jobs = @(
    @('desk', 1920, 1080, 1920, $false),
    @('folder', 1700, 1060, 1700, $true),
    @('tab', 200, 56, 200, $true),
    @('clip', 78, 222, 78, $true),
    @('cover', 820, 960, 820, $true),
    @('cover_inside', 820, 960, 820, $true),
    @('page_1', 780, 900, 780, $true),
    @('page_2', 780, 900, 780, $true),
    @('page_3', 780, 900, 780, $true),
    @('page_back', 780, 900, 780, $true),
    @('board', 1920, 1080, 1920, $false),
    @('note', 600, 380, 600, $true),
    @('pin', 96, 96, 96, $true)
)
if ($Only) { $jobs = @($jobs | Where-Object { $Only -contains $_[0] }) }
foreach ($j in $jobs) {
    $name, $w, $h, $ow, $alpha = $j
    $raw = Join-Path $tmp "$name.png"
    $arguments = @('--headless=new', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--allow-file-access-from-files', '--hide-scrollbars', '--force-device-scale-factor=1',
        "--user-data-dir=$tmp\profile", "--window-size=$([Math]::Max(600, $w)),$($h + 200)", '--virtual-time-budget=6000',
        '--default-background-color=00000000', "--screenshot=$raw", "${page}?m=$name")
    Start-Process -FilePath $edge -ArgumentList $arguments -Wait -WindowStyle Hidden
    $src = [Drawing.Bitmap]::FromFile($raw)
    $oh = [int]($h * $ow / $w)
    if ($alpha) { $fmt = [Drawing.Imaging.PixelFormat]::Format32bppArgb } else { $fmt = [Drawing.Imaging.PixelFormat]::Format24bppRgb }
    $bmp = New-Object Drawing.Bitmap $ow, $oh, $fmt
    $g = [Drawing.Graphics]::FromImage($bmp)
    $g.InterpolationMode = 'HighQualityBicubic'; $g.PixelOffsetMode = 'HighQuality'; $g.CompositingMode = 'SourceCopy'
    $g.DrawImage($src, (New-Object Drawing.Rectangle 0, 0, $ow, $oh), 0, 0, $w, $h, [Drawing.GraphicsUnit]::Pixel)
    $g.Dispose(); $src.Dispose()
    $file = Join-Path $out "$name.png"
    $bmp.Save($file, [Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()
    "$name ${ow}x$oh $((Get-Item $file).Length) bayt"
}
Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
