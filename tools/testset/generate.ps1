# Generates the fake labelled test set (PRD section 8) with headless Chrome.
#   .\tools\testset\generate.ps1 -PerType 15
# Output: tools/testset/out/<type>_<seed>.png + .json  (about 20% marked "holdout": true)
# Push to the phone:  adb push tools/testset/out/. /sdcard/Android/data/com.sharesafe.app/files/benchmark/
param(
    [int]$PerType = 15,
    [string]$Chrome = "C:\Program Files\Google\Chrome\Application\chrome.exe"
)
$ErrorActionPreference = "Continue"  # Chrome logs to stderr
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$out = Join-Path $here "out"
New-Item -ItemType Directory -Force $out | Out-Null
$page = (Resolve-Path (Join-Path $here "screens.html")).Path -replace '\\', '/'
$profile = Join-Path $env:TEMP "sharesafe-chrome-profile"
$common = @("--headless=new", "--disable-gpu", "--hide-scrollbars", "--user-data-dir=$profile",
            "--window-size=412,915", "--force-device-scale-factor=2.625", "--virtual-time-budget=2000")
$types = "bank", "card", "otp", "delivery", "idcard", "eubank", "chat"

foreach ($t in $types) {
    for ($s = 1; $s -le $PerType; $s++) {
        $dark = $s % 3 -eq 0
        $url = "file:///$page" + "?type=$t&seed=$s&dark=" + ([int]$dark)
        $name = "${t}_$s"
        $png = Join-Path $out "$name.png"
        & $Chrome @common "--screenshot=$png" $url 2>$null | Out-Null
        $dom = & $Chrome @common "--dump-dom" $url 2>$null | Out-String
        if ($dom -notmatch '<pre id="labels">(.*?)</pre>') { Write-Warning "no labels for $name"; continue }
        $labels = [System.Net.WebUtility]::HtmlDecode($Matches[1]) | ConvertFrom-Json
        $holdout = ($s % 5 -eq 0)   # every 5th image: don't look at these while tuning
        $obj = [ordered]@{ image = "$name.png"; holdout = $holdout; items = $labels.items }
        $obj | ConvertTo-Json -Depth 5 -Compress | Set-Content -Encoding utf8 (Join-Path $out "$name.json")
        Write-Host "$name  ($($labels.items.Count) labels)"
    }
}
Write-Host "Done: $out"
