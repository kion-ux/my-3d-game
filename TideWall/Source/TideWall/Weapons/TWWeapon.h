// 銃 1 丁。FTWGun の状態を部品の動きに映し、両手操作・手動リロード・発射を受け持つ
#pragma once

#include "Core/TWGun.h"
#include "Core/TWHandMath.h"
#include "Systems/TWModelDef.h"
#include "Weapons/TWItem.h"
#include "TWWeapon.generated.h"

class ATWAmmo;
class UPointLightComponent;
class UTWModel;

/** 銃の握り点 */
namespace ETWGunPoint
{
	enum Type : int32
	{
		Grip = 0,
		Support = 1,      // 先台・ハンドガード
		Action = 2,       // スライド / チャージングハンドル。ポンプは Support と同じ手で動かす
		Mag = 3,          // 入っている弾倉をつかんで抜く
		Cylinder = 4,     // 開いた回転弾倉(押し出し棒・押し戻し)
		Hammer = 5
	};
}

UCLASS()
class TIDEWALL_API ATWWeapon : public ATWItem
{
	GENERATED_BODY()

public:
	ATWWeapon();
	virtual void Tick(float DeltaSeconds) override;

	/** 生成直後に 1 度だけ呼ぶ。Id は "P9" "C57" "S12" "R44" */
	void Setup(FName Id, bool bLoaded);
	const FTWWeaponDef* Definition() const { return Def; }
	FTWGun& Gun() { return Mech; }
	const FTWGun& Gun() const { return Mech; }

	/** 手元の操作: 下ボタン。短押し=弾倉を落とす/遊底を閉じる、長押し=切り替え */
	void PressLower(bool bLong);

	// --- 装填(手に持った弾倉・弾から呼ばれる)
	/** 挿入口。弾倉と弾の両方で使う */
	bool Mouth(FVector& OutAt, FVector& OutDir) const;
	bool SeatMagazine(ATWAmmo* Mag);
	bool SeatRound(ATWAmmo* Round);
	/** この弾種を今受け入れられるか */
	bool Accepts(const ATWAmmo& Ammo) const;

	/** 確認用モードの自動リロード */
	void AutoReload();
	void AddReserveToRig(int32 Rounds);

	FTransform MuzzleWorld() const;
	bool IsTwoHanded() const { return Off.IsValid(); }

	virtual bool QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const override;
	virtual bool BeginGrab(UTWHand& Hand, int32 Point) override;
	virtual void TickGrab(UTWHand& Hand, int32 Point, float Dt) override;
	virtual void EndGrab(UTWHand& Hand, int32 Point) override;

protected:
	virtual FTransform HeldTransform(const UTWHand& Hand) const override;

private:
	UPROPERTY() TObjectPtr<UTWModel> Model;
	UPROPERTY() TObjectPtr<UPointLightComponent> Flash;
	/** 装着中の弾倉の見た目 */
	UPROPERTY(Transient) TObjectPtr<UStaticMeshComponent> SeatedMag;
	UPROPERTY(Transient) TArray<TObjectPtr<UStaticMeshComponent>> SeatedRounds;
	UPROPERTY(Transient) TArray<TObjectPtr<UStaticMeshComponent>> CylinderRounds;
	UPROPERTY(Transient) TObjectPtr<UStaticMeshComponent> ChamberRound;

	const FTWWeaponDef* Def = nullptr;
	FTWGun Mech;
	FTWRecoil Recoil;
	FTWRandom Rng;
	TWeakObjectPtr<UTWHand> Off;                // 支え・操作している手
	int32 OffPoint = 0;
	FVector OffStart = FVector::ZeroVector;     // 掴んだ瞬間の手の位置(銃空間)
	double OffStartPos = 0.0;
	double FlashLeft = 0.0;
	double FlickClock = 0.0;
	double LowerHeld = 0.0;

	void Fire(int32 Count);
	void PushEvents();
	void Animate(double Dt);
	void ShowRounds();
	int32 PartIndex(const TCHAR* Name) const;
};
