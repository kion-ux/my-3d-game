// コントローラーとキーボードの読み取り。Touch の値はアクションから、確認用モードの値はキーから取る
#include "Player/TWInput.h"

#include "CoreGlobals.h"
#include "Engine/LocalPlayer.h"
#include "EnhancedActionKeyMapping.h"
#include "EnhancedInputDeveloperSettings.h"
#include "EnhancedInputSubsystems.h"
#include "EnhancedPlayerInput.h"
#include "GameFramework/PlayerController.h"
#include "InputAction.h"
#include "InputActionValue.h"
#include "InputMappingContext.h"
#include "Misc/PackageName.h"
#include "TideWall.h"
#include "UObject/Package.h"

namespace
{
	/** Actions の添字。並びは TWInput_Rows と同じ */
	enum ETWInputSlot : int32
	{
		TWIn_LTrigger,
		TWIn_LGrip,
		TWIn_LStick,
		TWIn_LX,
		TWIn_LY,
		TWIn_LClick,
		TWIn_LMenu,
		TWIn_RTrigger,
		TWIn_RGrip,
		TWIn_RStick,
		TWIn_RA,
		TWIn_RB,
		TWIn_RClick,
		TWIn_Read,                              // ここまで読む。以降は割り当て漏れを作らないためだけに登録する
	};

	struct FTWInputRow
	{
		const TCHAR* Name;
		FKey Key;
		EInputActionValueType Type;
	};

	// EKeys の中身は起動時に作られるので、静的変数にせず呼ばれたときに組み立てる
	TArray<FTWInputRow> TWInput_Rows()
	{
		return {
			{ TEXT("IA_L_Trigger"), EKeys::OculusTouch_Left_Trigger_Axis, EInputActionValueType::Axis1D },
			{ TEXT("IA_L_Grip"), EKeys::OculusTouch_Left_Grip_Axis, EInputActionValueType::Axis1D },
			{ TEXT("IA_L_Stick"), EKeys::OculusTouch_Left_Thumbstick_2D, EInputActionValueType::Axis2D },
			{ TEXT("IA_L_X"), EKeys::OculusTouch_Left_X_Click, EInputActionValueType::Boolean },
			{ TEXT("IA_L_Y"), EKeys::OculusTouch_Left_Y_Click, EInputActionValueType::Boolean },
			{ TEXT("IA_L_StickClick"), EKeys::OculusTouch_Left_Thumbstick_Click, EInputActionValueType::Boolean },
			{ TEXT("IA_L_Menu"), EKeys::OculusTouch_Left_Menu_Click, EInputActionValueType::Boolean },
			{ TEXT("IA_R_Trigger"), EKeys::OculusTouch_Right_Trigger_Axis, EInputActionValueType::Axis1D },
			{ TEXT("IA_R_Grip"), EKeys::OculusTouch_Right_Grip_Axis, EInputActionValueType::Axis1D },
			{ TEXT("IA_R_Stick"), EKeys::OculusTouch_Right_Thumbstick_2D, EInputActionValueType::Axis2D },
			{ TEXT("IA_R_A"), EKeys::OculusTouch_Right_A_Click, EInputActionValueType::Boolean },
			{ TEXT("IA_R_B"), EKeys::OculusTouch_Right_B_Click, EInputActionValueType::Boolean },
			{ TEXT("IA_R_StickClick"), EKeys::OculusTouch_Right_Thumbstick_Click, EInputActionValueType::Boolean },
			{ TEXT("IA_L_XTouch"), EKeys::OculusTouch_Left_X_Touch, EInputActionValueType::Boolean },
			{ TEXT("IA_L_YTouch"), EKeys::OculusTouch_Left_Y_Touch, EInputActionValueType::Boolean },
			{ TEXT("IA_L_TriggerTouch"), EKeys::OculusTouch_Left_Trigger_Touch, EInputActionValueType::Boolean },
			{ TEXT("IA_L_StickTouch"), EKeys::OculusTouch_Left_Thumbstick_Touch, EInputActionValueType::Boolean },
			{ TEXT("IA_R_ATouch"), EKeys::OculusTouch_Right_A_Touch, EInputActionValueType::Boolean },
			{ TEXT("IA_R_BTouch"), EKeys::OculusTouch_Right_B_Touch, EInputActionValueType::Boolean },
			{ TEXT("IA_R_TriggerTouch"), EKeys::OculusTouch_Right_Trigger_Touch, EInputActionValueType::Boolean },
			{ TEXT("IA_R_StickTouch"), EKeys::OculusTouch_Right_Thumbstick_Touch, EInputActionValueType::Boolean },
		};
	}

	const TCHAR* const TWInput_Asset = TEXT("/Game/TideWall/Input/IMC_TideWall");
	const TCHAR* const TWInput_RuntimeName = TEXT("IMC_TideWallRuntime");

