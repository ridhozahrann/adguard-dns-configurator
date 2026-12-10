#Requires -Version 7.0
<#
.SYNOPSIS
    Memverifikasi asumsi API AdGuard DNS yang dipakai aplikasi.

.DESCRIPTION
    Tanpa -Write: hanya GET (read-only).
    Dengan -Write: mengirim PUT dengan NILAI YANG SAMA seperti konfigurasi saat ini,
    sehingga aman (tidak mengubah pengaturan) tetapi bisa menguji:
      - partial PUT diterima
      - nested object replace penuh
      - filter_list tidak terhapus
      - status/body respons PUT

.EXAMPLE
    pwsh tools/verify-api.ps1 -ApiKey "xxx" -AccountId 12345
    pwsh tools/verify-api.ps1 -ApiKey "xxx" -AccountId 12345 -ServerId "srv-1" -Write
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)] [string] $ApiKey,
    [Parameter(Mandatory = $true)] [long] $AccountId,
    [string] $ServerId,
    [switch] $Write
)

$ErrorActionPreference = 'Stop'
$Base = 'https://api.adguard-dns.io/oapi/'
$Headers = @{
    Authorization     = "ApiKey $ApiKey"
    'X-Account-Id'    = "$AccountId"
    Accept            = 'application/json'
    'Accept-Language' = 'en'
}

function Invoke-AdgApi {
    param(
        [Parameter(Mandatory)] [string] $Method,
        [Parameter(Mandatory)] [string] $Path,
        $Body
    )

    $params = @{
        Method             = $Method
        Uri                = "$Base$($Path.TrimStart('/'))"
        Headers            = $Headers
        SkipHttpErrorCheck = $true
        TimeoutSec         = 30
    }

    if ($null -ne $Body) {
        $params.ContentType = 'application/json; charset=utf-8'
        $params.Body = if ($Body -is [string]) {
            $Body
        } else {
            $Body | ConvertTo-Json -Depth 40 -Compress
        }
    }

    $resp = Invoke-WebRequest @params
    [pscustomobject]@{
        Status  = [int] $resp.StatusCode
        Body    = [string] $resp.Content
        HasBody = -not [string]::IsNullOrWhiteSpace([string] $resp.Content)
    }
}

function Convert-ResponseJson {
    param($Response)
    if (-not $Response.HasBody) { return $null }
    try { return $Response.Body | ConvertFrom-Json } catch { return $null }
}

function Get-JsonHash {
    param($Value)
    if ($null -eq $Value) { return '<null>' }
    return ($Value | ConvertTo-Json -Depth 40 -Compress)
}

function Write-Check {
    param(
        [string] $Name,
        [bool] $Pass,
        [string] $Detail,
        [switch] $Warning
    )
    if ($Warning) {
        Write-Host "[WARN] $Name — $Detail" -ForegroundColor Yellow
        return
    }
    $color = if ($Pass) { 'Green' } else { 'Red' }
    $label = if ($Pass) { 'PASS' } else { 'FAIL' }
    Write-Host "[$label] $Name — $Detail" -ForegroundColor $color
}

Write-Host "Base: $Base" -ForegroundColor Cyan
Write-Host "Account: $AccountId | Write mode: $($Write.IsPresent)" -ForegroundColor Cyan
Write-Host ''

# ---- GET -------------------------------------------------------------------

Write-Host '== GET dasar ==' -ForegroundColor Cyan

$user = Invoke-AdgApi GET 'v1/user'
Write-Check 'GET v1/user' ($user.Status -eq 200) "HTTP $($user.Status)"

$accounts = Invoke-AdgApi GET 'v1/accounts'
$accountJson = Convert-ResponseJson $accounts
$isBareArray = $accounts.Body.TrimStart().StartsWith('[')
$accountCount = if ($accountJson -is [array]) { $accountJson.Count } else { 1 }
Write-Check 'GET v1/accounts (bare array)' `
    ($accounts.Status -eq 200 -and $isBareArray) `
    "HTTP $($accounts.Status), array=$isBareArray, jumlah=$accountCount"

$license = Invoke-AdgApi GET 'v1/account/license'
Write-Check 'GET v1/account/license' ($license.Status -eq 200) "HTTP $($license.Status)"

$limits = Invoke-AdgApi GET 'v1/account/limits'
Write-Check 'GET v1/account/limits' ($limits.Status -eq 200) "HTTP $($limits.Status)"

$serversV2 = Invoke-AdgApi GET 'v2/dns_servers?limit=100'
$serversJson = Convert-ResponseJson $serversV2
$serverCount = @($serversJson.items).Count
Write-Check 'GET v2/dns_servers?limit=100' `
    ($serversV2.Status -eq 200) `
    "HTTP $($serversV2.Status), items=$serverCount, next=$($serversJson.navigation.next.page_cursor)"

$serversV1 = Invoke-AdgApi GET 'v1/dns_servers?limit=100'
Write-Check 'GET v1/dns_servers (fallback hidup?)' `
    ($serversV1.Status -eq 200) `
    "HTTP $($serversV1.Status) — asumsi #9"

