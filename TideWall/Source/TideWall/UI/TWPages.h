// 表示板の割り付け。ゲームの世界に触れず、渡された値だけから FTWCanvasModel を組み立てる
#pragma once

#include "UI/TWCanvas.h"

/** 表示板で使う色はこれだけ */
namespace TWInk
{
	FLinearColor Ink(float Opacity = 0.88f);    // 地
	FLinearColor Raised();                      // ボタン・枠
	FLinearColor Paper();                       // 主な文字
	FLinearColor Dim();                         // 添え字
	FLinearColor Teal();
	FLinearColor Brass();
	FLinearColor Warning();
}

struct FTWWristView
{
	int32 Health = 100;
	// --- 握っている銃
	bool bGun = false;
	FString Gun;
	int32 Mag = 0;                              // 弾倉。回転式では入っている実包
	int32 Chamber = -1;                         // 薬室 0/1。回転式は -1
	bool bNoMag = false;
	bool bOpen = false;                         // 遊底や回転弾倉が開いたまま
	bool bLow = false;
	int32 Reserve = 0;
	// --- 任務
	FText Objective;
	bool bGoal = false;
	int32 GoalAngle = 0;                        // 今向いている方が 0、時計回りの度
	int32 GoalMetres = 0;
	int32 GoalLevel = 0;                        // 1=上 -1=下
	int32 Wave = 0;                             // 0 なら出さない
	int32 Valves = -1;                          // ボスの残り弁。負なら出さない
	int32 Score = 0;
	int32 Rank = 0;
	// --- 集中と空中の一跳び
	int32 Focus = 0;                            // ゲージ。2 % 刻みの 0..50
	bool bFocusOn = false;
	bool bFocusReady = false;                   // 今押せば入れる
	int32 Dashes = 0;
	int32 DashMax = 0;

	uint32 Hash() const;
};

/** 倒した敵の近くに短く出る技名と段位 */
struct FTWTrickView
{
	FText Name;                                 // 空なら段位が上がったことだけを出す
	int32 Rank = 0;
	int32 Gauge = 0;                            // 次の段位まで。5 % 刻みの 0..20
	bool bRankUp = false;
};

struct FTWCaptionView
{
	FText Line;
	FLinearColor LineColor = FLinearColor::White;
	int32 Points = 0;                           // 0 なら加点を出さない
	int32 Percent = 100;                        // 倍率
	uint32 Style = 0;
	int32 Chain = 0;
	int32 Fade = 4;                             // 加点の濃さ 0..4。薄れる間だけ描き直す

	bool IsEmpty() const { return Line.IsEmpty() && Points <= 0; }
	uint32 Hash() const;
};

/** ボタンの番号。連番のものは番号に行や見出しの番号を足す */
namespace ETWMenuId
{
	enum Type : int32
	{
		Resume = 1, Start, Practice, Settings, Help, Recenter, Retry, Hub, Again, Quit, Back, Loadout,
		Tab = 20,                               // + 見出し
		Less = 40,                              // + 行
		More = 60,
		Gear = 80,                              // + 場所 x 2 + 候補
		GearSet = 100                           // + 組
	};
}

struct FTWMenuButton
{
	int32 Id = 0;
	FVector2D Pos = FVector2D::ZeroVector;
	FVector2D Size = FVector2D::ZeroVector;
	FText Label;
	bool bMain = false;                         // その頁で一番押してほしいもの
	bool bEnabled = true;
};

struct FTWMenuRow
{
	FText Label;
	FText Value;
	double Fill = -1.0;                         // 0..1 なら目盛りも出す
	bool bEnabled = true;
};

/** 装備の候補 1 つ */
struct FTWMenuGear
{
	FText Name;
	FText Note;
	bool bChosen = false;
};

struct FTWMenuView
{
	int32 Hover = INDEX_NONE;
	int32 Armed = INDEX_NONE;                   // もう一度押すと実行するボタン
	bool bFlat = false;
	bool bInHub = true;                         // まだ出撃していない
	bool bBossDown = false;                     // 倒れたが、ボスも沈んだ
	FText Objective;
	int32 Score = 0;
	int32 Rank = 0;
	int32 Kills = 0;
	int32 Deaths = 0;
	double Seconds = 0.0;
	bool bNewBest = false;
	bool bNovice = false;                       // まだ基本の手ほどきを終えていない
	int32 BestScore = 0;
	int32 BestRank = -1;
	double BestSeconds = 0.0;
	int32 Tab = 0;
	TArray<FTWMenuRow> Rows;
	// --- 装備
	TArray<FTWMenuGear> Gear;                   // 右腰・左腰・右肩・左肩・手榴弾の順に 2 つずつ
	int32 GearSet = INDEX_NONE;                 // 今の組み合わせが、どの組と同じか
	FText Places;                               // 操作説明に出す「武器の場所」
	FText Digits;                               // 確認用モードの数字キー
};

namespace TWPages
{
	void Wrist(const FTWWristView& View, FTWCanvasModel& Out);
	void Caption(const FTWCaptionView& View, FTWCanvasModel& Out);
	void Trick(const FTWTrickView& View, FTWCanvasModel& Out);

	// メニューの各頁。Buttons の矩形はそのまま当たり判定になる
	void Title(const FTWMenuView& View, FTWCanvasModel& Out, TArray<FTWMenuButton>& Buttons);
	void Settings(const FTWMenuView& View, FTWCanvasModel& Out, TArray<FTWMenuButton>& Buttons);
	void Loadout(const FTWMenuView& View, FTWCanvasModel& Out, TArray<FTWMenuButton>& Buttons);
	void Pause(const FTWMenuView& View, FTWCanvasModel& Out, TArray<FTWMenuButton>& Buttons);
	void Failed(const FTWMenuView& View, FTWCanvasModel& Out, TArray<FTWMenuButton>& Buttons);
	void Result(const FTWMenuView& View, FTWCanvasModel& Out, TArray<FTWMenuButton>& Buttons);
	void Help(const FTWMenuView& View, FTWCanvasModel& Out, TArray<FTWMenuButton>& Buttons);

	const TCHAR* RankLetter(int32 Rank);
}