	bool TWInput_Exists(const FString& Package)
	{
		return FPackageName::DoesPackageExist(Package, nullptr, false);
	}

	bool TWInput_Hysteresis(bool bWas, float V, float On, float Off)
	{
		return bWas ? V > Off : V >= On;
	}
}

void FTWButton::Update(bool bNow, double Dt)
{
	bPressed = bNow && !bDown;
	bReleased = !bNow && bDown;
	if (bPressed)
	{
		Held = 0.0;
	}
	else if (bNow)
	{
		Held += Dt;
	}
	else if (!bReleased)
	{
		Held = 0.0;
	}
	bDown = bNow;
}

void UTWInput::RegisterFallback()
{
	if (IsRunningCommandlet())
	{
		return;
	}
	UEnhancedInputDeveloperSettings* Settings = GetMutableDefault<UEnhancedInputDeveloperSettings>();
	for (const FDefaultContextSetting& Entry : Settings->DefaultMappingContexts)
	{
		if (Entry.InputMappingContext.Get() != nullptr || TWInput_Exists(Entry.InputMappingContext.ToSoftObjectPath().GetLongPackageName()))
		{
			return;
		}
	}

	FDefaultContextSetting Entry;
	Entry.Priority = 0;
	Entry.bAddImmediately = true;
	if (TWInput_Exists(TWInput_Asset))
	{
		// アセットはあるのに ini の登録だけが抜けている
		Entry.InputMappingContext = TSoftObjectPtr<UInputMappingContext>(FSoftObjectPath(FString::Printf(TEXT("%s.IMC_TideWall"), TWInput_Asset)));
		UE_LOG(LogTideWall, Warning, TEXT("DefaultInput.ini has no input mapping context, adding %s"), TWInput_Asset);
	}
	else
	{
		UInputMappingContext* Made = NewObject<UInputMappingContext>(GetTransientPackage(), TWInput_RuntimeName);
		Made->AddToRoot();
		for (const FTWInputRow& Row : TWInput_Rows())
		{
			UInputAction* Action = NewObject<UInputAction>(Made, Row.Name);
			Action->ValueType = Row.Type;
			Action->bTriggerWhenPaused = true;
			Action->ActionDescription = FText::FromString(Row.Name);    // 同じ説明が 2 つあると OpenXR の登録が失敗する
			Made->MapKey(Action, Row.Key);
		}
		Entry.InputMappingContext = Made;
		UE_LOG(LogTideWall, Warning, TEXT("%s is missing, using a mapping context made in C++"), TWInput_Asset);
	}
	Settings->DefaultMappingContexts.Reset();
	Settings->DefaultMappingContexts.Add(Entry);
}

void UTWInput::Setup(APlayerController* Controller)
{
	Pc = Controller;
	Contexts.Reset();
	Actions.Reset();
	Actions.SetNum(TWIn_Read);
	if (Pc == nullptr)
	{
		return;
	}
	// モジュール起動時に済んでいるはず。遅れても、HMD の無い環境では間に合う
	RegisterFallback();

	UEnhancedInputLocalPlayerSubsystem* Subsystem = ULocalPlayer::GetSubsystem<UEnhancedInputLocalPlayerSubsystem>(Pc->GetLocalPlayer());
	const TArray<FTWInputRow> Rows = TWInput_Rows();
	// 値が流れ込むのは、登録済みコンテキストに入っているアクションそのものだけ。名前ではなくキーから引く
	for (const FDefaultContextSetting& Entry : GetDefault<UEnhancedInputDeveloperSettings>()->DefaultMappingContexts)
	{
		const UInputMappingContext* Context = Entry.InputMappingContext.LoadSynchronous();
		if (Context == nullptr)
		{
			continue;
		}
		Contexts.Add(Context);
		if (Subsystem != nullptr)
		{
			Subsystem->AddMappingContext(Context, Entry.Priority, FModifyContextOptions());
		}
		for (const FEnhancedActionKeyMapping& Mapping : Context->GetMappings())
		{
			for (int32 I = 0; I < TWIn_Read; ++I)
			{
				if (Actions[I] == nullptr && Rows[I].Key.GetFName() == Mapping.Key.GetFName())
				{
					Actions[I] = Mapping.Action;
				}
			}
		}
	}
	for (int32 I = 0; I < TWIn_Read; ++I)
	{
		if (Actions[I] == nullptr)
		{
			UE_LOG(LogTideWall, Error, TEXT("No input action is mapped to %s"), *Rows[I].Key.ToString());
		}
	}
}

float UTWInput::Value(const UEnhancedPlayerInput* Source, int32 Action) const
{
	return Source != nullptr && Actions.IsValidIndex(Action) && Actions[Action] != nullptr ? Source->GetActionValue(Actions[Action]).GetMagnitude() : 0.0f;
}