if (-not $ServerId) {
    if ($serversJson.items.Count -gt 0) {
        $ServerId = $serversJson.items[0].id
        Write-Host "[INFO] ServerId tidak diberikan; memakai server pertama: $ServerId" -ForegroundColor Yellow
    } else {
        Write-Host '[SKIP] Tidak ada server; tes settings dilewati.' -ForegroundColor Yellow
    }
}

if (-not $ServerId) {
    Write-Host ''
    Write-Host 'Selesai (hanya GET).' -ForegroundColor Cyan
    exit 0
}

# ---- GET settings ----------------------------------------------------------

Write-Host ''
Write-Host '== Server settings ==' -ForegroundColor Cyan

$settingsPath = "v1/dns_servers/$ServerId/settings"
$beforeResp = Invoke-AdgApi GET $settingsPath
$before = Convert-ResponseJson $beforeResp
Write-Check 'GET settings' ($beforeResp.Status -eq 200 -and $null -ne $before) `
    "HTTP $($beforeResp.Status)"

if ($null -eq $before) {
    Write-Host '[FAIL] Tidak bisa melanjutkan tanpa settings.' -ForegroundColor Red
    exit 1
}

if (-not $Write) {
    Write-Host ''
    Write-Host 'Lewati tes PUT. Jalankan ulang dengan -Write untuk menguji partial update.' -ForegroundColor Yellow
    exit 0
}

# ---- PUT partial: protection_enabled (nilai sama) ---------------------------

Write-Host ''
Write-Host '== PUT dengan nilai yang sama (aman) ==' -ForegroundColor Cyan

$partialBody = @{ protection_enabled = $before.protection_enabled } |
    ConvertTo-Json -Depth 10 -Compress
$putResp = Invoke-AdgApi PUT $settingsPath $partialBody

Write-Check 'PUT partial diterima (asumsi #1)' ($putResp.Status -eq 200) "HTTP $($putResp.Status)"
Write-Check 'Respons PUT 200 body kosong (asumsi #6)' (-not $putResp.HasBody) `
    "panjang body=$($putResp.Body.Length)" -Warning

Start-Sleep -Milliseconds 800
$afterPartialResp = Invoke-AdgApi GET $settingsPath
$afterPartial = Convert-ResponseJson $afterPartialResp
Write-Check 'Field lain tidak berubah setelah PUT partial' `
    ((Get-JsonHash $before) -eq (Get-JsonHash $afterPartial)) `
    'membandingkan seluruh objek settings'

# ---- PUT nested safebrowsing lengkap ---------------------------------------

if ($null -ne $before.safebrowsing_settings) {
    $safeBody = @{ safebrowsing_settings = $before.safebrowsing_settings } |
        ConvertTo-Json -Depth 40 -Compress
    $safePut = Invoke-AdgApi PUT $settingsPath $safeBody
    Start-Sleep -Milliseconds 800
    $afterSafe = Convert-ResponseJson (Invoke-AdgApi GET $settingsPath)

    $sameNested = (Get-JsonHash $before.safebrowsing_settings) -eq
        (Get-JsonHash $afterSafe.safebrowsing_settings)
    Write-Check 'Nested safebrowsing replace penuh (asumsi #2)' `
        ($safePut.Status -eq 200 -and $sameNested) `
        "HTTP $($safePut.Status), nested sama=$sameNested"
}

# ---- PUT filter_list lengkap ------------------------------------------------

if ($null -ne $before.filter_lists_settings -and
    $null -ne $before.filter_lists_settings.filter_list) {

    $filterBefore = @($before.filter_lists_settings.filter_list)
    $filterBody = @{ filter_lists_settings = $before.filter_lists_settings } |
        ConvertTo-Json -Depth 40 -Compress
    $filterPut = Invoke-AdgApi PUT $settingsPath $filterBody
    Start-Sleep -Milliseconds 800
    $afterFilter = Convert-ResponseJson (Invoke-AdgApi GET $settingsPath)
    $filterAfter = @($afterFilter.filter_lists_settings.filter_list)

    $idsBefore = ($filterBefore | ForEach-Object { $_.filter_id } | Sort-Object) -join ','
    $idsAfter = ($filterAfter | ForEach-Object { $_.filter_id } | Sort-Object) -join ','

    Write-Check 'filter_list tidak terhapus (asumsi #5)' `
        ($filterPut.Status -eq 200 -and $idsBefore -eq $idsAfter) `
        "sebelum=[$idsBefore] sesudah=[$idsAfter]"
}

# ---- Ringkasan -------------------------------------------------------------

Write-Host ''
Write-Host '== Masih perlu diverifikasi manual ==' -ForegroundColor Cyan
Write-Host '  #3 periods parental maksimal 5 per hari (butuh akun uji, mengubah jadwal)'
Write-Host '  #4 batas atas block_ttl_seconds (jangan probe dengan nilai ekstrem di produksi)'
Write-Host '  #7 rate limit per menit (spike 30 request)'
Write-Host '  #8 akun VIEWER bisa GET settings (butuh akun shared)'
Write-Host ''
Write-Host 'Selesai.' -ForegroundColor Cyan
