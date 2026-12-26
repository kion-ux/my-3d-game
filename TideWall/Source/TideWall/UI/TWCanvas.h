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

struct FCompositeFont;

enum class ETWDraw : uint8 { Box, Text, Bar, Mark, Arc };
enum class ETWAlign : uint8 { Left, Center, Right };

struct FTWDrawItem
{
	ETWDraw Kind = ETWDraw::Box;
	FVector2D Pos = FVector2D::ZeroVector;      // 左上 (画素)
	FVector2D Size = FVector2D::ZeroVector;
	FLinearColor Color = FLinearColor::White;
	FText Text;
	int32 FontSize = 24;                        // 文字の高さ (画素)。枠に入らなければ縮めて描く
	bool bBold = false;
	ETWAlign Align = ETWAlign::Left;
	double Value = 0.0;                         // Bar と Arc: 0..1  Mark: 向き(度、上が 0 で時計回り)
	float Radius = 6.0f;                        // 角の丸み
	FLinearColor Back = FLinearColor::Transparent;  // Bar と Arc の地
	float Thickness = 4.0f;                     // Mark と Arc の線の太さ
};

struct FTWCanvasModel
{
	TArray<FTWDrawItem> Items;

	void Clear() { Items.Reset(); }
	void Box(const FVector2D& Pos, const FVector2D& Size, const FLinearColor& Color, float Radius = 6.0f);
	void Text(const FVector2D& Pos, const FVector2D& Size, const FText& InText, int32 FontSize, const FLinearColor& Color, ETWAlign Align = ETWAlign::Left, bool bBold = false);
	void Bar(const FVector2D& Pos, const FVector2D& Size, double Value, const FLinearColor& Color, const FLinearColor& Back);
	/** 目標の向きを示す矢じり */
	void Mark(const FVector2D& Center, double Radius, double AngleDeg, const FLinearColor& Color);
	/** 下が開いた 270 度の円弧の目盛り。左下から時計回りに満ちる */
	void Arc(const FVector2D& Center, double Radius, float Thickness, double Value, const FLinearColor& Color, const FLinearColor& Back);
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
	/** 描画が終わるまで筆を生かしておくため、丸みごとに 1 本ずつ持ち続ける */
	mutable TMap<int32, TSharedPtr<FSlateBrush>> Brushes;
	TSharedPtr<const FCompositeFont> Font;      // 無ければエンジン付属の書体

	const FSlateBrush* BrushFor(float Radius) const;
	FSlateFontInfo FontFor(double Pixels, bool bBold) const;
	void PaintText(const FTWDrawItem& Item, const FGeometry& Geometry, FSlateWindowElementList& Out, int32 Layer) const;
};
