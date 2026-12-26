// 敵 4 種
#pragma once

#include "Enemies/TWEnemy.h"
#include "Enemies/TWEnemyLegs.h"
#include "TWEnemyKinds.generated.h"

/** 見張り番: 四つの羽根で浮き、プレイヤーより高い位置を回りながら撃つ */
UCLASS()
class TIDEWALL_API ATWDrone : public ATWEnemy
{
	GENERATED_BODY()

public:
	ATWDrone();

protected:
	virtual void TickAlive(double Dt) override;
	virtual void TickDead(double Dt) override;
	virtual void OnKilled(const FTWDamage& Damage) override;
	virtual void OnSetDown() override;

private:
	double RotorAngle = 0.0;
	double Bank = 0.0;                          // 傾きの強さ。狙う間は弱めて砲口を安定させる
	double Bob = 0.0;
	double DiveLeft = 0.0;
	FVector Spin = FVector::ZeroVector;         // 墜落中の回転 (rad/s)
	FVector DiveVelocity = FVector::ZeroVector;
	FVector Avoid = FVector::ZeroVector;
	FVector Thrust = FVector::ZeroVector;       // なめらかにした加速度
	double ProbeT = 0.0;
	double PlatesOpen = 0.0;
	int32 ProbeTurn = 0;
	bool bCrashed = false;
	bool bWreckDown = false;                    // 残骸が床に着いた
	int32 Rotors[4] = { INDEX_NONE, INDEX_NONE, INDEX_NONE, INDEX_NONE };
	int32 EyePart = INDEX_NONE;
	int32 Plates[2] = { INDEX_NONE, INDEX_NONE };
	bool bInit = false;

	/** 球として動かし、壁では滑る。当たったら true */
	bool Slide(FVector& InOutAt, double Dt, double Radius, double Bounce);
	void Probe(double Dt);
};

/** 歩哨番: 二本脚の砲兵。左腕の盾は撃ち落とせる */
UCLASS()
class TIDEWALL_API ATWSentinel : public ATWEnemy
{
	GENERATED_BODY()

public:
	ATWSentinel();
	virtual double TakeShot(FTWDamage& Damage, UPrimitiveComponent* Component) override;

protected:
	virtual void TickAlive(double Dt) override;
	virtual void TickDead(double Dt) override;
	virtual void OnKilled(const FTWDamage& Damage) override;
	virtual FVector EyeAt() const override;

private:
	FTWGait Gait;
	double AimYaw = 0.0;
	double AimPitch = 0.0;
	double ArmKick = 0.0;
	double ShieldHp = 120.0;
	double Fall = 0.0;
	double VerticalSpeed = 0.0;
	bool bInit = false;

	FTWLegs Legs;
	int32 Pelvis = INDEX_NONE;
	int32 Torso = INDEX_NONE;
	int32 HeadPart = INDEX_NONE;
	int32 UpperArm[2] = { INDEX_NONE, INDEX_NONE };     // 0=左(盾) 1=右(砲)
	int32 ForeArm[2] = { INDEX_NONE, INDEX_NONE };
	int32 HipCover[2] = { INDEX_NONE, INDEX_NONE };
	int32 Barrel = INDEX_NONE;
	int32 ShieldPart = INDEX_NONE;
	bool bHop = false;
	double HopLeft = 0.0;
	FVector HopTo = FVector::ZeroVector;
	double FloorT = 0.0;
	double FloorZ = 0.0;
	bool bFloor = true;
	double Squat = 0.0;                         // 着地の沈み込み 0..1
	double Raise = 0.0;                         // 砲を構えた度合い 0..1
	double Lean = 0.0;                          // ひるんでのけぞる 0..1
	FVector Sway = FVector::ZeroVector;
	FVector FallDir = FVector::ForwardVector;
	double FallSpeed = 0.0;
	double PuffT = 0.0;
	bool bThud = false;

	void Setup();
	void StartHop(const FVector& To);
	void Land();
	void Walk(double Dt);

	void PoseBody(double Dt);
};

/** 這い番: 六本脚で壁も屋根も走り、飛びかかる */
UCLASS()
class TIDEWALL_API ATWCrawler : public ATWEnemy
{
	GENERATED_BODY()

public:
	ATWCrawler();

protected:
	virtual void TickAlive(double Dt) override;
	virtual void TickDead(double Dt) override;
	virtual void OnSetDown() override;

private:
	FTWGait Gait;
	bool bLeaping = false;
	bool bBit = false;
	double LeapTime = 0.0;
	double Jaw = 0.0;
	FVector Up = FVector::UpVector;
	bool bInit = false;

