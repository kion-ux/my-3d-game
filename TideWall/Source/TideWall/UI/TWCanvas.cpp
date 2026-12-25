// 表示板の描画リストを Slate の要素に変える
#include "UI/TWCanvas.h"

#include "Brushes/SlateRoundedBoxBrush.h"
#include "Fonts/CompositeFont.h"
#include "Fonts/FontMeasure.h"
#include "Fonts/SlateFontInfo.h"
#include "Framework/Application/SlateApplication.h"
#include "Misc/Paths.h"
#include "Rendering/SlateLayoutTransform.h"
#include "Rendering/SlateRenderer.h"
#include "Styling/CoreStyle.h"
#include "TideWall.h"

namespace
{
	/** Slate の文字の大きさは 96 dpi でのポイント。割り付けは画素で考えたいので直す */
	constexpr double TWCanvas_PointsPerPixel = 72.0 / 96.0;

	/** 日本語の書体。どの表示板も同じ物を使い、使う部品が無くなれば手放す */
	TSharedPtr<const FCompositeFont> TWCanvas_LoadFont()
	{
		static TWeakPtr<const FCompositeFont> Shared;
		TSharedPtr<const FCompositeFont> Font = Shared.Pin();
		if (Font.IsValid())
		{
			return Font;
		}
		const FString Dir = FPaths::ProjectContentDir() / TEXT("TideWall/Fonts");
		const FString Regular = Dir / TEXT("NotoSansJP-Regular.ttf");
		const FString Bold = Dir / TEXT("NotoSansJP-Bold.ttf");
		if (!FPaths::FileExists(Regular))
		{
			UE_LOG(LogTideWall, Warning, TEXT("Font not found: %s"), *Regular);
			return nullptr;
		}
		TSharedRef<FStandaloneCompositeFont> Made = MakeShared<FStandaloneCompositeFont>(FName(TEXT("Regular")), Regular, EFontHinting::None, EFontLoadingPolicy::LazyLoad);
		Made->DefaultTypeface.AppendFont(FName(TEXT("Bold")), FPaths::FileExists(Bold) ? Bold : Regular, EFontHinting::None, EFontLoadingPolicy::LazyLoad);
		Font = Made;
		Shared = Font;
		return Font;
	}

	FPaintGeometry TWCanvas_Area(const FGeometry& Geometry, const FVector2D& Pos, const FVector2D& Size)
	{
		return Geometry.ToPaintGeometry(FVector2f(Size), FSlateLayoutTransform(1.0f, FVector2f(Pos)));
	}

