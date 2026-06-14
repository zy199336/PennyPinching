param(
    [string]$SupabaseUrl = $env:SUPABASE_URL,
    [string]$AnonKey = $env:SUPABASE_ANON_KEY,
    [string]$Email = $env:SUPABASE_TEST_EMAIL,
    [string]$Password = $env:SUPABASE_TEST_PASSWORD
)

$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($SupabaseUrl)) {
    throw "Missing SupabaseUrl. Pass -SupabaseUrl or set SUPABASE_URL."
}

if ([string]::IsNullOrWhiteSpace($AnonKey)) {
    throw "Missing AnonKey. Pass -AnonKey or set SUPABASE_ANON_KEY."
}

if ([string]::IsNullOrWhiteSpace($Email)) {
    $Email = "pennypinching-test-$([guid]::NewGuid().ToString('N').Substring(0, 10))@example.com"
}

if ([string]::IsNullOrWhiteSpace($Password)) {
    $Password = "PennyPinchingTest123!"
}

$SupabaseUrl = $SupabaseUrl.TrimEnd("/")
$baseHeaders = @{
    "apikey" = $AnonKey
    "Content-Type" = "application/json"
}

function Invoke-SupabaseJson {
    param(
        [string]$Method,
        [string]$Path,
        [object]$Body = $null,
        [hashtable]$Headers = @{}
    )

    $mergedHeaders = @{}
    foreach ($key in $baseHeaders.Keys) { $mergedHeaders[$key] = $baseHeaders[$key] }
    foreach ($key in $Headers.Keys) { $mergedHeaders[$key] = $Headers[$key] }

    $params = @{
        Method = $Method
        Uri = "$SupabaseUrl$Path"
        Headers = $mergedHeaders
    }

    if ($null -ne $Body) {
        $params.Body = ($Body | ConvertTo-Json -Depth 10)
    }

    try {
        Invoke-RestMethod @params
    } catch {
        if ($_.ErrorDetails.Message) {
            throw $_.ErrorDetails.Message
        }
        throw
    }
}

Write-Host "1. Sign up or sign in test user: $Email"

$auth = $null
try {
    $auth = Invoke-SupabaseJson -Method "POST" -Path "/auth/v1/signup" -Body @{
        email = $Email
        password = $Password
    }
} catch {
    Write-Host "Signup failed or did not create a fresh session:"
    if ($_.ErrorDetails.Message) {
        Write-Host $_.ErrorDetails.Message
    } else {
        Write-Host $_.Exception.Message
    }
    Write-Host "Trying password login..."
}

if ($null -eq $auth -or [string]::IsNullOrWhiteSpace($auth.access_token)) {
    $auth = Invoke-SupabaseJson -Method "POST" -Path "/auth/v1/token?grant_type=password" -Body @{
        email = $Email
        password = $Password
    }
}

if ([string]::IsNullOrWhiteSpace($auth.access_token)) {
    throw "Could not get access token. If email confirmation is enabled, confirm the test user first or use an existing confirmed SUPABASE_TEST_EMAIL."
}

$accessToken = $auth.access_token
$userId = $auth.user.id
$authHeaders = @{
    "Authorization" = "Bearer $accessToken"
    "Prefer" = "return=representation"
}
$upsertHeaders = @{
    "Authorization" = "Bearer $accessToken"
    "Prefer" = "resolution=merge-duplicates,return=representation"
}

Write-Host "2. Upsert profile"
$profile = Invoke-SupabaseJson -Method "POST" -Path "/rest/v1/profiles?on_conflict=id" -Headers $upsertHeaders -Body @(
    @{
        id = $userId
        display_name = "Codex Test"
        monthly_income = 10000
        saving_persona = "iron_rooster"
    }
)

Write-Host "3. Insert expense and saving transactions"
$expense = Invoke-SupabaseJson -Method "POST" -Path "/rest/v1/transactions" -Headers $authHeaders -Body @{
    user_id = $userId
    type = "expense"
    amount = 88.50
    category = "餐饮"
    note = "Codex app-flow test expense"
    count_in_budget = $true
}

$saving = Invoke-SupabaseJson -Method "POST" -Path "/rest/v1/transactions" -Headers $authHeaders -Body @{
    user_id = $userId
    type = "saving"
    amount = 1200
    category = "固定存钱"
    note = "Codex app-flow test saving"
    count_in_budget = $true
}

Write-Host "4. Create competition group"
$inviteCode = "PX$([guid]::NewGuid().ToString('N').Substring(0, 6).ToUpperInvariant())"
$group = Invoke-SupabaseJson -Method "POST" -Path "/rest/v1/saving_groups" -Headers $authHeaders -Body @{
    name = "Codex Test Group"
    mode = "competition"
    owner_id = $userId
    invite_code = $inviteCode
}

$groupId = @($group)[0].id

Write-Host "5. Read group membership"
$members = Invoke-SupabaseJson -Method "GET" -Path "/rest/v1/group_members?group_id=eq.$groupId&user_id=eq.$userId" -Headers $authHeaders
if ($members.Count -lt 1) {
    throw "Owner membership was not created by trigger."
}

Write-Host "6. Read competition progress view"
$progress = Invoke-SupabaseJson -Method "GET" -Path "/rest/v1/group_member_monthly_progress?group_id=eq.$groupId&user_id=eq.$userId" -Headers $authHeaders
if ($progress.Count -lt 1) {
    throw "Competition progress view returned no rows."
}

Write-Host "7. Cleanup test transaction and group"
$transactionIds = @(@($expense)[0].id, @($saving)[0].id) -join ","
Invoke-SupabaseJson -Method "DELETE" -Path "/rest/v1/transactions?id=in.($transactionIds)" -Headers $authHeaders | Out-Null
Invoke-SupabaseJson -Method "DELETE" -Path "/rest/v1/saving_groups?id=eq.$groupId" -Headers $authHeaders | Out-Null

Write-Host ""
Write-Host "Supabase app-flow check passed."
Write-Host "User: $Email"
Write-Host "Profile persona: $(@($profile)[0].saving_persona)"
Write-Host "Group invite code tested: $inviteCode"
Write-Host "Progress row count: $($progress.Count)"
