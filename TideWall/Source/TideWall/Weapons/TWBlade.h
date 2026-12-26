// ナイフと刀。振れば斬れ、突けば刺さり、投げると回転を整えて刃から当たる。敵弾も弾き返す
#pragma once

#include "Core/TWHandMath.h"
#include "Systems/TWModelDef.h"
#include "Weapons/TWItem.h"
#include "TWBlade.generated.h"

class ATWPawn;
class UAudioComponent;
class UMaterialInstanceDynamic;
class UTWModel;
struct FHitResult;

UCLASS()
class TIDEWALL_API ATWBlade : public ATWItem
{
	GENERATED_BODY()

public:
	ATWBlade();
	virtual void EndPlay(const EEndPlayReason::Type EndPlayReason) override;
	virtual void Tick(float DeltaSeconds) override;
	virtual void FollowHand() override;
	void Setup(FName Id);
	/** 刀に溜まった刃の光 0..3。弾きと撃破で 1 つずつ増え、大振りが波にして放つ */
	int32 Charges() const { return Stored; }

	// 点 1 = 柄の下側。刀だけ両手で持てる
	virtual bool QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const override;
	virtual bool BeginGrab(UTWHand& Hand, int32 Point) override;
	virtual void TickGrab(UTWHand& Hand, int32 Point, float Dt) override;
	virtual void EndGrab(UTWHand& Hand, int32 Point) override;

protected:
	virtual FTransform HeldTransform(const UTWHand& Hand) const override;
	virtual void OnGrabbed(UTWHand& Hand) override;
	virtual void OnReleased(UTWHand& Hand) override;

private:
	UPROPERTY() TObjectPtr<UTWModel> Model;
	const FTWWeaponDef* Def = nullptr;
	TArray<FVector> PrevEdge;                   // 前フレームの刃の位置(ワールド)
	FTWThrowTracker Tip;
	/** 斬ったばかりの相手と、次に入るまでの残り時間。2 体に触れていても交互に入らない */
	struct FCut
	{
		TWeakObjectPtr<AActor> Who;
		double Left = 0.0;
	};
	TArray<FCut> Cuts;
	FVector Flight = FVector::ZeroVector;
	FVector FlightAxis = FVector::RightVector;
	double FlightTime = 0.0;
	uint32 ThrowStyle = 0;

	bool bThrown = false;
	bool bSwinging = false;                     // 風切り音を 1 振り 1 回にする
	double WallCooldown = 0.0;
	double SpinLeft = 0.0;                      // 着弾で 0 になる残りの回転(度)
	TWeakObjectPtr<AActor> Seek;                // 投げた瞬間に狙っていた敵
	FQuat FlightPose = FQuat::Identity;         // 刃先が進行方向を向く姿勢

	// --- 刀
	/** 飛ぶ刃の波 */
	struct FWave
	{
		static constexpr int32 MaxHit = 12;
		FVector P = FVector::ZeroVector;
		FVector Dir = FVector::ForwardVector;
		FVector Side = FVector::RightVector;    // 弧の広がる向き
		double Gone = 0.0;
		double Left = 0.0;                      // 0 なら空き
		uint32 Shut = 0;                        // 壁に当たって消えた列
		uint32 Style = 0;
		double SinceDraw = 1.0e9;
		TWeakObjectPtr<AActor> Hit[MaxHit];
		int32 Num = 0;
	};
	FWave Waves[3];
	UPROPERTY(Transient) TObjectPtr<UMaterialInstanceDynamic> Glow;
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> Hum;
	bool bSword = false;
	double Length = 14.0;                       // 握りから切先まで (cm)
	TWeakObjectPtr<UTWHand> Off;                // 柄の下側を持つ手
	double AimAlpha = 0.0;
	FQuat AimOffset = FQuat::Identity;
	FTWFullSwing Full;
	int32 Stored = 0;
	double Shine = 0.0;                         // 溜まった・放った直後の明るさの残り
	float GlowFill = -1.0f;
	float GlowPower = -1.0f;
	FVector RootWas = FVector::ZeroVector;      // 前フレームの刃の根元と切先(軌跡と弾きに使う)
	FVector TipWas = FVector::ZeroVector;
	double SwingT = -1.0;                       // 確認用モードの自動の一振り 0..1
	double SwingSide = 1.0;

	bool IsTwoHanded() const { return Off.IsValid(); }
	void Store(int32 Count);
	void UpdateAim(double Dt);
	void PinOff();
	void Parry(const FVector& Root, const FVector& TipNow, double Speed, UTWHand& Hand);
	void Release(const FVector& Root, const ATWPawn& Pawn);
	void TickWaves(double Dt);
	void TickLook(double Dt);

	FVector DefPoint(const TCHAR* Name, const FVector& Fallback) const;
	uint32 PlayerStyle() const;
	void Launch(const FVector& Velocity);
	void Land(const FHitResult& Hit);
	void Sweep(double Dt);
	void Fly(double Dt);
};
