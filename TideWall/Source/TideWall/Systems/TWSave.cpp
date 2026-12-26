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
		Save.BestRank = FMath::Clamp(Save.BestRank, -1, 5);
		Save.BestTime = TWSave_Range(Save.BestTime, 0.0f, 360000.0f, 0.0f);
		Save.Clears = FMath::Max(Save.Clears, 0);
		Save.Lessons &= ETWLesson::All;
		TWLoadout::Fix(Save.Loadout);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 装備の組み合わせ

FName TWLoadout::Choice(int32 Place, int32 Pick)
{
	static const FName Table[Num][2] = {
		{ FName(TEXT("H5")), FName(TEXT("P9")) },
		{ FName(TEXT("P9")), FName(TEXT("R44")) },
		{ FName(TEXT("L8")), FName(TEXT("C57")) },
		{ FName(TEXT("T1")), FName(TEXT("S12")) },
		{ FName(TEXT("V4")), FName(TEXT("G3")) },
	};
	return Table[FMath::Clamp(Place, 0, Num - 1)][Pick != 0 ? 1 : 0];
}

FName TWLoadout::Preset(int32 Set, int32 Place)
{
	return Choice(Place, Set != 0 ? 1 : 0);     // 表の左の列が近未来、右の列が正統派
}

void TWLoadout::Fix(TArray<FName>& Loadout)
{
	const bool bFresh = Loadout.Num() != Num;
	Loadout.SetNum(Num);
	for (int32 Place = 0; Place < Num; ++Place)
	{
		if (bFresh || (Loadout[Place] != Choice(Place, 0) && Loadout[Place] != Choice(Place, 1)))
		{
			Loadout[Place] = Preset(0, Place);
		}
	}
	Put(Loadout, 0, Loadout[0]);
}

void TWLoadout::Put(TArray<FName>& Loadout, int32 Place, FName Id)
{
	if (Loadout.Num() != Num || Place < 0 || Place >= Num || (Id != Choice(Place, 0) && Id != Choice(Place, 1)))
	{
		return;
	}
	Loadout[Place] = Id;
	for (int32 Other = 0; Other < Num; ++Other)
	{
		if (Other != Place && Loadout[Other] == Id)
		{
			Loadout[Other] = Choice(Other, 0) == Id ? Choice(Other, 1) : Choice(Other, 0);
		}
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
