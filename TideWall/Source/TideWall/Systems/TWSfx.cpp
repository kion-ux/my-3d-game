// 効果音。名前だけで鳴らし、変種と音程の揺らぎを自動で選ぶ
#include "Systems/TWSfx.h"

#include "Camera/PlayerCameraManager.h"
#include "Components/AudioComponent.h"
#include "Components/SceneComponent.h"
#include "Engine/Attenuation.h"
#include "Engine/World.h"
#include "GameFramework/Actor.h"
#include "Kismet/GameplayStatics.h"
#include "Sound/SoundAttenuation.h"
#include "Sound/SoundBase.h"
#include "Sound/SoundWave.h"
#include "Subsystems/SubsystemCollection.h"
#include "Systems/TWAssets.h"
#include "TideWall.h"

namespace
{
	constexpr int32 TWSfx_MaxVariants = 8;
	constexpr int32 TWSfx_MaxBurst = 24;
	constexpr double TWSfx_BurstWindow = 0.1;
	/** 0 にすると止まってしまう実装があるので、聞こえない小ささで残す */
	constexpr float TWSfx_Silence = 0.0001f;

	/** 初めて鳴らす瞬間に読み込みで引っ掛からないよう、開始時に読んでおく音 */
	const TCHAR* const TWSfx_Preload[] =
	{
		TEXT("S_P9_Fire"), TEXT("S_C57_Fire"), TEXT("S_S12_Fire"), TEXT("S_R44_Fire"), TEXT("S_Tail_City"), TEXT("S_Dry"), TEXT("S_MagOut"), TEXT("S_MagIn"),
		TEXT("S_SlideBack"), TEXT("S_SlideFwd"), TEXT("S_BoltBack"), TEXT("S_BoltFwd"), TEXT("S_PumpBack"), TEXT("S_PumpFwd"), TEXT("S_ShellIn"), TEXT("S_CylOpen"),
		TEXT("S_CylClose"), TEXT("S_RoundIn"), TEXT("S_Eject"), TEXT("S_Hammer"), TEXT("S_Selector"), TEXT("S_Casing"), TEXT("S_Hull"), TEXT("S_Draw"),
		TEXT("S_Holster"), TEXT("S_Grab"), TEXT("S_Knife_Swing"), TEXT("S_Knife_Hit"), TEXT("S_Knife_Stick"), TEXT("S_Grenade_Pin"), TEXT("S_Explosion"),
		TEXT("S_Hook_Fire"), TEXT("S_Hook_Stone"), TEXT("S_Hook_Wood"), TEXT("S_Hook_Metal"), TEXT("S_Hook_Miss"), TEXT("S_Hook_Release"), TEXT("S_Rope_Creak"), TEXT("S_Yank"),
		TEXT("S_Step_Stone"), TEXT("S_Step_Wood"), TEXT("S_Step_Roof"), TEXT("S_Step_Metal"), TEXT("S_Step_Water"), TEXT("S_Land_Soft"), TEXT("S_Land_Hard"), TEXT("S_Jump"),
		TEXT("S_WallRun"), TEXT("S_Mantle"), TEXT("S_Imp_Stone"), TEXT("S_Imp_Wood"), TEXT("S_Imp_Metal"), TEXT("S_Imp_Plaster"), TEXT("S_Imp_Water"), TEXT("S_Whiz"),
		TEXT("S_Drone_Alert"), TEXT("S_Charge"), TEXT("S_Bolt_Fire"), TEXT("S_Bolt_Hit"), TEXT("S_Sentinel_Step"), TEXT("S_Sentinel_Alert"), TEXT("S_Crawler_Leap"),
		TEXT("S_Enemy_Hit"), TEXT("S_Enemy_Weak"), TEXT("S_Enemy_Death"), TEXT("S_Steam"), TEXT("S_Lever"), TEXT("S_Target"), TEXT("S_UI_Hover"), TEXT("S_UI_Click"),
		TEXT("S_UI_Confirm"), TEXT("S_UI_Fail"), TEXT("S_Rank_Up"), TEXT("S_Wave"), TEXT("S_Hurt"), TEXT("S_Low"), TEXT("S_Heal"),
		TEXT("S_Bell"), TEXT("S_Gulls"), TEXT("S_Lift_Stop"), TEXT("S_Boss_Horn"), TEXT("S_Boss_Step"), TEXT("S_Boss_Steam"), TEXT("S_Boss_Death"),
		TEXT("S_Dash"), TEXT("S_AirJump"), TEXT("S_Focus_In"), TEXT("S_Focus_Out"), TEXT("S_Focus_Loop"), TEXT("S_Dodge"), TEXT("S_Deflect"), TEXT("S_Kick"), TEXT("S_Trick"),
		TEXT("S_Rank_S"), TEXT("S_Rank_SS"), TEXT("S_H5_Fire"), TEXT("S_H5_Lock"), TEXT("S_L8_Charge"), TEXT("S_L8_Fire"), TEXT("S_CellIn"), TEXT("S_CellOut"),
		TEXT("S_T1_Draw"), TEXT("S_T1_Swing"), TEXT("S_T1_Hit"), TEXT("S_T1_Wave"), TEXT("S_T1_Hum_Loop"), TEXT("S_V4_Arm"), TEXT("S_V4_Pull_Loop"), TEXT("S_V4_Implode"),
		// 途中から流れる続きの音と音楽
		TEXT("M_Style_Loop"), TEXT("S_Alarm_Loop"), TEXT("S_Drone_Loop"), TEXT("S_Crawler_Loop"), TEXT("M_Combat_Loop"), TEXT("M_Boss_Loop"), TEXT("M_Victory")
	};

