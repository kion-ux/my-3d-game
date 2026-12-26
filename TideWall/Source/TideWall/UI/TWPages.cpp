// 表示板の割り付け: 手首の計器、字幕、メニューの各頁
#include "UI/TWPages.h"

#include "Core/TWDirector.h"

namespace
{
	const FVector2D TWPages_Menu(1280.0, 800.0);
	constexpr double TWPages_Margin = 72.0;

	FLinearColor TWPages_Color(uint8 R, uint8 G, uint8 B, float Opacity)
	{
		FLinearColor Made = FLinearColor::FromSRGBColor(FColor(R, G, B));
		Made.A = Opacity;
		return Made;
	}

	FLinearColor TWPages_Rule()
	{
		return TWPages_Color(0xD9, 0xA4, 0x41, 0.75f);
	}

	FText TWPages_Number(int32 Value)
	{
		return FText::AsNumber(Value);
	}

	FText TWPages_Time(double Seconds)
	{
		const int32 Whole = FMath::Max(FMath::FloorToInt32(Seconds), 0);
		return FText::FromString(FString::Printf(TEXT("%d:%02d"), Whole / 60, Whole % 60));
	}

	/** 文字幅の見積もり(全角 = 1)。改行の位置を決めるためだけに使う */
	double TWPages_Width(TCHAR Letter)
	{
		return static_cast<uint32>(Letter) < 0x2E80u ? 0.58 : 1.0;
	}

	/** 行頭に置けない文字 */
	bool TWPages_NoStart(TCHAR Letter)
	{
		const TCHAR* const Bad = TEXT("、。，．・！？」』）ー…ぁぃぅぇぉっゃゅょァィゥェォッャュョ");
		for (const TCHAR* At = Bad; *At != 0; ++At)
		{
			if (*At == Letter)
			{
				return true;
			}
		}
		return false;
	}

	/** 日本語は単語の切れ目が無いので、文字数で折り返す。2 行になるときは長さをそろえる */
	void TWPages_Wrap(const FText& Source, double Ems, TArray<FString>& Lines)
	{
		Lines.Reset();
		const FString All = Source.ToString();
		double Total = 0.0;
		for (int32 I = 0; I < All.Len(); ++I)
		{
			Total += TWPages_Width(All[I]);
		}
		const int32 Count = FMath::Max(FMath::CeilToInt32(Total / FMath::Max(Ems, 1.0)), 1);
		const double Goal = Count > 1 ? FMath::Min(Total / Count + 1.0, Ems) : Total + 1.0;
		FString Line;
		double Used = 0.0;
		double Rest = Total;
		for (int32 I = 0; I < All.Len(); ++I)
		{
			const TCHAR Letter = All[I];
			// 残りが次からの行に収まるなら、句読点の直後で早めに改行する
			const TCHAR Last = Line.Len() > 0 ? Line[Line.Len() - 1] : TCHAR(0);
			const bool bAfterStop = (Last == TEXT('。') || Last == TEXT('、')) && Used > 0.45 * Ems && Rest <= (Count - 1 - Lines.Num()) * Ems;
			const bool bFull = Used + TWPages_Width(Letter) > (Rest > (Count - 1 - Lines.Num()) * Ems ? Ems : Goal);
			if (Line.Len() > 0 && (bFull || bAfterStop) && !TWPages_NoStart(Letter))
			{
				Lines.Add(Line);
				Line.Reset();
				Used = 0.0;
			}
			Line.AppendChar(Letter);
			Used += TWPages_Width(Letter);
			Rest -= TWPages_Width(Letter);
		}
		Lines.Add(Line);
	}

	double TWPages_Measure(const FString& Line)
	{
		double Used = 0.0;
		for (int32 I = 0; I < Line.Len(); ++I)
		{
			Used += TWPages_Width(Line[I]);
		}
		return Used;
	}

	void TWPages_Paragraph(FTWCanvasModel& Out, const FVector2D& Pos, const FVector2D& Size, const FText& Source, int32 FontSize, const FLinearColor& Color, ETWAlign Align, bool bBold)
	{
		TArray<FString> Lines;
		TWPages_Wrap(Source, Size.X / FontSize, Lines);
		const double Pitch = 1.3 * FontSize;
		double Y = Pos.Y + 0.5 * (Size.Y - Pitch * Lines.Num());
		for (const FString& Line : Lines)
		{
			Out.Text(FVector2D(Pos.X, Y), FVector2D(Size.X, Pitch), FText::FromString(Line), FontSize, Color, Align, bBold);
			Y += Pitch;
		}
	}

	FString TWPages_Styles(uint32 Style)
	{
		struct FName2
		{
			uint32 Bit;
			const TCHAR* Text;
		};
		const FName2 Names[] = {
			{ ETWStyle::Deflect, TEXT("弾き") }, { ETWStyle::Kick, TEXT("蹴り") }, { ETWStyle::Pierce, TEXT("貫通") }, { ETWStyle::Dash, TEXT("ダッシュ") }, { ETWStyle::Focus, TEXT("集中") },
			{ ETWStyle::Weak, TEXT("弱点") }, { ETWStyle::Blade, TEXT("斬撃") }, { ETWStyle::Thrown, TEXT("投擲") }, { ETWStyle::Blast, TEXT("爆破") }, { ETWStyle::WallRun, TEXT("壁走り") },
			{ ETWStyle::Hooked, TEXT("フック") }, { ETWStyle::Zip, TEXT("滑車") }, { ETWStyle::Slide, TEXT("滑り込み") }, { ETWStyle::Air, TEXT("空中") }, { ETWStyle::Fast, TEXT("高速") } };
		FString Text;
		int32 Count = 0;
		for (const FName2& One : Names)
		{
			if ((Style & One.Bit) != 0 && Count < 3)
			{
				Text += Count > 0 ? TEXT("・") : TEXT("");
				Text += One.Text;
				++Count;
			}
		}
		return Text;
	}

