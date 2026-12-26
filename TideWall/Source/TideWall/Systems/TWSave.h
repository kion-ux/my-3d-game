// 設定と記録の保存
#pragma once

#include "GameFramework/SaveGame.h"
#include "TWSave.generated.h"

/** 手ほどきの項目。実際にできたら UTWSave::Lessons に立てる */
namespace ETWLesson
{
	enum Type : int32 { Draw = 1, Shoot = 2, Reload = 4, Hook = 8, Basic = 15, Wall = 16, All = 31 };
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
	UPROPERTY() bool bHighQuality = true;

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