	/** 続けて鳴らす音は、音量 0 や遠くにいる間も止めずに進める(後から音量を上げるため) */
	void TWSfx_PrepareLoop(USoundBase& Sound)
	{
		Sound.VirtualizationMode = EVirtualizationMode::PlayWhenSilent;
		if (USoundWave* const Wave = Cast<USoundWave>(&Sound))
		{
			Wave->bLooping = true;
		}
	}
}

void UTWSfx::Initialize(FSubsystemCollectionBase& Collection)
{
	Super::Initialize(Collection);
	TWAssets::ForgetMissing();
	Rng = FTWRandom(20250607u);
	const UWorld* const W = GetWorld();
	if (W != nullptr && W->IsGameWorld())
	{
		for (const TCHAR* const Name : TWSfx_Preload)
		{
			Pick(Name);
		}
	}
}

USoundBase* UTWSfx::Pick(const TCHAR* Name)
{
	if (Name == nullptr || *Name == 0)
	{
		return nullptr;
	}
	// Variants: -1=無い 0=その名前のまま 1 以上=変種の数
	const FName Key(Name);
	const int32* const Known = Variants.Find(Key);
	int32 Count = Known != nullptr ? *Known : -1;
	if (Known == nullptr)
	{
		if (USoundBase* const Exact = TWAssets::Sound(Name))
		{
			Cache.Add(Key, Exact);
			Count = 0;
		}
		else
		{
			for (int32 I = 1; I <= TWSfx_MaxVariants; ++I)
			{
				USoundBase* const One = TWAssets::Sound(FString::Printf(TEXT("%s_%d"), Name, I));
				if (One == nullptr)
				{
					break;
				}
				// FName の番号は表示より 1 大きい。文字列を組まずに "_1" "_2" … を引ける
				Cache.Add(FName(Name, I + 1), One);
				Count = I;
			}
			if (Count < 0)
			{
				UE_LOG(LogTideWall, Warning, TEXT("音がありません: %s"), Name);
			}
		}
		Variants.Add(Key, Count);
	}
	if (Count < 0)
	{
		return nullptr;
	}
	const TObjectPtr<USoundBase>* const Found = Cache.Find(Count == 0 ? Key : FName(Name, Rng.Index(Count) + 2));
	return Found != nullptr ? Found->Get() : nullptr;
}

USoundAttenuation* UTWSfx::FalloffFor(float Radius)
{
	const float Far = FMath::Clamp(Radius, 200.0f, 100000.0f);
	const int32 Key = FMath::RoundToInt32(Far / 100.0f);
	if (const TObjectPtr<USoundAttenuation>* const Known = Falloff.Find(Key))
	{
		return Known->Get();
	}
	USoundAttenuation* const Made = NewObject<USoundAttenuation>(this);
	FSoundAttenuationSettings& S = Made->Attenuation;
	const float Inner = Far * 0.06f;
	S.bAttenuate = true;
	S.bSpatialize = true;
	S.DistanceAlgorithm = EAttenuationDistanceModel::NaturalSound;
	S.dBAttenuationAtMax = -60.0f;
	S.AttenuationShape = EAttenuationShape::Sphere;
	S.AttenuationShapeExtents = FVector(static_cast<double>(Inner), 0.0, 0.0);
	S.FalloffDistance = Far - Inner;
	// 遠い音はこもらせる。距離感が付き、細かい高音の処理も減る
	S.bAttenuateWithLPF = true;
	S.LPFRadiusMin = Far * 0.2f;
	S.LPFRadiusMax = Far;
	S.LPFFrequencyAtMin = 20000.0f;
	S.LPFFrequencyAtMax = 2500.0f;
	Falloff.Add(Key, Made);
	return Made;
}

