// 片手: 追跡姿勢、手の見た目、握る相手の管理、触覚
#pragma once

#include "Components/SceneComponent.h"
#include "Core/TWHandMath.h"
#include "Player/TWInput.h"
#include "Systems/TWTypes.h"
#include "TWHand.generated.h"

class ATWItem;
class ATWPawn;
class UStaticMesh;
class UStaticMeshComponent;

/** 手の形。SM_Hand_<R|L>_<名前> に対応する */
UENUM()
enum class ETWHandPose : uint8 { Free, Grip, Fore, Mag, Pinch, Climb, Fist };

/**
 * このコンポーネントの姿勢 = 掌の中心。+X が銃口の向き、+Z が親指側(ASSETS.md の握り基準)。
 * 武器を握っている間は手のメッシュを武器側へ貼り付け、反動や両手構えに追従させる。
 */
UCLASS()
class TIDEWALL_API UTWHand : public USceneComponent
{
	GENERATED_BODY()

public:
	UTWHand();

	/** ATWPawn が毎フレーム呼ぶ。姿勢を決めてから握りの判定をする */
	void UpdatePose(const FTransform& PalmWorld, bool bInTracked, double Dt);
	void UpdateGrab(const FTWHandButtons& Buttons, double Dt);

	int32 Side() const { return Index; }        // 0=左 1=右
	bool IsRight() const { return Index == 1; }
	bool IsTracked() const { return bTracked; }
	UTWHand* Other() const;
	ATWPawn* Pawn() const;
	const FTWHandButtons& Buttons() const { return Btn; }

	FVector Palm() const { return GetComponentLocation(); }
	/** ワールドの速度。軌跡がまだ無いときは体の速度 */
	FVector HandVelocity() const;
	const FTWThrowTracker& Tracker() const { return Track; }
	/** 1 段回った・瞬間移動した・停止が解けたフレーム。姿勢の飛びを振りや投げに数えない。UpdatePose の前に毎フレーム呼ぶ */
	void SetMotionCut(bool bInCut);
	bool IsMotionCut() const { return bMotionCut; }

	// --- 握っている相手
	UObject* HeldObject() const { return Held.Get(); }  // ITWGrabbable を実装したアクターまたはコンポーネント
	int32 HeldPoint() const { return HeldIndex; }
	ATWItem* HeldItem() const;                  // 主の握りで持っている ATWItem。無ければ nullptr
	bool IsEmpty() const { return !Held.IsValid(); }
	/** 強制的に持たせる/離させる。相手の BeginGrab / EndGrab を呼ぶ */
	bool Grab(UObject* Target, int32 Point);
	void Release();
	/** 相手側から「もう握っていない」ことにする(EndGrab を呼ばない) */
	void Forget();
	/** 地形を掴んでいる(FTWMover::bHandHold)。手の形と物を掴む判定に使う */
	void SetClimbing(bool bInClimbing) { bClimbing = bInClimbing; }

	// --- 見た目
	void SetPose(ETWHandPose InPose) { Pose = InPose; }
	/** 手のメッシュを相手に貼り付ける。World は掌の姿勢。毎フレーム呼ぶ。呼ばないフレームは追跡位置へ戻る */
	void PinVisual(const FTransform& World);
	/** 今光らせている候補の位置。UI が印を出す */
	bool HoverPoint(FVector& Out) const;

	/** Amplitude 0..1。強い方・長い方が優先される */
	void Haptic(float Amplitude, float Seconds, float Frequency = 0.5f);
	/** 一時停止や場面の切り替えで、鳴りっぱなしにしない */
	void StopHaptics();
	/** 溜めた振動を送る。UpdateGrab が呼ぶ。停止中は UpdateGrab が回らないので ATWPawn が直接呼ぶ */
	void TickHaptics(double Dt);
	/** 前腕の付け根。見えている手(武器や縁に貼り付いた姿勢)に付いて動く。発射機と手首の表示板を付ける */
	USceneComponent* Forearm() const { return ForearmRoot; }

	void Init(int32 InSide);

private:
	UPROPERTY(Transient)
	TObjectPtr<UStaticMeshComponent> Visual;
	UPROPERTY(Transient)
	TObjectPtr<USceneComponent> ForearmRoot;
	/** 全ての形を先に読んでおく。遊んでいる最中の読み込みは引っかかりになる */
	UPROPERTY(Transient)
	TArray<TObjectPtr<UStaticMesh>> Shapes;

	TWeakObjectPtr<UObject> Held;
	int32 HeldIndex = 0;
	int32 Index = 1;
	bool bTracked = false;
	bool bClimbing = false;
	bool bMotionCut = false;
	bool bBeginning = false;                    // 相手の BeginGrab を呼んでいる最中
	bool bWantGrab = false;                     // 握り込んだ直後で、まだ何も掴んでいない
	FTWHandButtons Btn;
	FTWThrowTracker Track;
	ETWHandPose Pose = ETWHandPose::Free;
	bool bPinned = false;
	int32 ShownShape = INDEX_NONE;
	TWeakObjectPtr<UObject> Hover;
	FTWGrabQuery HoverQuery;
	float HapticAmp = 0.0f;
	float HapticFreq = 0.5f;
	double HapticLeft = 0.0;
	float HapticSent = 0.0f;
	double HapticAge = 0.0;
	double Curl = 0.0;

	bool FindBest(TWeakObjectPtr<UObject>& OutTarget, FTWGrabQuery& OutQuery) const;
	void ShowShape(int32 Shape);
	void UpdateVisual(double Dt);
	void SendHaptics(float Amplitude, float Frequency);
};
