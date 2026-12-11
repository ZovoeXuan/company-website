# 鑫链官网全套本地开发服务一键停止脚本 (PowerShell)
Write-Host "正在关闭本地服务 (8088, 5173, 5174)..." -ForegroundColor Yellow

$ports = @(8088, 5173, 5174)
foreach ($port in $ports) {
    $conns = Get-NetTCPConnection -LocalPort $port -ErrorAction SilentlyContinue
    if ($conns) {
        $pids = $conns | Select-Object -ExpandProperty OwningProcess -Unique
        foreach ($procId in $pids) {
            try {
                Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
                Write-Host "[√] 已终止端口 $port 上的进程 (PID: $procId)" -ForegroundColor Green
            } catch {
                Write-Warning "无法终止 PID $procId"
            }
        }
    } else {
        Write-Host "[-] 端口 $port 当前未被占用" -ForegroundColor Gray
    }
}
Write-Host "服务停止完成！" -ForegroundColor Cyan