bool UTWSfx::MayPlay()
{
	const UWorld* const W = GetWorld();
	if (W == nullptr || !W->IsGameWorld() || W->bIsTearingDown)
	{
		return false;
	}
	const double Now = W->GetRealTimeSeconds();
	if (Now - BurstStart > TWSfx_BurstWindow || Now < BurstStart)
	{
		BurstStart = Now;
		BurstCount = 0;
	}
	return ++BurstCount <= TWSfx_MaxBurst;
}

void UTWSfx::Play(const TCHAR* Name, const FVector& At, float Volume, float Pitch, float Radius)
{
	if (Volume * Master < 0.002f || At.ContainsNaN())
	{
		return;
	}
	const UWorld* const W = GetWorld();
	const APlayerCameraManager* const View = W != nullptr ? UGameplayStatics::GetPlayerCameraManager(this, 0) : nullptr;
	if (View != nullptr && FVector::DistSquared(View->GetCameraLocation(), At) > FMath::Square(static_cast<double>(Radius)))
	{
		return;     // 届かない音で同時発音の枠を使わない
	}
	if (!MayPlay())
	{
		return;
	}
	if (USoundBase* const Sound = Pick(Name))
	{
		const float Gain = static_cast<float>(FMath::Pow(10.0, Rng.Range(-1.5, 1.5) / 20.0));
		const float Bend = static_cast<float>(Rng.Range(0.96, 1.04));
		UGameplayStatics::PlaySoundAtLocation(this, Sound, At, FRotator::ZeroRotator, Volume * Master * Gain, Pitch * Bend, 0.0f, FalloffFor(Radius), nullptr, nullptr, nullptr);
	}
}

void UTWSfx::Play2D(const TCHAR* Name, float Volume, float Pitch)
{
	if (Volume * Master < 0.002f || !MayPlay())
	{
		return;
	}
	if (USoundBase* const Sound = Pick(Name))
	{
		UGameplayStatics::PlaySound2D(this, Sound, Volume * Master, Pitch, 0.0f, nullptr, nullptr, true);
	}
}

UAudioComponent* UTWSfx::Loop(const TCHAR* Name, USceneComponent* Attach, float Volume, float Radius)
{
	const UWorld* const W = GetWorld();
	if (W == nullptr || !W->IsGameWorld() || W->bIsTearingDown || Attach == nullptr)
	{
		return nullptr;
	}
	USoundBase* const Sound = Pick(Name);
	if (Sound == nullptr)
	{
		return nullptr;
	}
	TWSfx_PrepareLoop(*Sound);
	UAudioComponent* const Made = UGameplayStatics::SpawnSoundAttached(Sound, Attach, NAME_None, FVector::ZeroVector, FRotator::ZeroRotator, EAttachLocation::KeepRelativeOffset,
		true, FMath::Max(Volume, TWSfx_Silence), 1.0f, 0.0f, FalloffFor(Radius), nullptr, false);
	if (Made != nullptr)
	{
		// 呼び出し側は SetVolumeMultiplier を自由に使う。全体の音量は別のつまみ (AdjustVolume) に掛ける
		if (Master < 0.999f)
		{
			Made->AdjustVolume(0.0f, FMath::Max(Master, TWSfx_Silence));
		}
		Loops.RemoveAllSwap([](const TWeakObjectPtr<UAudioComponent>& One) { return !One.IsValid(); });
		Loops.Add(Made);
	}
	return Made;
}

void UTWSfx::Replay(UAudioComponent& Player) const
{
	Player.Play(0.0f);
	if (Master < 0.999f)
	{
		Player.AdjustVolume(0.0f, FMath::Max(Master, TWSfx_Silence));
	}
}

void UTWSfx::Music(const TCHAR* Name, float Volume)
{
	const FName Next = Name != nullptr && *Name != 0 ? FName(Name) : FName();
	const float Level = FMath::Max(Volume * Master * MusicVolume, TWSfx_Silence);
	MusicBase = Volume;
	if (Next == MusicName && (Next.IsNone() || IsValid(MusicPlayer)))
	{
		if (IsValid(MusicPlayer))
		{
			MusicPlayer->AdjustVolume(0.5f, Level);
		}
		if (IsValid(StylePlayer))
		{
			StylePlayer->AdjustVolume(0.5f, Level);
		}
		return;
	}
	MusicName = Next;
	if (IsValid(MusicPlayer))
	{
		MusicPlayer->FadeOut(1.0f, 0.0f);
	}
	if (IsValid(StylePlayer))
	{
		StylePlayer->FadeOut(1.0f, 0.0f);
	}
	MusicPlayer = nullptr;
	StylePlayer = nullptr;
	const UWorld* const W = GetWorld();
	if (Next.IsNone() || W == nullptr || !W->IsGameWorld() || W->bIsTearingDown)
	{
		return;
	}
	MusicPlayer = StartMusic(Name, Level);
	if (MusicPlayer != nullptr && Next == FName(TEXT("M_Combat_Loop")))
	{
		StylePlayer = StartMusic(TEXT("M_Style_Loop"), Level);
	}
	MixMusic();
}

