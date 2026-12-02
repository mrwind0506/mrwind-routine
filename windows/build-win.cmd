@echo off
chcp 65001 >nul
cd /d "%~dp0"
where node >nul 2>nul
if errorlevel 1 (
  echo 请先安装 Node.js 22 或更高版本，再双击此文件。
  pause
  exit /b 1
)
call npm install
if errorlevel 1 goto fail
call npm run dist
if errorlevel 1 goto fail
explorer "%~dp0dist"
echo 已生成安装包和便携版 EXE。
pause
exit /b 0
:fail
echo 构建失败，请查看上方错误信息。
pause
exit /b 1
