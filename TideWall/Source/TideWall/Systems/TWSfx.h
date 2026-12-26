// 効果音。名前だけで鳴らし、"_1" "_2" … の変種と音程の揺らぎを自動で選ぶ
#pragma once

#include "Subsystems/WorldSubsystem.h"
#include "Core/TWCoreTypes.h"
#include "TWSfx.generated.h"

class UAudioComponent;
class USceneComponent;
class USoundAttenuation;
class USoundBase;

UCLASS()
class TIDEWALL_API UTWSfx : public UWorldSubsystem
{
	GENERATED_BODY()

public:
	virtual void Initialize(FSubsystemCollectionBase& Collection) override;

	/** その場で鳴らす。Radius は聞こえる距離 (cm) */
	void Play(const TCHAR* Name, const FVector& At, float Volume = 1.0f, float Pitch = 1.0f, float Radius = 6000.0f);
	/** 頭の中で鳴る(UI・被弾) */
	void Play2D(const TCHAR* Name, float Volume = 1.0f, float Pitch = 1.0f);
	/** 付けて鳴らし続ける。音量 0 で作り、呼び出し側が SetVolumeMultiplier / SetPitchMultiplier で動かす */
	UAudioComponent* Loop(const TCHAR* Name, USceneComponent* Attach, float Volume = 0.0f, float Radius = 4000.0f);
	/** Stop() しておいた Loop をまた鳴らす。全体の音量は鳴っている間しか効かないので、掛け直す */
	void Replay(UAudioComponent& Player) const;
	/** 音楽の切り替え(1 秒で入れ替わる)。空文字で止める */
	void Music(const TCHAR* Name, float Volume = 0.5f);
	void SetVolumes(float InMaster, float InMusic);
	/** 段位の音楽の濃さ 0..1。M_Combat_Loop と同時に流してある M_Style_Loop の音量だけを動かす */
	void Style(double Level);
	/** 集中の効き 0..1。音楽を遠く低くする */
	void Duck(double Alpha);

	static const TCHAR* StepName(ETWSurface Surface);
	static const TCHAR* ImpactName(ETWSurface Surface);
	static const TCHAR* HookName(ETWSurface Surface);

private:
	UPROPERTY(Transient)
	TMap<FName, TObjectPtr<USoundBase>> Cache;
	UPROPERTY(Transient)
	TObjectPtr<UAudioComponent> MusicPlayer;
	/** MusicPlayer と同じ瞬間に始め、同じ高さで流し続ける重ね。長さも同じなのでずれない */
	UPROPERTY(Transient)
	TObjectPtr<UAudioComponent> StylePlayer;
	UPROPERTY(Transient)
	TMap<int32, TObjectPtr<USoundAttenuation>> Falloff;

	TMap<FName, int32> Variants;
	FTWRandom Rng;
	FName MusicName;
	float Master = 1.0f;
	float MusicVolume = 0.6f;
	float MusicBase = 0.5f;                     // Music() で頼まれた音量(設定を掛ける前)
	TArray<TWeakObjectPtr<UAudioComponent>> Loops;
	double StyleLevel = 0.0;
	double DuckLevel = 0.0;
	double BurstStart = -1.0;                   // 一度に鳴らしすぎないための窓
	int32 BurstCount = 0;

	bool MayPlay();
	void MixMusic();
	UAudioComponent* StartMusic(const TCHAR* Name, float Level);
	USoundBase* Pick(const TCHAR* Name);
	USoundAttenuation* FalloffFor(float Radius);
};
