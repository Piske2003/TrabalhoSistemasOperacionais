@echo off
setlocal
chcp 65001 >nul
echo ================================================
echo   Mini Sistema de Arquivos - cenarios de alocacao
echo ================================================
echo.
if not exist "%~dp0pom.xml" (
  echo ERRO: pom.xml nao encontrado. Mantenha cenarios.bat na pasta do projeto.
  pause
  exit /b 1
)
where mvn >nul 2>nul
if errorlevel 1 (
  echo ERRO: Maven nao encontrado. Instale o Maven e adicione-o ao PATH.
  pause
  exit /b 1
)
echo Compilando o codigo atual e abrindo a janela dos cenarios...
echo.
call mvn -f "%~dp0pom.xml" javafx:run@cenarios
set "MINIFS_EXIT_CODE=%ERRORLEVEL%"
if not "%MINIFS_EXIT_CODE%"=="0" (
  echo.
  echo A execucao falhou.
  echo Confira se o Maven esta usando o JDK 17 ou superior com mvn -version.
  echo Na primeira execucao, o Maven pode precisar baixar dependencias.
  echo Confira as mensagens acima para mais detalhes.
)
pause
exit /b %MINIFS_EXIT_CODE%
