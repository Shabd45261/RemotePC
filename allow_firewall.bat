@echo off
REM Run as Administrator (right-click > Run as administrator)
netsh advfirewall firewall add rule name="RemotePC TCP 8899" dir=in action=allow protocol=TCP localport=8899
netsh advfirewall firewall add rule name="RemotePC UDP 47777" dir=in action=allow protocol=UDP localport=47777
echo.
echo Firewall rules added. Press any key to close.
pause >nul
