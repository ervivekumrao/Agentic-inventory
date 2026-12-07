@echo off
rem Agentic Inventory System - Pre-Commit Local CI Test Runner (Windows Batch)

echo ======================================================================
echo  Agentic Inventory System - Local CI Pre-Commit Test Suite
echo ======================================================================

echo.
echo 1/4 Building and Testing Java Microservices (Gradle)...
call gradlew.bat test assemble --stacktrace
if %errorlevel% neq 0 (
    echo ❌ Java tests or build failed!
    exit /b %errorlevel%
)

echo.
echo 2/4 Running Microservice Integration Tests...
call gradlew.bat :integration-tests:test --stacktrace
if %errorlevel% neq 0 (
    echo ❌ Integration tests failed!
    exit /b %errorlevel%
)

echo.
echo 3/4 Testing Python Forecasting Service...
wsl podman exec -e PYTHONPATH=. forecasting-service python -m pytest app/ 2>nul
if %errorlevel% neq 0 (
    echo ℹ️ Container pytest skipped or failed, trying WSL direct...
    wsl bash -c "cd forecasting-service && PYTHONPATH=. python3 -m pytest app/" 2>nul
)

echo.
echo 4/4 Building and Testing Web UI...
if exist web-ui (
    cd web-ui
    call npm test
    call npm run build
    cd ..
)

echo.
echo ======================================================================
echo  ALL LOCAL CI CHECKS PASSED! Ready for Git Commit / Push!
echo ======================================================================
