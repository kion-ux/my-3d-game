# C++ のコンパイル、素材とレベルの構築、エディターの起動
param([switch]$NoEditor)
. (Join-Path $PSScriptRoot 'Common.ps1')

Assert-ProjectPlace
$Engine = Find-Engine
Say "Unreal Engine: $Engine"
Assert-EditorClosed
Build-Editor $Engine

Step '素材とレベルを作っています (初回は 20〜60 分)'
Say 'Unreal Editor の画面が自動で開き、終わると閉じます。触らずにお待ちください。'
Say 'シェーダーの準備中は、文字が数分止まって見えることがあります。途中で閉じても、次は続きから始まります。'
$Head = Build-Content $Engine 'all'
$Record = Join-Path $Project 'Saved/TideWall/build.log'
if (-not (Test-LevelExists)) { Stop-WithHelp 'レベルを作れませんでした。' @("上の赤い行と $Record を確かめてください。") }

$Result = 0
if ($Head -eq 'ERROR')
{
	# レベルはあるので中は見られる。ただし成功とは扱わない
	Step '問題が残っています'
	Say "レベルはできましたが、一部の素材に問題があります。上の赤い行と $Record を確かめてください。" 'Red'
	$Result = 1
}
else { Step '準備ができました' }
if (-not $NoEditor)
{
	Say 'エディターを開きます。Quest 3 を Link でつなぎ、再生ボタン横の一覧から [VR プレビュー] を選ぶと遊べます。' 'Green'
	Start-Process -FilePath (Join-Path $Engine 'Engine\Binaries\Win64\UnrealEditor.exe') -ArgumentList "`"$ProjectFile`""
}
exit $Result
