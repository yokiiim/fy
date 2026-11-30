# 后台鉴权冒烟检查
#
# 用途：新增/修改后台模块后，一条命令验证三个不变量：
#   1. 未登录 -> 401
#   2. 越权角色 -> 403
#   3. 授权角色 -> 200
#
# 背景：角色映射在 AdminInterceptor，路径注册在 WebMvcConfig，
# 两处必须同时改；只改一处会出现「拦截器没执行」的越权。
#
# 用法：
#   powershell -ExecutionPolicy Bypass -File scripts\auth-smoke.ps1
#   powershell -ExecutionPolicy Bypass -File scripts\auth-smoke.ps1 -BaseUrl http://localhost:8080
#
# 退出码：0 全部通过；1 存在失败项（可用于 CI / 提交前检查）

param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$Password = "123456"
)

$ErrorActionPreference = "Stop"

# 测试账号（密码统一 123456，来自初始化数据）
$accounts = @{
    student = "13911119999"   # role=2 学员
    ops     = "13900000003"   # role=1 运营
    agent   = "13900008888"   # role=5 客服
    admin   = "13900000000"   # role=0 超管
}

$tokens = @{}
$results = New-Object System.Collections.Generic.List[object]

function Get-Token([string]$phone) {
    $resp = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/user/login?phone=$phone&password=$Password"
    if ($resp.code -ne 200 -or -not $resp.data.token) {
        throw "登录失败：$phone，请确认账号存在且密码为 $Password"
    }
    return $resp.data.token
}

# 只关心状态码：200 正常返回，401/403 由全局异常/拦截器写入
function Get-Status([string]$url, [string]$token) {
    $headers = @{}
    if ($token) { $headers.Authorization = "Bearer $token" }
    try {
        Invoke-WebRequest -Uri $url -Method Get -Headers $headers -UseBasicParsing | Out-Null
        return 200
    } catch {
        $response = $_.Exception.Response
        if ($response) { return [int]$response.StatusCode }
        return -1
    }
}

function Check([string]$name, [string]$url, [string]$token, [int]$expected) {
    $actual = Get-Status $url $token
    $passed = $actual -eq $expected
    $results.Add([pscustomobject]@{
        Case     = $name
        Expected = $expected
        Actual   = $actual
        Result   = if ($passed) { "PASS" } else { "FAIL" }
    })
    $color = if ($passed) { "Green" } else { "Red" }
    Write-Host ("[{0}] {1}  expected={2} actual={3}" -f $(if ($passed) { "PASS" } else { "FAIL" }), $name, $expected, $actual) -ForegroundColor $color
}

Write-Host "鉴权冒烟检查：$BaseUrl" -ForegroundColor Cyan

foreach ($key in $accounts.Keys) {
    $tokens[$key] = Get-Token $accounts[$key]
}

# 客服模块：/api/service/**
Check "未登录访问客服队列"        "$BaseUrl/api/service/tickets" $null           401
Check "学员访问客服队列"          "$BaseUrl/api/service/tickets" $tokens.student 403
Check "运营访问客服队列"          "$BaseUrl/api/service/tickets" $tokens.ops     403
Check "客服访问客服队列"          "$BaseUrl/api/service/tickets" $tokens.agent   200
Check "超管访问客服队列"          "$BaseUrl/api/service/tickets" $tokens.admin   200

# 运营模块：/api/ops/**
Check "未登录访问用户管理"        "$BaseUrl/api/ops/users" $null           401
Check "学员访问用户管理"          "$BaseUrl/api/ops/users" $tokens.student 403
Check "客服访问用户管理"          "$BaseUrl/api/ops/users" $tokens.agent   403
Check "运营访问用户管理"          "$BaseUrl/api/ops/users" $tokens.ops     200

# 超管模块：/api/admin/**
Check "未登录访问超管用户管理"    "$BaseUrl/api/admin/users" $null           401
Check "运营访问超管用户管理"      "$BaseUrl/api/admin/users" $tokens.ops     403
Check "超管访问超管用户管理"      "$BaseUrl/api/admin/users" $tokens.admin   200

# 用户侧工单：只校验登录，任何角色都可访问
Check "学员访问我的工单"          "$BaseUrl/api/tickets/my" $tokens.student 200
Check "未登录访问我的工单"        "$BaseUrl/api/tickets/my" $null           401

$failed = @($results | Where-Object { $_.Result -eq "FAIL" })
Write-Host ""
Write-Host ("共 {0} 项，通过 {1} 项，失败 {2} 项" -f $results.Count, ($results.Count - $failed.Count), $failed.Count) `
    -ForegroundColor $(if ($failed.Count -eq 0) { "Green" } else { "Red" })

if ($failed.Count -gt 0) {
    $failed | Format-Table -AutoSize
    exit 1
}
exit 0
