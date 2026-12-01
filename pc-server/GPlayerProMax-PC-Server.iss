#define AppVersion "3.0.4"
#ifndef SourceRoot
  #define SourceRoot "."
#endif
#ifndef OutputDir
  #define OutputDir "."
#endif

[Setup]
AppId={{C94B706F-C4F0-4CFB-A63B-593888E38293}
AppName=GPlayer Pro Max 电脑视频共享服务
AppVersion={#AppVersion}
AppPublisher=GPlayer Pro Max
DefaultDirName={localappdata}\Programs\GPlayerProMax PC Server
DefaultGroupName=GPlayer Pro Max
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
ArchitecturesInstallIn64BitMode=x64
OutputDir={#OutputDir}
OutputBaseFilename=GPlayerProMax_PC_Server_v{#AppVersion}_Setup
SetupIconFile={#SourceRoot}\pc-server\gplayer-server.ico
UninstallDisplayIcon={app}\pc-server\gplayer-server.ico
Compression=lzma2/ultra64
SolidCompression=yes
WizardStyle=modern
CloseApplications=force
RestartApplications=no

[Tasks]
Name: "autostart"; Description: "登录 Windows 后自动启动视频共享服务（推荐）"; GroupDescription: "启动选项："

[Files]
Source: "{#SourceRoot}\pc-server\*"; DestDir: "{app}\pc-server"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "{#SourceRoot}\runtime\*"; DestDir: "{app}\runtime"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "{#SourceRoot}\README-PC-Server.txt"; DestDir: "{app}"; DestName: "使用说明.txt"; Flags: ignoreversion

[Icons]
Name: "{autoprograms}\GPlayer Pro Max\电脑视频管理中心"; Filename: "{sys}\WindowsPowerShell\v1.0\powershell.exe"; Parameters: "-NoProfile -ExecutionPolicy Bypass -File ""{app}\pc-server\launch-server.ps1"" -OpenManagementPage"; WorkingDir: "{app}"; IconFilename: "{app}\pc-server\gplayer-server.ico"; Comment: "启动共享服务并管理电脑视频文件夹"
Name: "{autodesktop}\GPlayer Pro Max 电脑视频共享"; Filename: "{sys}\WindowsPowerShell\v1.0\powershell.exe"; Parameters: "-NoProfile -ExecutionPolicy Bypass -File ""{app}\pc-server\launch-server.ps1"" -OpenManagementPage"; WorkingDir: "{app}"; IconFilename: "{app}\pc-server\gplayer-server.ico"; Comment: "启动共享服务并管理电脑视频文件夹"
Name: "{userstartup}\GPlayer Pro Max PC Video Server"; Filename: "{sys}\WindowsPowerShell\v1.0\powershell.exe"; Parameters: "-NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File ""{app}\pc-server\launch-server.ps1"""; WorkingDir: "{app}"; IconFilename: "{app}\pc-server\gplayer-server.ico"; Tasks: autostart

[Run]
Filename: "{sys}\WindowsPowerShell\v1.0\powershell.exe"; Parameters: "-NoProfile -ExecutionPolicy Bypass -File ""{app}\pc-server\launch-server.ps1"" -OpenManagementPage"; Description: "启动电脑视频服务并配置共享文件夹"; Flags: postinstall nowait skipifsilent

[UninstallRun]
Filename: "{sys}\WindowsPowerShell\v1.0\powershell.exe"; Parameters: "-NoProfile -ExecutionPolicy Bypass -File ""{app}\pc-server\uninstall-autostart.ps1"""; Flags: runhidden
