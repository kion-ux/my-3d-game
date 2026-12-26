// 設定と記録の保存
#pragma once

#include "GameFramework/SaveGame.h"
#include "TWSave.generated.h"

/** 手ほどきの項目。実際にできたら UTWSave::Lessons に立てる */
namespace ETWLesson
{
	enum Type : int32 { Draw = 1, Shoot = 2, Reload = 4, Hook = 8, Basic = 15, Wall = 16, Dash = 32, Focus = 64, Kick = 128, All = 255 };
}

/** 腰と背中に着ける武器の組み合わせ。並びは 右腰・左腰・右肩・左肩・手榴弾 */
namespace TWLoadout
{
	constexpr int32 Num = 5;
	constexpr int32 Presets = 2;                // 0=近未来 1=正統派
	/** 場所 Place に着けられる 2 つのうちの Pick 番目 */
	FName Choice(int32 Place, int32 Pick);
	FName Preset(int32 Set, int32 Place);
	/** 壊れた値・古い版の値を直す。空なら近未来の一式。同じ武器は 2 つ持たない */
	void Fix(TArray<FName>& Loadout);
	/** Place に Id を着ける。ほかの場所にあれば、そちらを空いた方へ替える */
	void Put(TArray<FName>& Loadout, int32 Place, FName Id);
}

UCLASS()
class TIDEWALL_API UTWSave : public USaveGame
{
	GENERATED_BODY()

public:
	// --- 快適さ
	/** 0=なし 1=強い。高速移動中に視野の縁を暗くする */
	UPROPERTY() float Vignette = 0.45f;
	/** 0 なら滑らかに回る。それ以外は 1 回の角度 */
	UPROPERTY() float SnapAngle = 45.0f;
	UPROPERTY() float SmoothTurnSpeed = 130.0f;
	/** スティックの「前」を頭ではなく左手の向きにする */
	UPROPERTY() bool bHandOriented = false;
	UPROPERTY() bool bSeated = false;
	UPROPERTY() float SeatedOffset = 45.0f;
	UPROPERTY() bool bLeftHanded = false;
	/** 銃の角度の好み(度) */
	UPROPERTY() float GunPitch = 0.0f;
	UPROPERTY() float Haptics = 1.0f;
	UPROPERTY() float Volume = 1.0f;
	UPROPERTY() float MusicVolume = 0.6f;
	UPROPERTY() int32 Difficulty = 1;
	/** 1 なら弾倉交換を手助けする(吸い付きを広げ、薬室への装填を自動にする) */
	UPROPERTY() int32 ReloadAssist = 0;
	/** 間一髪で避けたとき、集中が自動で始まる */
	UPROPERTY() bool bAutoFocus = true;
	UPROPERTY() bool bHighQuality = true;
	/** 装備。TWLoadout の並び。保存に無ければ読み込み時に近未来の一式が入る */
	UPROPERTY() TArray<FName> Loadout;

	// --- 記録
	UPROPERTY() int32 BestScore = 0;
	UPROPERTY() int32 BestRank = -1;
	UPROPERTY() float BestTime = 0.0f;
	UPROPERTY() int32 Clears = 0;
	/** 身に付けた動作 (ETWLesson)。済んだものは二度と教えない */
	UPROPERTY() int32 Lessons = 0;

	static UTWSave* Load();
	void Store();
};
