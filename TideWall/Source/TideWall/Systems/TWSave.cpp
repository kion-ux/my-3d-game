// 設定と記録の保存
#include "Systems/TWSave.h"

#include "Kismet/GameplayStatics.h"
#include "TideWall.h"

namespace
{
	const TCHAR* const TWSave_Slot = TEXT("TideWall");

	float TWSave_Range(float Value, float Min, float Max, float Default)
	{
		return FMath::IsFinite(Value) ? FMath::Clamp(Value, Min, Max) : Default;
	}

	/** 壊れた値や古い版の値で操作不能にならないようにする */
	void TWSave_Clamp(UTWSave& Save)
	{
		Save.Vignette = TWSave_Range(Save.Vignette, 0.0f, 1.0f, 0.45f);
		Save.SnapAngle = TWSave_Range(Save.SnapAngle, 0.0f, 90.0f, 45.0f);
		Save.SmoothTurnSpeed = TWSave_Range(Save.SmoothTurnSpeed, 45.0f, 270.0f, 130.0f);
		Save.SeatedOffset = TWSave_Range(Save.SeatedOffset, 0.0f, 90.0f, 45.0f);
		Save.GunPitch = TWSave_Range(Save.GunPitch, -30.0f, 30.0f, 0.0f);
		Save.Haptics = TWSave_Range(Save.Haptics, 0.0f, 1.0f, 1.0f);
		Save.Volume = TWSave_Range(Save.Volume, 0.0f, 1.0f, 1.0f);
		Save.MusicVolume = TWSave_Range(Save.MusicVolume, 0.0f, 1.0f, 0.6f);
		Save.Difficulty = FMath::Clamp(Save.Difficulty, 0, 2);
		Save.ReloadAssist = FMath::Clamp(Save.ReloadAssist, 0, 1);
		Save.BestScore = FMath::Max(Save.BestScore, 0);
		Save.BestRank = FMath::Clamp(Save.BestRank, -1, 4);
		Save.BestTime = TWSave_Range(Save.BestTime, 0.0f, 360000.0f, 0.0f);
		Save.Clears = FMath::Max(Save.Clears, 0);
		Save.Lessons &= ETWLesson::All;
	}
}

UTWSave* UTWSave::Load()
{
	UTWSave* Save = nullptr;
	if (UGameplayStatics::DoesSaveGameExist(TWSave_Slot, 0))
	{
		Save = Cast<UTWSave>(UGameplayStatics::LoadGameFromSlot(TWSave_Slot, 0));
		if (Save == nullptr)
		{
			UE_LOG(LogTideWall, Warning, TEXT("保存データを読めません。初期設定で始めます"));
		}
	}
	if (Save == nullptr)
	{
		Save = Cast<UTWSave>(UGameplayStatics::CreateSaveGameObject(UTWSave::StaticClass()));
	}
	if (Save == nullptr)
	{
		Save = NewObject<UTWSave>();
	}
	TWSave_Clamp(*Save);
	return Save;
}

void UTWSave::Store()
{
	TWSave_Clamp(*this);
	if (!UGameplayStatics::SaveGameToSlot(this, TWSave_Slot, 0))
	{
		UE_LOG(LogTideWall, Warning, TEXT("設定を保存できませんでした"));
	}
}
