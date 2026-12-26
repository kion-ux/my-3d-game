// 敵の判断。知覚を受け取り「どこへ・何を狙い・撃つか」を返す純粋な状態機械
#pragma once

#include "Core/TWCoreTypes.h"

enum class ETWEnemy : uint8 { Drone, Sentinel, Crawler, Lockmaster };

enum class ETWBrain : uint8
{
	Dormant,
	Patrol,
	Alert,       // 発見の予備動作。プレイヤーに反応の猶予を与える
	Advance,
	Strafe,
	Aim,         // 射撃前の予告(レーザー・音)
	Burst,
	Lunge,       // 飛びかかり/急降下
	Recover,
	Stagger,
	Dead
};

struct FTWSense
{
	FVector Self = FVector::ZeroVector;
	FVector SelfVelocity = FVector::ZeroVector;
	FVector Forward = FVector::ForwardVector;
	FVector Target = FVector::ZeroVector;           // プレイヤーの胸
	FVector TargetVelocity = FVector::ZeroVector;
	bool bTargetVisible = false;
	bool bTargetAirborne = false;
	bool bPathDone = true;
	bool bToken = false;                            // 攻撃許可。同時攻撃数を Director が絞る
	double Health01 = 1.0;
};

struct FTWBrainConfig
{
	ETWEnemy Kind = ETWEnemy::Sentinel;
	double Sight = 6500.0;
	double AlertTime = 0.7;
	double KeepNear = 900.0;                        // 好む距離
	double KeepFar = 2400.0;
	double AimTime = 0.65;
	int32 BurstCount = 3;
	double BurstGap = 0.16;
	double Cooldown = 1.6;
	double LungeRange = 900.0;
	double LungeTime = 0.55;
	double BoltSpeed = 3400.0;                      // 弾速。VR で見て避けられる速さ
	double AimError = 2.2;                          // 度。対象が速いほど増える
	double Speed = 420.0;
	double HoverHeight = 520.0;                     // 飛行型が相手より高く保つ量
};

struct FTWIntent
{
	bool bMove = false;
	FVector MoveTo = FVector::ZeroVector;
	bool bRepath = false;
	FVector LookAt = FVector::ZeroVector;
	bool bCharge = false;                           // 予告中(レーザー・発光)
	double Charge01 = 0.0;
	bool bFire = false;                             // このフレームで 1 発
	FVector FireDir = FVector::ForwardVector;
	bool bLunge = false;                            // このフレームで飛びかかる
	FVector LungeVelocity = FVector::ZeroVector;
	bool bWantToken = false;
};

class FTWBrain
{
public:
	FTWBrainConfig Cfg;
	ETWBrain State = ETWBrain::Dormant;
	double StateTime = 0.0;

	void Init(const FTWBrainConfig& InCfg, uint32 Seed);
	void Wake();
	void Stagger(double Seconds);
	void Kill();
	/** 仲間の悲鳴や銃声。場所を知る */
	void Hear(const FVector& Where);
	void Tick(double Dt, const FTWSense& S, FTWIntent& Out);
	const FVector& LastSeen() const { return Seen; }

	/** 這い番の LungeVelocity が前提にする重力。飛行型の急降下は直線で、重力を使わない */
	static constexpr double LungeGravity = 980.0;

private:
	FTWRandom Rng;
	FVector Seen = FVector::ZeroVector;
	bool bKnows = false;
	double LostTime = 0.0;
	int32 BurstLeft = 0;
	double BurstT = 0.0;
	double Cool = 0.0;
	double StaggerTime = 0.0;
	double OrbitSign = 1.0;
	double OrbitT = 0.0;
	FVector Goal = FVector::ZeroVector;
	double GoalT = 0.0;                             // 次に目的地を選び直すまで
	double GoalAge = 0.0;
	bool bArrived = false;
	bool bWakePending = false;                      // 次の Tick で相手の居場所を知る
	bool bLunged = false;
	double LungeT = 0.0;
	double RecoverTime = 0.0;
	FVector Home = FVector::ZeroVector;
	FVector LastSelf = FVector::ZeroVector;
	bool bHasSelf = false;

	void Enter(ETWBrain S);
	FVector LeadAim(const FTWSense& S);
	FVector PickGoal(const FTWSense& S);
	void SetGoal(const FVector& P, double Hold, FTWIntent& Out);
	void MoveToGoal(const FTWSense& S, double Near, FTWIntent& Out);
	ETWBrain Engage(const FTWSense& S, bool bSees) const;
	void Recover(double Seconds);
	bool CanLunge(const FTWSense& S) const;
	FVector LungeVelocityTo(const FTWSense& S);
};

/** 重力 G のもと、From から To へ Time 秒で届く初速 */
FVector TWBallisticVelocity(const FVector& From, const FVector& To, double Time, double G);
