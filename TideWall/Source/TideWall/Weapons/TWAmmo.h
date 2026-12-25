// 手に取る弾倉と実包。銃の口へ近づけると吸い付き、押し込むと装填される
#pragma once

#include "Core/TWHandMath.h"
#include "Weapons/TWItem.h"
#include "TWAmmo.generated.h"

class ATWWeapon;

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
	virtual FTransform HeldTransform(const UTWHand& Hand) const override;
	virtual void OnReleased(UTWHand& Hand) override;

private:
	UPROPERTY(Transient) TArray<TObjectPtr<UStaticMeshComponent>> Shown;
	ETWAmmoKind AmmoKind = ETWAmmoKind::Magazine;
	int32 Count = 0;
	FTWMagSeat Seat;
	double SeatAlpha = 0.0;                     // 0=外 1=奥
	TWeakObjectPtr<ATWWeapon> Near;
	double Cooldown = 0.0;

	ATWWeapon* FindGun() const;
	void ShowRounds();
};