	uint32 TWPages_Mix(uint32 Hash, int32 Value)
	{
		return HashCombine(Hash, GetTypeHash(Value));
	}

	// --- メニューの部品

	void TWPages_Frame(FTWCanvasModel& Out, const FText& Heading, const FLinearColor& Accent)
	{
		Out.Box(FVector2D::ZeroVector, TWPages_Menu, TWInk::Ink(), 36.0f);
		Out.Box(FVector2D(TWPages_Margin, 50.0), FVector2D(10.0, 58.0), Accent, 3.0f);
		Out.Text(FVector2D(TWPages_Margin + 32.0, 34.0), FVector2D(700.0, 90.0), Heading, 60, TWInk::Paper(), ETWAlign::Left, true);
		Out.Text(FVector2D(900.0, 34.0), FVector2D(308.0, 90.0), INVTEXT("TIDEWALL"), 34, TWInk::Brass(), ETWAlign::Right, true);
		Out.Box(FVector2D(TWPages_Margin, 132.0), FVector2D(TWPages_Menu.X - 2.0 * TWPages_Margin, 3.0), TWPages_Rule(), 0.0f);
	}

	void TWPages_Add(TArray<FTWMenuButton>& Buttons, int32 Id, const FVector2D& Pos, const FVector2D& Size, const FText& Label, bool bMain = false, bool bEnabled = true)
	{
		FTWMenuButton& Button = Buttons.AddDefaulted_GetRef();
		Button.Id = Id;
		Button.Pos = Pos;
		Button.Size = Size;
		Button.Label = Label;
		Button.bMain = bMain;
		Button.bEnabled = bEnabled;
	}

	/** 同じ幅のボタンを縦に積む */
	struct FTWPages_Stack
	{
		TArray<FTWMenuButton>& Buttons;
		FVector2D At;
		FVector2D Size;
		double Gap;

		void Add(int32 Id, const FText& Label, bool bMain = false)
		{
			TWPages_Add(Buttons, Id, At, Size, Label, bMain);
			At.Y += Size.Y + Gap;
		}
	};

	void TWPages_Draw(const FTWMenuView& View, FTWCanvasModel& Out, const TArray<FTWMenuButton>& Buttons)
	{
		for (const FTWMenuButton& Button : Buttons)
		{
			const bool bHover = Button.bEnabled && Button.Id == View.Hover;
			const bool bArmed = Button.Id == View.Armed;
			const bool bTab = Button.Id >= ETWMenuId::Tab && Button.Id < ETWMenuId::Less;
			const bool bStep = Button.Id >= ETWMenuId::Less && Button.Id < ETWMenuId::Gear;
			const bool bSet = Button.Id >= ETWMenuId::GearSet;
			const bool bGear = Button.Id >= ETWMenuId::Gear && !bSet && View.Gear.IsValidIndex(Button.Id - ETWMenuId::Gear);
			const bool bChosen = (bTab && Button.Id - ETWMenuId::Tab == View.Tab) || (bSet && Button.Id - ETWMenuId::GearSet == View.GearSet)
				|| (bGear && View.Gear[Button.Id - ETWMenuId::Gear].bChosen);
			FLinearColor Fill = TWInk::Raised();
			FLinearColor Letter = Button.bEnabled ? TWInk::Paper() : TWInk::Dim().CopyWithNewOpacity(0.45f);
			if (bArmed)
			{
				Fill = TWInk::Warning();
				Letter = TWInk::Ink(1.0f);
			}
			else if (bHover)
			{
				Fill = TWInk::Brass();
				Letter = TWInk::Ink(1.0f);
			}
			else if (Button.bMain || bChosen)
			{
				Fill = TWInk::Teal();
				Letter = TWInk::Ink(1.0f);
			}
			else if (!Button.bEnabled)
			{
				Fill = TWInk::Raised().CopyWithNewOpacity(0.35f);
			}
			Out.Box(Button.Pos, Button.Size, Fill, 14.0f);
			if (!bStep && !bHover && !bArmed && !Button.bMain && !bChosen)
			{
				Out.Box(Button.Pos + FVector2D(16.0, 0.28 * Button.Size.Y), FVector2D(5.0, 0.44 * Button.Size.Y), TWPages_Rule(), 0.0f);
			}
			if (bGear)
			{
				// 名前の下に、どんな武器かを一言
				const FVector2D Wide(Button.Size.X - 52.0, 0.0);
				Out.Text(Button.Pos + FVector2D(36.0, 3.0), FVector2D(Wide.X, 46.0), Button.Label, 36, Letter, ETWAlign::Left, true);
				Out.Text(Button.Pos + FVector2D(36.0, 45.0), FVector2D(Wide.X, 36.0), View.Gear[Button.Id - ETWMenuId::Gear].Note, 28, bHover || bChosen ? Letter : TWInk::Dim(), ETWAlign::Left);
				continue;
			}
			const FText Label = bArmed ? INVTEXT("もう一度押して決定") : Button.Label;
			Out.Text(Button.Pos + FVector2D(bStep ? 0.0 : 24.0, 0.0), Button.Size - FVector2D(bStep ? 0.0 : 48.0, 0.0), Label, bStep ? 56 : (bTab ? 38 : 42), Letter, ETWAlign::Center, true);
		}
	}

	void TWPages_Fact(FTWCanvasModel& Out, const FVector2D& Pos, double Width, const FText& Label, const FText& Value, int32 FontSize, const FLinearColor& Color)
	{
		Out.Text(Pos, FVector2D(Width, 40.0), Label, 30, TWInk::Dim());
		Out.Text(Pos + FVector2D(0.0, 38.0), FVector2D(Width, 1.25 * FontSize), Value, FontSize, Color, ETWAlign::Left, true);
	}
}

