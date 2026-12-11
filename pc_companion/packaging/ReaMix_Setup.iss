; ReaMix PC Companion - Inno Setup Installer Script
; Compile with Inno Setup 6 (ISCC.exe packaging\ReaMix_Setup.iss) after running packaging\build_exe.bat.

#define MyAppName "ReaMix PC Companion"
#define MyAppVersion "2.1.1"
#define MyAppPublisher "ReaMix Remote"
#define MyAppExeName "ReaMix_Companion.exe"

[Setup]
AppId={{7E4B6C9A-1D52-4F8B-A3C1-84D2C7E912A0}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppPublisher={#MyAppPublisher}
DefaultDirName={autopf}\{#MyAppName}
DefaultGroupName={#MyAppName}
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog
OutputDir=..\dist
OutputBaseFilename=ReaMix_Companion_Setup
Compression=lzma2/ultra64
SolidCompression=yes
WizardStyle=modern
SetupIconFile=..\assets\reamix_logo.ico
UninstallDisplayIcon={app}\assets\reamix_logo.ico
CloseApplications=yes

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"; Flags: unchecked
Name: "autostart"; Description: "Start ReaMix PC Companion minimized to tray with Windows"; GroupDescription: "Startup Options:"; Flags: unchecked

[Files]
Source: "..\dist\{#MyAppExeName}"; DestDir: "{app}"; Flags: ignoreversion
Source: "..\assets\ReaMix_Bridge.lua"; DestDir: "{app}\assets"; Flags: ignoreversion
Source: "..\assets\reamix_logo.ico"; DestDir: "{app}\assets"; Flags: ignoreversion
Source: "..\assets\reamix_logo.png"; DestDir: "{app}\assets"; Flags: ignoreversion
Source: "..\assets\reamix_tray.png"; DestDir: "{app}\assets"; Flags: ignoreversion

[Icons]
Name: "{group}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"
Name: "{group}\Uninstall {#MyAppName}"; Filename: "{uninstallexe}"
Name: "{autodesktop}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; Tasks: desktopicon

[Registry]
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: string; ValueName: "ReaMixPCCompanion"; ValueData: """{app}\{#MyAppExeName}"" --minimized"; Flags: uninsdeletevalue; Tasks: autostart

[Run]
Filename: "{app}\{#MyAppExeName}"; Description: "{cm:LaunchProgram,{#StringChange(MyAppName, '&', '&&')}}"; Flags: nowait postinstall skipifsilent
