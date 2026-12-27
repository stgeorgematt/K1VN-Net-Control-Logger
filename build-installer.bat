@echo off
rem Builds the Windows installer for Net Control Logger.
rem Needs: a JDK 17 or newer (JAVA_HOME or java on PATH), internet on the first run, and for the
rem installer (.msi) the WiX Toolset 3.x (https://github.com/wixtoolset/wix3/releases, wix314.exe).
rem Without WiX this still builds a ready-to-run folder you can zip and copy to another PC.
setlocal
cd /d "%~dp0"

rem WiX is often installed but missing from PATH in a window opened before it was installed; look for it.
where candle.exe >nul 2>nul
if not errorlevel 1 goto wixfound
set "WIXBIN="
for /d %%D in ("%ProgramFiles(x86)%\WiX Toolset v3*" "%ProgramFiles%\WiX Toolset v3*") do if exist "%%~D\bin\candle.exe" set "WIXBIN=%%~D\bin"
if defined WIXBIN set "PATH=%PATH%;%WIXBIN%"
where candle.exe >nul 2>nul
if errorlevel 1 goto nowix

:wixfound
echo WiX found. Building the installer...
set /p VER=<version.txt
echo Installer version will be %VER%
rem Remove old installers so the only .msi left in the folder is the new one.
del /q "composeApp\build\compose\binaries\main\msi\*.msi" >nul 2>nul
call gradlew.bat :composeApp:packageMsi
if errorlevel 1 goto failed
set /p VER=<version.txt
echo.
echo Done. Installer version %VER%, in composeApp\build\compose\binaries\main\msi
explorer "composeApp\build\compose\binaries\main\msi"

rem Raise the last number by one, so the next build is newer than the one just made.
for /f "tokens=1-3 delims=." %%a in ("%VER%") do (set "V1=%%a" & set "V2=%%b" & set /a V3=%%c+1)
>version.txt echo %V1%.%V2%.%V3%
goto end

:nowix
echo WiX Toolset 3.x was not found, so the .msi cannot be built.
echo Install wix314.exe, then run this again. Building a portable app folder instead...
call gradlew.bat :composeApp:createDistributable
if errorlevel 1 goto failed
echo.
echo Done. Run composeApp\build\compose\binaries\main\app\NetControlLogger\NetControlLogger.exe
goto end

:failed
echo.
echo The build failed. Scroll up for the first error.
exit /b 1

:end
endlocal