FLinearColor TWInk::Ink(float Opacity) { return TWPages_Color(0x10, 0x18, 0x1A, Opacity); }
FLinearColor TWInk::Raised() { return TWPages_Color(0x2A, 0x3A, 0x3D, 1.0f); }
FLinearColor TWInk::Paper() { return TWPages_Color(0xE9, 0xE2, 0xD0, 1.0f); }
FLinearColor TWInk::Dim() { return TWPages_Color(0xAE, 0xAC, 0xA0, 1.0f); }
FLinearColor TWInk::Teal() { return TWPages_Color(0x3F, 0xB6, 0xA8, 1.0f); }
FLinearColor TWInk::Brass() { return TWPages_Color(0xD9, 0xA4, 0x41, 1.0f); }
FLinearColor TWInk::Warning() { return TWPages_Color(0xE4, 0x57, 0x2E, 1.0f); }

const TCHAR* TWPages::RankLetter(int32 Rank)
{
	return Rank < 0 ? TEXT("-") : TWRankLetter(Rank);
}

// ---------------------------------------------------------------------------------------------------------------------
// 手首 (512 x 256, 幅 7 cm)。60 cm 先で 1 画素 = 0.78 分角なので、読ませる文字は 32 画素 (25 分角) を下回らせない

uint32 FTWWristView::Hash() const
{
	uint32 H = HashCombine(GetTypeHash(Gun), GetTypeHash(Objective.ToString()));
	const int32 Values[] = { Health, bGun ? 1 : 0, Mag, Chamber, bNoMag ? 1 : 0, bOpen ? 1 : 0, bLow ? 1 : 0, Reserve, bGoal ? 1 : 0, GoalAngle, GoalMetres, GoalLevel, Wave, Valves, Score, Rank, Focus, bFocusOn ? 1 : 0, bFocusReady ? 1 : 0, Dashes, DashMax };
	for (const int32 Value : Values)
	{
		H = TWPages_Mix(H, Value);
	}
	return H;
}

void TWPages::Wrist(const FTWWristView& View, FTWCanvasModel& Out)
{
	Out.Clear();
	Out.Box(FVector2D::ZeroVector, FVector2D(512.0, 256.0), TWInk::Ink(0.94f), 30.0f);

	// 体力
	const bool bHurt = View.Health < 30;
	const FLinearColor Life = bHurt ? TWInk::Warning() : TWInk::Teal();
	Out.Arc(FVector2D(92.0, 94.0), 74.0, 15.0f, View.Health / 100.0, Life, TWInk::Raised());
	Out.Text(FVector2D(41.0, 54.0), FVector2D(102.0, 76.0), FText::AsNumber(View.Health), 60, bHurt ? TWInk::Warning() : TWInk::Paper(), ETWAlign::Center, true);
	Out.Text(FVector2D(42.0, 126.0), FVector2D(100.0, 36.0), INVTEXT("体力"), 32, TWInk::Dim(), ETWAlign::Center);

	if (View.bGun)
	{
		// 弾倉と薬室。現物を覗かなくても次に何をすべきか分かるようにする
		const bool bEmpty = View.Mag <= 0;
		const FLinearColor Count = View.bNoMag || bEmpty || View.bLow ? TWInk::Warning() : TWInk::Paper();
		Out.Text(FVector2D(174.0, 12.0), FVector2D(156.0, 148.0), View.bNoMag ? INVTEXT("–") : FText::AsNumber(View.Mag), 128, Count, ETWAlign::Right, true);
		if (View.Chamber >= 0)
		{
			Out.Text(FVector2D(338.0, 78.0), FVector2D(70.0, 72.0), View.Chamber > 0 ? INVTEXT("+1") : INVTEXT("+0"), 52, View.Chamber > 0 ? TWInk::Brass() : TWInk::Warning(), ETWAlign::Left, true);
		}
		// 手を止めている原因があれば、銃の名前よりそちらを出す
		const TCHAR* Note = nullptr;
		if (View.bNoMag)
		{
			Note = TEXT("弾倉なし");
		}
		else if (View.bOpen)
		{
			Note = View.Chamber < 0 ? TEXT("弾倉開放") : (bEmpty ? TEXT("弾切れ") : TEXT("遊底開放"));
		}
		else if (View.Chamber == 0)
		{
			Note = TEXT("薬室が空");
		}
		Out.Text(FVector2D(340.0, 16.0), FVector2D(150.0, 50.0), FText::FromString(Note != nullptr ? FString(Note) : View.Gun), Note != nullptr ? 34 : 40, Note != nullptr ? TWInk::Warning() : TWInk::Brass(), ETWAlign::Right, true);
		Out.Text(FVector2D(418.0, 74.0), FVector2D(72.0, 52.0), FText::AsNumber(View.Reserve), 40, View.Reserve > 0 ? TWInk::Paper() : TWInk::Warning(), ETWAlign::Right, true);
		Out.Text(FVector2D(418.0, 124.0), FVector2D(72.0, 36.0), INVTEXT("予備"), 32, TWInk::Dim(), ETWAlign::Right);
	}
	else
	{
		Out.Text(FVector2D(196.0, 16.0), FVector2D(200.0, 36.0), INVTEXT("目標"), 32, TWInk::Brass(), ETWAlign::Left, true);
		TWPages_Paragraph(Out, FVector2D(196.0, 52.0), FVector2D(296.0, 104.0), View.Objective, 38, TWInk::Paper(), ETWAlign::Left, true);
	}

	// 集中のゲージと、残りの空中の一跳び。切り欠きまで溜まれば集中に入れる
	const double Pips = 34.0 * View.DashMax;
	const double Wide = 468.0 - Pips;
	const FLinearColor Calm = View.bFocusOn ? TWInk::Paper() : (View.bFocusReady ? TWInk::Teal() : TWInk::Dim());
	Out.Bar(FVector2D(22.0, 164.0), FVector2D(Wide, 12.0), View.Focus / 50.0, Calm, TWInk::Raised());
	Out.Box(FVector2D(21.0 + 0.25 * Wide, 162.0), FVector2D(3.0, 16.0), TWInk::Ink(1.0f), 0.0f);
	for (int32 I = 0; I < View.DashMax; ++I)
	{
		Out.Box(FVector2D(28.0 + Wide + 34.0 * I, 164.0), FVector2D(28.0, 12.0), I < View.Dashes ? TWInk::Brass() : TWInk::Raised(), 6.0f);
	}

	// 目標の方向と距離
	if (View.bGoal)
	{
		Out.Mark(FVector2D(52.0, 214.0), 29.0, View.GoalAngle, TWInk::Teal());
		const bool bFar = View.GoalMetres >= 1000;
		const TCHAR* const Level = View.GoalLevel > 0 ? TEXT("上") : (View.GoalLevel < 0 ? TEXT("下") : TEXT(""));
		const FString Distance = bFar ? FString::Printf(TEXT("%d.%d km"), View.GoalMetres / 1000, View.GoalMetres % 1000 / 100) : FString::Printf(TEXT("%d m"), View.GoalMetres);
		Out.Text(FVector2D(90.0, 184.0), FVector2D(116.0, 60.0), FText::FromString(Distance), 40, TWInk::Paper(), ETWAlign::Left, true);
		Out.Text(FVector2D(212.0, 184.0), FVector2D(36.0, 60.0), FText::FromString(Level), 32, TWInk::Teal(), ETWAlign::Left, true);
	}
	// 波とスタイル評価、得点
	const bool bFight = View.Valves >= 0 || View.Wave > 0;
	if (bFight)
	{
		const FString Text = View.Valves >= 0 ? FString::Printf(TEXT("弁 %d"), View.Valves) : FString::Printf(TEXT("第%d波"), View.Wave);
		Out.Text(FVector2D(254.0, 180.0), FVector2D(94.0, 34.0), FText::FromString(Text), 32, TWInk::Brass(), ETWAlign::Left, true);
	}
	const FString Style = FString::Printf(TEXT("評価 %s"), RankLetter(View.Rank));
	Out.Text(FVector2D(254.0, bFight ? 214.0 : 184.0), FVector2D(96.0, bFight ? 34.0 : 60.0), FText::FromString(Style), 32, View.Rank >= 3 ? TWInk::Teal() : TWInk::Dim(), ETWAlign::Left, true);
	Out.Text(FVector2D(352.0, 184.0), FVector2D(138.0, 60.0), TWPages_Number(View.Score), 42, TWInk::Paper(), ETWAlign::Right, true);
}

