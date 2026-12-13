# ============================================================
# Performance baseline script: core page/API response time
# Usage: powershell -ExecutionPolicy Bypass -File scripts\perf-test.ps1
# Metric: N serial requests per endpoint, report avg/min/p95/max
# NOTE: keep this file ASCII-only (PS5 reads it as GBK on CN Windows)
# ============================================================
param(
    [int]$Rounds = 50,
    [string]$Base = "http://localhost:8080"
)

$targets = @(
    @{ Name = "home";            Url = "$Base/" },
    @{ Name = "goods-list";      Url = "$Base/goods/list" },
    @{ Name = "search-keyword";  Url = "$Base/goods/list?keyword=java" },
    @{ Name = "filter-category"; Url = "$Base/goods/list?categoryId=2" },
    @{ Name = "goods-detail";    Url = "$Base/goods/1" },
    @{ Name = "login-page";      Url = "$Base/login" }
)

$results = @()
foreach ($t in $targets) {
    $times = @()
    $ok = 0
    for ($i = 0; $i -lt $Rounds; $i++) {
        $sw = [System.Diagnostics.Stopwatch]::StartNew()
        try {
            $resp = Invoke-WebRequest -Uri $t.Url -UseBasicParsing -TimeoutSec 15
            $sw.Stop()
            if ($resp.StatusCode -eq 200) {
                $ok++
                $times += $sw.Elapsed.TotalMilliseconds
            }
        } catch {
            $sw.Stop()
        }
    }
    if ($times.Count -gt 0) {
        $sorted = $times | Sort-Object
        $p95Index = [Math]::Max(0, [Math]::Ceiling($sorted.Count * 0.95) - 1)
        $results += [PSCustomObject]@{
            Endpoint = $t.Name
            Success  = ("{0}/{1}" -f $ok, $Rounds)
            AvgMs    = [Math]::Round(($times | Measure-Object -Average).Average, 1)
            MinMs    = [Math]::Round(($sorted | Select-Object -First 1), 1)
            P95Ms    = [Math]::Round($sorted[$p95Index], 1)
            MaxMs    = [Math]::Round(($sorted | Select-Object -Last 1), 1)
        }
    } else {
        $results += [PSCustomObject]@{
            Endpoint = $t.Name; Success = "0/$Rounds"; AvgMs = "-"; MinMs = "-"; P95Ms = "-"; MaxMs = "-"
        }
    }
}

Write-Output "=============== Core endpoint baseline ($Rounds rounds each) ==============="
$results | Format-Table -AutoSize
