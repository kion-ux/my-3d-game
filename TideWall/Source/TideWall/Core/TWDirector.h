// ミッション進行・敵の波・スタイル得点
#pragma once

#include "Core/TWBrain.h"

enum class ETWPhase : uint8
{
	Hub,          // 工房の屋上。装備と練習
	Tower,        // 制御塔の奪還 (Stage 0..2)
	Travel,       // 次の塔への移動
	Boss,
	Victory,
	Failed
};

/** 倒し方。ビット和で渡す */
namespace ETWStyle
{
	enum Type : uint32
	{
		None = 0,
		Weak = 1 << 0,        // 弱点
		Air = 1 << 1,         // 空中から
		WallRun = 1 << 2,
		Hooked = 1 << 3,      // フックで移動中
		Blade = 1 << 4,
		Thrown = 1 << 5,      // 投げナイフ
		Blast = 1 << 6,       // 爆発・環境
		Fast = 1 << 7,        // 高速移動中
		Zip = 1 << 8,
		Slide = 1 << 9
	};
}

struct FTWWave
{
	int32 Drones = 0;
	int32 Sentinels = 0;
	int32 Crawlers = 0;
	int32 MaxAlive = 5;
	double Delay = 2.0;       // 前の波を片付けてから
};

struct FTWSpawnRequest
{
	ETWEnemy Kind = ETWEnemy::Drone;
	int32 Stage = 0;
};

struct FTWScoreEvent
{
	int32 Points = 0;
	uint32 Style = 0;
	double Multiplier = 1.0;
};

class FTWDirector
{
public:
	ETWPhase Phase = ETWPhase::Hub;
	int32 Stage = 0;
	int32 Wave = 0;
	int32 Alive = 0;
	int32 Score = 0;
	double Time = 0.0;              // 任務開始からの秒
	double StyleMeter = 0.0;        // 0..5 (D C B A S)
	int32 Chain = 0;
	double ChainLeft = 0.0;
	int32 Kills = 0;
	int32 Deaths = 0;
	bool bTowerSecured[3] = { false, false, false };
	double Console01 = 0.0;         // 制御盤の復旧度

	void Init(uint32 Seed, int32 InDifficulty);
	void StartMission();
	/** プレイヤーが塔の区域に入った */
	void EnterTower(int32 InStage);
	/** 制御盤のレバーを引き切った */
	void ThrowLever(int32 InStage);
	void BossDefeated();
	void PlayerDied();
	void Retry();

	/** OutSpawns は空にしてから、最大 1 件入れる。塔の区域を離れている間は波が進まない */
	void Tick(double Dt, bool bPlayerInTowerZone, TArray<FTWSpawnRequest>& OutSpawns);
	FTWScoreEvent AddKill(ETWEnemy Kind, uint32 Style);
	/** 壁走りや大ジャンプなど、移動そのものの加点。連続技を途切れさせない */
	void AddFlow(double Amount);
	void OnDamaged();

	/** 同時に攻撃してよい敵の数 */
	int32 AttackTokens() const;
	int32 Rank() const;             // 0=D 1=C 2=B 3=A 4=S
	/** 最終評価 */
	int32 FinalRank() const;
	bool IsWaveCleared() const;
	bool CanThrowLever() const;
	/** StartMission 済みか。塔に入るまで Phase は Hub のまま */
	bool IsStarted() const { return bStarted; }
	/** 倒れている間にボスも沈んだ。次は Retry() で勝利へ進む */
	bool IsBossDown() const { return bBossDown; }
	/** この任務の難易度。Init で決まり、途中では変わらない */
	int32 Level() const { return Difficulty; }

private:
	FTWRandom Rng;
	int32 Difficulty = 1;           // 0 易 1 普 2 難
	TArray<FTWWave> Waves[3];
	TArray<ETWEnemy> Queue;
	double SpawnT = 0.0;
	double WaveDelay = 0.0;
	double IdleTime = 0.0;          // 最後の加点からの秒
	int32 WaveTotal = 0;
	bool bStarted = false;
	bool bBossDown = false;         // 相討ち。再挑戦で勝利になる
	ETWPhase FailedFrom = ETWPhase::Hub;
	void LoadWave();
	void UpdateConsole();
	void GainStyle(double Amount);
};
