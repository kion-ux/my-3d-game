# 作った APK を USB でつないだ Quest 3 に入れて起動し、動作の記録を取る
. (Join-Path $PSScriptRoot 'Common.ps1')

function Find-Adb
{
	$Places = @()
	if ($env:ANDROID_HOME) { $Places += Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe' }
	if ($env:LOCALAPPDATA) { $Places += Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe' }
	foreach ($Place in $Places) { if (Test-Path -LiteralPath $Place) { return $Place } }
	$Command = Get-Command 'adb' -ErrorAction SilentlyContinue
	if ($Command) { return $Command.Source }
	Stop-WithHelp 'adb が見つかりません。' @('Android Studio の SDK Manager で [Android SDK Platform-Tools] を入れてください。')
}

# 出力を文字の配列で返す。adb は通常の知らせも標準エラーへ書くので、それで止めない
function Invoke-Adb([string[]]$Arguments)
{
	$ErrorActionPreference = 'Continue'
	return @(& $Adb @Arguments 2>&1 | ForEach-Object { "$_" })
}

$Adb = Find-Adb
$Apk = $null
$Folder = Join-Path $PackageFolder 'Quest3'
if (Test-Path -LiteralPath $Folder) { $Apk = Get-ChildItem -LiteralPath $Folder -Recurse -Filter '*.apk' | Sort-Object LastWriteTime -Descending | Select-Object -First 1 }
if (-not $Apk) { Stop-WithHelp 'APK がまだありません。' @('先に [2_Quest3用APKを作る.bat] を実行してください。') }

Step 'Quest 3 を探しています'
$Devices = @(Invoke-Adb @('devices') | Where-Object { $_ -match '^\S+\s+(device|unauthorized|offline)\s*$' })
if ($Devices -match '\sunauthorized')
{
	Stop-WithHelp 'Quest 3 がこの PC を許可していません。' @('ヘッドセットをかぶり、[USB デバッグを許可しますか?] で [常に許可] を選んでから、もう一度実行してください。')
}
$Ready = @($Devices | Where-Object { $_ -match '\sdevice\s*$' })
if ($Ready.Count -eq 0)
{
	Stop-WithHelp 'Quest 3 が見つかりません。' @(
		'データ通信ができる USB ケーブルでつないでください。',
		'スマートフォンの Meta Horizon アプリで、ヘッドセットの [開発者モード] をオンにしてください。')
}
if ($Ready.Count -gt 1) { Stop-WithHelp 'Android の端末が 2 台以上つながっています。' @('Quest 3 だけを残して外してください。') }

Step "インストールしています: $($Apk.Name)"
$Text = Invoke-Adb @('install', '-r', $Apk.FullName)
if ($Text -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE')
{
	Say '別の PC で作った版が入っているため、上書きできません。' 'Yellow'
	$Answer = Read-Host '古い版を消して入れ直しますか? ゲームの記録も消えます (y / n)'
	if ($Answer -ne 'y') { exit 1 }
	[void](Invoke-Adb @('uninstall', $Package))
	$Text = Invoke-Adb @('install', '-r', $Apk.FullName)
}
if (-not ($Text -match '^Success')) { Stop-WithHelp 'インストールできませんでした。' $Text }

Step '起動しています'
[void](Invoke-Adb @('logcat', '-c'))
[void](Invoke-Adb @('shell', 'monkey', '-p', $Package, '-c', 'android.intent.category.LAUNCHER', '1'))
Say 'ヘッドセットをかぶってください。25 秒間、動作の記録を取ります。'
$Wait = 25
if ($env:TW_WAIT) { $Wait = [int]$env:TW_WAIT }
Start-Sleep -Seconds $Wait
$Log = Join-Path $PackageFolder 'quest_log.txt'
Invoke-Adb @('logcat', '-d', '-s', 'UE:V', 'AndroidRuntime:E', 'DEBUG:F', 'OpenXR:V') | Set-Content -LiteralPath $Log -Encoding UTF8
$Running = (Invoke-Adb @('shell', 'pidof', $Package)) -match '^\d+'
if (-not $Running)
{
	Stop-WithHelp 'ゲームが動いていません。' @(
		'ヘッドセットの [アプリ] > [提供元不明] から TIDEWALL を選んで起動してみてください。',
		"それでも終了するときは、この記録に原因が書かれています: $Log")
}
Step '起動しました'
Say "記録: $Log" 'Green'
Say '次からは、ヘッドセットの [アプリ] > [提供元不明] > [TIDEWALL] で起動できます。'
exit 0
