// コントローラー入力の読み取り。OpenXR (Touch) とキーボード+マウスの確認用モードを同じ形にそろえる
#pragma once

#include "CoreMinimal.h"
#include "InputCoreTypes.h"
#include "UObject/Object.h"
#include "TWInput.generated.h"

class APlayerController;
class UEnhancedPlayerInput;
class UInputAction;
class UInputMappingContext;

struct FTWButton
{
	bool bDown = false;
	bool bPressed = false;                      // このフレームで押した
	bool bReleased = false;
	double Held = 0.0;                          // 押し続けている秒数。離したフレームは直前の値

	void Update(bool bNow, double Dt);
};

struct FTWHandButtons
{
	float Grip = 0.0f;                          // 0..1
	float Trigger = 0.0f;
	FVector2D Stick = FVector2D::ZeroVector;
	FTWButton GripButton;                       // しきい値 0.55 で握り、0.35 で離す
	FTWButton TriggerButton;
	FTWButton Lower;                            // A / X
	FTWButton Upper;                            // B / Y
	FTWButton StickClick;
};

struct FTWFlatInput
{
	FVector2D Move = FVector2D::ZeroVector;
	FVector2D Look = FVector2D::ZeroVector;     // このフレームの回転量(度)
	FTWButton Fire;                             // 左クリック
	FTWButton HookLeft;                         // Q
	FTWButton HookRight;                        // E / 右クリック
	FTWButton Reload;                           // R
	FTWButton Next;                             // 数字・ホイールで持ち替え
	FTWButton Use;                              // F
	FTWButton Focus;                            // V。コントローラーでは回転用スティックの押し込み
	int32 Slot = INDEX_NONE;                    // 1..5 を押したら 0..4
};

struct FTWInputFrame
{
	FTWHandButtons Hand[2];                     // 0=左 1=右
	FTWButton Menu;
	FTWButton Jump;                             // 右スティック上 / Space
	bool bCrouch = false;
	bool bSprint = false;
	FTWFlatInput Flat;
};

/**
 * OpenXR はセッション開始前に登録された Input Mapping Context のアクションにしか値を流さない。
 * そのため /Game/TideWall/Input/IMC_TideWall (DefaultInput.ini で登録済み) のアクションの値を読む。キーの直接参照は確認用モードだけで使う。
 */
UCLASS()
class TIDEWALL_API UTWInput : public UObject
{
	GENERATED_BODY()

public:
	/**
	 * 入力アセットが無いときだけ、同じ中身のコンテキストを作って Enhanced Input の設定へ足す。
	 * OpenXR がセッションへ結び付けるのは 1 度きりなので、モジュールの StartupModule から呼ぶ。何度呼んでもよい
	 */
	static void RegisterFallback();

	void Setup(APlayerController* Controller);
	bool IsReady() const { return Pc != nullptr; }
	void Read(double Dt, bool bFlat, FTWInputFrame& InOut);

private:
	UPROPERTY(Transient) TObjectPtr<APlayerController> Pc;
	/** 値を読むあいだ生かしておくためだけに持つ */
	UPROPERTY(Transient) TArray<TObjectPtr<const UInputMappingContext>> Contexts;
	UPROPERTY(Transient) TArray<TObjectPtr<const UInputAction>> Actions;

	float Value(const UEnhancedPlayerInput* Source, int32 Action) const;
	FVector2D Stick(const UEnhancedPlayerInput* Source, int32 Action) const;
	bool Down(const FKey& Key) const;
	void ReadTouch(double Dt, FTWInputFrame& InOut) const;
	void ReadDesk(double Dt, FTWInputFrame& InOut) const;
};
