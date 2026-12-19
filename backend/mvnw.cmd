@echo off
setlocal
if not exist "%JAVA_HOME%\bin\javac.exe" (
  for /d %%j in ("C:\Program Files\Java\jdk*") do set "JAVA_HOME=%%~fj"
)
if not exist "%JAVA_HOME%\bin\javac.exe" (
  for /f "delims=" %%i in ('where javac 2^>nul') do (
    for %%d in ("%%~dpi..") do set "JAVA_HOME=%%~fd"
    goto :found_java
  )
)
:found_java
set MAVEN_HOME=%USERPROFILE%\.m2\wrapper\apache-maven-3.9.9
if exist "%MAVEN_HOME%\bin\mvn.cmd" (
  call "%MAVEN_HOME%\bin\mvn.cmd" %*
  exit /b %ERRORLEVEL%
)
if exist "%ProgramData%\chocolatey\bin\mvn.exe" (
  call mvn %*
  exit /b %ERRORLEVEL%
)
echo Bootstrapping Apache Maven 3.9.9 into %MAVEN_HOME% ...
powershell -NoProfile -ExecutionPolicy Bypass -Command "New-Item -ItemType Directory -Force -Path '%USERPROFILE%\.m2\wrapper' | Out-Null; Invoke-WebRequest -Uri 'https://archive.apache.org/dist/maven/maven-3/3.9.9/binaries/apache-maven-3.9.9-bin.zip' -OutFile '%TEMP%\maven.zip'; Expand-Archive -Path '%TEMP%\maven.zip' -DestinationPath '%USERPROFILE%\.m2\wrapper' -Force; Remove-Item '%TEMP%\maven.zip'"
call "%MAVEN_HOME%\bin\mvn.cmd" %*
exit /b %ERRORLEVEL%
