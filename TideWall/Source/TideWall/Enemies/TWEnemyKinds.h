// 敵 4 種
#pragma once

#include "Enemies/TWEnemy.h"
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

private:
	double RotorAngle = 0.0;
	double Bank = 0.0;
	double Bob = 0.0;
	double DiveLeft = 0.0;
	FVector Spin = FVector::ZeroVector;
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

private:
	FTWGait Gait;
	double AimYaw = 0.0;
	double AimPitch = 0.0;
	double ArmKick = 0.0;
	double ShieldHp = 120.0;
	double Fall = 0.0;
	double VerticalSpeed = 0.0;
	bool bInit = false;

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

private:
	FTWGait Gait;
	bool bLeaping = false;
	bool bBit = false;
	double LeapTime = 0.0;
	double Jaw = 0.0;
	FVector Up = FVector::UpVector;
	bool bInit = false;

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
	virtual FVector Center() const override;
	virtual double TakeShot(FTWDamage& Damage, UPrimitiveComponent* Component) override;

	int32 ValvesLeft() const;

protected:
	virtual void TickAlive(double Dt) override;
	virtual void TickDead(double Dt) override;
	virtual bool IsWeakHit(const FTWDamage& Damage, UPrimitiveComponent* Component) const override;

private:
	FTWGait Gait;
	double ValveHp[3] = { 420.0, 420.0, 420.0 };
	double CapOpen[3] = { 0.0, 0.0, 0.0 };
	double TurretYaw = 0.0;
	double JibYaw = 0.0;
	double SwingT = -1.0;
	double SteamT = 0.0;
	double StompT = 0.0;
	double Kneel = 0.0;
	double SinkT = 0.0;
	int32 Attack = 0;
	bool bInit = false;

	void PoseBody(double Dt);
	void TickAttacks(double Dt);
};
