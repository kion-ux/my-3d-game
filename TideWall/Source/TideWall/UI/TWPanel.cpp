// VR 空間に浮かぶ表示板: 手首の計器、字幕、メニュー盤
#include "UI/TWPanel.h"

#include "CollisionQueryParams.h"
#include "Engine/HitResult.h"
#include "Engine/World.h"
#include "Framework/Application/SlateApplication.h"
#include "GameFramework/PlayerController.h"
#include "Kismet/KismetSystemLibrary.h"
#include "Player/TWHand.h"
#include "Player/TWPawn.h"
#include "Player/TWRig.h"
#include "Systems/TWGameMode.h"
#include "Systems/TWModelDef.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSave.h"
#include "Systems/TWSfx.h"
#include "TideWall.h"
#include "Weapons/TWWeapon.h"
#include "Widgets/InvalidateWidgetReason.h"

namespace
{
	constexpr double TWPanel_CaptionDistance = 160.0;
	constexpr double TWPanel_CaptionWidth = 60.0;
	constexpr double TWPanel_CaptionDrop = 12.0;        // 視線からの下げ角(度)
	constexpr double TWPanel_MenuDistance = 170.0;
	constexpr double TWPanel_MenuWidth = 120.0;
	constexpr double TWPanel_PopTime = 2.0;             // 加点を出しておく秒数
	constexpr double TWPanel_TrickTime = 0.8;
	constexpr double TWPanel_TrickClose = 0.1;          // 終わりに縦へ潰れて消える時間
	constexpr double TWPanel_TrickHalf = 7.0;           // 見かけの幅の半分(度)
	constexpr double TWPanel_TrickLift = 8.0;           // 視線の中央から板の中心まで、最小の上への開き(度)

	/** 表面 (+X) を Eye へ向け、上端を水平に保つ姿勢 */
	FRotator TWPanel_Face(const FVector& At, const FVector& Eye)
	{
		return (Eye - At).Rotation();
	}

	void TWPanel_Sound(const UObject* Context, const TCHAR* Name, float Volume = 0.7f)
	{
		const UTWRegistry* const Registry = UTWRegistry::Get(Context);
		if (UTWSfx* const Sfx = Registry != nullptr ? Registry->Sfx() : nullptr)
		{
			Sfx->Play2D(Name, Volume);
		}
	}

	/** 幅 Width の板を Way の向きへ置ける距離。中央と左右の端まで見通し、遮る物があればその手前 */
	double TWPanel_ClearTo(const UWorld* World, const AActor* Self, const FVector& Eye, const FVector& Way, double Distance, double Width)
	{
		if (World == nullptr)
		{
			return Distance;
		}
		FCollisionObjectQueryParams Solid;
		Solid.AddObjectTypesToQuery(TWChannel::Static);
		Solid.AddObjectTypesToQuery(TWChannel::Moving);
		FCollisionQueryParams Params;
		Params.AddIgnoredActor(Self);
		const FVector Side = FVector(-Way.Y, Way.X, 0.0).GetSafeNormal() * (0.45 * Width);
		double Clear = Distance;
		for (int32 I = -1; I <= 1; ++I)
		{
			FHitResult Hit;
			if (World->LineTraceSingleByObjectType(Hit, Eye, Eye + Way * Distance + Side * static_cast<double>(I), Solid, Params) && !Hit.bStartPenetrating)
			{
				Clear = FMath::Min(Clear, static_cast<double>(Hit.Time) * Distance - 8.0);
			}
		}
		return FMath::Max(Clear, 35.0);             // 35 cm より近いと両目で合わせられない
	}

	/** 装備の頁に出す一言 */
	FText TWPanel_GearNote(const FName& Id)
	{
		struct FNote
		{
			const TCHAR* Id;
			const TCHAR* Text;
		};
		static const FNote Notes[] = {
			{ TEXT("H5"), TEXT("拳銃。弾が敵を追って曲がる") }, { TEXT("P9"), TEXT("拳銃。癖がなく扱いやすい") }, { TEXT("R44"), TEXT("回転式。6 発、弱点に強い") },
			{ TEXT("L8"), TEXT("コイル銃。溜めて撃てば貫く") }, { TEXT("C57"), TEXT("小銃。引き続ければ連射") },
			{ TEXT("T1"), TEXT("刀。弾を弾き返し、大振りで波") }, { TEXT("S12"), TEXT("散弾銃。近いほど強い") },
			{ TEXT("V4"), TEXT("渦。敵を吸い寄せて潰す") }, { TEXT("G3"), TEXT("破裂。広く吹き飛ばす") } };
		for (const FNote& One : Notes)
		{
			if (Id == FName(One.Id))
			{
				return FText::FromString(One.Text);
			}
		}
		return FText();
	}