	FTWLegs Legs;
	FQuat Pose = FQuat::Identity;
	FVector Facing = FVector::ForwardVector;
	TArray<FVector> ClimbAt;                    // 壁を伝う折れ線と、各点での背中の向き
	TArray<FVector> ClimbUp;
	int32 ClimbLeg = 0;
	double ClimbS = 0.0;
	double Bend = 0.0;
	double LidOpen = 0.0;
	double BrushAngle = 0.0;
	double EdgeT = 0.0;
	double PuffT = 0.0;
	double Roll = 0.0;
	bool bAttack = false;                       // 飛びかかり中(縁を跳び移るだけの跳躍と区別する)
	bool bRest = false;
	bool bFlip = false;                         // 壊れて跳ね上がった
	int32 SegMid = INDEX_NONE;
	int32 SegFront = INDEX_NONE;
	int32 SegRear = INDEX_NONE;
	int32 Lid = INDEX_NONE;
	int32 Brush = INDEX_NONE;
	int32 JawPart[2] = { INDEX_NONE, INDEX_NONE };

	void Setup();
	void Walk(double Dt);
	bool BeginClimb(const FVector& A, const FVector& B);
	void Climb(double Dt);
	void BeginLeap(const FVector& V, bool bInAttack);
	void Leap(double Dt);
	void Bite(const FVector& From, const FVector& To);

	void PoseBody(double Dt);
};

/** 水門番: 四本脚の歩行起重機。体に乗り、三つの弁を壊して倒す */
UCLASS()
class TIDEWALL_API ATWLockmaster : public ATWEnemy
{
	GENERATED_BODY()

public:
	ATWLockmaster();
	virtual void BeginPlay() override;
	virtual void EndPlay(const EEndPlayReason::Type EndPlayReason) override;
	virtual FVector Center() const override;
	virtual double TakeShot(FTWDamage& Damage, UPrimitiveComponent* Component) override;
	virtual void DescribeSurface(const UPrimitiveComponent* Component, const FVector& Normal, ETWSurface& OutSurface, uint8& OutFlags) const override;

	int32 ValvesLeft() const;

protected:
	virtual void TickAlive(double Dt) override;
	virtual void TickDead(double Dt) override;
	virtual void OnKilled(const FTWDamage& Damage) override;
	virtual bool IsWeakHit(const FTWDamage& Damage, UPrimitiveComponent* Component) const override;
	virtual FVector EyeAt() const override;

private:
	FTWGait Gait;
	double ValveHp[3] = { 1600.0, 1600.0, 1600.0 };     // BeginPlay で Def->Health を三等分する
	double CapOpen[3] = { 0.0, 0.0, 0.0 };
	double SwingT = -1.0;
	double SteamT = 0.0;
	double StompT = 0.0;
	double Kneel = 0.0;
	double SinkT = 0.0;
	int32 Attack = 0;                           // 0=砲 1=腕木 2=蒸気 3=踏みつけ
	bool bInit = false;

	FTWLegs Legs;
	int32 Hull = INDEX_NONE;
	int32 Turret = INDEX_NONE;
	int32 Jib = INDEX_NONE;
	int32 Claw = INDEX_NONE;
	TArray<int32> Cannons;
	TArray<FVector> CannonTips;                 // 砲口(砲の部品座標)
	int32 ValvePart[3] = { INDEX_NONE, INDEX_NONE, INDEX_NONE };
	int32 CapPart[3] = { INDEX_NONE, INDEX_NONE, INDEX_NONE };
	FVector ValveAt[3];                         // ValvePart の座標
	double ValveSize[3] = { 90.0, 90.0, 90.0 };
	TArray<uint8> PartFlags;
	FVector Stops[4];                           // 運河沿いの立ち位置
	int32 StopAt = 0;
	double RestT = 3.0;
	int32 OpenValve = INDEX_NONE;
	double OpenT = 2.0;
	double KneelLeft = 0.0;
	double Drop = 0.0;                          // 船体を下げている量 (cm)
	double GroundZ = 0.0;
	FVector Tilt = FVector::UpVector;
	ETWBrain LastState = ETWBrain::Dormant;
	int32 Turn = 0;
	int32 CannonAt = 0;
	double SwingFrom = 0.0;
	double SwingTo = 0.0;
	double SwingSign = 1.0;
	bool bSwingHit = false;
	bool bJibSolid = true;
	bool bStompHit = false;
	FVector StompAt = FVector::ZeroVector;
	double SteamTick = 0.0;
	double ScaldT = 0.0;
	int32 Beat = 0;                             // 何回目の攻撃か。技の順番に使う
	double LeakT = 0.0;
	double BlastT = 0.0;
	double GlowT = 0.0;
	int32 Blasts = 0;

	void PoseBody(double Dt);
	void TickAttacks(double Dt);
	FVector ValveWorld(int32 Valve) const;
	bool JibReaches(const FVector& Feet) const;
	bool CannonFaces(int32 Index, const FVector& Dir) const;
	static FVector SteamAt(const FTWFoot& Foot);
	int32 ValveHitBy(const FTWDamage& Damage, UPrimitiveComponent* Component) const;
	void BreakValve(int32 Valve, FTWDamage& Damage);
	void TickValves(double Dt);
	void Walk(double Dt);
	void PickAttack();
	void StartAttack();
	void StopAttacks();
	int32 SwingPart() const;
	void SetJibSolid(bool bSolid);
	FVector CannonMuzzle(int32 Index) const;
	bool IsPlayerAboard() const;
	void Shove(const FVector& V, double Amount, const FVector& From);
	void FootSteps();
};
