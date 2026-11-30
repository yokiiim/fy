# 规则库命中回归
#
# 用途：修改关键词、优先级或生效范围后，验证「问题 -> 期望规则」没有漂移。
# 原理：调用 /api/ops/policies/preview（dry-run，不写命中统计），与期望编号比对。
# 背景：规则之间关键词会重叠，改一条可能误伤另一条；这套清单就是安全网。
#
# 用法：
#   powershell -ExecutionPolicy Bypass -File scripts\policy-regression.ps1
#   powershell -ExecutionPolicy Bypass -File scripts\policy-regression.ps1 -BaseUrl http://localhost:8080
#
# 退出码：0 全部通过；1 存在失败项（可用于提交前检查或 CI）

param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$Phone = "13900000000",
    [string]$Password = "123456"
)

$ErrorActionPreference = "Stop"

# 预览接口在 /api/ops/** 下，用超管账号即可（超管拥有全部后台权限）
$login = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/admin/login?phone=$Phone&password=$Password"
if ($login.code -ne 200 -or -not $login.data.token) {
    throw "登录失败：$Phone，请确认账号为超管且密码为 $Password"
}
$token = $login.data.token

# expect 为空字符串表示「不应命中任何规则」
$cases = @(
    @{ q = "课程能退款吗"; expect = "REFUND_01"; scene = "CHAT" },
    @{ q = "退款多久到账"; expect = "REFUND_02"; scene = "CHAT" },
    @{ q = "重复扣款怎么办"; expect = "PAY_01"; scene = "CHAT" },
    @{ q = "怎么开发票"; expect = "INVOICE_01"; scene = "CHAT" },
    @{ q = "发票开错了怎么办"; expect = "INVOICE_02"; scene = "CHAT" },
    @{ q = "考试没过怎么办"; expect = "EXAM_01"; scene = "CHAT" },
    @{ q = "成绩不对怎么办"; expect = "EXAM_02"; scene = "CHAT" },
    @{ q = "被判作弊了"; expect = "EXAM_03"; scene = "CHAT" },
    @{ q = "证书怎么拿"; expect = "CERT_01"; scene = "CHAT" },
    @{ q = "证书查不到"; expect = "CERT_02"; scene = "CHAT" },
    @{ q = "密码忘了"; expect = "ACCOUNT_01"; scene = "CHAT" },
    @{ q = "怎么换手机号"; expect = "ACCOUNT_02"; scene = "CHAT" },
    @{ q = "我要注销账号"; expect = "ACCOUNT_03"; scene = "CHAT" },
    @{ q = "实名认证失败"; expect = "ACCOUNT_04"; scene = "CHAT" },
    @{ q = "账号被封了"; expect = "ACCOUNT_05"; scene = "CHAT" },
    @{ q = "你们能保过吗"; expect = "PROMISE_01"; scene = "CHAT" },
    @{ q = "考不过退费吗"; expect = "PROMISE_02"; scene = "CHAT" },
    @{ q = "你们包找工作吗"; expect = "PROMISE_03"; scene = "CHAT" },
    @{ q = "证书什么时候发"; expect = "PROMISE_04"; scene = "CHAT" },
    @{ q = "课程过期了"; expect = "PROMISE_05"; scene = "CHAT" },
    @{ q = "课程降价了能补差价吗"; expect = "PRICE_01"; scene = "CHAT" },
    @{ q = "活动规则是什么"; expect = "PRICE_02"; scene = "CHAT" },
    @{ q = "优惠券过期了"; expect = "COUPON_01"; scene = "CHAT" },
    @{ q = "取消订单"; expect = "ORDER_01"; scene = "CHAT" },
    @{ q = "线下课能改地址吗"; expect = "ORDER_02"; scene = "TICKET" },
    @{ q = "我要投诉"; expect = "LEGAL_01"; scene = "CHAT" },
    @{ q = "合同条款怎么理解"; expect = "LEGAL_02"; scene = "CHAT" },
    @{ q = "可以咨询律师吗"; expect = "LEGAL_03"; scene = "CHAT" },
    @{ q = "给我个投资建议"; expect = "SCOPE_01"; scene = "CHAT" },
    @{ q = "给我个投资建议"; expect = ""; scene = "TICKET" },
    @{ q = "学习记录没了"; expect = "SYSTEM_01"; scene = "CHAT" },
    @{ q = "页面打不开"; expect = "SYSTEM_02"; scene = "CHAT" },
    @{ q = "怎么改地址"; expect = ""; scene = "CHAT" },
    @{ q = "今天天气怎么样"; expect = ""; scene = "CHAT" },
    @{ q = "推荐一门 PPT 课程"; expect = ""; scene = "CHAT" },
    @{ q = "我要转人工"; expect = ""; scene = "CHAT" }
)

function Invoke-Preview([string]$question, [string]$scene) {
    $json = @{ question = $question; scene = $scene } | ConvertTo-Json -Compress
    # PS5 用字符串 body 会按本地编码发送，中文会变问号，这里直接传 UTF-8 字节
    $bytes = [Text.Encoding]::UTF8.GetBytes($json)
    return Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/ops/policies/preview" `
        -Headers @{ Authorization = "Bearer $token" } `
        -ContentType "application/json; charset=utf-8" -Body $bytes
}

$failed = 0
foreach ($case in $cases) {
    $resp = Invoke-Preview $case.q $case.scene
    $actual = if ($resp.data.winner) { $resp.data.winner.code } else { "" }
    $actualText = if ($actual) { $actual } else { "无命中" }
    $expectText = if ($case.expect) { $case.expect } else { "无命中" }

    if ($actual -eq $case.expect) {
        Write-Host "[PASS] $($case.q) [$($case.scene)] -> $actualText" -ForegroundColor Green
    } else {
        $failed++
        Write-Host "[FAIL] $($case.q) [$($case.scene)] -> 期望 $expectText，实际 $actualText" -ForegroundColor Red
    }
}

Write-Host ""
Write-Host "共 $($cases.Count) 条，通过 $($cases.Count - $failed) 条，失败 $failed 条"
if ($failed -gt 0) {
    exit 1
}
exit 0
