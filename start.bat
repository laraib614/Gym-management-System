@echo off
setlocal EnableDelayedExpansion
cd /d "%~dp0"

set "PORT=8000"
set "JAVAC_EXE="
set "JAVA_EXE="

:: 1. Prefer installed JDK 17+ / JDK 25 directly (avoids JRE 8 PATH conflicts)
if exist "C:\Program Files\Java\jdk-25\bin\javac.exe" (
    set "JAVAC_EXE=C:\Program Files\Java\jdk-25\bin\javac.exe"
    set "JAVA_EXE=C:\Program Files\Java\jdk-25\bin\java.exe"
) else (
    for /d %%D in ("C:\Program Files\Java\jdk-*") do (
        if exist "%%D\bin\javac.exe" (
            set "JAVAC_EXE=%%D\bin\javac.exe"
            set "JAVA_EXE=%%D\bin\java.exe"
        )
    )
)

if "%JAVAC_EXE%"=="" (
    where javac >nul 2>nul
    if !ERRORLEVEL! EQU 0 (
        set "JAVAC_EXE=javac"
        set "JAVA_EXE=java"
    )
)

if "%JAVAC_EXE%"=="" (
    echo ==============================================================
    echo  [ERROR] Java JDK ^(javac^) was not found on this PC.
    echo  Please install Java JDK 17+ and run start.bat again.
    echo ==============================================================
    pause
    exit /b 1
)

echo ==============================================================
echo   Gym Management System — Compiling Java Backend...
echo ==============================================================
if not exist "backend\out" mkdir "backend\out"

"%JAVAC_EXE%" -encoding UTF-8 -cp "backend\lib\*" -d "backend\out" ^
    backend\src\gym\*.java ^
    backend\src\gym\api\*.java

if %ERRORLEVEL% NEQ 0 (
    echo.
    echo [ERROR] Java compilation failed. Check errors above.
    pause
    exit /b 1
)

echo   Compilation successful! Starting Java server on port %PORT%...
echo   Press Ctrl+C to stop the server.
echo.

if /I not "%~1"=="--no-browser" (
    start "" "http://localhost:%PORT%/landing.html"
)

"%JAVA_EXE%" -cp "backend\out;backend\lib\*" gym.Server %PORT%
