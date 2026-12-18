# CyberShield for Windows

Use 64-bit Windows 10 or 11 and allow 3 GB of free working space per extracted copy.
Verify the SHA-256 hash of your download with Get-FileHash against SHA256SUMS.txt.
These builds are unsigned. Check the source and hash before opening a download.

## Install or extract

Run CyberShield-Setup.exe as the intended user. Prefer the default folder on the
Windows system drive. Secondary drives can block Installer rollback permissions.
Choose a writable folder, select
shortcuts and launch CyberShield from Start. Close both applications before
upgrading. Keep the same Windows account. Settings are stored in the per-user
Java preferences and history in %LOCALAPPDATA%\CyberShield. Use Apps in Windows
Settings to remove the program. Back up settings from Tools and copy history
before upgrading or removing a version.

For portable use, extract the entire ZIP to a new folder and open CyberShield.exe
or CyberShield-Worker.exe. Keep portable.flag beside the launcher. Copy the data
folder with the program when moving a USB drive. Read-only media fall back to
local user storage. Keep paths within Windows path length limits and avoid a
semicolon in a Java class path. Do not launch from inside an archive.

## First run

Open Tools → Dependencies. Sequential and parallel CPU runs need no GPU.
CUDA requires compatible NVIDIA hardware and driver. To diagnose missing files,
check the reported paths and hashes. Close the app, extract a verified copy into
a fresh folder and copy only your data folder. Restart after fixing a driver.
For a missing runtime or launcher use the same recovery steps. Do not fetch
individual DLLs. HTML and CSV export work offline. PDF export uses local Edge or Chrome when available. Without a browser the
bundled renderer produces image-based PDF pages. Use HTML for selectable text.
Memory comparison uses Windows PowerShell.

## Distributed runs

Start with managed loopback TCP or local multicore MPJ. For an authorized peer,
open the Worker on that computer. Select the local IPv4 adapter, choose distinct
unused task and health ports and press Start worker. Check connection tests the
health port. Give the coordinator the task endpoint. Configure separate workers
on different ports when needed. Stop each worker before disconnecting. A port
in use or blocked by local policy requires another approved endpoint. No
Windows Firewall changes are made. Use only a trusted private lab network.

Multi-host MPJ additionally requires matching directories, compatible MPJ daemons
on the participating hosts and a machines file. The TCP Worker does not start
MPJ daemons. For authorized lab setups, use the runtime\bin Java executable and
app\resources\mpj as MPJ_HOME for each daemon. Never expose MPJ services on
public networks. Physical networking has not been verified.
