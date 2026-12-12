<#
.SYNOPSIS
    Automated measurement of the retrieval benchmark under a range of operating conditions.

.DESCRIPTION
    For every strategy and repetition, calls POST /api/admin/benchmark on a running application, stores the raw JSON,
    and writes a Markdown summary: mean and spread over the repetitions for k = 1, 3 and 5 (prompt sizes), plus a
    per-question-type breakdown. Repetitions show the natural fluctuation of the measurement (LLM steps are not fully
    deterministic), so an improvement can be judged against the noise.

    A run is VALID only if no LLM step failed (degradedShare = 0). Provider rate limits (HTTP 429) make the system fall
    back to simpler behaviour, which would quietly distort the numbers; the script therefore stops with an error when it
    sees a degraded case. Increase -PauseMs and run again.

    Existing <strategy>-r<N>.json files in the label folder are reused (resume after an abort, or add repetitions by
    raising -Repeats); pass -Force to measure everything again.

.EXAMPLE
    .\scripts\run-benchmark.ps1 -Label baseline -Strategies plain,rewrite -PauseMs 4000
    .\scripts\run-benchmark.ps1 -Label rerank -Strategies rerank -PauseMs 8000 -Repeats 2
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory)] [string] $Label,
    [string[]] $Strategies = @('plain', 'rewrite'),
    [int] $Repeats = 3,
    [int] $MaxK = 5,
    [int] $PauseMs = 0,
    [string] $BaseUrl = 'http://127.0.0.1:8080',
    [string] $OutRoot = (Join-Path $PSScriptRoot '..\reports\results'),
    [int] $TimeoutSec = 3600,
    [switch] $Force
)

$ErrorActionPreference = 'Stop'
$plusMinus = [string][char]0x00B1   # kept out of the source text so the file stays plain ASCII
$outDir = Join-Path $OutRoot $Label
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

function Get-Mean([double[]] $values) { ($values | Measure-Object -Average).Average }

function Get-StdDev([double[]] $values) {
    if ($values.Count -lt 2) { return 0 }
    $mean = Get-Mean $values
    [math]::Sqrt((($values | ForEach-Object { ($_ - $mean) * ($_ - $mean) }) | Measure-Object -Sum).Sum / $values.Count)
}

function Format-Stat([double[]] $values, [string] $format = '0.000') {
    '{0} {1} {2}' -f (Get-Mean $values).ToString($format), $plusMinus, (Get-StdDev $values).ToString($format)
}

# Raw results are saved with curl so that the UTF-8 (Russian questions) is kept byte for byte.
$runs = @()
foreach ($strategy in $Strategies) {
    for ($repeat = 1; $repeat -le $Repeats; $repeat++) {
        $file = Join-Path $outDir ('{0}-r{1}.json' -f $strategy, $repeat)
        if ((Test-Path $file) -and -not $Force) {
            # Resume: a repetition that already exists (and passes the validity check below) is not paid for again.
            Write-Host ("[{0}] strategy={1} repeat={2}/{3}: reusing {4}" -f (Get-Date -Format HH:mm:ss), $strategy, $repeat, $Repeats, $file)
        }
        else {
            Write-Host ("[{0}] strategy={1} repeat={2}/{3}" -f (Get-Date -Format HH:mm:ss), $strategy, $repeat, $Repeats)
            $url = "$BaseUrl/api/admin/benchmark?strategy=$strategy&maxK=$MaxK&pauseMs=$PauseMs"
            $status = & curl.exe -s -o $file -w '%{http_code}' --max-time $TimeoutSec -X POST $url
            if ($status -ne '200') { throw "Benchmark failed (HTTP $status): $(Get-Content -Raw -Encoding UTF8 $file)" }
        }
        $report = Get-Content -Raw -Encoding UTF8 $file | ConvertFrom-Json
        $degraded = @($report.cases | Where-Object { $_.degraded }).Count
        if ($degraded -gt 0) {
            throw "Invalid run: $degraded case(s) fell back after an LLM failure (rate limit?). See $file. Use a larger -PauseMs."
        }
        $runs += [pscustomobject]@{ Strategy = $strategy; Repeat = $repeat; Report = $report }
    }
}

$ks = @($runs[0].Report.byK.PSObject.Properties.Name | ForEach-Object { [int]$_ } | Sort-Object)
$md = New-Object System.Collections.Generic.List[string]
$md.Add("# Benchmark results: $Label")
$md.Add('')
$md.Add(('Generated {0}. {1} repetition(s) per strategy; values are mean {2} standard deviation over repetitions. No degraded cases (no LLM fallbacks) in any run.' -f (Get-Date -Format 'yyyy-MM-dd HH:mm'), $Repeats, $plusMinus))
$md.Add('')
$md.Add('## Overall')
$md.Add('')
$md.Add('| Strategy | k | Recall@k | Hit rate@k | Full recall@k | MRR | Precision@k | Chunks in prompt | Latency, ms | LLM calls |')
$md.Add('|---|---|---|---|---|---|---|---|---|---|')
foreach ($strategy in $Strategies) {
    foreach ($k in $ks) {
        $o = $runs | Where-Object { $_.Strategy -eq $strategy } | ForEach-Object { $_.Report.byK."$k".overall }
        $md.Add(('| {0} | {1} | {2} | {3} | {4} | {5} | {6} | {7} | {8} | {9} |' -f $strategy, $k,
            (Format-Stat @($o.recall)), (Format-Stat @($o.hitRate)), (Format-Stat @($o.fullRecall)), (Format-Stat @($o.mrr)),
            (Format-Stat @($o.precision)), (Format-Stat @($o.avgContextChunks) '0.00'),
            (Format-Stat @($o.avgLatencyMs) '0'), (Format-Stat @($o.avgLlmCalls) '0.0')))
    }
}

$types = $runs[0].Report.byK."$($ks[-1])".byType.PSObject.Properties.Name
foreach ($metric in @(@('recall', 'Recall'), @('precision', 'Precision'))) {
    foreach ($k in $ks) {
        $md.Add('')
        $md.Add("## $($metric[1])@$k by question type")
        $md.Add('')
        $md.Add('| Type | ' + ($Strategies -join ' | ') + ' |')
        $md.Add('|---|' + (($Strategies | ForEach-Object { '---' }) -join '|') + '|')
        foreach ($type in $types) {
            $cells = foreach ($strategy in $Strategies) {
                $values = $runs | Where-Object { $_.Strategy -eq $strategy } | ForEach-Object { $_.Report.byK."$k".byType.$type.($metric[0]) }
                Format-Stat @($values)
            }
            $md.Add("| $type | " + ($cells -join ' | ') + ' |')
        }
    }
}

$summary = Join-Path $outDir 'summary.md'
[IO.File]::WriteAllLines($summary, $md, (New-Object System.Text.UTF8Encoding($false)))
Write-Host "Summary written to $summary"