UAudioComponent* UTWSfx::StartMusic(const TCHAR* Name, float Level)
{
	USoundBase* const Sound = Pick(Name);
	if (Sound == nullptr)
	{
		return nullptr;
	}
	if (FString(Name).EndsWith(TEXT("_Loop")))
	{
		TWSfx_PrepareLoop(*Sound);
	}
	UAudioComponent* const Made = UGameplayStatics::CreateSound2D(this, Sound, 1.0f, 1.0f, 0.0f, nullptr, false, true);
	if (Made != nullptr)
	{
		Made->SetUISound(true);
		Made->FadeIn(1.0f, Level);
	}
	return Made;
}

void UTWSfx::MixMusic()
{
	// 設定の音量とフェードは AdjustVolume、段位と集中は倍率。二つのつまみは互いに触らない
	const float Down = static_cast<float>(FMath::Lerp(1.0, 0.55, DuckLevel));
	const float Pitch = static_cast<float>(FMath::Lerp(1.0, 0.94, DuckLevel));
	if (IsValid(MusicPlayer))
	{
		MusicPlayer->SetVolumeMultiplier(Down);
		MusicPlayer->SetPitchMultiplier(Pitch);
	}
	if (IsValid(StylePlayer))
	{
		StylePlayer->SetVolumeMultiplier(FMath::Max(Down * static_cast<float>(StyleLevel), TWSfx_Silence));
		StylePlayer->SetPitchMultiplier(Pitch);
	}
}

void UTWSfx::Style(double Level)
{
	const double Next = FMath::Clamp(Level, 0.0, 1.0);
	if (FMath::Abs(Next - StyleLevel) > 0.004 || (Next != StyleLevel && (Next == 0.0 || Next == 1.0)))
	{
		StyleLevel = Next;
		MixMusic();
	}
}

void UTWSfx::Duck(double Alpha)
{
	const double Next = FMath::Clamp(Alpha, 0.0, 1.0);
	if (Next != DuckLevel)
	{
		DuckLevel = Next;
		MixMusic();
	}
}

void UTWSfx::SetVolumes(float InMaster, float InMusic)
{
	Master = FMath::Clamp(InMaster, 0.0f, 1.0f);
	MusicVolume = FMath::Clamp(InMusic, 0.0f, 1.0f);
	for (const TWeakObjectPtr<UAudioComponent>& One : Loops)
	{
		if (UAudioComponent* const Player = One.Get())
		{
			Player->AdjustVolume(0.1f, FMath::Max(Master, TWSfx_Silence));
		}
	}
	if (IsValid(MusicPlayer))
	{
		MusicPlayer->AdjustVolume(0.3f, FMath::Max(MusicBase * Master * MusicVolume, TWSfx_Silence));
	}
	if (IsValid(StylePlayer))
	{
		StylePlayer->AdjustVolume(0.3f, FMath::Max(MusicBase * Master * MusicVolume, TWSfx_Silence));
	}
}

const TCHAR* UTWSfx::StepName(ETWSurface Surface)
{
	switch (Surface)
	{
	case ETWSurface::Wood:
		return TEXT("S_Step_Wood");
	case ETWSurface::Roof:
		return TEXT("S_Step_Roof");
	case ETWSurface::Metal:
		return TEXT("S_Step_Metal");
	case ETWSurface::Water:
		return TEXT("S_Step_Water");
	default:
		return TEXT("S_Step_Stone");
	}
}

const TCHAR* UTWSfx::ImpactName(ETWSurface Surface)
{
	switch (Surface)
	{
	case ETWSurface::Wood:
		return TEXT("S_Imp_Wood");
	case ETWSurface::Metal:
		return TEXT("S_Imp_Metal");
	case ETWSurface::Water:
		return TEXT("S_Imp_Water");
	case ETWSurface::Plaster:
	case ETWSurface::Foliage:
		return TEXT("S_Imp_Plaster");
	default:
		return TEXT("S_Imp_Stone");
	}
}

const TCHAR* UTWSfx::HookName(ETWSurface Surface)
{
	switch (Surface)
	{
	case ETWSurface::Wood:
	case ETWSurface::Foliage:
		return TEXT("S_Hook_Wood");
	case ETWSurface::Metal:
		return TEXT("S_Hook_Metal");
	case ETWSurface::Water:
		return TEXT("S_Hook_Miss");
	default:
		return TEXT("S_Hook_Stone");
	}
}