// ---------------------------------------------------------------------------------------------------------------------
// 字幕 (1024 x 256, 幅 60 cm)

uint32 FTWCaptionView::Hash() const
{
	uint32 H = GetTypeHash(Line.ToString());
	const int32 Values[] = { Points, Percent, static_cast<int32>(Style), Chain, Points > 0 ? Fade : 0 };
	for (const int32 Value : Values)
	{
		H = TWPages_Mix(H, Value);
	}
	return H;
}

void TWPages::Caption(const FTWCaptionView& View, FTWCanvasModel& Out)
{
	Out.Clear();
	if (View.Points > 0)
	{
		const float Alpha = 0.25f * static_cast<float>(FMath::Clamp(View.Fade, 0, 4));
		const FString Points = FText::Format(INVTEXT("+{0}"), TWPages_Number(View.Points)).ToString();
		const int32 Tenths = (View.Percent + 5) / 10;
		const FString Times = Tenths > 10 ? FString::Printf(TEXT("×%d.%d"), Tenths / 10, Tenths % 10) : FString();
		FString Side = TWPages_Styles(View.Style);
		if (View.Chain > 1)
		{
			Side += Side.IsEmpty() ? TEXT("") : TEXT("  ");
			Side += FString::Printf(TEXT("%d連続"), View.Chain);
		}
		// 背景の明るさに左右されないよう、加点にも細い地を敷く。幅は中身に合わせる
		constexpr double Edge = 36.0;
		const double Widths[] = { 62.0 * TWPages_Measure(Points) + 8.0, 42.0 * TWPages_Measure(Times) + 4.0, 40.0 * TWPages_Measure(Side) + 4.0 };
		const FString* const Parts[] = { &Points, &Times, &Side };
		const FLinearColor Colors[] = { TWInk::Brass(), TWInk::Paper(), TWInk::Teal() };
		const int32 Sizes[] = { 62, 42, 40 };
		double Width = 2.0 * Edge;
		for (int32 I = 0; I < 3; ++I)
		{
			Width += Parts[I]->IsEmpty() ? 0.0 : Widths[I] + (I > 0 ? 22.0 : 0.0);
		}
		Width = FMath::Min(Width, 1016.0);
		double X = 0.5 * (1024.0 - Width);
		Out.Box(FVector2D(X, 4.0), FVector2D(Width, 82.0), TWInk::Ink(0.82f * Alpha), 41.0f);
		const double Right = X + Width - Edge;
		X += Edge;
		for (int32 I = 0; I < 3; ++I)
		{
			if (!Parts[I]->IsEmpty())
			{
				X += I > 0 ? 22.0 : 0.0;
				Out.Text(FVector2D(X, 4.0), FVector2D(FMath::Min(Widths[I], Right - X), 82.0), FText::FromString(*Parts[I]), Sizes[I], Colors[I].CopyWithNewOpacity(Alpha), ETWAlign::Left, true);
				X += Widths[I];
			}
		}
	}
	if (!View.Line.IsEmpty())
	{
		TArray<FString> Lines;
		constexpr int32 FontSize = 46;
		TWPages_Wrap(View.Line, 900.0 / FontSize, Lines);
		double Widest = 0.0;
		for (const FString& One : Lines)
		{
			Widest = FMath::Max(Widest, TWPages_Measure(One));
		}
		const double Width = FMath::Clamp(Widest * FontSize + 100.0, 320.0, 1016.0);
		const double Height = Lines.Num() > 1 ? 152.0 : 92.0;
		const double Left = 0.5 * (1024.0 - Width);
		Out.Box(FVector2D(Left, 98.0), FVector2D(Width, Height), TWInk::Ink(), 16.0f);
		Out.Box(FVector2D(Left + 20.0, 98.0 + 0.2 * Height), FVector2D(6.0, 0.6 * Height), TWInk::Brass(), 0.0f);
		TWPages_Paragraph(Out, FVector2D(Left + 44.0, 98.0), FVector2D(Width - 60.0, Height), View.Line, FontSize, View.LineColor, ETWAlign::Left, true);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 技名 (640 x 224)

void TWPages::Trick(const FTWTrickView& View, FTWCanvasModel& Out)
{
	Out.Clear();
	const FString Rank = FString::Printf(TEXT("%s  %s"), RankLetter(View.Rank), TWRankName(View.Rank));
	const FLinearColor Accent = View.bRankUp || View.Rank >= 3 ? TWInk::Brass() : TWInk::Teal();
	const bool bNamed = !View.Name.IsEmpty();
	const FString Main = bNamed ? View.Name.ToString() : Rank;
	constexpr int32 FontSize = 104;
	const double Width = FMath::Clamp(TWPages_Measure(Main) * FontSize + 72.0, 300.0, 632.0);
	const double Left = 0.5 * (640.0 - Width);
	Out.Box(FVector2D(Left, 6.0), FVector2D(Width, 212.0), TWInk::Ink(0.72f), 18.0f);
	Out.Text(FVector2D(Left + 24.0, 8.0), FVector2D(Width - 48.0, 136.0), FText::FromString(Main), FontSize, bNamed ? TWInk::Paper() : Accent, ETWAlign::Center, true);
	// 下の線は、次の段位までの溜まり具合を兼ねる
	Out.Bar(FVector2D(Left + 30.0, 146.0), FVector2D(Width - 60.0, 8.0), View.Gauge / 20.0, Accent, TWInk::Raised());
	Out.Text(FVector2D(Left + 24.0, 156.0), FVector2D(Width - 48.0, 58.0), bNamed ? FText::FromString(Rank) : INVTEXT("評価が上がった"), bNamed ? 46 : 38, bNamed ? Accent : TWInk::Paper(), ETWAlign::Center, true);
}

// ---------------------------------------------------------------------------------------------------------------------
// メニュー (1280 x 800, 幅 120 cm)

void TWPages::Title(const FTWMenuView& View, FTWCanvasModel& Out, TArray<FTWMenuButton>& Buttons)
{
	Out.Clear();
	Buttons.Reset();
	Out.Box(FVector2D::ZeroVector, TWPages_Menu, TWInk::Ink(), 36.0f);
	Out.Box(FVector2D(TWPages_Margin, 120.0), FVector2D(120.0, 8.0), TWInk::Teal(), 0.0f);
	Out.Text(FVector2D(TWPages_Margin - 4.0, 140.0), FVector2D(640.0, 150.0), INVTEXT("TIDEWALL"), 124, TWInk::Paper(), ETWAlign::Left, true);
	Out.Text(FVector2D(TWPages_Margin, 292.0), FVector2D(620.0, 60.0), INVTEXT("水門都市ホーエンヴェーア奪還作戦"), 38, TWInk::Teal(), ETWAlign::Left, true);
	Out.Box(FVector2D(TWPages_Margin, 382.0), FVector2D(600.0, 3.0), TWPages_Rule(), 0.0f);
	if (View.BestRank >= 0)
	{
		TWPages_Fact(Out, FVector2D(TWPages_Margin, 414.0), 300.0, INVTEXT("最高得点"), TWPages_Number(View.BestScore), 72, TWInk::Paper());
		TWPages_Fact(Out, FVector2D(380.0, 414.0), 100.0, INVTEXT("評価"), FText::FromString(RankLetter(View.BestRank)), 72, TWInk::Brass());
		TWPages_Fact(Out, FVector2D(496.0, 414.0), 200.0, INVTEXT("最短時間"), TWPages_Time(View.BestSeconds), 72, TWInk::Paper());
	}
	else
	{
		TWPages_Paragraph(Out, FVector2D(TWPages_Margin, 404.0), FVector2D(600.0, 160.0), INVTEXT("三つの制御塔を取り戻し、街を高潮から守れ。"), 40, TWInk::Paper(), ETWAlign::Left, false);
	}
	Out.Text(FVector2D(TWPages_Margin, 676.0), FVector2D(620.0, 44.0), View.bFlat ? INVTEXT("画面の中央を合わせて、左クリックで決定") : INVTEXT("光線を合わせて、引き金で決定"), 30, TWInk::Dim());

	FTWPages_Stack Stack{ Buttons, FVector2D(780.0, 104.0), FVector2D(428.0, 88.0), 14.0 };
	if (View.bNovice)
	{
		// 初めての人がいきなり出撃しないよう、訓練を先に勧める
		Stack.Add(ETWMenuId::Practice, INVTEXT("訓練から始める"), true);
		Stack.Add(ETWMenuId::Start, INVTEXT("任務開始"));
	}
	else
	{
		Stack.Add(ETWMenuId::Start, INVTEXT("任務開始"), true);
		Stack.Add(ETWMenuId::Practice, INVTEXT("訓練する"));
	}
	Stack.Add(ETWMenuId::Loadout, INVTEXT("装備"));
	Stack.Add(ETWMenuId::Settings, INVTEXT("設定"));
	Stack.Add(ETWMenuId::Help, INVTEXT("操作説明"));
	Stack.Add(ETWMenuId::Quit, INVTEXT("終了"));
	TWPages_Draw(View, Out, Buttons);
}

void TWPages::Settings(const FTWMenuView& View, FTWCanvasModel& Out, TArray<FTWMenuButton>& Buttons)
{
	Out.Clear();
	Buttons.Reset();
	TWPages_Frame(Out, INVTEXT("設定"), TWInk::Teal());
	const FText Tabs[] = { INVTEXT("快適さ"), INVTEXT("操作"), INVTEXT("音と画質") };
	for (int32 I = 0; I < 3; ++I)
	{
		TWPages_Add(Buttons, ETWMenuId::Tab + I, FVector2D(TWPages_Margin, 164.0 + 108.0 * I), FVector2D(264.0, 92.0), Tabs[I]);
	}
	TWPages_Add(Buttons, ETWMenuId::Back, FVector2D(TWPages_Margin, 636.0), FVector2D(264.0, 92.0), INVTEXT("戻る"));

	constexpr double Left = 384.0;
	const double Pitch = View.Rows.Num() > 5 ? 96.0 : 114.0;    // 6 行の頁は少し詰める
	const double Tall = Pitch - 22.0;
	for (int32 I = 0; I < View.Rows.Num(); ++I)
	{
		const FTWMenuRow& Row = View.Rows[I];
		const double Y = 164.0 + Pitch * I;
		Out.Text(FVector2D(Left, Y), FVector2D(330.0, Tall), Row.Label, 38, Row.bEnabled ? TWInk::Paper() : TWInk::Dim().CopyWithNewOpacity(0.45f), ETWAlign::Left, true);
		TWPages_Add(Buttons, ETWMenuId::Less + I, FVector2D(724.0, Y), FVector2D(92.0, Tall), INVTEXT("−"), false, Row.bEnabled);
		TWPages_Add(Buttons, ETWMenuId::More + I, FVector2D(1116.0, Y), FVector2D(92.0, Tall), INVTEXT("＋"), false, Row.bEnabled);
		const bool bGauge = Row.Fill >= 0.0;
		Out.Text(FVector2D(824.0, bGauge ? Y + 4.0 : Y), FVector2D(284.0, bGauge ? 62.0 : Tall), Row.Value, 40, Row.bEnabled ? TWInk::Brass() : TWInk::Dim().CopyWithNewOpacity(0.45f), ETWAlign::Center, true);
		if (bGauge)
		{
			Out.Bar(FVector2D(846.0, Y + 68.0), FVector2D(240.0, 12.0), Row.Fill, Row.bEnabled ? TWInk::Teal() : TWInk::Dim().CopyWithNewOpacity(0.3f), TWInk::Raised());
		}
		if (I + 1 < View.Rows.Num())
		{
			Out.Box(FVector2D(Left, Y + Pitch - 12.0), FVector2D(824.0, 2.0), TWInk::Raised(), 0.0f);
		}
	}
	TWPages_Draw(View, Out, Buttons);
}

void TWPages::Loadout(const FTWMenuView& View, FTWCanvasModel& Out, TArray<FTWMenuButton>& Buttons)
{
	Out.Clear();
	Buttons.Reset();
	TWPages_Frame(Out, INVTEXT("装備"), TWInk::Teal());
	const FText Places[] = { INVTEXT("右腰"), INVTEXT("左腰"), INVTEXT("右肩"), INVTEXT("左肩"), INVTEXT("手榴弾") };
	for (int32 Row = 0; Row < 5; ++Row)
	{
		const double Y = 152.0 + 95.0 * Row;
		Out.Text(FVector2D(TWPages_Margin, Y), FVector2D(150.0, 84.0), Places[Row], 40, TWInk::Brass(), ETWAlign::Left, true);
		for (int32 Pick = 0; Pick < 2; ++Pick)
		{
			const int32 Index = 2 * Row + Pick;
			if (View.Gear.IsValidIndex(Index))
			{
				TWPages_Add(Buttons, ETWMenuId::Gear + Index, FVector2D(232.0 + 494.0 * Pick, Y), FVector2D(482.0, 84.0), View.Gear[Index].Name);
			}
		}
	}
	Out.Text(FVector2D(TWPages_Margin, 648.0), FVector2D(150.0, 84.0), INVTEXT("まとめて"), 34, TWInk::Dim(), ETWAlign::Left, true);
	TWPages_Add(Buttons, ETWMenuId::GearSet, FVector2D(232.0, 648.0), FVector2D(300.0, 84.0), INVTEXT("近未来"));
	TWPages_Add(Buttons, ETWMenuId::GearSet + 1, FVector2D(548.0, 648.0), FVector2D(300.0, 84.0), INVTEXT("正統派"));
	TWPages_Add(Buttons, ETWMenuId::Back, FVector2D(904.0, 648.0), FVector2D(304.0, 84.0), INVTEXT("戻る"));
	TWPages_Draw(View, Out, Buttons);
}

void TWPages::Pause(const FTWMenuView& View, FTWCanvasModel& Out, TArray<FTWMenuButton>& Buttons)
{
	Out.Clear();
	Buttons.Reset();
	TWPages_Frame(Out, INVTEXT("一時停止"), TWInk::Teal());
	Out.Text(FVector2D(TWPages_Margin, 160.0), FVector2D(300.0, 40.0), INVTEXT("目標"), 30, TWInk::Dim());
	TWPages_Paragraph(Out, FVector2D(TWPages_Margin, 200.0), FVector2D(620.0, 124.0), View.Objective, 46, TWInk::Paper(), ETWAlign::Left, true);
	if (!View.bInHub)
	{
		Out.Box(FVector2D(TWPages_Margin, 348.0), FVector2D(600.0, 2.0), TWInk::Raised(), 0.0f);
		TWPages_Fact(Out, FVector2D(TWPages_Margin, 372.0), 600.0, INVTEXT("得点"), TWPages_Number(View.Score), 112, TWInk::Brass());
		TWPages_Fact(Out, FVector2D(TWPages_Margin, 588.0), 230.0, INVTEXT("経過時間"), TWPages_Time(View.Seconds), 60, TWInk::Paper());
		TWPages_Fact(Out, FVector2D(330.0, 588.0), 150.0, INVTEXT("撃破"), TWPages_Number(View.Kills), 60, TWInk::Paper());
		TWPages_Fact(Out, FVector2D(500.0, 588.0), 180.0, INVTEXT("倒れた回数"), TWPages_Number(View.Deaths), 60, TWInk::Paper());
	}
	FTWPages_Stack Stack{ Buttons, FVector2D(780.0, 160.0), FVector2D(428.0, 74.0), 11.0 };
	Stack.Add(ETWMenuId::Resume, INVTEXT("再開"), true);
	Stack.Add(ETWMenuId::Loadout, INVTEXT("装備"));
	Stack.Add(ETWMenuId::Settings, INVTEXT("設定"));
	Stack.Add(ETWMenuId::Help, INVTEXT("操作説明"));
	Stack.Add(ETWMenuId::Recenter, INVTEXT("位置を合わせ直す"));
	if (View.bInHub)
	{
		Stack.Add(ETWMenuId::Start, INVTEXT("任務開始"));
	}
	else
	{
		Stack.Add(ETWMenuId::Hub, INVTEXT("工房へ戻る"));
	}
	Stack.Add(ETWMenuId::Quit, INVTEXT("終了"));
	TWPages_Draw(View, Out, Buttons);
}

void TWPages::Failed(const FTWMenuView& View, FTWCanvasModel& Out, TArray<FTWMenuButton>& Buttons)
{
	Out.Clear();
	Buttons.Reset();
	TWPages_Frame(Out, View.bBossDown ? INVTEXT("相討ち") : INVTEXT("作戦中断"), View.bBossDown ? TWInk::Brass() : TWInk::Warning());
	TWPages_Paragraph(Out, FVector2D(TWPages_Margin, 160.0), FVector2D(620.0, 160.0), View.bBossDown ? INVTEXT("水門番も沈んだ。作戦成功。") : INVTEXT("まだ終わりではない。直前の戦いからやり直せる。"), 44, TWInk::Paper(), ETWAlign::Left, true);
	Out.Box(FVector2D(TWPages_Margin, 348.0), FVector2D(600.0, 2.0), TWInk::Raised(), 0.0f);
	TWPages_Fact(Out, FVector2D(TWPages_Margin, 372.0), 600.0, INVTEXT("得点"), TWPages_Number(View.Score), 112, TWInk::Brass());
	TWPages_Fact(Out, FVector2D(TWPages_Margin, 588.0), 230.0, INVTEXT("経過時間"), TWPages_Time(View.Seconds), 60, TWInk::Paper());
	TWPages_Fact(Out, FVector2D(330.0, 588.0), 150.0, INVTEXT("撃破"), TWPages_Number(View.Kills), 60, TWInk::Paper());
	TWPages_Fact(Out, FVector2D(500.0, 588.0), 180.0, INVTEXT("倒れた回数"), TWPages_Number(View.Deaths), 60, TWInk::Paper());
	FTWPages_Stack Stack{ Buttons, FVector2D(780.0, 164.0), FVector2D(428.0, 120.0), 22.0 };
	Stack.Add(ETWMenuId::Retry, View.bBossDown ? INVTEXT("結果へ進む") : INVTEXT("再挑戦"), true);
	Stack.Add(ETWMenuId::Settings, INVTEXT("設定"));
	if (!View.bBossDown)
	{
		Stack.Add(ETWMenuId::Hub, INVTEXT("工房へ戻る"));
	}
	TWPages_Draw(View, Out, Buttons);
}

void TWPages::Result(const FTWMenuView& View, FTWCanvasModel& Out, TArray<FTWMenuButton>& Buttons)
{
	Out.Clear();
	Buttons.Reset();
	TWPages_Frame(Out, INVTEXT("任務完了"), TWInk::Brass());
	Out.Box(FVector2D(TWPages_Margin, 168.0), FVector2D(360.0, 420.0), TWInk::Raised().CopyWithNewOpacity(0.55f), 20.0f);
	Out.Text(FVector2D(TWPages_Margin, 184.0), FVector2D(360.0, 44.0), INVTEXT("評価"), 32, TWInk::Dim(), ETWAlign::Center);
	Out.Text(FVector2D(TWPages_Margin, 216.0), FVector2D(360.0, 360.0), FText::FromString(RankLetter(View.Rank)), 330, View.Rank >= 3 ? TWInk::Brass() : TWInk::Paper(), ETWAlign::Center, true);

	TWPages_Fact(Out, FVector2D(492.0, 164.0), 716.0, INVTEXT("得点"), TWPages_Number(View.Score), 128, TWInk::Paper());
	if (View.bNewBest)
	{
		Out.Box(FVector2D(1000.0, 168.0), FVector2D(208.0, 56.0), TWInk::Teal(), 28.0f);
		Out.Text(FVector2D(1000.0, 168.0), FVector2D(208.0, 56.0), INVTEXT("記録更新"), 34, TWInk::Ink(1.0f), ETWAlign::Center, true);
	}
	Out.Box(FVector2D(492.0, 378.0), FVector2D(716.0, 2.0), TWInk::Raised(), 0.0f);
	TWPages_Fact(Out, FVector2D(492.0, 398.0), 240.0, INVTEXT("時間"), TWPages_Time(View.Seconds), 64, TWInk::Paper());
	TWPages_Fact(Out, FVector2D(752.0, 398.0), 200.0, INVTEXT("撃破"), TWPages_Number(View.Kills), 64, TWInk::Paper());
	TWPages_Fact(Out, FVector2D(972.0, 398.0), 236.0, INVTEXT("倒れた回数"), TWPages_Number(View.Deaths), 64, View.Deaths > 0 ? TWInk::Warning() : TWInk::Paper());
	Out.Text(FVector2D(492.0, 536.0), FVector2D(716.0, 48.0),
		FText::Format(INVTEXT("最高記録  {0}   評価 {1}   {2}"), TWPages_Number(View.BestScore), FText::FromString(RankLetter(View.BestRank)), TWPages_Time(View.BestSeconds)), 34, TWInk::Teal(), ETWAlign::Left, true);

	TWPages_Add(Buttons, ETWMenuId::Again, FVector2D(TWPages_Margin, 624.0), FVector2D(556.0, 108.0), INVTEXT("もう一度出撃"), true);
	TWPages_Add(Buttons, ETWMenuId::Hub, FVector2D(652.0, 624.0), FVector2D(556.0, 108.0), INVTEXT("工房へ戻る"));
	TWPages_Draw(View, Out, Buttons);
}

void TWPages::Help(const FTWMenuView& View, FTWCanvasModel& Out, TArray<FTWMenuButton>& Buttons)
{
	struct FTWPages_Line
	{
		const TCHAR* Key;
		const TCHAR* Text;
	};
	static const FTWPages_Line Touch[] = {
		{ TEXT("武器の場所"), nullptr },          // 今の装備から作る
		{ TEXT("グリップ"), TEXT("銃やレバーをつかむ、縁やはしごを登る") },
		{ TEXT("引き金"), TEXT("撃つ。素手ならフックを射出") },
		{ TEXT("フック中"), TEXT("深く引くと巻き取り、緩めると振り子") },
		{ TEXT("敵へフック"), TEXT("軽い敵は手元へ引き寄せる。腕を振って放せば投げる") },
		{ TEXT("B / Y"), TEXT("銃を持ったままフックを射出") },
		{ TEXT("A / X"), TEXT("弾倉を外す。長押しで連射切り替え、撃鉄") },
		{ TEXT("左スティック"), TEXT("移動。押し込みで走る。壁へ跳ぶと壁走り") },
		{ TEXT("右スティック"), TEXT("左右で向き、上で跳ぶ、下で滑り込み") },
		{ TEXT("右を押し込む"), TEXT("集中。敵と敵の弾だけが遅くなる") },
		{ TEXT("空中で跳ぶ"), TEXT("倒した向きへダッシュ。倒さなければもう一段跳ぶ") },
		{ TEXT("敵へ飛び込む"), TEXT("速ければ蹴り。高く跳ね返る") },
		{ TEXT("刃"), TEXT("敵の弾を斬ると、敵へ弾き返す") },
		{ TEXT("装填"), TEXT("左前の腰の弾倉を差し込み、遊底を引いて放す") } };
	static const FTWPages_Line Desk[] = {
		{ TEXT("W A S D"), TEXT("移動") },
		{ TEXT("Shift"), TEXT("走る") },
		{ TEXT("Ctrl"), TEXT("しゃがむ。走りながらなら滑り込み") },
		{ TEXT("Space"), TEXT("跳ぶ。空中でもう一度押すと、進む向きへダッシュ") },
		{ TEXT("V"), TEXT("集中。敵と敵の弾だけが遅くなる") },
		{ TEXT("壁へ跳ぶ"), TEXT("斜めなら壁走り、正面なら駆け上がる") },
		{ TEXT("左クリック"), TEXT("撃つ、斬る") },
		{ TEXT("Q / E"), TEXT("左右のフック(右クリックは右)") },
		{ TEXT("敵へフック"), TEXT("軽い敵は手元へ引き寄せる。放せば投げる") },
		{ TEXT("敵へ飛び込む"), TEXT("速ければ蹴り。高く跳ね返る") },
		{ TEXT("刃"), TEXT("敵の弾を斬ると、敵へ弾き返す") },
		{ TEXT("R"), TEXT("自動で装填") },
		{ TEXT("1 - 6"), nullptr },
		{ TEXT("F"), TEXT("つかむ、使う") } };

	Out.Clear();
	Buttons.Reset();
	TWPages_Frame(Out, INVTEXT("操作説明"), TWInk::Teal());
	constexpr int32 Count = UE_ARRAY_COUNT(Touch);
	static_assert(UE_ARRAY_COUNT(Desk) == Count);
	for (int32 I = 0; I < Count; ++I)
	{
		const FTWPages_Line& Line = View.bFlat ? Desk[I] : Touch[I];
		const double Y = 139.0 + 36.5 * I;
		Out.Text(FVector2D(TWPages_Margin, Y), FVector2D(250.0, 35.0), FText::FromString(Line.Key), 28, TWInk::Brass(), ETWAlign::Left, true);
		Out.Text(FVector2D(340.0, Y), FVector2D(868.0, 35.0), Line.Text != nullptr ? FText::FromString(Line.Text) : (View.bFlat ? View.Digits : View.Places), 30, TWInk::Paper(), ETWAlign::Left, true);
		if (I + 1 < Count)
		{
			Out.Box(FVector2D(TWPages_Margin, Y + 35.0), FVector2D(1136.0, 1.0), TWInk::Raised(), 0.0f);
		}
	}
	Out.Text(FVector2D(TWPages_Margin, 660.0), FVector2D(780.0, 68.0), View.bFlat ? INVTEXT("Tab か Esc で一時停止(エディターでは Tab)") : INVTEXT("左手のメニューボタンで一時停止。左手首の横線が集中"), 32, TWInk::Teal(), ETWAlign::Left, true);
	TWPages_Add(Buttons, ETWMenuId::Back, FVector2D(904.0, 656.0), FVector2D(304.0, 84.0), INVTEXT("戻る"), true);
	TWPages_Draw(View, Out, Buttons);
}
