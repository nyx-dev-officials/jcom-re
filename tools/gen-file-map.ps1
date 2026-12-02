# Generates NOTES\02-file-map.md from the jadx output tree.
# Run from the workspace root:  powershell -ExecutionPolicy Bypass -File tools\gen-file-map.ps1
param(
    [string]$Root = "C:\Users\bian\jcom-re"
)

$src  = Join-Path $Root "decompiled\sources"
$out  = Join-Path $Root "NOTES\02-file-map.md"
if (-not (Test-Path $src)) { throw "No decompiled sources at $src" }

$files = Get-ChildItem $src -Recurse -Filter *.java -File

function Get-Pkg($p) { $p.DirectoryName.Substring($src.Length).Trim('\').Replace('\', '.') }

$appPkg = 'com.jcomdroid_universal.jh'
$app = $files | Where-Object { $_.FullName -match '\\com\\jcomdroid_universal\\jh\\' }
$lib = $files | Where-Object { $_.FullName -notmatch '\\com\\jcomdroid_universal\\jh\\' }

$sb = [System.Text.StringBuilder]::new()
[void]$sb.AppendLine("# 02 — File Map")
[void]$sb.AppendLine()
[void]$sb.AppendLine("Auto-generated from ``decompiled\sources``. One row per decompiled ``.java`` file.")
[void]$sb.AppendLine()
[void]$sb.AppendLine("Totals: **$($files.Count)** classes — app: $($app.Count), libraries: $($lib.Count).")
[void]$sb.AppendLine()

# ---- app classes, grouped by package ----
[void]$sb.AppendLine("## App classes (``$appPkg``)")
[void]$sb.AppendLine()
foreach ($g in ($app | Group-Object { Get-Pkg $_ } | Sort-Object Name)) {
    $sub = if ($g.Name -eq $appPkg) { "(root)" } else { $g.Name.Substring($appPkg.Length + 1) }
    [void]$sb.AppendLine("### ``$sub`` — $($g.Count) file(s)")
    [void]$sb.AppendLine()
    [void]$sb.AppendLine("| File | Lines | Role (inferred) |")
    [void]$sb.AppendLine("|---|---|---|")
    foreach ($f in ($g.Group | Sort-Object Name)) {
        $lines = (Get-Content $f.FullName | Measure-Object -Line).Lines
        $hint = ''
        $head = Get-Content $f.FullName -TotalCount 400
        if ($head -match 'extends\s+Activity|extends\s+AppCompatActivity') { $hint = 'Activity' }
        elseif ($head -match 'extends\s+Service|extends\s+IntentService|FirebaseMessagingService') { $hint = 'Service' }
        elseif ($head -match 'extends\s+BroadcastReceiver') { $hint = 'Receiver' }
        elseif ($head -match 'extends\s+AsyncTask') { $hint = 'AsyncTask (network/IO)' }
        elseif ($head -match 'class\s+\w*Adapter') { $hint = 'RecyclerView Adapter' }
        elseif ($head -match 'extends\s+Fragment') { $hint = 'Fragment' }
        elseif ($head -match 'interface\s+\w+') { $hint = 'Interface' }
        if ($head -match 'startLockTask|setLockTaskPackages') { $hint += ' + LOCK TASK' }
        if ($head -match 'UsageStatsManager|UsageStats') { $hint += ' + usage-stats monitor' }
        if ($head -match 'startActivityForResult.*SCAN|IntentIntegrator|CaptureActivity') { $hint += ' + QR scan' }
        if ($head -match 'OneSignal|FirebaseMessaging') { $hint += ' + push' }
        if ($head -match 'LocationManager|FusedLocation|getLastKnownLocation') { $hint += ' + geofence' }
        [void]$sb.AppendLine("| ``$($f.Name)`` | $lines | $($hint.Trim()) |")
    }
    [void]$sb.AppendLine()
}

# ---- libraries ----
[void]$sb.AppendLine("## Bundled libraries (grouped)")
[void]$sb.AppendLine()
[void]$sb.AppendLine("| Top-level package | Files |")
[void]$sb.AppendLine("|---|---|")
foreach ($g in ($lib | Group-Object { (Get-Pkg $_).Split('.')[0..1] -join '.' } | Sort-Object Name)) {
    [void]$sb.AppendLine("| ``$($g.Name)`` | $($g.Count) |")
}
[void]$sb.AppendLine()
[void]$sb.AppendLine("These are third-party; do not port them by hand. Swap for real dependencies in Gradle.")
[void]$sb.AppendLine()

# ---- resources ----
$res = Join-Path $Root "decompiled\resources"
if (Test-Path $res) {
    [void]$sb.AppendLine("## Resources of interest")
    [void]$sb.AppendLine()
    foreach ($p in 'res\values\strings.xml','res\values\public.xml','res\xml','AndroidManifest.xml') {
        $full = Join-Path $res $p
        if (Test-Path $full) { [void]$sb.AppendLine("- ``$p`` — present") }
    }
}

New-Item -ItemType Directory -Force -Path (Split-Path $out) | Out-Null
$sb.ToString() | Out-File -Encoding utf8 $out
"Wrote $out ($($files.Count) classes)"
