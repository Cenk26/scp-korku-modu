# SCP dosya fotografini oyuna hazirlar: 4:3 kirpar, 640x480'e kucultur, hafif soluk bir baski havasi verir.
# Kullanim:  .\tools\prepare_photo.ps1 -Source foto.jpg -Id scp009
# Ek fotograflar icin -Id scp009_2, -Id scp009_3; -Tone gray siyah beyaz, -Tone archive aydinlik siyah beyaz, -Tone dark karanlik yapar.
# Yalnizca lisansi uygun (CC BY-SA 3.0 uyumlu) fotograf kullan ve kaynagini PHOTO_CREDITS.md'ye yaz.
param(
    [Parameter(Mandatory)] [string] $Source,
    [Parameter(Mandatory)] [string] $Id,
    [double] $CenterX = 0.5,
    [double] $CenterY = 0.5,
    [double] $Zoom = 1.0,
    [ValidateSet('normal', 'gray', 'archive', 'dark')] [string] $Tone = 'normal'
)
Add-Type -AssemblyName System.Drawing
$w = 640; $h = 480
$outDir = Join-Path $PSScriptRoot '..\src\main\resources\assets\scpkorku\textures\gui\dossier'
New-Item -ItemType Directory -Force $outDir | Out-Null
$out = Join-Path (Resolve-Path $outDir) "photo_$Id.png"

$src = [Drawing.Image]::FromFile((Resolve-Path $Source))
$cw = [Math]::Min($src.Width, $src.Height * $w / $h) / $Zoom
$ch = $cw * $h / $w
$cx = [Math]::Max(0, [Math]::Min($src.Width - $cw, $src.Width * $CenterX - $cw / 2))
$cy = [Math]::Max(0, [Math]::Min($src.Height - $ch, $src.Height * $CenterY - $ch / 2))

# Renkleri biraz soldur
$s = 0.82; $k = 0.92
if ($Tone -eq 'gray') { $s = 0.12; $k = 0.55 }
if ($Tone -eq 'archive') { $s = 0.12; $k = 0.90 }
if ($Tone -eq 'dark') { $s = 0.85; $k = 0.62 }
$r = 0.30 * (1 - $s); $g = 0.59 * (1 - $s); $b = 0.11 * (1 - $s)
$m = New-Object Drawing.Imaging.ColorMatrix
$m.Matrix00 = ($r + $s) * $k; $m.Matrix01 = $r * $k;        $m.Matrix02 = $r * $k
$m.Matrix10 = $g * $k;        $m.Matrix11 = ($g + $s) * $k; $m.Matrix12 = $g * $k
$m.Matrix20 = $b * $k;        $m.Matrix21 = $b * $k;        $m.Matrix22 = ($b + $s) * $k
$m.Matrix40 = 0.03; $m.Matrix41 = 0.025; $m.Matrix42 = 0.01
$attr = New-Object Drawing.Imaging.ImageAttributes
$attr.SetColorMatrix($m)
$attr.SetWrapMode([Drawing.Drawing2D.WrapMode]::TileFlipXY)

$bmp = New-Object Drawing.Bitmap $w, $h, ([Drawing.Imaging.PixelFormat]::Format24bppRgb)
$gfx = [Drawing.Graphics]::FromImage($bmp)
$gfx.InterpolationMode = 'HighQualityBicubic'
$rect = New-Object Drawing.Rectangle 0, 0, $w, $h
$gfx.DrawImage($src, $rect, [single]$cx, [single]$cy, [single]$cw, [single]$ch, [Drawing.GraphicsUnit]::Pixel, $attr)
$gfx.Dispose(); $src.Dispose()
$bmp.Save($out, [Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()
"$out ($((Get-Item $out).Length) bayt)"