	FVector2f TWCanvas_Around(const FVector2D& Center, double Radius, double AngleDeg)
	{
		const double A = FMath::DegreesToRadians(AngleDeg);
		return FVector2f(static_cast<float>(Center.X + Radius * FMath::Sin(A)), static_cast<float>(Center.Y - Radius * FMath::Cos(A)));
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 描画リスト

void FTWCanvasModel::Box(const FVector2D& Pos, const FVector2D& Size, const FLinearColor& Color, float Radius)
{
	FTWDrawItem& Item = Items.AddDefaulted_GetRef();
	Item.Kind = ETWDraw::Box;
	Item.Pos = Pos;
	Item.Size = Size;
	Item.Color = Color;
	Item.Radius = Radius;
}

void FTWCanvasModel::Text(const FVector2D& Pos, const FVector2D& Size, const FText& InText, int32 FontSize, const FLinearColor& Color, ETWAlign Align, bool bBold)
{
	FTWDrawItem& Item = Items.AddDefaulted_GetRef();
	Item.Kind = ETWDraw::Text;
	Item.Pos = Pos;
	Item.Size = Size;
	Item.Color = Color;
	Item.Text = InText;
	Item.FontSize = FontSize;
	Item.Align = Align;
	Item.bBold = bBold;
}

void FTWCanvasModel::Bar(const FVector2D& Pos, const FVector2D& Size, double Value, const FLinearColor& Color, const FLinearColor& Back)
{
	FTWDrawItem& Item = Items.AddDefaulted_GetRef();
	Item.Kind = ETWDraw::Bar;
	Item.Pos = Pos;
	Item.Size = Size;
	Item.Color = Color;
	Item.Back = Back;
	Item.Value = FMath::Clamp(Value, 0.0, 1.0);
	Item.Radius = static_cast<float>(0.5 * FMath::Min(Size.X, Size.Y));
}

void FTWCanvasModel::Mark(const FVector2D& Center, double Radius, double AngleDeg, const FLinearColor& Color)
{
	FTWDrawItem& Item = Items.AddDefaulted_GetRef();
	Item.Kind = ETWDraw::Mark;
	Item.Pos = Center - FVector2D(Radius, Radius);
	Item.Size = FVector2D(2.0 * Radius, 2.0 * Radius);
	Item.Color = Color;
	Item.Value = AngleDeg;
	Item.Thickness = static_cast<float>(0.3 * Radius);
}

void FTWCanvasModel::Arc(const FVector2D& Center, double Radius, float Thickness, double Value, const FLinearColor& Color, const FLinearColor& Back)
{
	FTWDrawItem& Item = Items.AddDefaulted_GetRef();
	Item.Kind = ETWDraw::Arc;
	Item.Pos = Center - FVector2D(Radius, Radius);
	Item.Size = FVector2D(2.0 * Radius, 2.0 * Radius);
	Item.Color = Color;
	Item.Back = Back;
	Item.Value = FMath::Clamp(Value, 0.0, 1.0);
	Item.Thickness = Thickness;
}

// ---------------------------------------------------------------------------------------------------------------------
// Slate 部品

void STWCanvas::Construct(const FArguments& InArgs, TSharedRef<FTWCanvasModel> InModel, FVector2D InSize)
{
	Model = InModel;
	Size = InSize;
	Font = TWCanvas_LoadFont();
}

FVector2D STWCanvas::ComputeDesiredSize(float LayoutScaleMultiplier) const
{
	return Size;
}

const FSlateBrush* STWCanvas::BrushFor(float Radius) const
{
	const int32 Key = FMath::Max(FMath::RoundToInt32(Radius), 0);
	TSharedPtr<FSlateBrush>& Brush = Brushes.FindOrAdd(Key);
	if (!Brush.IsValid())
	{
		// 色は描くときに掛ける
		Brush = MakeShared<FSlateRoundedBoxBrush>(FLinearColor::White, static_cast<float>(Key), FVector2f(32.0f, 32.0f));
	}
	return Brush.Get();
}

FSlateFontInfo STWCanvas::FontFor(double Pixels, bool bBold) const
{
	const float Points = static_cast<float>(FMath::Max(Pixels, 6.0) * TWCanvas_PointsPerPixel);
	const FName Face(bBold ? TEXT("Bold") : TEXT("Regular"));
	return Font.IsValid() ? FSlateFontInfo(Font, Points, Face, FFontOutlineSettings::NoOutline) : FCoreStyle::GetDefaultFontStyle(Face, Points);
}

void STWCanvas::PaintText(const FTWDrawItem& Item, const FGeometry& Geometry, FSlateWindowElementList& Out, int32 Layer) const
{
	if (Item.Text.IsEmpty() || !FSlateApplication::IsInitialized() || FSlateApplication::Get().GetRenderer() == nullptr)
	{
		return;
	}
	const TSharedRef<FSlateFontMeasure> Measure = FSlateApplication::Get().GetRenderer()->GetFontMeasureService();
	FSlateFontInfo Face = FontFor(Item.FontSize, Item.bBold);
	FVector2D Extent(Measure->Measure(Item.Text, Face, 1.0f));
	if (Extent.X > Item.Size.X && Extent.X > 1.0)
	{
		// 長い文字列は切らずに縮める
		Face = FontFor(Item.FontSize * FMath::Max(Item.Size.X / Extent.X, 0.4), Item.bBold);
		Extent = FVector2D(Measure->Measure(Item.Text, Face, 1.0f));
	}
	FVector2D At = Item.Pos;
	At.Y += 0.5 * (Item.Size.Y - Extent.Y);
	if (Item.Align == ETWAlign::Center)
	{
		At.X += 0.5 * (Item.Size.X - Extent.X);
	}
	else if (Item.Align == ETWAlign::Right)
	{
		At.X += Item.Size.X - Extent.X;
	}
	FSlateDrawElement::MakeText(Out, Layer, TWCanvas_Area(Geometry, At, Extent), Item.Text, Face, ESlateDrawEffect::None, Item.Color);
}

int32 STWCanvas::OnPaint(const FPaintArgs& Args, const FGeometry& AllottedGeometry, const FSlateRect& MyCullingRect, FSlateWindowElementList& OutDrawElements, int32 LayerId, const FWidgetStyle& InWidgetStyle, bool bParentEnabled) const
{
	if (!Model.IsValid())
	{
		return LayerId;
	}
	int32 Layer = LayerId;
	bool bAfterText = false;
	for (const FTWDrawItem& Item : Model->Items)
	{
		// 重なり順は並び順のとおり。続いた文字どうしは重ならないので同じ層へまとめる
		const bool bText = Item.Kind == ETWDraw::Text;
		Layer += bText && bAfterText ? 0 : 1;
		bAfterText = bText;
		const FVector2D Center = Item.Pos + 0.5 * Item.Size;
		const double R = 0.5 * Item.Size.X;
		switch (Item.Kind)
		{
		case ETWDraw::Box:
			FSlateDrawElement::MakeBox(OutDrawElements, Layer, TWCanvas_Area(AllottedGeometry, Item.Pos, Item.Size), BrushFor(Item.Radius), ESlateDrawEffect::None, Item.Color);
			break;

		case ETWDraw::Text:
			PaintText(Item, AllottedGeometry, OutDrawElements, Layer);
			break;

		case ETWDraw::Bar:
		{
			FSlateDrawElement::MakeBox(OutDrawElements, Layer, TWCanvas_Area(AllottedGeometry, Item.Pos, Item.Size), BrushFor(Item.Radius), ESlateDrawEffect::None, Item.Back);
			if (Item.Value > 0.0)
			{
				// 角の丸みより短いと形が潰れる
				const FVector2D Filled(FMath::Max(Item.Size.X * Item.Value, FMath::Min(Item.Size.Y, Item.Size.X)), Item.Size.Y);
				++Layer;
				FSlateDrawElement::MakeBox(OutDrawElements, Layer, TWCanvas_Area(AllottedGeometry, Item.Pos, Filled), BrushFor(Item.Radius), ESlateDrawEffect::None, Item.Color);
			}
			break;
		}

		case ETWDraw::Mark:
		{
			// 矢じり: 先端、左右の尾、尾の切れ込み。太い線で縁取り、中も線で埋める
			const double Inner = R - Item.Thickness;
			TArray<FVector2f> Edge;
			Edge.Add(TWCanvas_Around(Center, Inner, Item.Value));
			Edge.Add(TWCanvas_Around(Center, Inner, Item.Value + 142.0));
			Edge.Add(TWCanvas_Around(Center, 0.35 * Inner, Item.Value + 180.0));
			Edge.Add(TWCanvas_Around(Center, Inner, Item.Value - 142.0));
			Edge.Add(Edge[0]);
			Edge.Add(Edge[2]);
			FSlateDrawElement::MakeLines(OutDrawElements, Layer, AllottedGeometry.ToPaintGeometry(), Edge, ESlateDrawEffect::None, Item.Color, true, Item.Thickness);
			break;
		}

		case ETWDraw::Arc:
		{
			const double Mid = R - 0.5 * Item.Thickness;
			for (int32 Pass = 0; Pass < 2; ++Pass)
			{
				const double Part = Pass == 0 ? 1.0 : Item.Value;
				if (Part <= 0.0)
				{
					continue;
				}
				const int32 Steps = FMath::Max(FMath::CeilToInt32(48.0 * Part), 2);
				TArray<FVector2f> Points;
				Points.Reserve(Steps + 1);
				for (int32 I = 0; I <= Steps; ++I)
				{
					Points.Add(TWCanvas_Around(Center, Mid, -135.0 + 270.0 * Part * I / Steps));
				}
				Layer += Pass;
				FSlateDrawElement::MakeLines(OutDrawElements, Layer, AllottedGeometry.ToPaintGeometry(), Points, ESlateDrawEffect::None, Pass == 0 ? Item.Back : Item.Color, true, Item.Thickness);
			}
			break;
		}
		}
	}
	return Layer;
}
