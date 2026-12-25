# Quest 3 用の APK を作る
. (Join-Path $PSScriptRoot 'Common.ps1')

$Engine = Find-Engine
Say "Unreal Engine: $Engine"
Assert-EditorClosed
if (-not (Test-LevelExists))
{
	Stop-WithHelp 'レベルがまだありません。' @('先に [1_プロジェクトを準備.bat] を実行してください。')
}
foreach ($Name in 'ANDROID_HOME', 'NDKROOT', 'JAVA_HOME')
{
	$Value = [Environment]::GetEnvironmentVariable($Name)
	if (-not $Value -or -not (Test-Path -LiteralPath $Value))
	{
		Say "[注意] 環境変数 $Name が見つかりません。Android の準備がまだなら、次を実行して PC を再起動してください:" 'Yellow'
		Say "  $(Join-Path $Engine 'Engine\Extras\Android\SetupAndroid.bat')" 'Yellow'
	}
}

Step 'APK を作っています (初回は 30〜90 分)'
$Output = Join-Path $PackageFolder 'Quest3'
$Started = Get-Date
$Code = Invoke-Tool (Join-Path $Engine 'Engine\Build\BatchFiles\RunUAT.bat') "BuildCookRun -project=`"$ProjectFile`" -noP4 -utf8output -platform=Android -cookflavor=ASTC -clientconfig=Development -build -cook -stage -package -pak -iostore -compressed -archive -archivedirectory=`"$Output`""
if ($Code -ne 0)
{
	Stop-WithHelp "APK を作れませんでした (コード $Code)。" @(
		'SDK / NDK / JDK の行が赤いとき: SetupAndroid.bat をもう一度実行し、ライセンスに y と答えて PC を再起動してください。',
		'Android が選べないとき: Epic Games Launcher の 5.9 の [オプション] で Android に印を付けてください。',
		'それ以外: 上に出ている最初の ERROR の行が原因です。')
}
$Apk = Get-ChildItem -LiteralPath $Output -Recurse -Filter '*.apk' | Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $Apk -or $Apk.LastWriteTime -lt $Started) { Stop-WithHelp "新しい APK が $Output にありません。" }
Step '完成しました'
Say "$($Apk.FullName) ($([int]($Apk.Length / 1MB)) MB)" 'Green'
Say '次は Quest 3 を USB でつないで [3_Quest3に入れて起動.bat] を実行してください。'
exit 0
