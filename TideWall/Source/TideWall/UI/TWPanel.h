// VR 空間に浮かぶ表示板。手首の計器と、レーザーで押すメニュー盤の 2 種類
#pragma once

#include "Components/WidgetComponent.h"
#include "UI/TWCanvas.h"
#include "TWPanel.generated.h"

class ATWGameMode;
class ATWPawn;
class UTWHand;

/** 表示板の土台。中身が変わったときだけ描き直す */
UCLASS(Abstract)
class TIDEWALL_API UTWPanel : public UWidgetComponent
{
	GENERATED_BODY()

public:
	UTWPanel();
	/** 画素数と実寸 (幅 cm) */
	void Open(FIntPoint Pixels, float WidthCm);

protected:
	TSharedPtr<FTWCanvasModel> Canvas;
	FIntPoint Px = FIntPoint(512, 256);
	void Redraw();
};

/** 手首の計器: 体力、残弾、目標までの距離と方向、波、得点、スタイル */
UCLASS()
class TIDEWALL_API UTWWristPanel : public UTWPanel
{
	GENERATED_BODY()

public:
	void Refresh(double Dt, const ATWPawn& Pawn, const ATWGameMode* Mode);

private:
	double Clock = 0.0;
	uint32 LastHash = 0;
};

/** 視界の少し下に遅れて付いてくる字幕と加点表示 */
UCLASS()
class TIDEWALL_API UTWCaptionPanel : public UTWPanel
{
	GENERATED_BODY()

public:
	void Refresh(double Dt, const ATWPawn& Pawn, const ATWGameMode* Mode);

private:
	uint32 LastHash = 0;
	FVector Smooth = FVector::ZeroVector;
	bool bPlaced = false;
};

/** メニュー盤: 開始・設定・再挑戦・結果 */
UCLASS()
class TIDEWALL_API UTWMenuPanel : public UTWPanel
{
	GENERATED_BODY()

public:
	enum class EPage : uint8 { Title, Settings, Pause, Failed, Result, Help };

	void Show(EPage InPage, const FVector& Eye, const FRotator& View);
	void Hide();
	bool IsShown() const { return bShown; }
	EPage Page() const { return Current; }
	/** 手から出したレーザーで選ぶ。bClick は引き金を引いた瞬間 */
	void Point(const FVector& From, const FVector& Dir, bool bClick, double Dt, ATWPawn& Pawn, ATWGameMode* Mode, FVector& OutHit);
	void Refresh(double Dt, ATWPawn& Pawn, ATWGameMode* Mode);

private:
	struct FButton
	{
		int32 Id = 0;
		FVector2D Pos = FVector2D::ZeroVector;
		FVector2D Size = FVector2D::ZeroVector;
		FText Label;
		FText Value;
	};

	TArray<FButton> Buttons;
	EPage Current = EPage::Title;
	EPage Back = EPage::Title;
	int32 HoverId = INDEX_NONE;
	bool bShown = false;
	bool bDirty = true;

	void Layout(const ATWPawn& Pawn, const ATWGameMode* Mode);
	void Press(int32 Id, ATWPawn& Pawn, ATWGameMode* Mode);
};