FVector2D UTWInput::Stick(const UEnhancedPlayerInput* Source, int32 Action) const
{
	return Source != nullptr && Actions.IsValidIndex(Action) && Actions[Action] != nullptr ? Source->GetActionValue(Actions[Action]).Get<FVector2D>() : FVector2D::ZeroVector;
}

bool UTWInput::Down(const FKey& Key) const
{
	return Pc->IsInputKeyDown(Key);
}

void UTWInput::Read(double Dt, bool bFlat, FTWInputFrame& InOut)
{
	if (Pc == nullptr)
	{
		return;
	}
	if (bFlat)
	{
		ReadDesk(Dt, InOut);
	}
	else
	{
		ReadTouch(Dt, InOut);
	}
}

void UTWInput::ReadTouch(double Dt, FTWInputFrame& InOut) const
{
	const UEnhancedInputLocalPlayerSubsystem* Subsystem = ULocalPlayer::GetSubsystem<UEnhancedInputLocalPlayerSubsystem>(Pc->GetLocalPlayer());
	const UEnhancedPlayerInput* Source = Subsystem != nullptr ? Subsystem->GetPlayerInput() : nullptr;
	for (int32 Side = 0; Side < 2; ++Side)
	{
		const bool bRight = Side == 1;
		FTWHandButtons& Hand = InOut.Hand[Side];
		Hand.Trigger = FMath::Clamp(Value(Source, bRight ? TWIn_RTrigger : TWIn_LTrigger), 0.0f, 1.0f);
		Hand.Grip = FMath::Clamp(Value(Source, bRight ? TWIn_RGrip : TWIn_LGrip), 0.0f, 1.0f);
		Hand.Stick = Stick(Source, bRight ? TWIn_RStick : TWIn_LStick);
		Hand.GripButton.Update(TWInput_Hysteresis(Hand.GripButton.bDown, Hand.Grip, 0.55f, 0.35f), Dt);
		Hand.TriggerButton.Update(TWInput_Hysteresis(Hand.TriggerButton.bDown, Hand.Trigger, 0.30f, 0.18f), Dt);
		Hand.Lower.Update(Value(Source, bRight ? TWIn_RA : TWIn_LX) > 0.5f, Dt);
		Hand.Upper.Update(Value(Source, bRight ? TWIn_RB : TWIn_LY) > 0.5f, Dt);
		Hand.StickClick.Update(Value(Source, bRight ? TWIn_RClick : TWIn_LClick) > 0.5f, Dt);
	}
	InOut.Menu.Update(Value(Source, TWIn_LMenu) > 0.5f, Dt);
}

void UTWInput::ReadDesk(double Dt, FTWInputFrame& InOut) const
{
	FTWFlatInput& Flat = InOut.Flat;
	Flat.Move.X = (Down(EKeys::D) ? 1.0 : 0.0) - (Down(EKeys::A) ? 1.0 : 0.0);
	Flat.Move.Y = (Down(EKeys::W) ? 1.0 : 0.0) - (Down(EKeys::S) ? 1.0 : 0.0);
	if (Flat.Move.SizeSquared() > 1.0)
	{
		Flat.Move = Flat.Move.GetSafeNormal();
	}
	float X = 0.0f;
	float Y = 0.0f;
	Pc->GetInputMouseDelta(X, Y);
	constexpr double DegPerUnit = 2.0;          // エンジン既定の感度 0.07 を掛けた後の値に対する角度
	Flat.Look = FVector2D(X * DegPerUnit, Y * DegPerUnit);

	Flat.Fire.Update(Down(EKeys::LeftMouseButton), Dt);
	Flat.HookLeft.Update(Down(EKeys::Q), Dt);
	Flat.HookRight.Update(Down(EKeys::E) || Down(EKeys::RightMouseButton), Dt);
	Flat.Reload.Update(Down(EKeys::R), Dt);
	Flat.Use.Update(Down(EKeys::F), Dt);
	Flat.Focus.Update(Down(EKeys::V), Dt);
	Flat.Next.Update(Pc->WasInputKeyJustPressed(EKeys::MouseScrollUp) || Pc->WasInputKeyJustPressed(EKeys::MouseScrollDown), Dt);

	Flat.Slot = INDEX_NONE;
	const FKey Numbers[] = { EKeys::One, EKeys::Two, EKeys::Three, EKeys::Four, EKeys::Five, EKeys::Six };
	for (int32 I = 0; I < UE_ARRAY_COUNT(Numbers); ++I)
	{
		if (Pc->WasInputKeyJustPressed(Numbers[I]))
		{
			Flat.Slot = I;
		}
	}
	InOut.Jump.Update(Down(EKeys::SpaceBar), Dt);
	InOut.bCrouch = Down(EKeys::LeftControl) || Down(EKeys::C);
	InOut.bSprint = Down(EKeys::LeftShift);
	// エディターでは Esc がプレイの停止に使われるので Tab も受け付ける
	InOut.Menu.Update(Down(EKeys::Escape) || Down(EKeys::Tab), Dt);
}
