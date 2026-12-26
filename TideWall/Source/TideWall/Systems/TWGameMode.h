// 進行役: FTWDirector を UE の世界につなぎ、敵を出し、攻撃許可を配り、メッセージと目標を管理する
#pragma once

#include "Core/TWDirector.h"
#include "GameFramework/GameModeBase.h"
#include "Systems/TWTypes.h"
#include "TWGameMode.generated.h"

class ATWEnemy;
class ATWLockmaster;
class ATWPawn;
class ATWGimmick;
class ATWNavData;
class ATWWeapon;
class UAudioComponent;
class UStaticMesh;
class UTWSfx;

/** 画面(手首の表示板・浮かぶ字幕)に出す情報 */
struct FTWMessage
{
	FText Text;
	FLinearColor Color = FLinearColor::White;
	double Left = 0.0;
	double Life = 3.0;
};

UCLASS()
class TIDEWALL_API ATWGameMode : public AGameModeBase
{
	GENERATED_BODY()

public:
	ATWGameMode();
	virtual void BeginPlay() override;
	virtual void Tick(float DeltaSeconds) override;

	const FTWDirector& Director() const { return Dir; }

	// --- 他から知らせる
	/** Damage.Style は弱点や蹴りまで足し終えたもの */
	void NotifyKill(ATWEnemy* Enemy, const FTWDamage& Damage, const FVector& At);
	/** 毎フレームの体の速さと着地。段位の冷めにくさと空中三連に使う */
	void NotifyMotion(double Speed, bool bLanded);
	/** 集中が始まった・終わった */
	void NotifyFocus();
	void NotifyHurt();
	void NotifyPlayerDead();
	void NotifyLever(int32 Stage);              // ATWConsole が引き切られた
	void NotifyValve(int32 Left);               // ボスの弁が壊れた
	void AddFlow(double Amount);                // 壁走りなどの加点

	// --- メニューから
	void StartMission();
	void Retry();
	void ReturnToHub();
	void SetPausedByMenu(bool bInPaused);

	// --- 表示用
	void Say(const FText& Text, const FLinearColor& Color, double Seconds);
	const TArray<FTWMessage>& Messages() const { return Queue; }
	FText ObjectiveText() const;
	bool ObjectivePoint(FVector& Out) const;
	int32 BossValves() const;                   // 残りの弁。ボスがいなければ負
	bool IsNewBest() const { return bNewBest; } // 直前の勝利で最高得点を更新した
	const FTWScoreEvent& LastScore() const { return Last; }
	double LastScoreAge() const { return LastAge; }
	const FVector& LastScoreAt() const { return LastAt; }

private:
	FTWDirector Dir;
	TArray<FTWMessage> Queue;
	FTWScoreEvent Last;
	double LastAge = 100.0;
	FVector LastAt = FVector::ZeroVector;       // 倒した場所。技名をその近くに出す
	double StyleMix = 0.0;                      // 段位の音楽の、今の濃さ
	double TokenT = 0.0;
	ETWPhase ShownPhase = ETWPhase::Hub;
	int32 ShownWave = INDEX_NONE;
	int32 ShownRank = 0;
	TWeakObjectPtr<ATWLockmaster> Boss;
	uint32 SpawnSeed = 1;
	double FailClock = 0.0;

	// --- 見せ終えた状態。Dir と食い違ったら、合図・音・無線を出す
	bool bLeverShown = false;
	bool bNewBest = false;
	bool bMenuPause = false;
	bool bInTower = false;                      // 今の塔の区域に立っている
	bool bMet = false;                          // プレイヤーと初めて会えた
	bool bBossBeaten = false;
	double TitleClock = 1.2;                    // 題字を出すまで。HMD の姿勢が落ち着くのを待つ
	double ResultClock = 0.0;
	double BossClock = 0.0;
	double MissingClock = 0.0;
	double HuntClock = 0.0;
	double GullClock = 12.0;
	double WaterLevel = 0.0;                    // 運河の水音の今の大きさ
	double AlarmTime = 0.0;
	double ShownRepair = -1.0;

	// --- 手ほどき。どこまで済んだかは UTWSave::Lessons が覚えている
	TWeakObjectPtr<ATWWeapon> CoachGun;
	int32 CoachRounds = 0;                      // その銃の、前のフレームの残弾
	bool bCoachFed = false;                     // その銃に弾を込めた
	bool bCoachSent = false;                    // 開始レバーを勧めた
	int32 CoachTold = 0;                        // 同じ項目を言った回数。しつこくならないよう間を延ばす
	double CoachClock = 2.0;
	int32 BossTries = 0;
	FVector StartFeet = FVector::ZeroVector;    // 復帰地点のデータが無いときの戻り先
	float StartYaw = 0.0f;
	FTWRandom Rng;
	TArray<FTWSpawnRequest> Spawns;
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> Alarm;
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> Ambience;
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> WaterBed;
	UPROPERTY(Transient) TArray<TObjectPtr<UStaticMesh>> Preloaded;   // 途中で消されて読み直しにならないよう握る

	ATWPawn* Player() const;
	ATWNavData* NavData() const;
	UTWSfx* Sfx() const;
	void Meet(ATWPawn& Pawn);
	void Begin();
	void GoHub();
	void CloseMenu();
	void RespawnPlayer();
	bool FindSpawn(int32 Stage, ETWEnemy Kind, FVector& Out);
	bool Spawn(const FTWSpawnRequest& Request);
	void SpawnBoss();
	void ClearEnemies();
	void HandOutTokens();
	void WatchPhase();
	void EnterPhase(ETWPhase From);
	void WatchBoss(double Dt);
	void WatchEnemies(double Dt);
	void TickMessages(double Dt);
	/** 初めての人にだけ、次の動作を字幕で教える。できるまで間を置いて繰り返す */
	void TickCoach(double Dt, const ATWPawn& Pawn);
	void TickAlarm(double Dt);
	void TickWater(double Dt);
	void SetAlarm(bool bOn);
	void Radio(const FText& Text, double Seconds = 4.0);
	bool InStageZone(const ATWPawn& Pawn) const;
	/** Stage の制御盤。3 は工房 */
	ATWGimmick* Console(int32 Stage) const;
	void SignalAll(FName What, double Value, FName OnlyName = NAME_None);
};
