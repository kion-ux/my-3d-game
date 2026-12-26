// 銃の機構。弾倉・薬室・遊底・撃鉄・回転弾倉を「部品の状態」として持ち、手動リロードの手順がそのまま成立する。
#pragma once

#include "Core/TWCoreTypes.h"

enum class ETWAction : uint8
{
	Striker,     // 自動拳銃
	Gas,         // 自動小銃
	Pump,        // ポンプ式散弾銃
	Revolver
};

enum class ETWRound : uint8 { None, Live, Spent };
enum class ETWSelector : uint8 { Safe, Semi, Auto };

/** 銃ごとの諸元。値は Generated/TWWeaponTable.cpp に置く */
struct FTWGunConfig
{
	ETWAction Action = ETWAction::Striker;
	int32 Capacity = 17;               // 弾倉 / 管状弾倉 / 回転弾倉の装弾数
	bool bHasAuto = false;
	bool bHasSafe = false;
	double Rpm = 480.0;                // 連射上限
	double ActionTravel = 3.9;         // 遊底の全行程 (cm)
	double LockPos = 3.6;              // 弾切れで止まる位置 (cm)
	double CycleTime = 0.065;          // 自動で往復する時間

	double Damage = 34.0;              // 1 発(散弾は 1 粒)
	double WeakMul = 2.2;              // 弱点倍率
	int32 Pellets = 1;
	double Spread = 0.15;              // 拡散の半角(度)
	double FalloffStart = 2500.0;
	double FalloffEnd = 7000.0;
	double FalloffMin = 0.45;
	double Range = 20000.0;
	double Impulse = 220.0;

	double ChargeTime = 0.0;           // 0 より大きいと、引き金を引き続けて溜め、満ちた瞬間に落ちる (秒)。途中で戻せば取り消し
	int32 Pierce = 1;                  // 1 発が抜ける相手の数。1 なら貫通しない
	double PierceMul = 0.75;           // 1 体抜けるごとの威力
	double SmartAngle = 0.0;           // 0 より大きいと、銃身からこの角度(度)以内の敵へ弾が曲がる (TWSmartAim)
	double SmartRange = 0.0;           // 曲がる弾が追える距離 (cm)
	bool bCaseless = false;            // 薬莢の無い弾。排莢しない

	double KickBack = 1.6;             // 後退 (cm)
	double KickPitch = 5.5;            // 跳ね上がり(度)
	double KickYaw = 1.2;
	double KickRoll = 1.0;
	double TwoHandMul = 0.42;          // 両手保持時の反動倍率
	double Recover = 16.0;             // 復帰の速さ
};

struct FTWGunEvents
{
	int32 Shots = 0;                   // このフレームの発射数(最大 1 だが低 FPS 時は 2 以上)
	bool bDry = false;                 // 空撃ち
	int32 EjectSpent = 0;              // 排莢(空)
	int32 EjectLive = 0;               // 未発射弾を捨てた
	bool bMagIn = false;
	bool bMagOut = false;
	bool bShellIn = false;             // 1 発込め(散弾・回転弾倉)
	bool bLockedBack = false;          // 弾切れで遊底が止まった
	bool bActionBack = false;          // 手で引き切った
	bool bActionClosed = false;        // 閉鎖した
	bool bChambered = false;           // 薬室に入った。閉鎖と合わせ、発射に伴う自動往復では立てない
	bool bSelector = false;
	bool bCylinderOpen = false;
	bool bCylinderClose = false;
	bool bTriggerReset = false;
	bool bHammer = false;              // 親指で撃鉄を起こした
	bool bChargeStart = false;         // 溜め始めた
	bool bChargeCancel = false;        // 撃たずに溜めを捨てた

	void Clear() { *this = FTWGunEvents(); }
};

/** 1 丁の銃の内部状態 */
class FTWGun
{
public:
	void Init(const FTWGunConfig& InCfg, bool bLoaded);

	/** 時間を進める。Trigger は 0..1 */
	void Tick(double Dt, double Trigger);

	// --- 弾倉
	bool CanInsertMag() const;
	bool InsertMag(int32 InRounds);
	/** 弾倉を抜く。抜けたら true、残弾を返す */
	bool RemoveMag(int32& OutRounds);
	bool HasMag() const { return bMag; }
	int32 MagRounds() const { return Rounds; }

	// --- 遊底(スライド / チャージングハンドル / フォアエンド)
	void GrabAction(bool bGrabbed);
	/**
	 * 掴んでいる間、手が求める遊底の位置 (cm, 0=閉鎖) を渡す。掴んだ瞬間の ActionPos() + 手の後退量。
	 * 行程の外は中で丸める。自動往復の最中は無視する
	 */
	void PullAction(double Cm);
	/** スライドストップを押して閉鎖。実際に閉じて給弾するのは続く Tick (約 8 ms) */
	bool ReleaseLock();
	double ActionPos() const { return Pos; }
	double ActionAlpha() const { return Cfg.ActionTravel > 0.0 ? Pos / Cfg.ActionTravel : 0.0; }
	bool IsLocked() const { return bLock; }
	bool IsActionGrabbed() const { return bGrab; }
	ETWRound Chamber() const { return ChamberRound; }

	// --- 1 発ずつ込める
	/** 管状弾倉の装填口へ 1 発 */
	bool LoadTube();
	/** 開いた薬室へ直接 1 発(散弾銃の緊急装填)。一度引き切っていて、口が開いている間だけ入る */
	bool CanLoadChamber() const;
	bool LoadChamber();

