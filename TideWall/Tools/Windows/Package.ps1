# Quest 3 用の APK を作る
. (Join-Path $PSScriptRoot 'Common.ps1')

Assert-ProjectPlace
$Engine = Find-Engine
Say "Unreal Engine: $Engine"
Assert-EditorClosed
if (-not (Test-LevelExists))
{
	Stop-WithHelp 'レベルがまだありません。' @('先に [1_プロジェクトを準備.bat] を実行してください。')
}
if (-not (Test-Path -LiteralPath (Join-Path $Project 'Saved/TideWall/build_result.txt')))
{
	# レベルのファイルは組み立ての最初に空で作られるので、あるだけでは完成と言えない
	Stop-WithHelp '素材とレベルの構築が、途中で止まったままです。' @('[1_プロジェクトを準備.bat] をもう一度実行してください。続きから始まります。')
}
foreach ($Name in 'ANDROID_HOME', 'NDKROOT', 'JAVA_HOME')
{
	$Value = [Environment]::GetEnvironmentVariable($Name)
	if (-not $Value -or -not (Test-Path -LiteralPath $Value))
	{
		Say "[注意] 環境変数 $Name が見つかりません。Android の準備がまだなら、次を実行して PC を再起動してください:" 'Yellow'
		Say "  $(Join-Path $Engine 'Engine\Extras\Android\SetupAndroid.bat')" 'Yellow'
	}
	elseif ($Name -ne 'JAVA_HOME' -and $Value -match '[^\x21-\x7E]')
	{
		Say "[注意] $Name の場所に日本語か空白が入っています: $Value" 'Yellow'
		Say '  APK を作れないときは、Android Studio の SDK Manager で SDK の場所を C:\Android\Sdk などへ変えてください。' 'Yellow'
	}
}

Step 'APK を作っています (初回は 30〜90 分)'
$Output = Join-Path $PackageFolder 'Quest3'
$Code = Invoke-Tool (Join-Path $Engine 'Engine\Build\BatchFiles\RunUAT.bat') "BuildCookRun -project=`"$ProjectFile`" -noP4 -utf8output -platform=Android -cookflavor=ASTC -clientconfig=Development -build -cook -stage -package -pak -iostore -compressed -archive -archivedirectory=`"$Output`""
if ($Code -ne 0)
{
	Stop-WithHelp "APK を作れませんでした (コード $Code)。" @(
		'SDK / NDK / JDK の行が赤いとき: SetupAndroid.bat をもう一度実行し、ライセンスに y と答えて PC を再起動してください。',
		'Android が選べないとき: Epic Games Launcher の 5.9 の [オプション] で Android に印を付けてください。',
		'それ以外: 上に出ている最初の ERROR の行が原因です。')
}
# 変更が無ければ前の APK がそのまま使われ、日付は古いままになる
$Apk = Find-Apk
if (-not $Apk) { Stop-WithHelp "APK が $Output にありません。" }
Step '完成しました'
Say "$($Apk.FullName) ($([int]($Apk.Length / 1MB)) MB)" 'Green'
Say '次は Quest 3 を USB でつないで [3_Quest3に入れて起動.bat] を実行してください。'
exit 0
