# 3 つのバッチが共有する関数
$ErrorActionPreference = 'Stop'
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch { }

$Project = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
$ProjectFile = Join-Path $Project 'TideWall.uproject'
$Package = 'com.tidewall.game'
$PackageFolder = Join-Path $Project 'Packaged'

function Say([string]$Text, [string]$Color = 'White') { Write-Host $Text -ForegroundColor $Color }

function Step([string]$Text) { Write-Host ''; Write-Host "=== $Text ===" -ForegroundColor Cyan }

function Stop-WithHelp([string]$Text, [string[]]$Hints = @())
{
	Write-Host ''
	Write-Host "[失敗] $Text" -ForegroundColor Red
	foreach ($Hint in $Hints) { Write-Host "  ・$Hint" -ForegroundColor Yellow }
	exit 1
}

# 置き場所の確認。Android の組み立て (Gradle) は、全角文字を含む場所では必ず失敗する
function Assert-ProjectPlace
{
	$Move = 'TideWall フォルダーごと、C:\Dev\TideWall のような半角英数字だけの短い場所へ移してから、もう一度実行してください。'
	if ($Project -match '[^\x20-\x7E]')
	{
		Stop-WithHelp "フォルダーの場所に、日本語などの全角文字が入っています: $Project" @($Move, 'デスクトップやドキュメントも、日本語名のフォルダーになっていることがあります。')
	}
	if ($Project -match '\\OneDrive' -or $Project.Length -gt 90) { Say "[注意] OneDrive の中や深いフォルダーでは、途中で失敗することがあります: $Project" 'Yellow'; Say "  $Move" 'Yellow' }
}

# Unreal Engine 5.9 のフォルダー。環境変数 TW_ENGINE があればそれを優先する
function Find-Engine
{
	$Places = @()
	if ($env:TW_ENGINE) { $Places += $env:TW_ENGINE.Trim('" ') }
	try { $Places += (Get-ItemProperty -Path 'HKLM:\SOFTWARE\EpicGames\Unreal Engine\5.9' -ErrorAction Stop).InstalledDirectory } catch { }
	if ($env:ProgramData)
	{
		$List = Join-Path $env:ProgramData 'Epic\UnrealEngineLauncher\LauncherInstalled.dat'
		if (Test-Path -LiteralPath $List)
		{
			try
			{
				$Installed = Get-Content -LiteralPath $List -Raw -Encoding UTF8 | ConvertFrom-Json
				foreach ($Item in $Installed.InstallationList) { if ($Item.AppName -eq 'UE_5.9') { $Places += $Item.InstallLocation } }
			}
			catch { }
		}
	}
	$Places += 'C:\Program Files\Epic Games\UE_5.9', 'D:\Program Files\Epic Games\UE_5.9', 'D:\Epic Games\UE_5.9', 'E:\Epic Games\UE_5.9'
	foreach ($Place in $Places)
	{
		# Join-Path は、無いドライブ (D: など) を渡すとエラーで止まる。文字列のままつなぐ
		if ($Place -and (Test-Path -LiteralPath "$Place\Engine\Build\BatchFiles\Build.bat")) { return $Place }
	}
	Stop-WithHelp 'Unreal Engine 5.9 が見つかりません。' @(
		'Epic Games Launcher の [Unreal Engine] > [ライブラリ] で 5.9 をインストールしてください。',
		'別の場所に入れた場合は、環境変数 TW_ENGINE に UE_5.9 フォルダーの場所を設定してください。')
}

# 引数をそのままの形で渡して実行し、終了コードを返す (PowerShell 5.1 は引用符を崩すため)
function Invoke-Tool([string]$File, [string]$Arguments)
{
	$Info = New-Object System.Diagnostics.ProcessStartInfo
	$Info.UseShellExecute = $false
	$Info.WorkingDirectory = $Project
	if ($File -like '*.bat')
	{
		$Info.FileName = 'cmd.exe'
		$Info.Arguments = "/d /s /c `"`"$File`" $Arguments`""
	}
	else
	{
		$Info.FileName = $File
		$Info.Arguments = $Arguments
	}
	$Process = [System.Diagnostics.Process]::Start($Info)
	$Process.WaitForExit()
	return $Process.ExitCode
}

# エディターが開いたままだと DLL を書き換えられない
function Assert-EditorClosed
{
	while (Get-Process -Name 'UnrealEditor' -ErrorAction SilentlyContinue)
	{
		Say 'Unreal Editor が開いています。保存して閉じてから Enter キーを押してください。' 'Yellow'
		[void](Read-Host)
	}
}

function Build-Editor([string]$Engine)
{
	Step 'C++ をコンパイルしています (初回は 5〜15 分)'
	$Code = Invoke-Tool (Join-Path $Engine 'Engine\Build\BatchFiles\Build.bat') "TideWallEditor Win64 Development -Project=`"$ProjectFile`" -WaitMutex"
	if ($Code -ne 0)
	{
		Stop-WithHelp "C++ のコンパイルに失敗しました (コード $Code)。" @(
			'Visual Studio 2022 (17.14 以降) か 2026 に [C++ によるゲーム開発] が入っているか確かめてください。',
			'Windows SDK 10.0.22621 以降が必要です。',
			'上に出ている最初の error の行が原因です。')
	}
}

# 素材とレベルを作る。結果は Saved/TideWall/build_result.txt の 1 行目 (OK / WARN / ERROR) で判断する
function Build-Content([string]$Engine, [string]$Mode)
{
	$Result = Join-Path $Project 'Saved/TideWall/build_result.txt'
	if (Test-Path -LiteralPath $Result) { Remove-Item -LiteralPath $Result }
	$Code = Invoke-Tool (Join-Path $Engine 'Engine\Binaries\Win64\UnrealEditor-Cmd.exe') "`"$ProjectFile`" -ExecutePythonScript=`"tw_cli.py`" -TWMode=$Mode -unattended -nosplash -stdout"
	if (-not (Test-Path -LiteralPath $Result))
	{
		Stop-WithHelp "素材の構築が途中で止まりました (コード $Code)。" @(
			'もう一度実行すると、終わったところの続きから始まります。',
			"記録: $(Join-Path $Project 'Saved/Logs')")
	}
	$Lines = @(Get-Content -LiteralPath $Result -Encoding UTF8)
	$Problems = @($Lines | Where-Object { $_ -match '^(error|warning) ' })
	foreach ($Line in ($Problems | Select-Object -First 20))
	{
		if ($Line -like 'error *') { Say $Line 'Red' } else { Say $Line 'Yellow' }
	}
	if ($Problems.Count -gt 20) { Say "ほか $($Problems.Count - 20) 件: $Result" 'Yellow' }
	return $Lines[0].Trim()
}

# いちばん新しい APK。AFS_ で始まるものは転送用の補助アプリで、ゲームではない
function Find-Apk
{
	$Folder = Join-Path $PackageFolder 'Quest3'
	if (-not (Test-Path -LiteralPath $Folder)) { return $null }
	return Get-ChildItem -LiteralPath $Folder -Recurse -Filter '*.apk' | Where-Object { $_.Name -notlike 'AFS_*' } | Sort-Object LastWriteTime -Descending | Select-Object -First 1
}

function Test-LevelExists { return (Test-Path -LiteralPath (Join-Path $Project 'Content/TideWall/Maps/L_Hohenwehr.umap')) }
