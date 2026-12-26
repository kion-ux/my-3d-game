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
		Slide = 1 << 9,
		Dash = 1 << 10,       // 空中ダッシュの最中か直後
		Focus = 1 << 11,      // 集中の最中
		Deflect = 1 << 12,    // 弾き返した弾で
		Kick = 1 << 13,       // 蹴り
		Pierce = 1 << 14,     // 1 発で 2 体以上。撃つ側が、当たった相手を数えてから全員に付ける
		All = (1 << 15) - 1
	};
}

/** 技名。上から順に、最初に当てはまったものになる */
enum class ETWTrick : uint8
{
	None,
	SwallowReturn,   // 燕返し: 弾いた弾で
	HookKick,        // 鉤蹴り
	Whirlpool,       // 渦潮: 1 つの渦で 2 体以上
	Skewer,          // 貫き: 1 発で 2 体以上
	StillWater,      // 静中動: 1 回の集中で 3 体(6 体目、9 体目…も)
	AirTriple,       // 空中三連: 着地せずに 3 体(同上)
	QuickDraw,       // 居合: 抜いて 0.6 秒以内の斬撃
	WallSlash,       // 壁走り斬り
	Lightning,       // 紫電: ダッシュ斬り
	SkyShot,         // 天翔撃ち: ダッシュ + 弱点
	FlyingEdge,      // 飛燕刃: 空中からの投擲
	SlideShot,       // 滑走撃ち
	ZipShot,         // 索道撃ち
	PendulumShot,    // 振り子撃ち: フックで移動中に弱点
	GaleSlash,       // 疾風斬り: 高速の斬撃
	Count
};
/** 表示名。None は空文字 */
const TCHAR* TWTrickName(ETWTrick Trick);
/** 段位の文字 D C B A S SS と名前 凪…天翔。範囲外は丸める */
const TCHAR* TWRankLetter(int32 Rank);
const TCHAR* TWRankName(int32 Rank);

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

/** 1 体の撃破。分かるものだけ入れればよい */
struct FTWKill
{
	ETWEnemy Kind = ETWEnemy::Drone;
	uint32 Style = 0;               // ETWStyle のビット和
	uint32 Weapon = 0;              // 武器 ID のハッシュ (GetTypeHash(FName))。0 は武器なし
	double SinceDraw = 1e9;         // その武器を抜いて(持ち替えて)からの秒
	bool bVortex = false;           // 渦手榴弾の吸引か爆縮で
};

struct FTWScoreEvent
{
	int32 Points = 0;
	uint32 Style = 0;
	double Multiplier = 1.0;
	ETWTrick Trick = ETWTrick::None;
	double Variety = 1.0;           // 同じ倒し方の繰り返しで 1 / 0.6 / 0.35 / 0.2
	bool bSwitch = false;           // 持ち替え直後の撃破
	int32 Heal = 0;                 // プレイヤーに返す体力。A 以上で 8
	double Focus = 0.0;             // 集中ゲージに足す量 (FTWFocus::Gain へ)
	int32 Rank = 0;                 // この撃破の後の段位
	bool bRankUp = false;           // この撃破で段位が上がった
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
	double StyleMeter = 0.0;        // 0..6 (D C B A S SS)
	double PlayerSpeed = 0.0;       // 体の速さ (cm/s)。毎フレーム外から入れる。700 を超えて動く間は冷めにくい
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
	FTWScoreEvent AddKill(const FTWKill& Kill);
	FTWScoreEvent AddKill(ETWEnemy Kind, uint32 Style);
	/** 着地した。空中三連の数え直し */
	void NotifyLanded() { AirKills = 0; }
	/** 集中が始まった・終わった。静中動の数え直し */
	void NotifyFocus() { FocusKills = 0; }
	/** 壁走りや大ジャンプなど、移動そのものの加点。連続技を途切れさせない */
	void AddFlow(double Amount);
	void OnDamaged();

	/** 同時に攻撃してよい敵の数 */
	int32 AttackTokens() const;
	int32 Rank() const;             // 0=D 1=C 2=B 3=A 4=S 5=SS
	/** 段位の中での進み 0..1。ゲージ表示用 */
	double RankAlpha() const;
	/** 最終評価。段位と同じ 0..5。保存の BestRank もこの値 */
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
	static constexpr int32 MaxSigns = 4;
	uint64 Signs[MaxSigns] = {};    // 直近の倒し方(武器 + 技)
	int32 NumSigns = 0;
	uint32 LastWeapon = 0;
	double SinceKill = 1e9;
	double SinceVortex = 1e9;
	int32 VortexKills = 0;
	int32 AirKills = 0;
	int32 FocusKills = 0;
	bool bStarted = false;
	bool bBossDown = false;         // 相討ち。再挑戦で勝利になる
	ETWPhase FailedFrom = ETWPhase::Hub;
	void LoadWave();
	void UpdateConsole();
	void GainStyle(double Amount);
	void ResetFlow();
	/** この倒し方が直近 4 回に何度あったか。数えた後で覚える */
	double TakeVariety(uint32 Weapon, uint32 Style);
	ETWTrick FindTrick(const FTWKill& Kill);
};
