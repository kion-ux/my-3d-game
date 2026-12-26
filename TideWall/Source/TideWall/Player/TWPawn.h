// プレイヤー本体。HMD と両手の姿勢を集め、FTWMover で体を動かし、武器・フック・快適機能を束ねる
#pragma once

#include "GameFramework/Pawn.h"
#include "Core/TWFocus.h"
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
class USceneComponent;
class UStaticMeshComponent;
class UTWGauntlet;
class ATWEnemy;
class UTWHand;
class UTWCaptionPanel;
class UTWMenuPanel;
class UTWTrickPanel;
class UTWWristPanel;
struct FTWScoreEvent;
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

	// --- 集中と技
	/** 敵の世界が遅くなっている最中か */
	bool IsFocused() const { return Zone.bOn; }
	FTWFocus& Focus() { return Zone; }
	const FTWFocus& Focus() const { return Zone; }
	/** 敵の弾や体当たりが、避けた体をかすめた。速く動いていたときだけ「間一髪」になる */
	void Graze(const FVector& At);
	/** 前のフレームの胸と頭。かすめたかどうかの判定に使う */
	const FVector& ChestBefore() const { return ChestWas; }
	const FVector& HeadBefore() const { return HeadWas; }
	/** 弾を弾き返した */
	void NotifyDeflect(const FVector& At, int32 Count);
	/** 撃破の褒美: 体力、空中の一跳び、集中のゲージ */
	void Reward(const FTWScoreEvent& Score);
	/** 両手の強い手応えだけ。視野の縁は暗くしない */
	void Thump(float Strength, float Seconds = 0.07f);
	/** 蹴った直後。体当たりや噛みつきを受けない */
	bool IsKicking() const { return KickGrace > 0.0; }
	/** この起動で実際にやってみせた動作 (ETWLesson)。手ほどきが読む */
	int32 Feats() const { return Done; }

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
	UPROPERTY() TObjectPtr<UTWTrickPanel> Trick;               // 倒した敵の近くに出る技名
	UPROPERTY() TObjectPtr<UTWMenuPanel> Menu;
	UPROPERTY() TObjectPtr<UStaticMeshComponent> Laser;
	UPROPERTY(Transient) TObjectPtr<UTWInput> InputReader;
	UPROPERTY(Transient) TObjectPtr<UTWSave> Save;
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> WindLoop;
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> SlideLoop;

	UPROPERTY(Transient) TObjectPtr<UAudioComponent> HeartLoop;
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> FocusLoop;

	FTWMover Move;
	FTWUEWorldQuery Query;
	FTWInputFrame Input;

	// --- 追跡空間。ワールドへは OriginAt と Yaw だけで写す (Player/TWTracking.h)
	double Yaw = 0.0;                           // 追跡空間の向き
	FVector OriginAt = FVector::ZeroVector;     // 追跡空間の床の原点(ワールド)
	FVector HeadLocal = FVector(0.0, 0.0, 165.0);
	FQuat HeadLocalRot = FQuat::Identity;
	FVector LastHeadLocal = FVector::ZeroVector;
	FTransform PalmLocal[2];
	FQuat AimLocal[2] = { FQuat::Identity, FQuat::Identity };
	bool bPalmTracked[2] = { false, false };
	FVector RoomStep = FVector::ZeroVector;     // このフレームに現実で歩いたぶん(ワールド)
	bool bHaveHead = false;
	int32 RecenterLeft = 0;                     // ランタイムが原点を置き直す知らせの後、姿勢の飛びを待つ残りフレーム
	bool bFacePending = true;                   // 最初に頭が見えたとき、FaceYaw を向かせる
	double FaceYaw = 0.0;
	bool bSnapped = false;                      // このフレームに 1 段回った
	bool bPoseCut = false;                      // 瞬間移動・停止の直後。次に手を動かすとき、飛びを速さに数えない
	double EyeLower = 0.0;                      // しゃがみ・滑り込みで目を下げている量

	bool bFlat = false;
	bool bAutoFlat = false;                     // HMD が見つからないので確認用モードにした
	bool bPaused = false;
	bool bDead = false;
	double Hp = 100.0;
	double SinceHurt = 100.0;
	double TurnLatch = 0.0;
	double ShadeNow = 0.0;
	double FlatPitch = 0.0;
	double FlatEye = 165.0;
	FVector HurtDir = FVector::ZeroVector;
	double HurtGlow = 0.0;
	FVector SafeFeet = FVector::ZeroVector;
	FVector SafeNext = FVector::ZeroVector;
	double SafeT = 0.0;
	double Fade = 1.0;                          // 1 = 真っ暗。開始時は暗転から明ける
	double RescueLeft = -1.0;                   // 0 以上なら救助の暗転中
	double PulseShade = 0.0;

	// --- 操作の読み替え
	int32 HookBy[2] = { 0, 0 };                 // 射出している操作 0=なし 1=引き金 2=上ボタン
	double HookReel[2] = { 0.0, 0.0 };
	bool bSprintOn = false;
	double FullStick = 0.0;
	bool bRecenterDone = false;
	int32 LaserHand = 1;
	bool bLaserOnMenu = false;
	bool bMenuTrigger[2] = { false, false };    // 頁を押した引き金。離すまで手の物へ渡さない
	bool bFlatReach = false;
	FVector FlatReach = FVector::ZeroVector;
	bool bInputReady = false;
	bool bWantPause = false;                    // HMD を外した知らせ。処理は次の Tick で
	double DiagnoseLeft = 5.0;                  // 入力の割り当てを記録するまでの秒数
	float ScreenBase = -1.0f;                   // 設定ファイルが決めた描画倍率
	int32 FoveationBase = -1;

	// --- 照準の印は左右を 1 フレームおきに調べる
	struct FAim
	{
		FVector At = FVector::ZeroVector;
		bool bValid = false;
		bool bAssisted = false;
	};
	FAim Aim[2];
	int32 AimTurn = 0;

	// --- 集中・間一髪・蹴り
	FTWFocus Zone;
	FVector ChestWas = FVector::ZeroVector;
	FVector HeadWas = FVector::ZeroVector;
	double KickGrace = 0.0;
	double GrazeLock = 0.0;
	int32 Done = 0;                             // ETWLesson
	int32 StreakTurn = 0;                       // 風の筋を出す位置の順番

	// --- フックで捕まえた敵。FTWMover は敵を知らないので、鉤の動きもここで決める
	enum class ECatch : uint8 { None, Fly, Pull, Hang, Tow, Back };
	struct FCatch
	{
		TWeakObjectPtr<ATWEnemy> Enemy;
		ECatch State = ECatch::None;
		double T = 0.0;
		double Speed = 0.0;
		FVector Tip = FVector::ZeroVector;
		FVector Dir = FVector::ForwardVector;
		bool bFired = false;                    // この Tick の合図。FTWMover の合図と一緒に音と手応えへ回す
		bool bBit = false;
		bool bLetGo = false;
	};
	FCatch Catch[2];
	TWeakObjectPtr<ATWEnemy> Prey[2];           // 照準の先にいる、捕まえられる敵

	FDelegateHandle HeadsetOff;
	FDelegateHandle HeadsetBackground;
	FDelegateHandle HeadsetRecenter;

	void EnsureInput();
	void SetFlat(bool bInFlat);
	void ReadHead();
	void TickTurn(double Dt);
	void GatherHands();
	void GatherFlatHands();
	void TakeSlot(int32 Slot);
	void PoseHands(double Dt);
	void ReadHooks(FTWMoveInput& In);
	void TickMove(double Dt);
	void TickZone(double Dt, bool bControl);
	/** 敵へ向けた射出と、捕まえている間の操作を、FTWMover へ渡す前に抜き取る */
	void TakeHooks(FTWMoveInput& In, bool bControl);
	void TickCatch(double Dt);
	void DropCatch(int32 Side, bool bBack);
	bool IsTowed() const { return Catch[0].State == ECatch::Tow || Catch[1].State == ECatch::Tow; }
	/** 鋼索と音に渡す、今の鉤の様子。敵を捕まえている間はその敵の位置 */
	FTWHook ShownHook(int32 Side) const;
	ATWEnemy* FindPrey(const FVector& From, const FVector& Dir) const;
	void TickKick(double Dt);
	void Streaks(int32 Count, const FVector& Dir);
	void TickSafety(double Dt);
	void TickAim();
	void TickFeedback(double Dt);
	void TickComfort(double Dt);
	void TickPanels(double Dt);
	void PlaceOrigin();
	void StopFeel();
	void OpenPause();
	void OnHeadsetOff();
	void OnHeadsetRecenter();
	bool UsesTrigger(int32 Side) const;
	/** 移動に使う手。左利き設定で入れ替わる */
	int32 MoveSide() const;
};
