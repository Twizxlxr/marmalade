# Crops and joins the raw "gradlew runShowcase" screenshots (1600x900) into the Modrinth gallery pictures.
param(
    [string]$In = (Join-Path $PSScriptRoot "..\run\screenshots\showcase\screenshots"),
    [string]$Out = (Join-Path $PSScriptRoot "gallery")
)
Add-Type -AssemblyName System.Drawing
$W = 1600; $H = 900; $Gap = 12; $Label = 44
$font = New-Object System.Drawing.Font "Segoe UI Semibold", 17
$white = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(230, 233, 240))
$middle = New-Object System.Drawing.StringFormat
$middle.Alignment = "Center"; $middle.LineAlignment = "Center"

# panel: file, label, where it goes (x y w h, label strip included), and the centre and width of the part to show
function Panel($file, $label, $x, $y, $w, $h, $cx = 800, $cy = 450, $cw = 1600) {
    @{ file = $file; label = $label; x = $x; y = $y; w = $w; h = $h; cx = $cx; cy = $cy; cw = $cw }
}
function Join-Shots($name, $panels, $W = 1600, $H = 900) {
    $bmp = New-Object System.Drawing.Bitmap $W, $H
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.Clear([System.Drawing.Color]::FromArgb(20, 22, 28))
    $g.TextRenderingHint = "AntiAliasGridFit"
    $g.PixelOffsetMode = "HighQuality"
    foreach ($p in $panels) {
        $strip = if ($p.label) { $Label } else { 0 }
        $ph = $p.h - $strip
        $cw = $p.cw; $ch = $cw * $ph / $p.w
        if ($ch -gt 900) { $ch = 900; $cw = $ch * $p.w / $ph }
        $sx = [Math]::Max(0, [Math]::Min(1600 - $cw, $p.cx - $cw / 2))
        $sy = [Math]::Max(0, [Math]::Min(900 - $ch, $p.cy - $ch / 2))
        # enlarged pixel art keeps hard edges; shrunk pictures are smoothed
        $g.InterpolationMode = if ($p.w -gt $cw) { "NearestNeighbor" } else { "HighQualityBicubic" }
        $img = [System.Drawing.Image]::FromFile((Join-Path $In "$($p.file).png"))
        $to = New-Object System.Drawing.RectangleF $p.x, ($p.y + $strip), $p.w, $ph
        $from = New-Object System.Drawing.RectangleF $sx, $sy, $cw, $ch
        $g.DrawImage($img, $to, $from, "Pixel")
        $img.Dispose()
        if ($p.label) {
            $g.DrawString($p.label, $font, $white, (New-Object System.Drawing.RectangleF $p.x, $p.y, $p.w, $strip), $middle)
        }
    }
    $bmp.Save((Join-Path $Out "$name.png"), "Png")
    $g.Dispose(); $bmp.Dispose()
}
# two whole screens next to each other
function Join-Wide($name, $a, $aLabel, $b, $bLabel) {
    Join-Shots $name @((Panel $a $aLabel 0 0 1280 764), (Panel $b $bLabel 1292 0 1280 764)) 2572 764
}
$half = ($W - $Gap) / 2
$row = ($H - $Gap) / 2
$right = $half + $Gap
$low = $row + $Gap

Join-Wide "01_hud" "hud" "Info, look-at info, minimap and armor HUD" "hud_editor" "HUD editor: drag anything where you want it"
Join-Shots "02_fullbright" @(
    (Panel "cave_off" "Without Fullbright" 0 0 $half $H),
    (Panel "cave_on" "With Fullbright" $right 0 $half $H))
Join-Shots "03_maps" @(
    (Panel "minimap" "Minimap" 0 148 560 604 1446 157 300),
    (Panel "world_map" "World map" 572 0 1028 $H 800 455 930))
Join-Shots "04_waypoints_and_zoom" @(
    (Panel "waypoints" "Waypoints" 0 0 $half $H 815 345 640),
    (Panel "zoom_on" "Zoom" $right 0 $half $H),
    (Panel "zoom_off" "" ($right + 16) 712 306 172))
Join-Shots "05_tools_and_inventory" @(
    (Panel "durability" "Durability guard: stops you before a tool breaks" 0 0 $half $row 800 740 1120),
    (Panel "slot_lock" "Slot lock: locked items can't be moved or dropped" $right 0 $half $row 800 620 560),
    (Panel "recipe" "Recipe viewer" 0 $low $half $row 800 450 900),
    (Panel "shulker" "Shulker box preview" $right $low $half $row 1040 540 700))
Join-Shots "06_food" @(
    (Panel "food_2" "" 0 0 $W 480 945 787 300)) $W 480
Join-Shots "07_chat" @(
    (Panel "chat_only" "" 0 0 $W 416 0 659 1000)) $W 416
Join-Shots "08_text_formatter" @(
    (Panel "text_formatter" "" 0 0 $W $H))
Join-Shots "09_server_helpers" @(
    (Panel "restart" "Restart countdown" 0 0 $half $row 800 150 620),
    (Panel "server_online_5" "Alert when a server is back online" $right 0 $half $row 970 0 1260),
    (Panel "find_item" "Find Item: search the chests you've opened" 0 $low $half $row 800 246 900),
    (Panel "map_limit" "Map limit: stop the map at the server's border" $right $low $half $row 800 450 1500))
Join-Shots "10_sounds" @(
    (Panel "settings_mob_sounds" "" 0 0 $W $H))
Join-Shots "11_loading_screens" @(
    (Panel "loading_startup" "Starting the game" 0 0 $half $row 800 400 900),
    (Panel "loading_connecting" "Connecting to a server" $right 0 $half $row 800 280 900),
    (Panel "loading_world_10" "Loading a world" 0 $low $half $row 800 400 900),
    (Panel "loading_saving" "Saving" $right $low $half $row 800 400 900))
Join-Wide "12_settings" "settings_visuals" "Settings, sorted into pages" "settings_search" "Search every setting"
Join-Shots "13_block_outline" @(
    (Panel "outline" "" 0 0 $W $H))
