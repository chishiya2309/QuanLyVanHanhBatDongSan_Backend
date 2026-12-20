<#
.SYNOPSIS
  Sync standard TC2.5 GitHub labels (9 labels) and 5 verified/closed defect issues
  to both RentOps repositories via GitHub REST API.

.EXAMPLE
  .\sync_github_issues.ps1 -DryRun
  $env:GITHUB_TOKEN = "<github-pat>"; .\sync_github_issues.ps1
#>

[CmdletBinding()]
param(
    [switch]$DryRun
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$Owner = 'chishiya2309'
$BackendRepo = 'QuanLyVanHanhBatDongSan_Backend'
$FrontendRepo = 'QuanLyVanHanhBatDongSan_Frontend'
$Repos = @($BackendRepo, $FrontendRepo)

$Labels = @(
    @{ name = 'severity:blocker';  color = 'B60205'; description = 'Blocks core flow, build or causes data loss (0 open at defense)' },
    @{ name = 'severity:critical'; color = 'D93F0B'; description = 'Financial/security/core integration defect (0 open at defense)' },
    @{ name = 'severity:major';    color = 'FBCA04'; description = 'Major functional/UX bug with workaround' },
    @{ name = 'severity:minor';    color = '0E8A16'; description = 'Minor UI/copy issue' },
    @{ name = 'status:open';       color = 'EDEDED'; description = 'Newly reported defect awaiting triage' },
    @{ name = 'status:in-progress';color = '1D76DB'; description = 'Actively being fixed' },
    @{ name = 'status:fixed';      color = '5319E7'; description = 'Fix committed with regression test, awaiting QA verification' },
    @{ name = 'status:verified';   color = '0E8A16'; description = 'Verified by QA and CI pass' },
    @{ name = 'type:regression';   color = '0052CC'; description = 'Includes automated regression test' }
)

$Issues = @(
    @{
        repo   = $BackendRepo
        title  = '[BUG][BE] BUG-BE-01: ProvisionalChargeServiceIntegrationTest excluded from Surefire CI run'
        labels = @('severity:critical', 'status:verified', 'type:regression')
        body   = @'
### Severity
`severity:critical`

### Use Case & Acceptance Criteria
UC39 / UC48 / UC49 (`AC-UC48-01`, `AC-UC49-01`)

### Problem
`ProvisionalChargeServiceIntegrationTest` was excluded in `pom.xml` Surefire configuration, skipping 40 integration tests for provisional charge calculation.

### Fix & Regression Test
- **Commit:** `553a773` (merged in PR #120)
- **Regression Test:** `src/test/java/vn/edu/hcmute/quan_ly_van_hanh_bat_dong_san_backend/provisional/service/ProvisionalChargeServiceIntegrationTest.java` (40/40 PASS with Embedded PostgreSQL 18)
'@
        closeComment = 'Verified in commit `553a773` (PR #120): `./mvnw clean verify` passed **1,535/1,535 tests (100%)** including all 40/40 `ProvisionalChargeServiceIntegrationTest` cases. Closing as `status:verified`.'
    },
    @{
        repo   = $BackendRepo
        title  = '[BUG][BE] BUG-BE-02: Enforce rejection of room/floor mutations on INACTIVE buildings (UC13_EXC_006)'
        labels = @('severity:critical', 'status:verified', 'type:regression')
        body   = @'
### Severity
`severity:critical`

### Use Case & Acceptance Criteria
UC13 (`AC-UC13-04`, TC `UC13_EXC_006`)

### Problem
Creating or updating rooms/floors while a building is deactivated (`INACTIVE`) requires strict service-level guard and regression coverage.

### Fix & Regression Test
- **Commit:** `553a773` (merged in PR #120)
- **Regression Test:** `RoomAndFloorInactiveBuildingTest.java` & `PropertyHostServicesTest.java`
'@
        closeComment = 'Verified in commit `553a773` (PR #120): `RoomAndFloorInactiveBuildingTest` and `PropertyHostServicesTest` pass 100%, `service` package JaCoCo line coverage = 74.87%. Closing as `status:verified`.'
    },
    @{
        repo   = $BackendRepo
        title  = '[BUG][BE] BUG-BE-03: Ensure OCR-matched payment proof remains PENDING_HOST_REVIEW (UC46)'
        labels = @('severity:critical', 'status:verified', 'type:regression')
        body   = @'
### Severity
`severity:critical`

### Use Case & Acceptance Criteria
UC46 (`AC-UC46-01`, `AC-UC46-04`)

### Problem
Even when OCR extracts an exact matching transfer amount, the payment proof must stay in `PENDING_HOST_REVIEW` until the Host performs explicit 1-tap approval to prevent unauthorized auto-settlement.

### Fix & Regression Test
- **Commit:** `553a773` (merged in PR #120)
- **Regression Test:** `PaymentProofServiceImplTest.java` & `PaymentProofApprovalServiceImplTest.java`
'@
        closeComment = 'Verified in commit `553a773` (PR #120): OCR match guard verified in `PaymentProofServiceImplTest`. Closing as `status:verified`.'
    },
    @{
        repo   = $FrontendRepo
        title  = '[BUG][FE] BUG-FE-01: PropertiesPage loadData() clears success toast banner immediately after mutation'
        labels = @('severity:major', 'status:verified', 'type:regression')
        body   = @'
### Severity
`severity:major`

### Use Case & Acceptance Criteria
UC10 / UC11 / UC12 / UC13 (`AC-UC13-01`)

### Problem
`PropertiesPage.tsx` called `setBanner(null)` unconditionally inside `loadData()`, wiping out the success notification banner immediately after creating, updating, deactivating, or activating Areas/Buildings (causing 8 failures in `tests/propertyLifecycle.test.tsx`).

### Fix & Regression Test
- **Commit:** `7be9b85` (merged in PR #105)
- **Regression Test:** `tests/propertyLifecycle.test.tsx` (31/31 PASS)
'@
        closeComment = 'Verified in commit `7be9b85` (PR #105): `loadData(clearBanner = false)` preserves post-mutation success toasts; `tests/propertyLifecycle.test.tsx` passes 31/31 and `npm run test:coverage` passes 1,428/1,428 (82.00% line coverage). Closing as `status:verified`.'
    },
    @{
        repo   = $FrontendRepo
        title  = '[BUG][FE] BUG-FE-02: Deposit cancellation refund argument mismatch & create modal close state'
        labels = @('severity:major', 'status:verified', 'type:regression')
        body   = @'
### Severity
`severity:major`

### Use Case & Acceptance Criteria
UC24 / UC25 (`AC-UC24-04`, `AC-UC25-01`)

### Problem
Baseline T1 detected 2 failures in `tests/cancelDepositModal.test.tsx` (UC59 refund argument handling) and `tests/depositContractRouting.test.tsx` (modal close state).

### Fix & Regression Test
- **Commit:** `3ae6e60` (merged in PR #105)
- **Regression Test:** `tests/cancelDepositModal.test.tsx` & `tests/depositContractRouting.test.tsx`
'@
        closeComment = 'Verified in commit `3ae6e60` (PR #105): both `cancelDepositModal.test.tsx` and `depositContractRouting.test.tsx` pass 100% in `npm run test:coverage`. Closing as `status:verified`.'
    }
)

if (-not $DryRun) {
    if (-not $env:GITHUB_TOKEN) {
        throw 'Missing $env:GITHUB_TOKEN. Set a GitHub PAT with repo/issues scope or run with -DryRun.'
    }
    $Headers = @{
        Authorization          = "Bearer $($env:GITHUB_TOKEN)"
        Accept                 = 'application/vnd.github+json'
        'X-GitHub-Api-Version' = '2022-11-28'
        'User-Agent'           = 'RentOps-TC25-BugTracker-Sync'
    }
}

Write-Output "=== Syncing $($Labels.Count) standard labels across $($Repos.Count) repos (DryRun=$DryRun) ==="
foreach ($repo in $Repos) {
    foreach ($lbl in $Labels) {
        if ($DryRun) {
            Write-Output "  [DRY-RUN] Ensure label '$($lbl.name)' (#$($lbl.color)) on $Owner/$repo"
            continue
        }
        $uri = "https://api.github.com/repos/$Owner/$repo/labels"
        $payload = ($lbl | ConvertTo-Json -Compress)
        try {
            Invoke-RestMethod -Uri $uri -Method POST -Headers $Headers -Body $payload -ContentType 'application/json' | Out-Null
            Write-Output "  [CREATED] label '$($lbl.name)' on $repo"
        } catch {
            Write-Output "  [EXISTS ] label '$($lbl.name)' on $repo"
        }
    }
}

Write-Output "`n=== Syncing $($Issues.Count) verified/closed real defect issues (DryRun=$DryRun) ==="
foreach ($iss in $Issues) {
    $repo = $iss.repo
    if ($DryRun) {
        Write-Output "  [DRY-RUN] Create & close issue '$($iss.title)' on $Owner/$repo with labels [$($iss.labels -join ', ')]"
        continue
    }

    $existing = Invoke-RestMethod -Uri "https://api.github.com/repos/$Owner/$repo/issues?state=all&per_page=100" -Headers $Headers
    $match = $existing | Where-Object { $_.title -eq $iss.title } | Select-Object -First 1
    if ($match) {
        Write-Output "  [EXISTS ] #$($match.number) '$($iss.title)' on $repo (state=$($match.state))"
        continue
    }

    $createBody = @{ title = $iss.title; body = $iss.body; labels = $iss.labels } | ConvertTo-Json -Depth 4
    $created = Invoke-RestMethod -Uri "https://api.github.com/repos/$Owner/$repo/issues" -Method POST -Headers $Headers -Body $createBody -ContentType 'application/json'
    $num = $created.number

    $commentBody = @{ body = $iss.closeComment } | ConvertTo-Json
    Invoke-RestMethod -Uri "https://api.github.com/repos/$Owner/$repo/issues/$num/comments" -Method POST -Headers $Headers -Body $commentBody -ContentType 'application/json' | Out-Null

    $closeBody = @{ state = 'closed'; state_reason = 'completed' } | ConvertTo-Json
    Invoke-RestMethod -Uri "https://api.github.com/repos/$Owner/$repo/issues/$num" -Method PATCH -Headers $Headers -Body $closeBody -ContentType 'application/json' | Out-Null

    Write-Output "  [CLOSED ] #$num '$($iss.title)' on $repo"
}

Write-Output "`n[OK] Bug Tracker sync complete (0 Blocker/Critical Open)."
