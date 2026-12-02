Add-Type -AssemblyName System.Drawing

function New-RoundedRectPath([int]$x, [int]$y, [int]$w, [int]$h, [int]$r) {
    $p = New-Object System.Drawing.Drawing2D.GraphicsPath
    $d = $r * 2
    $p.AddArc($x, $y, $d, $d, 180, 90)
    $p.AddArc($x + $w - $d, $y, $d, $d, 270, 90)
    $p.AddArc($x + $w - $d, $y + $h - $d, $d, $d, 0, 90)
    $p.AddArc($x, $y + $h - $d, $d, $d, 90, 90)
    $p.CloseFigure()
    return $p
}

function Draw-Glyph([System.Drawing.Graphics]$g, [string]$kind, [int]$size, [System.Drawing.Brush]$brush) {
    $s = [double]$size
    if ($kind -eq 'youtube') {
        # White play triangle centred, using an equilateral-ish shape.
        $cx = [double]$s * 0.54
        $cy = [double]$s * 0.50
        $half = [double]$s * 0.23
        $x1 = [single]($cx - $half * 0.72)
        $y1 = [single]($cy - $half)
        $x2 = [single]($cx - $half * 0.72)
        $y2 = [single]($cy + $half)
        $x3 = [single]($cx + $half)
        $y3 = [single]$cy
        $pts = [System.Drawing.PointF[]]@(
            [System.Drawing.PointF]::new($x1, $y1),
            [System.Drawing.PointF]::new($x2, $y2),
            [System.Drawing.PointF]::new($x3, $y3)
        )
        $g.FillPolygon($brush, $pts)
    } else {
        # White speech bubble with a green "W".
        $bx = $s * 0.20; $by = $s * 0.24; $bw = $s * 0.60; $bh = $s * 0.50
        $bpath = New-RoundedRectPath ([int]$bx) ([int]$by) ([int]$bw) ([int]$bh) ([int]($s * 0.15))
        $g.FillPath($brush, $bpath)
        $t1 = [System.Drawing.PointF]::new([single]($bx + $bw * 0.28), [single]($by + $bh - $s * 0.01))
        $t2 = [System.Drawing.PointF]::new([single]($bx + $bw * 0.20), [single]($by + $bh + $s * 0.14))
        $t3 = [System.Drawing.PointF]::new([single]($bx + $bw * 0.48), [single]($by + $bh - $s * 0.01))
        $tail = [System.Drawing.PointF[]]@($t1, $t2, $t3)
        $g.FillPolygon($brush, $tail)
        $font = New-Object System.Drawing.Font('Arial', [single]($s * 0.30), [System.Drawing.FontStyle]::Bold, [System.Drawing.GraphicsUnit]::Pixel)
        $sf = New-Object System.Drawing.StringFormat
        $sf.Alignment = [System.Drawing.StringAlignment]::Center
        $sf.LineAlignment = [System.Drawing.StringAlignment]::Center
        $rect = New-Object System.Drawing.RectangleF($bx, $by, $bw, $bh)
        $g.DrawString('W', $font, (New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 7, 94, 84))), $rect, $sf)
        $font.Dispose()
        $sf.Dispose()
    }
}

function Save-Scaled([System.Drawing.Bitmap]$src, [string]$path, [int]$size) {
    $out = New-Object System.Drawing.Bitmap($size, $size)
    $g = [System.Drawing.Graphics]::FromImage($out)
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
    $g.DrawImage($src, 0, 0, $size, $size)
    $g.Dispose()
    $dir = Split-Path -Parent $path
    if (-not (Test-Path $dir)) { New-Item -ItemType Directory -Force -Path $dir | Out-Null }
    $out.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
    $out.Dispose()
}