	/** 今見せるべき銃: 利き手側に持っている物を優先する */
	const ATWWeapon* TWPanel_HeldGun(const ATWPawn& Pawn)
	{
		for (int32 Side = 1; Side >= 0; --Side)
		{
			const UTWHand* const Hand = Pawn.Hand(Side);
			const ATWWeapon* const Gun = Hand != nullptr ? Cast<ATWWeapon>(Hand->HeldItem()) : nullptr;
			if (Gun != nullptr)
			{
				return Gun;
			}
		}
		return nullptr;
	}

	void TWPanel_FillGun(const ATWWeapon* Gun, const ATWPawn& Pawn, FTWWristView& Out)
	{
		Out.bGun = Gun != nullptr;
		if (Gun == nullptr)
		{
			return;
		}
		const FTWGun& Mech = Gun->Gun();
		const FTWGunConfig& Cfg = Mech.Config();
		const bool bRevolver = Cfg.Action == ETWAction::Revolver;
		if (Out.Gun != Gun->ItemId.ToString())
		{
			Out.Gun = Gun->ItemId.ToString();
		}
		Out.Mag = bRevolver ? Mech.TotalRounds() : Mech.MagRounds();
		Out.Chamber = bRevolver ? -1 : (Mech.Chamber() == ETWRound::Live ? 1 : 0);
		Out.bNoMag = (Cfg.Action == ETWAction::Striker || Cfg.Action == ETWAction::Gas) && !Mech.HasMag();
		Out.bOpen = bRevolver ? Mech.IsCylinderOpen() : Mech.IsLocked();
		Out.bLow = Out.Mag * 4 <= Cfg.Capacity;
		Out.Reserve = Pawn.Rig() != nullptr ? Pawn.Rig()->Reserve(Gun->ItemId) : 0;
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 土台

UTWPanel::UTWPanel()
{
	SetCastShadow(false);
	SetCollisionEnabled(ECollisionEnabled::NoCollision);
	SetGenerateOverlapEvents(false);
	SetVisibility(false);                       // 中身が決まるまで白い板を見せない
}

void UTWPanel::Open(FIntPoint Pixels, float WidthCm)
{
	Px = FIntPoint(FMath::Max(Pixels.X, 16), FMath::Max(Pixels.Y, 16));
	SetWidgetSpace(EWidgetSpace::World);
	SetPivot(FVector2D(0.5, 0.5));
	SetTwoSided(false);
	SetWindowFocusable(false);
	SetBlendMode(EWidgetBlendMode::Transparent);
	SetBackgroundColor(FLinearColor::Transparent);
	SetTickMode(ETickMode::Enabled);
	SetDrawSize(FVector2D(Px));
	SetWorldScale3D(FVector(static_cast<double>(WidthCm) / Px.X));
	if (!Canvas.IsValid())
	{
		Canvas = MakeShared<FTWCanvasModel>();
	}
	if (!View.IsValid() && FSlateApplication::IsInitialized())
	{
		View = SNew(STWCanvas, Canvas.ToSharedRef(), FVector2D(Px));
		SetSlateWidget(View);
	}
	SetManuallyRedraw(true);
	SetTickWhenOffscreen(true);                 // 既定では一度映るまで描き直さず、開いた瞬間に前の頁が見える。隠れている間は描かない
	Redraw();
}

void UTWPanel::Redraw()
{
	if (View.IsValid())
	{
		View->Invalidate(EInvalidateWidgetReason::Paint);
		RequestRenderUpdate();
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 手首

void UTWWristPanel::Refresh(double Dt, const ATWPawn& Pawn, const ATWGameMode* Mode)
{
	if (!Canvas.IsValid())
	{
		return;
	}
	Clock -= Dt;
	const ATWWeapon* const Gun = TWPanel_HeldGun(Pawn);
	const FTWGun* const Mech = Gun != nullptr ? &Gun->Gun() : nullptr;
	// 残弾だけは撃った瞬間に変える。ほかは 1 秒に 8 回で足りる
	const bool bAmmo = Shown.bGun != (Gun != nullptr) || (Mech != nullptr && Shown.Mag != (Shown.Chamber < 0 ? Mech->TotalRounds() : Mech->MagRounds()));
	if (Clock > 0.0 && !bAmmo)
	{
		return;
	}
	Clock = 0.125;

	TWPanel_FillGun(Gun, Pawn, Shown);
	Shown.Health = FMath::Clamp(FMath::CeilToInt32(Pawn.Health()), 0, 100);
	Shown.Focus = FMath::FloorToInt32(50.0 * Pawn.Focus().Meter01());
	Shown.bFocusOn = Pawn.IsFocused();
	Shown.bFocusReady = Pawn.Focus().CanStart();
	Shown.Dashes = Pawn.Mover().DashLeft;
	Shown.DashMax = FMath::Clamp(Pawn.Mover().Cfg.AirDashes, 0, 4);
	Shown.bGoal = false;
	Shown.Wave = 0;
	Shown.Valves = -1;
	if (Mode != nullptr)
	{
		const FTWDirector& Dir = Mode->Director();
		Shown.Objective = Mode->ObjectiveText();
		Shown.Score = Dir.Score;
		Shown.Rank = Dir.Rank();
		Shown.Wave = Dir.Phase == ETWPhase::Tower ? Dir.Wave + 1 : 0;
		Shown.Valves = Dir.Phase == ETWPhase::Boss ? Mode->BossValves() : -1;
		FVector Goal;
		if (Mode->ObjectivePoint(Goal))
		{
			// 地図と同じく、顔を向けている方を上にする。5 度と 1 m の刻みで描き直しを減らす
			const FVector To = Goal - Pawn.HeadLocation();
			const double Turn = FMath::FindDeltaAngleDegrees(static_cast<double>(Pawn.HeadRotation().Yaw), static_cast<double>(To.Rotation().Yaw));
			Shown.bGoal = true;
			Shown.GoalAngle = 5 * FMath::RoundToInt32(Turn / 5.0);
			const int32 Metres = FMath::RoundToInt32(To.Size() / 100.0);
			Shown.GoalMetres = Metres < 100 ? Metres : 5 * (Metres / 5);
			Shown.GoalLevel = To.Z > 700.0 ? 1 : (To.Z < -900.0 ? -1 : 0);
		}
	}
	const uint32 Hash = Shown.Hash();
	if (Hash != LastHash)
	{
		LastHash = Hash;
		TWPages::Wrist(Shown, *Canvas);
		Redraw();
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 字幕

void UTWCaptionPanel::Refresh(double Dt, const ATWPawn& Pawn, const ATWGameMode* Mode)
{
	if (!Canvas.IsValid())
	{
		return;
	}
	FTWCaptionView Now;
	const bool bMenu = Pawn.MenuPanel() != nullptr && Pawn.MenuPanel()->IsShown();
	if (Mode != nullptr && !bMenu)
	{
		if (Mode->Messages().Num() > 0)
		{
			Now.Line = Mode->Messages()[0].Text;
			Now.LineColor = Mode->Messages()[0].Color;
		}
		const double Left = TWPanel_PopTime - Mode->LastScoreAge();
		if (Left > 0.0 && Mode->LastScore().Points > 0)
		{
			const FTWScoreEvent& Score = Mode->LastScore();
			Now.Points = Score.Points;
			Now.Percent = FMath::RoundToInt32(100.0 * Score.Multiplier);
			Now.Style = Score.Style;
			Now.Chain = Mode->Director().Chain;
			Now.Fade = FMath::Clamp(FMath::CeilToInt32(Left / 0.08), 1, 4);
		}
	}
	const bool bWas = IsVisible();
	if (Now.IsEmpty())
	{
		if (bWas)
		{
			SetVisibility(false);
		}
		bPlaced = false;
		LastHash = 0;
		return;
	}
	const uint32 Hash = Now.Hash();
	if (Hash != LastHash)
	{
		LastHash = Hash;
		TWPages::Caption(Now, *Canvas);
		Redraw();
	}

	const FVector Eye = Pawn.HeadLocation();
	const FRotator Look = Pawn.HeadRotation();
	// 真上や真下を向いたときに裏返らないよう、縦の動きは途中で止める
	const FRotator Wanted(FMath::Clamp(static_cast<double>(Look.Pitch) - TWPanel_CaptionDrop, -50.0, 35.0), static_cast<double>(Look.Yaw), 0.0);
	const FVector Goal = Wanted.Vector();
	const double Apart = bPlaced ? FMath::RadiansToDegrees(FMath::Acos(FMath::Clamp(FVector::DotProduct(Smooth, Goal), -1.0, 1.0))) : 180.0;
	if (Apart > 60.0)
	{
		Smooth = Goal;                          // 一気に向きを変えたら、流さずに出し直す
		bPlaced = true;
	}
	else if (Apart > 2.0)
	{
		Smooth = FMath::Lerp(Smooth, Goal, TWExpAlpha(Apart > 14.0 ? 7.0 : 3.0, Dt)).GetSafeNormal(UE_SMALL_NUMBER, Goal);
	}
	// 板は壁に隠れる。壁が近ければ手前へ寄せ、同じ大きさに見えるよう縮める。戻るときはゆっくり
	const double Clear = TWPanel_ClearTo(GetWorld(), GetOwner(), Eye, Smooth, TWPanel_CaptionDistance, TWPanel_CaptionWidth) / TWPanel_CaptionDistance;
	Reach = Apart > 60.0 || Clear < Reach ? Clear : FMath::Lerp(Reach, Clear, TWExpAlpha(4.0, Dt));
	const FVector At = Eye + Smooth * (TWPanel_CaptionDistance * Reach);
	SetWorldLocationAndRotation(At, TWPanel_Face(At, Eye), false, nullptr, ETeleportType::None);
	SetWorldScale3D(FVector(TWPanel_CaptionWidth * Reach / Px.X));
	SetTranslucentSortPriority(1050);           // 視野の縁を暗くする球 (1000) より手前に描く
	if (!bWas)
	{
		SetVisibility(true);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 技名

void UTWTrickPanel::Refresh(double Dt, const ATWPawn& Pawn, const ATWGameMode* Mode)
{
	if (!Canvas.IsValid())
	{
		return;
	}
	const FVector Eye = Pawn.HeadLocation();
	const FQuat View = Pawn.HeadRotation().Quaternion();
	Age += Dt;
	const int32 Kills = Mode != nullptr ? Mode->Director().Kills : 0;
	bool bFresh = false;
	if (Kills != SeenKills)
	{
		SeenKills = Kills;
		// 作戦のやり直しで数が戻ったときは、古い撃破なので出さない
		if (Mode != nullptr && Mode->LastScoreAge() < 0.25 && (Mode->LastScore().Trick != ETWTrick::None || Mode->LastScore().bRankUp))
		{
			const FTWScoreEvent& Score = Mode->LastScore();
			FTWTrickView Now;
			Now.Name = FText::FromString(TWTrickName(Score.Trick));
			Now.Rank = Score.Rank;
			Now.Gauge = FMath::RoundToInt32(20.0 * Mode->Director().RankAlpha());
			Now.bRankUp = Score.bRankUp;
			TWPages::Trick(Now, *Canvas);
			Redraw();
			Anchor = Mode->LastScoreAt() + FVector(0.0, 0.0, 70.0);
			Age = 0.0;
			bFresh = true;
		}
	}
	const bool bMenu = Pawn.MenuPanel() != nullptr && Pawn.MenuPanel()->IsShown();
	if (Age >= TWPanel_TrickTime || bMenu || Pawn.IsDead())
	{
		Age = 1.0e9;
		if (IsVisible())
		{
			SetVisibility(false);
		}
		return;
	}

	// 敵の向きに置くが、見ている点から上へ TWPanel_TrickLift 度は必ず空ける。視野の外で倒したら、その側の端へ
	const FVector To = Anchor - Eye;
	const FVector Local = View.UnrotateVector(To);
	const double Turn = FMath::Clamp(FMath::RadiansToDegrees(FMath::Atan2(Local.Y, Local.X)), -22.0, 22.0);
	const double Up = FMath::Clamp(FMath::RadiansToDegrees(FMath::Asin(FMath::Clamp(Local.Z / FMath::Max(Local.Size(), 1.0), -1.0, 1.0))), TWPanel_TrickLift, 16.0);
	const FVector Way = View.RotateVector(FRotator(Up, Turn, 0.0).Vector());
	const double Slope = 2.0 * FMath::Tan(FMath::DegreesToRadians(TWPanel_TrickHalf));
	const double Want = FMath::Clamp(To.Size(), 160.0, 1200.0);
	const double Clear = TWPanel_ClearTo(GetWorld(), GetOwner(), Eye, Way, Want, Slope * Want);
	Depth = bFresh || Clear < Depth ? Clear : FMath::Lerp(Depth, Clear, TWExpAlpha(4.0, Dt));
	const FVector At = Eye + Way * Depth;
	const double Pop = 1.0 + 0.3 * FMath::Square(1.0 - FMath::Clamp(Age / 0.12, 0.0, 1.0));
	SetWorldLocationAndRotation(At, TWPanel_Face(At, Eye), false, nullptr, ETeleportType::None);
	const double Size = Slope * Depth * Pop / Px.X;
	SetWorldScale3D(FVector(Size, Size, Size * FMath::Clamp((TWPanel_TrickTime - Age) / TWPanel_TrickClose, 0.02, 1.0)));
	SetTranslucentSortPriority(1040);           // 字幕 (1050) の下、視野の縁を暗くする球 (1000) の上
	if (!IsVisible())
	{
		SetVisibility(true);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// メニュー盤

void UTWMenuPanel::Show(EPage InPage, const FVector& Eye, const FRotator& InView)
{
	bShown = true;
	Tab = 0;
	Back = InPage;
	Go(InPage);
	Place(Eye, InView);
	SetTranslucentSortPriority(1100);
	SetVisibility(true);
	TWPanel_Sound(this, TEXT("S_UI_Confirm"), 0.5f);
}

void UTWMenuPanel::Hide()
{
	if (!bShown)
	{
		return;
	}
	SaveSettings();
	bShown = false;
	HoverId = INDEX_NONE;
	Armed = INDEX_NONE;
	SetVisibility(false);
}

void UTWMenuPanel::Go(EPage InPage)
{
	SaveSettings();
	Current = InPage;
	HoverId = INDEX_NONE;
	Armed = INDEX_NONE;
	Age = 0.0;
	Away = 0.0;
	bDirty = true;
}

void UTWMenuPanel::Place(const FVector& Eye, const FRotator& InView)
{
	const FRotator Level(0.0, static_cast<double>(InView.Yaw), 0.0);
	const FVector Ahead = Level.Vector();
	const FVector Side(-Ahead.Y, Ahead.X, 0.0);
	// 壁の中に出さない。遮る物があれば手前へ寄せ、同じ大きさに見えるよう縮める
	double Reach = 1.0;
	if (const UWorld* const World = GetWorld())
	{
		FCollisionObjectQueryParams Solid;
		Solid.AddObjectTypesToQuery(TWChannel::Static);
		Solid.AddObjectTypesToQuery(TWChannel::Moving);
		FCollisionQueryParams Params;
		Params.AddIgnoredActor(GetOwner());
		const FVector Center = Eye + Ahead * TWPanel_MenuDistance - FVector(0.0, 0.0, 10.0);
		const FVector2D Corners[] = { FVector2D(0.0, 0.0), FVector2D(-60.0, 36.0), FVector2D(60.0, 36.0), FVector2D(-60.0, -36.0), FVector2D(60.0, -36.0) };
		for (const FVector2D& Corner : Corners)
		{
			FHitResult Hit;
			if (World->LineTraceSingleByObjectType(Hit, Eye, Center + Side * Corner.X + FVector(0.0, 0.0, Corner.Y), Solid, Params) && !Hit.bStartPenetrating)
			{
				Reach = FMath::Min(Reach, static_cast<double>(Hit.Time) - 0.06);
			}
		}
	}
	Reach = FMath::Clamp(Reach, 0.35, 1.0);
	const FVector At = Eye + (Ahead * TWPanel_MenuDistance - FVector(0.0, 0.0, 10.0)) * Reach;
	SetWorldLocationAndRotation(At, TWPanel_Face(At, Eye), false, nullptr, ETeleportType::None);
	SetWorldScale3D(FVector(TWPanel_MenuWidth * Reach / Px.X));
}

void UTWMenuPanel::Point(const FVector& From, const FVector& Dir, bool bClick, double Dt, ATWPawn& Pawn, ATWGameMode* Mode, FVector& OutHit)
{
	if (!bShown)
	{
		return;
	}
	const FTransform& Board = GetComponentTransform();
	const FVector A = Board.InverseTransformPosition(From);
	const FVector D = Board.InverseTransformVector(Dir);
	int32 Over = INDEX_NONE;
	if (A.X > 0.0 && D.X < -1.0e-4)
	{
		const FVector Hit = From + Dir * (-A.X / D.X);
		FVector2D Pixel;
		GetLocalHitLocation(Hit, Pixel);
		if (Pixel.X >= 0.0 && Pixel.Y >= 0.0 && Pixel.X <= Px.X && Pixel.Y <= Px.Y)
		{
			OutHit = Hit;
			for (const FTWMenuButton& Button : Buttons)
			{
				// 隙間で選択が途切れないよう、少し広めに取る
				const FVector2D Local = Pixel - Button.Pos;
				if (Button.bEnabled && Local.X >= -6.0 && Local.Y >= -6.0 && Local.X <= Button.Size.X + 6.0 && Local.Y <= Button.Size.Y + 6.0)
				{
					Over = Button.Id;
				}
			}
		}
	}
	if (Over != HoverId)
	{
		HoverId = Over;
		bDirty = true;
		if (Over != INDEX_NONE)
		{
			TWPanel_Sound(this, TEXT("S_UI_Hover"), 0.35f);
			for (int32 Side = 0; Side < 2 && !Pawn.IsFlat(); ++Side)
			{
				UTWHand* const Hand = Pawn.Hand(Side);
				if (Hand != nullptr && FVector::DistSquared(Hand->Palm(), From) < 20.0 * 20.0)
				{
					Hand->Haptic(0.2f, 0.02f);
				}
			}
		}
	}
	// 出た直後の引き金は、直前まで撃っていた指の続きとみなす
	if (bClick && Over != INDEX_NONE && Age > 0.25)
	{
		Press(Over, Pawn, Mode);
	}
}

void UTWMenuPanel::Refresh(double Dt, ATWPawn& Pawn, ATWGameMode* Mode)
{
	if (!bShown || !Canvas.IsValid())
	{
		return;
	}
	Age += Dt;
	if (bUnsaved)
	{
		// 頁を開いたままアプリを終えられても、変えた設定を失わない
		SaveIn -= Dt;
		if (SaveIn <= 0.0)
		{
			SaveSettings();
		}
	}
	if (Armed != INDEX_NONE)
	{
		ArmedLeft -= Dt;
		if (ArmedLeft <= 0.0)
		{
			Armed = INDEX_NONE;
			bDirty = true;
		}
	}

	// 歩いて離れたとき: 開始前の題字は消え、返事の要る頁は付いてくる。止めている間の頁は決して消さない
	const bool bTitle = Back == EPage::Title;
	const FVector Eye = Pawn.HeadLocation();
	const FVector To = GetComponentLocation() - Eye;
	const bool bFar = To.SizeSquared() > 450.0 * 450.0;
	if (bFar && bTitle)
	{
		Hide();
		return;
	}
	const bool bLost = bFar || FVector::DotProduct(To.GetSafeNormal(), Pawn.HeadRotation().Vector()) < 0.2;
	Away = bLost ? Away + Dt : 0.0;
	if (Away > (bFar ? 0.3 : 2.5) && (!bTitle || Age < 12.0))
	{
		Away = 0.0;
		Place(Eye, Pawn.HeadRotation());
	}

	if (bDirty)
	{
		bDirty = false;
		Layout(Pawn, Mode);
		Redraw();
	}
}

void UTWMenuPanel::Layout(const ATWPawn& Pawn, const ATWGameMode* Mode)
{
	Shown.Hover = HoverId;
	Shown.Armed = Armed;
	Shown.Tab = Tab;
	Shown.bFlat = Pawn.IsFlat();
	const UTWSave* const Save = Pawn.Settings();
	if (Save != nullptr)
	{
		Shown.BestScore = Save->BestScore;
		Shown.BestRank = Save->BestRank;
		Shown.BestSeconds = static_cast<double>(Save->BestTime);
		Shown.bNovice = Save->Clears == 0 && (Save->Lessons & ETWLesson::Basic) != ETWLesson::Basic;
	}
	if (Mode != nullptr)
	{
		const FTWDirector& Dir = Mode->Director();
		Shown.bInHub = Dir.Phase == ETWPhase::Hub && !Dir.IsStarted();
		Shown.bBossDown = Dir.IsBossDown();
		Shown.Objective = Mode->ObjectiveText();
		Shown.Score = Dir.Score;
		Shown.Rank = Dir.FinalRank();
		Shown.Kills = Dir.Kills;
		Shown.Deaths = Dir.Deaths;
		Shown.Seconds = Dir.Time;
		Shown.bNewBest = Mode->IsNewBest();
	}
	switch (Current)
	{
	case EPage::Title:
		TWPages::Title(Shown, *Canvas, Buttons);
		break;
	case EPage::Settings:
		if (Save != nullptr)
		{
			FillRows(*Save, Pawn.IsFlat());
		}
		TWPages::Settings(Shown, *Canvas, Buttons);
		break;
	case EPage::Pause:
		TWPages::Pause(Shown, *Canvas, Buttons);
		break;
	case EPage::Failed:
		TWPages::Failed(Shown, *Canvas, Buttons);
		break;
	case EPage::Result:
		TWPages::Result(Shown, *Canvas, Buttons);
		break;
	case EPage::Help:
		if (Save != nullptr)
		{
			FillGear(*Save);
		}
		TWPages::Help(Shown, *Canvas, Buttons);
		break;
	case EPage::Loadout:
		if (Save != nullptr)
		{
			FillGear(*Save);
		}
		TWPages::Loadout(Shown, *Canvas, Buttons);
		break;
	}
}

void UTWMenuPanel::Press(int32 Id, ATWPawn& Pawn, ATWGameMode* Mode)
{
	const bool bLosesRun = Id == ETWMenuId::Quit || (Id == ETWMenuId::Hub && Current == EPage::Pause);
	if (bLosesRun && Armed != Id)
	{
		Armed = Id;
		ArmedLeft = 3.0;
		bDirty = true;
		TWPanel_Sound(this, TEXT("S_UI_Click"));
		return;
	}
	Armed = INDEX_NONE;
	bDirty = true;
	TWPanel_Sound(this, TEXT("S_UI_Click"));

	if (Id >= ETWMenuId::GearSet)
	{
		ChangeGear(INDEX_NONE, Id - ETWMenuId::GearSet, Pawn);
		return;
	}
	if (Id >= ETWMenuId::Gear)
	{
		ChangeGear((Id - ETWMenuId::Gear) / TWLoadout::Presets, (Id - ETWMenuId::Gear) % TWLoadout::Presets, Pawn);
		return;
	}
	if (Id >= ETWMenuId::More)
	{
		ChangeSetting(Id - ETWMenuId::More, 1, Pawn);
		return;
	}
	if (Id >= ETWMenuId::Less)
	{
		ChangeSetting(Id - ETWMenuId::Less, -1, Pawn);
		return;
	}
	if (Id >= ETWMenuId::Tab)
	{
		Tab = FMath::Clamp(Id - ETWMenuId::Tab, 0, 2);
		return;
	}
	switch (Id)
	{
	case ETWMenuId::Resume:
		Hide();
		if (Mode != nullptr)
		{
			Mode->SetPausedByMenu(false);
		}
		Pawn.SetPaused(false);
		break;
	case ETWMenuId::Start:
	case ETWMenuId::Again:
		// 頁を閉じるのは進行役
		if (Mode != nullptr)
		{
			Mode->StartMission();
		}
		break;
	case ETWMenuId::Practice:
		Hide();
		break;
	case ETWMenuId::Settings:
		Go(EPage::Settings);
		break;
	case ETWMenuId::Help:
		Go(EPage::Help);
		break;
	case ETWMenuId::Loadout:
		Go(EPage::Loadout);
		break;
	case ETWMenuId::Back:
		Go(Back);
		break;
	case ETWMenuId::Recenter:
		Pawn.Recenter();
		Place(Pawn.HeadLocation(), Pawn.HeadRotation());
		break;
	case ETWMenuId::Retry:
		if (Mode != nullptr)
		{
			Mode->Retry();
		}
		break;
	case ETWMenuId::Hub:
		if (Mode != nullptr)
		{
			Mode->ReturnToHub();
		}
		break;
	case ETWMenuId::Quit:
		SaveSettings();
		UKismetSystemLibrary::QuitGame(this, Cast<APlayerController>(Pawn.GetController()), EQuitPreference::Quit, false);
		break;
	default:
		break;
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 設定

void UTWMenuPanel::SaveSettings()
{
	const ATWPawn* const Pawn = Cast<ATWPawn>(GetOwner());
	if (bUnsaved && Pawn != nullptr && Pawn->Settings() != nullptr)
	{
		Pawn->Settings()->Store();
	}
	bUnsaved = false;
}

void UTWMenuPanel::FillRows(const UTWSave& Save, bool bFlat)
{
	Shown.Rows.Reset();
	const auto Add = [this](const FText& Label, const FText& Value, double Fill, bool bEnabled)
	{
		FTWMenuRow& Row = Shown.Rows.AddDefaulted_GetRef();
		Row.Label = Label;
		Row.Value = Value;
		Row.Fill = Fill;
		Row.bEnabled = bEnabled;
	};
	const auto Percent = [](float Value)
	{
		return FText::FromString(FString::Printf(TEXT("%d %%"), FMath::RoundToInt32(100.0f * Value)));
	};
	const auto Yes = [](bool bOn)
	{
		return bOn ? INVTEXT("する") : INVTEXT("しない");
	};
	if (Tab == 0)
	{
		const int32 Snap = FMath::RoundToInt32(Save.SnapAngle);
		Add(INVTEXT("視野の縁の暗さ"), Percent(Save.Vignette), static_cast<double>(Save.Vignette), true);
		Add(INVTEXT("回り方"), Snap <= 0 ? INVTEXT("滑らかに") : FText::FromString(FString::Printf(TEXT("%d° ずつ"), Snap)), -1.0, true);
		Add(INVTEXT("回る速さ"), FText::FromString(FString::Printf(TEXT("毎秒 %d°"), FMath::RoundToInt32(Save.SmoothTurnSpeed))), (static_cast<double>(Save.SmoothTurnSpeed) - 60.0) / 180.0, Snap <= 0);
		Add(INVTEXT("座って遊ぶ"), Yes(Save.bSeated), -1.0, true);
		Add(INVTEXT("座高の補正"), FText::FromString(FString::Printf(TEXT("+%d cm"), FMath::RoundToInt32(Save.SeatedOffset))), static_cast<double>(Save.SeatedOffset) / 90.0, Save.bSeated);
	}
	else if (Tab == 1)
	{
		const FText Levels[] = { INVTEXT("やさしい"), INVTEXT("ふつう"), INVTEXT("むずかしい") };
		Add(Shown.bInHub ? INVTEXT("難易度") : INVTEXT("難易度 (次回から)"), Levels[FMath::Clamp(Save.Difficulty, 0, 2)], -1.0, true);
		Add(INVTEXT("装填の補助"), Yes(Save.ReloadAssist != 0), -1.0, true);
		Add(INVTEXT("移動の向き"), Save.bHandOriented ? INVTEXT("手の向き") : INVTEXT("顔の向き"), -1.0, !bFlat);
		Add(INVTEXT("移動スティック"), Save.bLeftHanded ? INVTEXT("右手") : INVTEXT("左手"), -1.0, !bFlat);
		Add(INVTEXT("銃の角度"), FText::FromString(FString::Printf(TEXT("%+d°"), FMath::RoundToInt32(Save.GunPitch))), -1.0, !bFlat);
		Add(INVTEXT("集中の自動発動"), Yes(Save.bAutoFocus), -1.0, true);
	}
	else
	{
		Add(INVTEXT("全体の音量"), Percent(Save.Volume), static_cast<double>(Save.Volume), true);
		Add(INVTEXT("音楽の音量"), Percent(Save.MusicVolume), static_cast<double>(Save.MusicVolume), true);
		Add(INVTEXT("振動の強さ"), Percent(Save.Haptics), static_cast<double>(Save.Haptics), !bFlat);
		Add(INVTEXT("画質"), Save.bHighQuality ? INVTEXT("高い") : INVTEXT("軽い"), -1.0, true);
	}
}

void UTWMenuPanel::FillGear(const UTWSave& Save)
{
	TArray<FName> Now = Save.Loadout;
	TWLoadout::Fix(Now);
	Shown.Gear.Reset();
	for (int32 Place = 0; Place < TWLoadout::Num; ++Place)
	{
		for (int32 Pick = 0; Pick < TWLoadout::Presets; ++Pick)
		{
			const FName Id = TWLoadout::Choice(Place, Pick);
			const FTWWeaponDef* const Def = TWFindWeapon(Id);
			FTWMenuGear& One = Shown.Gear.AddDefaulted_GetRef();
			One.Name = FText::FromString(Def != nullptr ? FString(Def->Model.DisplayJa) : Id.ToString());
			One.Note = TWPanel_GearNote(Id);
			One.bChosen = Now[Place] == Id;
		}
	}
	Shown.GearSet = INDEX_NONE;
	for (int32 Set = 0; Set < TWLoadout::Presets; ++Set)
	{
		bool bSame = true;
		for (int32 Place = 0; Place < TWLoadout::Num; ++Place)
		{
			bSame = bSame && Now[Place] == TWLoadout::Preset(Set, Place);
		}
		Shown.GearSet = bSame ? Set : Shown.GearSet;
	}
	Shown.Places = FText::FromString(FString::Printf(TEXT("右腰=%s  左腰=%s  右肩=%s  左肩=%s  胸=ナイフ"), *Now[0].ToString(), *Now[1].ToString(), *Now[2].ToString(), *Now[3].ToString()));
	Shown.Digits = FText::FromString(FString::Printf(TEXT("%s、%s、%s、%s、ナイフ、手榴弾 %s"), *Now[0].ToString(), *Now[2].ToString(), *Now[3].ToString(), *Now[1].ToString(), *Now[4].ToString()));
}

/** Place が負なら Pick 番の組にまとめて替える */
void UTWMenuPanel::ChangeGear(int32 Place, int32 Pick, ATWPawn& Pawn)
{
	UTWSave* const Save = Pawn.Settings();
	if (Save == nullptr || Pick < 0 || Pick >= TWLoadout::Presets || Place >= TWLoadout::Num)
	{
		return;
	}
	const TArray<FName> Was = Save->Loadout;
	TWLoadout::Fix(Save->Loadout);
	for (int32 I = 0; I < TWLoadout::Num; ++I)
	{
		if (Place < 0 || Place == I)
		{
			TWLoadout::Put(Save->Loadout, I, Place < 0 ? TWLoadout::Preset(Pick, I) : TWLoadout::Choice(I, Pick));
		}
	}
	if (Save->Loadout == Was)
	{
		return;
	}
	bUnsaved = true;
	SaveIn = 1.0;
	if (UTWRig* const Rig = Pawn.Rig())
	{
		Rig->ApplyLoadout(*Save);
	}
	TWPanel_Sound(this, TEXT("S_Holster"), 0.6f);
}

void UTWMenuPanel::ChangeSetting(int32 Row, int32 Step, ATWPawn& Pawn)
{
	UTWSave* const Save = Pawn.Settings();
	if (Save == nullptr)
	{
		return;
	}
	const auto Slide = [Step](float& Value, float Unit, float Min, float Max)
	{
		// 端数の付いた値も、押せば刻みに揃う
		Value = FMath::Clamp(Unit * static_cast<float>(FMath::RoundToInt32(Value / Unit) + Step), Min, Max);
	};
	switch (10 * Tab + Row)
	{
	case 0:
		Slide(Save->Vignette, 0.05f, 0.0f, 1.0f);
		break;
	case 1:
	{
		const float Angles[] = { 0.0f, 30.0f, 45.0f, 60.0f, 90.0f };
		int32 At = 0;
		for (int32 I = 1; I < 5; ++I)
		{
			At = FMath::Abs(Angles[I] - Save->SnapAngle) < FMath::Abs(Angles[At] - Save->SnapAngle) ? I : At;
		}
		Save->SnapAngle = Angles[(At + Step + 5) % 5];
		break;
	}
	case 2:
		Slide(Save->SmoothTurnSpeed, 10.0f, 60.0f, 240.0f);
		break;
	case 3:
		Save->bSeated = !Save->bSeated;
		break;
	case 4:
		Slide(Save->SeatedOffset, 5.0f, 0.0f, 90.0f);
		break;
	case 10:
		Save->Difficulty = FMath::Clamp(Save->Difficulty + Step, 0, 2);
		break;
	case 11:
		Save->ReloadAssist = Save->ReloadAssist != 0 ? 0 : 1;
		break;
	case 12:
		Save->bHandOriented = !Save->bHandOriented;
		break;
	case 13:
		Save->bLeftHanded = !Save->bLeftHanded;
		break;
	case 14:
		Slide(Save->GunPitch, 1.0f, -30.0f, 30.0f);
		break;
	case 15:
		Save->bAutoFocus = !Save->bAutoFocus;
		break;
	case 20:
		Slide(Save->Volume, 0.1f, 0.0f, 1.0f);
		break;
	case 21:
		Slide(Save->MusicVolume, 0.1f, 0.0f, 1.0f);
		break;
	case 22:
		Slide(Save->Haptics, 0.1f, 0.0f, 1.0f);
		if (UTWHand* const Hand = Pawn.Hand(1))
		{
			Hand->Haptic(0.8f, 0.1f);
		}
		break;
	case 23:
		Save->bHighQuality = !Save->bHighQuality;
		break;
	default:
		return;
	}
	bUnsaved = true;
	SaveIn = 1.0;
	Pawn.ApplySettings();
}
