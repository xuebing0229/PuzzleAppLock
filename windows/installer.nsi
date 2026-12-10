!include "MUI2.nsh"
!include "LogicLib.nsh"
!include "x64.nsh"
Unicode true
Name "拼图应用锁 · 测试版"
!ifndef BUILD_NUMBER
  !define BUILD_NUMBER "0"
!endif
!ifndef OUTPUT_FILE
  !define OUTPUT_FILE "PuzzleAppLock-Setup.exe"
!endif
OutFile "${OUTPUT_FILE}"
InstallDir "$LOCALAPPDATA\Programs\PuzzleAppLock"
InstallDirRegKey HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PuzzleAppLock" "InstallLocation"
RequestExecutionLevel user
SetCompressor /SOLID lzma
ShowInstDetails show
ShowUninstDetails show
!define MUI_ABORTWARNING
!define MUI_FINISHPAGE_RUN "$INSTDIR\PuzzleAppLock.exe"
!define MUI_FINISHPAGE_RUN_NOTCHECKED
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_WELCOME
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_UNPAGE_FINISH
!insertmacro MUI_LANGUAGE "SimpChinese"

!macro CheckRunning
  Sleep 1200
  checkRunning:
    System::Call 'kernel32::OpenMutexW(i 0x00100000, i 0, w "PuzzleAppLock.Test") p.r0'
    StrCmp $0 0 notRunning
    System::Call 'kernel32::CloseHandle(p r0)'
    MessageBox MB_RETRYCANCEL|MB_ICONEXCLAMATION "请先从任务栏右下角托盘退出拼图应用锁，再继续。" /SD IDCANCEL IDRETRY checkRunning
    Abort
  notRunning:
!macroend
Function .onInit
  SetShellVarContext current
  ${IfNot} ${RunningX64}
    MessageBox MB_OK|MB_ICONSTOP "本测试版需要支持 x64 程序的 64 位 Windows。" /SD IDOK
    Abort
  ${EndIf}
  SetRegView 64
  ReadRegDWORD $0 HKLM "SOFTWARE\Microsoft\NET Framework Setup\NDP\v4\Full" "Release"
  SetRegView 32
  ${If} $0 < 528040
    MessageBox MB_OK|MB_ICONSTOP "请先安装 .NET Framework 4.8 或更新版本。" /SD IDOK
    Abort
  ${EndIf}
  !insertmacro CheckRunning
FunctionEnd
Function un.onInit
  SetShellVarContext current
  !insertmacro CheckRunning
FunctionEnd

Section "安装"
  SetOutPath "$INSTDIR"
  File "bin\Release\net48\PuzzleAppLock.exe"
  File "bin\Release\net48\puzzle.dll"
  File "bin\Release\net48\WinEventHook.dll"
  File /nonfatal "bin\Release\net48\PuzzleAppLock.exe.config"
  File "bin\Release\net48\THIRD_PARTY.md"
  SetOutPath "$INSTDIR\licenses"
  File "bin\Release\net48\licenses\WinEventHook.txt"
  SetOutPath "$INSTDIR"
  WriteUninstaller "$INSTDIR\Uninstall.exe"
  CreateDirectory "$SMPROGRAMS\拼图应用锁"
  CreateShortCut "$SMPROGRAMS\拼图应用锁\拼图应用锁.lnk" "$INSTDIR\PuzzleAppLock.exe"
  CreateShortCut "$SMPROGRAMS\拼图应用锁\卸载拼图应用锁.lnk" "$INSTDIR\Uninstall.exe"
  CreateShortCut "$DESKTOP\拼图应用锁.lnk" "$INSTDIR\PuzzleAppLock.exe"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PuzzleAppLock" "DisplayName" "拼图应用锁（测试版）"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PuzzleAppLock" "DisplayVersion" "0.1.${BUILD_NUMBER}"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PuzzleAppLock" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PuzzleAppLock" "DisplayIcon" "$INSTDIR\PuzzleAppLock.exe"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PuzzleAppLock" "UninstallString" '$\"$INSTDIR\Uninstall.exe$\"'
  WriteRegDWORD HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PuzzleAppLock" "NoModify" 1
  WriteRegDWORD HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PuzzleAppLock" "NoRepair" 1
SectionEnd

Section "Uninstall"
  Delete "$DESKTOP\拼图应用锁.lnk"
  Delete "$SMPROGRAMS\拼图应用锁\拼图应用锁.lnk"
  Delete "$SMPROGRAMS\拼图应用锁\卸载拼图应用锁.lnk"
  RMDir "$SMPROGRAMS\拼图应用锁"
  Delete "$INSTDIR\PuzzleAppLock.exe"
  Delete "$INSTDIR\PuzzleAppLock.exe.config"
  Delete "$INSTDIR\puzzle.dll"
  Delete "$INSTDIR\WinEventHook.dll"
  Delete "$INSTDIR\THIRD_PARTY.md"
  Delete "$INSTDIR\licenses\WinEventHook.txt"
  RMDir "$INSTDIR\licenses"
  Delete "$INSTDIR\Uninstall.exe"
  RMDir "$INSTDIR"
  DeleteRegKey HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PuzzleAppLock"
  ; Preserve imported artwork and settings for reinstall. Delete only with consent.
  IfSilent keepData
  MessageBox MB_YESNO|MB_ICONQUESTION|MB_DEFBUTTON2 "是否同时删除已导入的图片素材和锁定应用设置？" IDNO keepData
  RMDir /r "$LOCALAPPDATA\PuzzleAppLock"
  keepData:
SectionEnd
