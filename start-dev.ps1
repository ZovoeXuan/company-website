# 鑫链官网全套本地开发服务一键启动脚本 (PowerShell)
$root = $PSScriptRoot

Write-Host "=========================================" -ForegroundColor Cyan
Write-Host "   正在启动 鑫链科技 官网本地开发服务   " -ForegroundColor Cyan
Write-Host "=========================================" -ForegroundColor Cyan

# 1. 检查 MySQL 3306 端口
$mysql = Get-NetTCPConnection -LocalPort 3306 -ErrorAction SilentlyContinue
if (-not $mysql) {
    Write-Warning "未检测到本地 MySQL (端口 3306) 运行，请确保本地 MySQL 服务已启动！"
} else {
    Write-Host "[√] MySQL 数据库正在运行 (端口 3306)" -ForegroundColor Green
}

# 2. 启动后端 Spring Boot (8088)
Write-Host "[>] 正在启动 后端服务 (端口 8088)..." -ForegroundColor Yellow
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$root\website\server'; Write-Host '>>> 后端 API 服务 (8088) 启动中...'; .\mvnw.cmd spring-boot:run '-Dspring-boot.run.arguments=--spring.profiles.active=local --server.port=8088'"

# 3. 启动前台 Web (5173)
Write-Host "[>] 正在启动 前台官网 (端口 5173)..." -ForegroundColor Yellow
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$root\website\web'; Write-Host '>>> 前台官网 (5173) 启动中...'; npm run dev -- --port 5173"

# 4. 启动后台 Admin (5174)
Write-Host "[>] 正在启动 管理后台 (端口 5174)..." -ForegroundColor Yellow
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$root\website\admin'; Write-Host '>>> 管理后台 (5174) 启动中...'; npm run dev -- --port 5174"

Write-Host "`n-----------------------------------------" -ForegroundColor Cyan
Write-Host "所有服务已在独立终端窗口中拉起！" -ForegroundColor Green
Write-Host "  前台官网:   http://localhost:5173" -ForegroundColor White
Write-Host "  管理后台:   http://localhost:5174/admin/" -ForegroundColor White
Write-Host "  后端 API:   http://127.0.0.1:8088/actuator/health" -ForegroundColor White
Write-Host "-----------------------------------------" -ForegroundColor Cyan
Write-Host "提示：关闭对应的 PowerShell 窗口即可停止该服务。" -ForegroundColor Gray
