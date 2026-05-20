@ECHO OFF
SETLOCAL EnableExtensions EnableDelayedExpansion

SET "MVNW_PROJECTBASEDIR=%~dp0"
IF "%MVNW_PROJECTBASEDIR:~-1%"=="\" SET "MVNW_PROJECTBASEDIR=%MVNW_PROJECTBASEDIR:~0,-1%"

SET "WRAPPER_PROPERTIES=%MVNW_PROJECTBASEDIR%\.mvn\wrapper\maven-wrapper.properties"
IF NOT EXIST "%WRAPPER_PROPERTIES%" (
  ECHO [ERROR] Missing "%WRAPPER_PROPERTIES%"
  EXIT /B 1
)

SET "DISTRIBUTION_URL="
FOR /F "usebackq tokens=1,* delims==" %%A IN (`findstr /R /B /C:"distributionUrl=" "%WRAPPER_PROPERTIES%"`) DO (
  SET "DISTRIBUTION_URL=%%B"
)

IF NOT DEFINED DISTRIBUTION_URL (
  ECHO [ERROR] distributionUrl not found in "%WRAPPER_PROPERTIES%"
  EXIT /B 1
)

SET "CACHE_ROOT=%USERPROFILE%\.m2\wrapper\dists"

FOR /F "usebackq delims=" %%I IN (`powershell -NoProfile -Command "$u='%DISTRIBUTION_URL%'; [System.IO.Path]::GetFileName($u)"`) DO (
  SET "DIST_FILE=%%I"
)

FOR /F "usebackq delims=" %%I IN (`powershell -NoProfile -Command "$f='%DIST_FILE%'; $f -replace '-bin\.zip$','' -replace '\.zip$',''"`) DO (
  SET "MAVEN_DIR_NAME=%%I"
)

SET "DIST_DIR=%CACHE_ROOT%\%MAVEN_DIR_NAME%"
SET "ZIP_PATH=%DIST_DIR%\%DIST_FILE%"
SET "MAVEN_CMD=%DIST_DIR%\%MAVEN_DIR_NAME%\bin\mvn.cmd"

IF EXIST "%MAVEN_CMD%" GOTO RUN_MAVEN

ECHO [INFO] Local Maven not found. Bootstrapping Maven from:
ECHO        %DISTRIBUTION_URL%

IF NOT EXIST "%DIST_DIR%" MKDIR "%DIST_DIR%"

IF NOT EXIST "%ZIP_PATH%" (
  powershell -NoProfile -ExecutionPolicy Bypass -Command ^
    "$ProgressPreference='SilentlyContinue';" ^
    "Invoke-WebRequest -UseBasicParsing -Uri '%DISTRIBUTION_URL%' -OutFile '%ZIP_PATH%'"
  IF ERRORLEVEL 1 (
    ECHO [ERROR] Failed to download Maven distribution.
    EXIT /B 1
  )
)

powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$ProgressPreference='SilentlyContinue';" ^
  "Expand-Archive -Force -LiteralPath '%ZIP_PATH%' -DestinationPath '%DIST_DIR%'"
IF ERRORLEVEL 1 (
  ECHO [ERROR] Failed to extract Maven distribution.
  EXIT /B 1
)

IF NOT EXIST "%MAVEN_CMD%" (
  ECHO [ERROR] Maven bootstrap finished but "%MAVEN_CMD%" was not found.
  EXIT /B 1
)

:RUN_MAVEN
CALL "%MAVEN_CMD%" %*
EXIT /B %ERRORLEVEL%