function Generate-App([string]$root, [string]$kind, [System.Drawing.Color]$brand, [System.Drawing.Color]$dark) {
    $hi = 512
    # Launcher master (rounded square brand background + glyph).
    $master = New-Object System.Drawing.Bitmap($hi, $hi)
    $g = [System.Drawing.Graphics]::FromImage($master)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
    $g.Clear([System.Drawing.Color]::Transparent)
    $bg = New-RoundedRectPath 8 8 ($hi - 16) ($hi - 16) ([int]($hi * 0.22))
    $g.FillPath((New-Object System.Drawing.SolidBrush($brand)), $bg)
    Draw-Glyph $g $kind $hi (New-Object System.Drawing.SolidBrush([System.Drawing.Color]::White))
    $g.Dispose()

    $densities = @{ 'mdpi' = 48; 'hdpi' = 72; 'xhdpi' = 96; 'xxhdpi' = 144; 'xxxhdpi' = 192 }
    foreach ($k in $densities.Keys) {
        Save-Scaled $master (Join-Path $root "app\src\main\res\mipmap-$k\ic_launcher.png") $densities[$k]
    }
    $master.Dispose()

    # Splash logo: glyph only, white, transparent background.
    $splash = New-Object System.Drawing.Bitmap(256, 256)
    $g2 = [System.Drawing.Graphics]::FromImage($splash)
    $g2.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
    $g2.Clear([System.Drawing.Color]::Transparent)
    Draw-Glyph $g2 $kind 256 (New-Object System.Drawing.SolidBrush([System.Drawing.Color]::White))
    $g2.Dispose()
    $sp = Join-Path $root 'app\src\main\res\drawable\splash_logo.png'
    if (-not (Test-Path (Split-Path -Parent $sp))) { New-Item -ItemType Directory -Force -Path (Split-Path -Parent $sp) | Out-Null }
    $splash.Save($sp, [System.Drawing.Imaging.ImageFormat]::Png)
    $splash.Dispose()
}

function Generate-NotificationIcon([string]$root) {
    $sizes = @{ 'mdpi' = 24; 'hdpi' = 36; 'xhdpi' = 48; 'xxhdpi' = 72; 'xxxhdpi' = 96 }
    foreach ($k in $sizes.Keys) {
        $sz = $sizes[$k]
        $bmp = New-Object System.Drawing.Bitmap($sz, $sz)
        $g = [System.Drawing.Graphics]::FromImage($bmp)
        $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
        $g.Clear([System.Drawing.Color]::Transparent)
        $half = [double]$sz * 0.24
        $cx = [double]$sz * 0.54
        $cy = [double]$sz * 0.50
        $pts = [System.Drawing.PointF[]]@(
            [System.Drawing.PointF]::new([single]($cx - $half * 0.72), [single]($cy - $half)),
            [System.Drawing.PointF]::new([single]($cx - $half * 0.72), [single]($cy + $half)),
            [System.Drawing.PointF]::new([single]($cx + $half), [single]$cy)
        )
        $g.FillPolygon((New-Object System.Drawing.SolidBrush([System.Drawing.Color]::White)), $pts)
        $g.Dispose()
        $dir = Join-Path $root "app\src\main\res\drawable-$k"
        if (-not (Test-Path $dir)) { New-Item -ItemType Directory -Force -Path $dir | Out-Null }
        $bmp.Save((Join-Path $dir 'ic_stat_play.png'), [System.Drawing.Imaging.ImageFormat]::Png)
        $bmp.Dispose()
    }
    $vec = Join-Path $root 'app\src\main\res\drawable\ic_stat_play.xml'
    if (Test-Path $vec) { Remove-Item $vec -Force }
}

$base = 'D:\Youtube_Real\AndroidApps'
Generate-App (Join-Path $base 'WhatsAppWeb') 'whatsapp' ([System.Drawing.Color]::FromArgb(255, 7, 94, 84)) ([System.Drawing.Color]::FromArgb(255, 6, 78, 70))
Generate-App (Join-Path $base 'YouTubeWeb') 'youtube' ([System.Drawing.Color]::FromArgb(255, 229, 57, 53)) ([System.Drawing.Color]::FromArgb(255, 190, 40, 35))
Generate-NotificationIcon (Join-Path $base 'YouTubeWeb')

Write-Output 'Icons generated.'
