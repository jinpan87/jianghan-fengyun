; 江汉风云 Windows x64 离线安装脚本（NSIS）
Unicode true
!include "MUI2.nsh"
!include "FileFunc.nsh"

Name "江汉风云"
OutFile "Jianghan-Setup-x64.exe"
InstallDir "$LOCALAPPDATA\JianghanFengyun"
InstallDirRegKey HKCU "Software\JianghanFengyun" "InstallDir"
RequestExecutionLevel user
SetCompressor /SOLID lzma
BrandingText "江汉风云 0.2.0"

!define MUI_ABORTWARNING
!define MUI_ICON "icon.ico"
!define MUI_UNICON "icon.ico"

!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "SimpChinese"
!insertmacro MUI_LANGUAGE "English"

Section "Install"
  SetOutPath "$INSTDIR"
  File /r "payload\*.*"

  CreateDirectory "$SMPROGRAMS\江汉风云"
  CreateShortCut "$SMPROGRAMS\江汉风云\江汉风云.lnk" "$INSTDIR\Jianghan.exe" "" "$INSTDIR\Jianghan.exe" 0
  CreateShortCut "$DESKTOP\江汉风云.lnk" "$INSTDIR\Jianghan.exe" "" "$INSTDIR\Jianghan.exe" 0

  WriteRegStr HKCU "Software\JianghanFengyun" "InstallDir" "$INSTDIR"
  WriteUninstaller "$INSTDIR\Uninstall.exe"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\JianghanFengyun" "DisplayName" "江汉风云"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\JianghanFengyun" "UninstallString" "$INSTDIR\Uninstall.exe"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\JianghanFengyun" "DisplayIcon" "$INSTDIR\Jianghan.exe"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\JianghanFengyun" "Publisher" "Jianghan Studio"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\JianghanFengyun" "DisplayVersion" "0.2.0"
  ${GetSize} "$INSTDIR" "/S=0K" $0 $1 $2
  IntFmt $0 "0x%08X" $0
  WriteRegDWORD HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\JianghanFengyun" "EstimatedSize" "$0"
SectionEnd

Section "Uninstall"
  Delete "$DESKTOP\江汉风云.lnk"
  Delete "$SMPROGRAMS\江汉风云\江汉风云.lnk"
  RMDir "$SMPROGRAMS\江汉风云"
  Delete "$INSTDIR\Uninstall.exe"
  RMDir /r "$INSTDIR"
  DeleteRegKey HKCU "Software\JianghanFengyun"
  DeleteRegKey HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\JianghanFengyun"
SectionEnd
