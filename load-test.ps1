$url = "http://localhost:8080/api/v1/payments"
$key = "load-test-" + (Get-Random)
$body = '{"merchantId":"merchant_load_test","amount":4999.00,"currency":"INR"}'

Write-Host "Firing 50 concurrent payment requests with Idempotency-Key: $key..." -ForegroundColor Cyan

$jobs = 1..50 | ForEach-Object {
    Start-Job -ScriptBlock {
        param($u, $k, $b)
        try {
            $resp = Invoke-WebRequest -Uri $u -Method Post `
                -Headers @{ "Idempotency-Key" = $k; "Content-Type" = "application/json" } `
                -Body $b -UseBasicParsing -ErrorAction Stop
            $replay = if ($resp.Headers["X-Idempotency-Replay"]) { $resp.Headers["X-Idempotency-Replay"] } else { "false" }
            [PSCustomObject]@{ Status = [int]$resp.StatusCode; Replay = "$replay" }
        } catch {
            $code = if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { 500 }
            [PSCustomObject]@{ Status = $code; Replay = "N/A" }
        }
    } -ArgumentList $url, $key, $body
}

$results = $jobs | Wait-Job | Receive-Job
$jobs | Remove-Job

Write-Host "`n--- Concurrency Test Results ---" -ForegroundColor Green
$results | Group-Object Status, Replay | Select-Object Count, Name | Format-Table -AutoSize
