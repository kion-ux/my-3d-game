// 動く仕掛けの土台と、すべての仕掛け。プレイヤーが乗る・掛ける・撃つ・握ることができる
#pragma once

#include "GameFramework/Actor.h"
#include "Systems/TWTypes.h"
#include "TWGimmick.generated.h"

class UAudioComponent;
class UInstancedStaticMeshComponent;
class UPointLightComponent;
class UStaticMeshComponent;
class UTWModel;

UCLASS(Abstract)
class TIDEWALL_API ATWGimmick : public AActor, public ITWSurfaceSource
{
	GENERATED_BODY()

public:
	ATWGimmick();
	virtual void BeginPlay() override;
	virtual void EndPlay(const EEndPlayReason::Type EndPlayReason) override;

	/** 進行側が名指しで動かすための名前 */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") FName GimmickName;

	/** 進行側からの合図。What は "Power" "Open" "Close" "Reset" など */
	virtual void Signal(FName What, double Value) {}
	virtual void DescribeSurface(const UPrimitiveComponent* Component, const FVector& Normal, ETWSurface& OutSurface, uint8& OutFlags) const override;

protected:
	UPROPERTY() TObjectPtr<USceneComponent> RootScene;
	UPROPERTY() TObjectPtr<UTWModel> Model;
	ETWSurface Surface = ETWSurface::Metal;
};

/** 昇降機: 停止階を往復する。レバー不要、乗ると動き出す */
UCLASS()
class TIDEWALL_API ATWLift : public ATWGimmick
{
	GENERATED_BODY()

public:
	ATWLift();
	virtual void BeginPlay() override;
	virtual void Tick(float DeltaSeconds) override;
	virtual void Signal(FName What, double Value) override;

	/** 停止位置(アクター原点からの高さ cm、昇順) */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") TArray<float> Stops;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") float Speed = 420.0f;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") float Wait = 2.5f;

private:
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> Loop;
	int32 Target = 0;
	int32 Step = 1;
	double Height = 0.0;
	double Velocity = 0.0;
	double WaitLeft = 0.0;
};

/** ジップライン。Points はワールド座標の折れ線(高い側から) */
UCLASS()
class TIDEWALL_API ATWZipline : public ATWGimmick, public ITWGrabbable
{
	GENERATED_BODY()

public:
	ATWZipline();
	virtual void BeginPlay() override;
	virtual void EndPlay(const EEndPlayReason::Type EndPlayReason) override;
	virtual void Tick(float DeltaSeconds) override;

	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") TArray<FVector> Points;

	virtual bool QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const override;
	virtual bool BeginGrab(UTWHand& Hand, int32 Point) override;
	virtual void TickGrab(UTWHand& Hand, int32 Point, float Dt) override;
	virtual void EndGrab(UTWHand& Hand, int32 Point) override;

private:
	UPROPERTY(Transient) TArray<TObjectPtr<UStaticMeshComponent>> Cables;
	UPROPERTY(Transient) TObjectPtr<UStaticMeshComponent> Handle;
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> Loop;
	double HandleDist = 0.0;
	double Length = 0.0;

	FVector At(double Distance) const;
	double Closest(const FVector& P, FVector& Out) const;
};

/** 水車。羽根に乗れる・フックできる */
UCLASS()
class TIDEWALL_API ATWWheel : public ATWGimmick
{
	GENERATED_BODY()

public:
	ATWWheel();
	virtual void BeginPlay() override;
	virtual void Tick(float DeltaSeconds) override;
	virtual void Signal(FName What, double Value) override;

	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") float DegreesPerSecond = 9.0f;

private:
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> Loop;
	double Angle = 0.0;
	double Rate = 1.0;
	double RateGoal = 1.0;
};

/** 水門。Signal("Open"/"Close")、開くと滝が流れる */
UCLASS()
class TIDEWALL_API ATWGate : public ATWGimmick
{
	GENERATED_BODY()

public:
	ATWGate();
	virtual void BeginPlay() override;
	virtual void Tick(float DeltaSeconds) override;
	virtual void Signal(FName What, double Value) override;

	/** true=大水門 false=運河の小水門 */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") bool bGreat = true;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") float OpenHeight = 1400.0f;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") float StartOpen = 0.35f;

private:
	UPROPERTY() TObjectPtr<UStaticMeshComponent> Fall;
	UPROPERTY() TObjectPtr<UStaticMeshComponent> Foam;
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> FallLoop;
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> MoveLoop;
	double Open = 0.0;
	double Goal = 0.0;
};

