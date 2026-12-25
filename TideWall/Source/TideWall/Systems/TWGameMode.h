// 進行役: FTWDirector を UE の世界につなぎ、敵を出し、攻撃許可を配り、メッセージと目標を管理する
#pragma once

#include "Core/TWDirector.h"
#include "GameFramework/GameModeBase.h"
#include "TWGameMode.generated.h"

class ATWEnemy;
class ATWLockmaster;
class ATWPawn;
class ATWGimmick;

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
	void NotifyKill(ATWEnemy* Enemy, uint32 Style, const FVector& At);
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
	double BossHealth01() const;                // ボス戦でなければ負
	const FTWScoreEvent& LastScore() const { return Last; }
	double LastScoreAge() const { return LastAge; }

private:
	FTWDirector Dir;
	TArray<FTWMessage> Queue;
	FTWScoreEvent Last;
	double LastAge = 100.0;
	double TokenT = 0.0;
	ETWPhase ShownPhase = ETWPhase::Hub;
	int32 ShownWave = INDEX_NONE;
	int32 ShownRank = 0;
	TWeakObjectPtr<ATWLockmaster> Boss;
	uint32 SpawnSeed = 1;
	double FailClock = 0.0;

	ATWPawn* Player() const;
	void Spawn(const FTWSpawnRequest& Request);
	void SpawnBoss();
	void ClearEnemies();
	void HandOutTokens();
	void WatchPhase();
	void SignalAll(FName What, double Value, FName OnlyName = NAME_None);
};
