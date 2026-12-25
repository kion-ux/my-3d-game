// プレイヤー本体。HMD と両手の姿勢を集め、FTWMover で体を動かし、武器・フック・快適機能を束ねる
#pragma once

#include "GameFramework/Pawn.h"
#include "Core/TWMover.h"
#include "Player/TWInput.h"
#include "Systems/TWTypes.h"
#include "Systems/TWWorldQuery.h"
#include "TWPawn.generated.h"

class ATWItem;
class ATWWeapon;
class UAudioComponent;
class UCameraComponent;
class UMaterialInstanceDynamic;
class UMotionControllerComponent;
class UPointLightComponent;
class UStaticMeshComponent;
class UTWGauntlet;
class UTWHand;
class UTWCaptionPanel;
class UTWMenuPanel;
class UTWWristPanel;
class UTWRig;
class UTWSave;

UCLASS()
class TIDEWALL_API ATWPawn : public APawn
{
	GENERATED_BODY()

public:
	ATWPawn();
	virtual void BeginPlay() override;
	virtual void EndPlay(const EEndPlayReason::Type EndPlayReason) override;
	virtual void Tick(float DeltaSeconds) override;

	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall")
	FTWMoveConfig MoveConfig;

	// --- 体
	FTWMover& Mover() { return Move; }
	const FTWMover& Mover() const { return Move; }
	UTWHand* Hand(int32 Side) const { return Side == 0 ? LeftHand : RightHand; }
	UTWRig* Rig() const { return BodyRig; }
	UTWGauntlet* Gauntlet(int32 Side) const { return Side == 0 ? LeftGauntlet : RightGauntlet; }
	FVector HeadLocation() const;
	FRotator HeadRotation() const;
	/** 敵が狙う点 */
	FVector Chest() const;
	/** 今の動きを ETWStyle のビットで返す */
	uint32 StyleNow() const;
	bool IsFlat() const { return bFlat; }

	// --- 体力 (0..100)
	double Health() const { return Hp; }
	bool IsDead() const { return bDead; }
	void Hurt(double Amount, const FVector& From);
	void Heal(double Amount);
	/** 敵弾との当たり判定。線分が体のカプセルに触れたか */
	bool SegmentHitsBody(const FVector& A, const FVector& B, double Radius) const;

	// --- 進行側から
	void Respawn(const FVector& Feet, float Yaw);
	void SetPaused(bool bInPaused);
	void Shake(float Strength);                 // 触覚と視野の縁だけで伝える(カメラは揺らさない)
	/** 足場を失った・落水したときに最後の安全な場所へ戻す */
	void Rescue();

	UTWMenuPanel* MenuPanel() const { return Menu; }
	UTWSave* Settings() const { return Save; }
	void ApplySettings();
	void Recenter();

private:
	UPROPERTY() TObjectPtr<USceneComponent> Origin;            // 追跡空間の床
	UPROPERTY() TObjectPtr<UCameraComponent> Camera;
	UPROPERTY() TObjectPtr<UMotionControllerComponent> GripPose[2];
	UPROPERTY() TObjectPtr<UMotionControllerComponent> AimPose[2];
	UPROPERTY() TObjectPtr<UTWHand> LeftHand;
	UPROPERTY() TObjectPtr<UTWHand> RightHand;
	UPROPERTY() TObjectPtr<UTWGauntlet> LeftGauntlet;
	UPROPERTY() TObjectPtr<UTWGauntlet> RightGauntlet;
	UPROPERTY() TObjectPtr<UTWRig> BodyRig;
	UPROPERTY() TObjectPtr<UStaticMeshComponent> Shade;        // 視野の縁を暗くする球
	UPROPERTY(Transient) TObjectPtr<UMaterialInstanceDynamic> ShadeMaterial;
	UPROPERTY() TObjectPtr<UTWWristPanel> Wrist;
	UPROPERTY() TObjectPtr<UTWCaptionPanel> Caption;
	UPROPERTY() TObjectPtr<UTWMenuPanel> Menu;
	UPROPERTY() TObjectPtr<UStaticMeshComponent> Laser;
	UPROPERTY(Transient) TObjectPtr<UTWInput> InputReader;
	UPROPERTY(Transient) TObjectPtr<UTWSave> Save;
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> WindLoop;
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> SlideLoop;

	FTWMover Move;
	FTWUEWorldQuery Query;
	FTWInputFrame Input;
	double Yaw = 0.0;                           // 追跡空間の向き
	FVector LastHeadLocal = FVector::ZeroVector;
	bool bFlat = false;
	bool bPaused = false;
	bool bDead = false;
	double Hp = 100.0;
	double SinceHurt = 100.0;
	double TurnLatch = 0.0;
	double ShadeNow = 0.0;
	double FlatPitch = 0.0;
	double FlatEye = 165.0;
	FVector HurtDir = FVector::ZeroVector;
	FVector SafeFeet = FVector::ZeroVector;
	double SafeT = 0.0;

	void GatherHands(double Dt);
	void GatherFlatHands(double Dt);
	void TickMove(double Dt);
	void TickTurn(double Dt);
	void TickFeedback(double Dt);
	void TickComfort(double Dt);
	void TickPanels(double Dt);
	void PlaceOrigin();
};