/** 蒸気の噴き出し口。乗ると打ち上げられる */
UCLASS()
class TIDEWALL_API ATWVent : public ATWGimmick
{
	GENERATED_BODY()

public:
	ATWVent();
	virtual void Tick(float DeltaSeconds) override;

	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") FVector LaunchVelocity = FVector(0.0, 0.0, 1650.0);

private:
	double Charge = 1.0;
	double PuffT = 0.0;
};

/** 赤い圧力タンク。撃つと爆発する */
UCLASS()
class TIDEWALL_API ATWTank : public ATWGimmick, public ITWShootable
{
	GENERATED_BODY()

public:
	ATWTank();
	virtual void Tick(float DeltaSeconds) override;
	virtual void Signal(FName What, double Value) override;
	virtual double TakeShot(FTWDamage& Damage, UPrimitiveComponent* Component) override;

private:
	double Hp = 60.0;
	double Fuse = -1.0;
	uint32 Style = 0;
	bool bBroken = false;
	double Return = 0.0;
};

/** 歩いて回る起重機。腕の先にフックでき、撃つと旋回する */
UCLASS()
class TIDEWALL_API ATWCrane : public ATWGimmick, public ITWShootable
{
	GENERATED_BODY()

public:
	ATWCrane();
	virtual void BeginPlay() override;
	virtual void Tick(float DeltaSeconds) override;
	virtual double TakeShot(FTWDamage& Damage, UPrimitiveComponent* Component) override;

	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") float SwingDegrees = 70.0f;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") float Period = 16.0f;

private:
	double Phase = 0.0;
	double Boost = 0.0;
};

/** 制御盤。波を片付けた後、レバーを引き切ると塔が復旧する */
UCLASS()
class TIDEWALL_API ATWConsole : public ATWGimmick, public ITWGrabbable
{
	GENERATED_BODY()

public:
	ATWConsole();
	virtual void BeginPlay() override;
	virtual void EndPlay(const EEndPlayReason::Type EndPlayReason) override;
	virtual void Tick(float DeltaSeconds) override;
	virtual void Signal(FName What, double Value) override;

	/** 0..2=各塔 3=工房の開始レバー */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") int32 Stage = 0;

	virtual bool QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const override;
	virtual bool BeginGrab(UTWHand& Hand, int32 Point) override;
	virtual void TickGrab(UTWHand& Hand, int32 Point, float Dt) override;
	virtual void EndGrab(UTWHand& Hand, int32 Point) override;

private:
	UPROPERTY() TObjectPtr<UPointLightComponent> Lamp;
	double Lever = 0.0;                         // 0..1
	bool bPower = false;
	bool bThrown = false;
};

/** 鐘。撃つと鳴り、近くの番機がひるむ */
UCLASS()
class TIDEWALL_API ATWBell : public ATWGimmick, public ITWShootable
{
	GENERATED_BODY()

public:
	ATWBell();
	virtual void Tick(float DeltaSeconds) override;
	virtual double TakeShot(FTWDamage& Damage, UPrimitiveComponent* Component) override;

private:
	double Angle = 0.0;
	double Speed = 0.0;
	double Rest = 0.0;
};

/** 訓練用の的。倒れて数秒で起き上がる。Travel を入れると左右に動く */
UCLASS()
class TIDEWALL_API ATWTarget : public ATWGimmick, public ITWShootable
{
	GENERATED_BODY()

public:
	ATWTarget();
	virtual void BeginPlay() override;
	virtual void Tick(float DeltaSeconds) override;
	virtual double TakeShot(FTWDamage& Damage, UPrimitiveComponent* Component) override;

	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") FVector Travel = FVector::ZeroVector;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") float Period = 5.0f;

private:
	double Tilt = 0.0;
	double Speed = 0.0;
	double DownLeft = 0.0;
	double Clock = 0.0;
	FVector Base = FVector::ZeroVector;
};

/** 弾薬箱。近づくとふたが開き、予備弾を補充する */
UCLASS()
class TIDEWALL_API ATWAmmoCrate : public ATWGimmick
{
	GENERATED_BODY()

public:
	ATWAmmoCrate();
	virtual void BeginPlay() override;
	virtual void Tick(float DeltaSeconds) override;

private:
	UPROPERTY() TObjectPtr<UStaticMeshComponent> Box;
	UPROPERTY() TObjectPtr<UStaticMeshComponent> Lid;
	double Open = 0.0;
	double Rest = 0.0;
};
