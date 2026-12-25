// 手に取る弾倉と実包。銃の口へ近づけると吸い付き、押し込むと装填される
#pragma once

#include "Core/TWHandMath.h"
#include "Weapons/TWItem.h"
#include "TWAmmo.generated.h"

class ATWWeapon;
struct FTWWeaponDef;

UENUM()
enum class ETWAmmoKind : uint8 { Magazine, Round, Loader };

UCLASS()
class TIDEWALL_API ATWAmmo : public ATWItem
{
	GENERATED_BODY()

public:
	ATWAmmo();
	virtual void Tick(float DeltaSeconds) override;

	/** 弾倉: InRounds 発入り。実包: 手に重ねて持つ数(散弾は 2)。Loader は回転式の 6 発込め */
	void Setup(FName WeaponId, ETWAmmoKind InKind, int32 InRounds);
	ETWAmmoKind Kind() const { return AmmoKind; }
	int32 Rounds() const { return Count; }
	/** 1 発使った後に呼ぶ。0 になったら消える */
	void Consume(int32 N);

protected:
	virtual void OnExpired() override;
	virtual FTransform HeldTransform(const UTWHand& Hand) const override;
	virtual void OnGrabbed(UTWHand& Hand) override;
	virtual void OnReleased(UTWHand& Hand) override;

private:
	UPROPERTY(Transient) TArray<TObjectPtr<UStaticMeshComponent>> Shown;
	ETWAmmoKind AmmoKind = ETWAmmoKind::Magazine;
	int32 Count = 0;
	FTWMagSeat Seat;
	double SeatAlpha = 0.0;                     // 0=外 1=奥
	TWeakObjectPtr<ATWWeapon> Near;
	double Cooldown = 0.0;

	const FTWWeaponDef* Def = nullptr;
	UPROPERTY(Transient) TObjectPtr<UStaticMeshComponent> Follower;
	double RoundSize = 3.0;                     // 実包の長さ (cm)
	double LoadT = -1.0;                        // 実包が装填口へ滑り込む進み。負なら手の中
	double Blend = 0.0;                         // 手の姿勢 → 挿入口に沿った姿勢
	FTransform Guided = FTransform::Identity;   // 挿入口に沿った姿勢(ワールド)

	ATWWeapon* FindGun() const;
	void ShowRounds();
	void Approach(double Dt);
	void GuideMagazine(ATWWeapon& Gun, const FTransform& Free);
	void GuideLoader(ATWWeapon& Gun, const FTransform& Free);
	void GuideRound(ATWWeapon& Gun, const FTransform& Free, double Dt);
	bool SeatNow();
	/** 口まで来たのに入らないことを手に伝える */
	void Refuse();
	void GiveBack();
	UStaticMeshComponent* AddShown(const TCHAR* MeshName, const FVector& At);
};