	// --- 回転弾倉
	bool OpenCylinder();
	bool CloseCylinder();
	bool IsCylinderOpen() const { return bCylOpen; }
	/** 空の穴に 1 発。Slot=INDEX_NONE なら最初の空き */
	bool LoadCylinder(int32 Slot = INDEX_NONE);
	/** 押し出し棒。空薬莢と実包をすべて捨てる。戻り値は捨てた総数、うち実包が OutLive */
	int32 EjectCylinder(int32& OutLive);
	ETWRound CylinderAt(int32 Slot) const { return Cyl.IsValidIndex(Slot) ? Cyl[Slot] : ETWRound::None; }
	/** 表示用: 回転弾倉の角度(度, 累積)と撃鉄 0..1。穴 i は、角度が 360/装弾数*i のとき銃身の後ろへ来る */
	double CylinderAngle() const { return CylAngle; }
	double Hammer() const { return HammerPos; }
	bool CockHammer();

	// --- セレクター
	void CycleSelector();
	ETWSelector Selector() const { return Sel; }

	/** 薬室を含む残弾 */
	int32 TotalRounds() const;
	bool ReadyToFire() const;
	/** 溜め具合 0..1。光・音・触覚に使う。溜めない銃では常に 0 */
	double Charge01() const { return Cfg.ChargeTime > 0.0 ? FMath::Clamp(Charge / Cfg.ChargeTime, 0.0, 1.0) : 0.0; }
	bool IsCharging() const { return Charge > 0.0; }

	const FTWGunConfig& Config() const { return Cfg; }
	FTWGunEvents Events;               // Tick / 操作で積まれる。読んだ側が Clear する

private:
	FTWGunConfig Cfg;
	ETWRound ChamberRound = ETWRound::None;
	bool bMag = false;
	int32 Rounds = 0;                  // 弾倉または管状弾倉
	double Pos = 0.0;
	bool bGrab = false;
	bool bLock = false;
	bool bEjected = false;             // 今回の後退で排莢済み
	bool bStroke = false;              // 引き切った(戻りで給弾する)。自動往復では止め金の判定を済ませた印
	bool bCocked = false;
	bool bSear = false;                // 引き金が引かれたまま(セミの再発射防止)
	double Cool = 0.0;                 // 次弾までの待ち
	double Charge = 0.0;               // 溜めた秒
	double CycleT = -1.0;              // 自動往復の進み。負なら停止中
	ETWSelector Sel = ETWSelector::Semi;
	TArray<ETWRound> Cyl;
	int32 CylIndex = 0;
	double CylAngle = 0.0;
	double CylTarget = 0.0;
	bool bCylOpen = false;
	double HammerPos = 0.0;
	int32 CylSteps = 0;                // 回した回数の累積。CylTarget と CylIndex の元
	bool bStepped = false;             // 今回の引きで回転弾倉を送り終えた
	bool bOpened = false;              // 遊底がはっきり開いた(閉鎖の通知を 1 回にする)
	bool bPulled = false;              // 引き金が落ちる深さまで引かれ、まだ戻っていない
	bool bLight = false;               // 起こした撃鉄を軽い引きで落とした。戻す深さも浅い位置で判定する
	double TrigLast = 0.0;
	double TrigMin = 0.0;              // 前の撃発のあと引き金が戻った最も浅い位置

	void Step(double H, double Trigger);
	void StepCycle(double H);
	void StepTrigger(double H, double Trigger);
	void PullTrigger(double H, double Trigger, double Held);
	void StepRevolver(double H, double Trigger);
	bool TryFire();
	void OnActionMoved(double Prev);
	bool FeedFromMag();
	bool IsClosed() const;
	void TurnCylinder(int32 Steps);
};

/** 反動: 位置と姿勢のばね。武器の見た目だけでなく射線にも乗る */
struct FTWRecoil
{
	FVector Pos = FVector::ZeroVector;      // cm (武器空間)
	FVector Vel = FVector::ZeroVector;
	FVector Rot = FVector::ZeroVector;      // 度 (X=ロール Y=ピッチ Z=ヨー)
	FVector RotVel = FVector::ZeroVector;

	void Kick(const FTWGunConfig& C, bool bTwoHanded, FTWRandom& Rng);
	void Tick(double Dt, double Recover);
};

/** 距離減衰後の威力 */
double TWDamageAt(const FTWGunConfig& C, double Distance);
/** 曲がる弾の的。呼び出し側が毎回詰め直す */
struct FTWSmartTarget
{
	FVector Pos = FVector::ZeroVector;      // 狙う点(胴の芯や弱点)
	double Radius = 25.0;                   // 射線がこの中を通るなら、曲げずに射手の狙いを活かす
	int32 Id = 0;                           // 呼び出し側の印。前回の的を見分けるのに使う
};
/**
 * 射線を最良の的へ曲げる。的は Dir から AngleDeg 以内、Range 以内で、軸に最も近いもの (近い敵を少し優先)。
 * KeepId は前回の的。1 度ぶん有利にして、照準が 2 体の間でちらつかないようにする。
 * IsClear(番号) は間に壁が無いかを返す。良い順に、必要なだけ呼ぶ。
 * 戻り値は的の番号、無ければ INDEX_NONE。OutDir は曲げた向き(的が無ければ Dir のまま)
 */
int32 TWSmartAim(const FVector& Origin, const FVector& Dir, const TArray<FTWSmartTarget>& Targets, double AngleDeg, double Range, int32 KeepId, TFunctionRef<bool(int32)> IsClear, FVector& OutDir);
/** 円錐内の一様な射線 */
FVector TWSpreadDir(const FVector& Dir, double HalfAngleDeg, FTWRandom& Rng);
