// 表示板の描画リスト。中身は矩形・文字・目盛りだけで、同じ矩形を当たり判定にも使う
#pragma once

#include "CoreMinimal.h"
#include "Layout/Geometry.h"
#include "Layout/SlateRect.h"
#include "Rendering/DrawElements.h"
#include "Styling/SlateBrush.h"
#include "Types/PaintArgs.h"
#include "Widgets/DeclarativeSyntaxSupport.h"
#include "Widgets/SLeafWidget.h"

enum class ETWDraw : uint8 { Box, Text, Bar, Mark };
enum class ETWAlign : uint8 { Left, Center, Right };

struct FTWDrawItem
{
	ETWDraw Kind = ETWDraw::Box;
	FVector2D Pos = FVector2D::ZeroVector;      // 左上 (画素)
	FVector2D Size = FVector2D::ZeroVector;
	FLinearColor Color = FLinearColor::White;
	FText Text;
	int32 FontSize = 24;
	bool bBold = false;
	ETWAlign Align = ETWAlign::Left;
	double Value = 0.0;                         // Bar: 0..1
	float Radius = 6.0f;                        // 角の丸み
};

struct FTWCanvasModel
{
	TArray<FTWDrawItem> Items;

	void Clear() { Items.Reset(); }
	void Box(const FVector2D& Pos, const FVector2D& Size, const FLinearColor& Color, float Radius = 6.0f);
	void Text(const FVector2D& Pos, const FVector2D& Size, const FText& InText, int32 FontSize, const FLinearColor& Color, ETWAlign Align = ETWAlign::Left, bool bBold = false);
	void Bar(const FVector2D& Pos, const FVector2D& Size, double Value, const FLinearColor& Color, const FLinearColor& Back);
};

/** FTWCanvasModel をそのまま描く Slate 部品 */
class STWCanvas : public SLeafWidget
{
public:
	SLATE_BEGIN_ARGS(STWCanvas) {}
	SLATE_END_ARGS()

	void Construct(const FArguments& InArgs, TSharedRef<FTWCanvasModel> InModel, FVector2D InSize);
	virtual int32 OnPaint(const FPaintArgs& Args, const FGeometry& AllottedGeometry, const FSlateRect& MyCullingRect, FSlateWindowElementList& OutDrawElements, int32 LayerId, const FWidgetStyle& InWidgetStyle, bool bParentEnabled) const override;
	virtual FVector2D ComputeDesiredSize(float LayoutScaleMultiplier) const override;

private:
	TSharedPtr<FTWCanvasModel> Model;
	FVector2D Size = FVector2D(512.0, 256.0);
	FSlateBrush Rounded;
};
