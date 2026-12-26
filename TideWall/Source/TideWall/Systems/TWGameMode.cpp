// 進行役: 波と敵の出現、攻撃許可、無線と目標、勝敗から保存まで
#include "Systems/TWGameMode.h"

#include "Components/AudioComponent.h"
#include "Enemies/TWBolts.h"
#include "Enemies/TWEnemyKinds.h"
#include "Engine/StaticMesh.h"
#include "Engine/World.h"
#include "Player/TWHand.h"
#include "Player/TWPawn.h"
#include "Player/TWRig.h"
#include "Systems/TWAssets.h"
#include "Systems/TWModelDef.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSave.h"
#include "Systems/TWSfx.h"
#include "TideWall.h"
#include "UI/TWPanel.h"
#include "Weapons/TWWeapon.h"
#include "World/TWGimmick.h"
#include "World/TWNavData.h"
#include "World/TWZone.h"

namespace
{
	constexpr int32 TWGameMode_HubConsole = 3;
	constexpr int32 TWGameMode_BossStage = 3;
	constexpr double TWGameMode_FailDelay = 1.8;        // 倒れてからメニューまで
	constexpr double TWGameMode_ResultDelay = 9.0;      // 水門番が沈み切るのを見届ける
	constexpr double TWGameMode_Bounds = -3000.0;       // これより下へ落ちた敵は戻って来ない

	FName TWGameMode_Gate(int32 Stage)
	{
		return FName(*FString::Printf(TEXT("Gate%d"), Stage));
	}

	UClass* TWGameMode_Class(ETWEnemy Kind)
	{
		switch (Kind)
		{
		case ETWEnemy::Drone: return ATWDrone::StaticClass();
		case ETWEnemy::Sentinel: return ATWSentinel::StaticClass();
		case ETWEnemy::Crawler: return ATWCrawler::StaticClass();
		case ETWEnemy::Lockmaster: return ATWLockmaster::StaticClass();
		}
		return nullptr;
	}

	/** その敵が立てる節点の種類 */
	uint32 TWGameMode_NavMask(ETWEnemy Kind)
	{
		const auto Bit = [](ETWNavKind One) { return 1u << static_cast<uint32>(One); };
		switch (Kind)
		{
		case ETWEnemy::Drone: return Bit(ETWNavKind::Air) | Bit(ETWNavKind::Roof);
		case ETWEnemy::Sentinel: return Bit(ETWNavKind::Street) | Bit(ETWNavKind::Roof) | Bit(ETWNavKind::Perch);
		case ETWEnemy::Crawler: return Bit(ETWNavKind::Street) | Bit(ETWNavKind::Roof) | Bit(ETWNavKind::Gallery);
		case ETWEnemy::Lockmaster: return Bit(ETWNavKind::Street);
		}
		return 0;
	}
}

ATWGameMode::ATWGameMode()
{
	PrimaryActorTick.bCanEverTick = true;
	PrimaryActorTick.bStartWithTickEnabled = true;
	DefaultPawnClass = ATWPawn::StaticClass();
}

void ATWGameMode::BeginPlay()
{
	Super::BeginPlay();
	SpawnSeed = static_cast<uint32>(FMath::Rand()) + 1u;
	Rng = FTWRandom(SpawnSeed);
	Dir.Init(SpawnSeed, 1);

	// 敵や薬莢の形は途中で初めて出てくる。その瞬間に読むと引っ掛かるので、始めに読んで握っておく
	const auto Hold = [this](const TCHAR* Name)
	{
		if (UStaticMesh* const Shape = TWAssets::MeshOrNull(Name))
		{
			Preloaded.AddUnique(Shape);
		}
	};
	for (const ETWEnemy Kind : { ETWEnemy::Drone, ETWEnemy::Sentinel, ETWEnemy::Crawler, ETWEnemy::Lockmaster })
	{
		if (const FTWEnemyDef* const Def = TWFindEnemy(Kind))
		{
			for (const FTWPartDef& Part : Def->Model.Parts)
			{
				Hold(Part.Mesh);
			}
		}
	}
	for (const TCHAR* const Id : { TEXT("P9"), TEXT("C57"), TEXT("S12"), TEXT("R44"), TEXT("H5"), TEXT("L8") })
	{
		if (const FTWWeaponDef* const Def = TWFindWeapon(FName(Id)))
		{
			Hold(Def->MagMesh);
			Hold(Def->RoundMesh);
			Hold(Def->CaseMesh);
		}
	}
	Hold(TEXT("SM_Tank_Broken"));
}

// ---------------------------------------------------------------------------------------------------------------------
// 参照

ATWPawn* ATWGameMode::Player() const
{
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	return Registry != nullptr ? Registry->Player.Get() : nullptr;
}

ATWNavData* ATWGameMode::NavData() const
{
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	return Registry != nullptr ? Registry->Nav.Get() : nullptr;
}

UTWSfx* ATWGameMode::Sfx() const
{
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	return Registry != nullptr ? Registry->Sfx() : nullptr;
}

ATWGimmick* ATWGameMode::Console(int32 Stage) const
{
	if (const UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		for (const TWeakObjectPtr<ATWGimmick>& One : Registry->Gimmicks())
		{
			ATWConsole* const Desk = Cast<ATWConsole>(One.Get());
			if (Desk != nullptr && Desk->Stage == Stage)
			{
				return Desk;
			}
		}
	}
	return nullptr;
}

void ATWGameMode::SignalAll(FName What, double Value, FName OnlyName)
{
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	if (Registry == nullptr)
	{
		return;
	}
	// 合図の先で仕掛けが増減しても困らないよう、写しを回す
	const TArray<TWeakObjectPtr<ATWGimmick>> All = Registry->Gimmicks();
	for (const TWeakObjectPtr<ATWGimmick>& One : All)
	{
		ATWGimmick* const Gimmick = One.Get();
		if (Gimmick != nullptr && (OnlyName.IsNone() || Gimmick->GimmickName == OnlyName))
		{
			Gimmick->Signal(What, Value);
		}
	}
}

bool ATWGameMode::InStageZone(const ATWPawn& Pawn) const
{
	const int32 Stage = FMath::Clamp(Dir.Stage, 0, 2);
	const ETWZoneKind Wanted = Stage == 0 ? ETWZoneKind::Tower0 : (Stage == 1 ? ETWZoneKind::Tower1 : ETWZoneKind::Tower2);
	const FVector At = Pawn.Mover().Feet + FVector(0.0, 0.0, 60.0);
	bool bAny = false;
	if (const UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		for (const TWeakObjectPtr<ATWZone>& One : Registry->Zones())
		{
			const ATWZone* const Zone = One.Get();
			if (Zone != nullptr && Zone->ZoneKind == Wanted)
			{
				bAny = true;
				if (Zone->Contains(At))
				{
					return true;
				}
			}
		}
	}
	// 区域が置かれていない地図でも進めるように、制御盤からの距離で代える
	const ATWNavData* const Nav = NavData();
	return !bAny && Nav != nullptr && Nav->Objectives.IsValidIndex(Stage) && FVector::Dist2D(Nav->Objectives[Stage], At) < 4500.0;
}

// ---------------------------------------------------------------------------------------------------------------------
// 毎フレーム

void ATWGameMode::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	const double Dt = FMath::Clamp(static_cast<double>(DeltaSeconds), 0.0, 0.1);
	LastAge += Dt;
	ATWPawn* const Pawn = Player();
	if (Pawn == nullptr || Pawn->MenuPanel() == nullptr)
	{
		return;
	}
	if (!bMet)
	{
		Meet(*Pawn);
	}
	if (TitleClock > 0.0)
	{
		TitleClock -= Dt;
		if (TitleClock <= 0.0 && Dir.Phase == ETWPhase::Hub && !Dir.IsStarted() && !Pawn->MenuPanel()->IsShown())
		{
			Pawn->MenuPanel()->Show(UTWMenuPanel::EPage::Title, Pawn->HeadLocation(), Pawn->HeadRotation());
		}
	}

	bInTower = InStageZone(*Pawn);
	if (bInTower && Dir.IsStarted())
	{
		Dir.EnterTower(Dir.Stage);              // 向かっている途中でなければ何も起きない
	}
	Dir.Tick(Dt, bInTower && !Pawn->IsDead(), Spawns);
	for (const FTWSpawnRequest& Request : Spawns)
	{
		if (!Spawn(Request))
		{
			Dir.Alive = FMath::Max(Dir.Alive - 1, 0);   // 出せなかった敵を待ち続けない
		}
	}
	WatchPhase();
	WatchBoss(Dt);
	WatchEnemies(Dt);
	TokenT -= Dt;
	if (TokenT <= 0.0)
	{
		TokenT = 0.2;
		HandOutTokens();
	}
	TickMessages(Dt);
	TickCoach(Dt, *Pawn);
	TickAlarm(Dt);
	TickWater(Dt);
	if (UTWSfx* const Sound = Sfx())
	{
		// B で聞こえ始め、S で全開。上がるときは速く、冷めるときはゆっくり
		const double Want = Dir.Phase == ETWPhase::Tower ? FMath::Clamp((Dir.StyleMeter - 1.4) / 2.6, 0.0, 1.0) : 0.0;
		StyleMix += (Want - StyleMix) * TWExpAlpha(Want > StyleMix ? 2.5 : 0.8, Dt);
		StyleMix = FMath::Abs(Want - StyleMix) < 0.005 ? Want : StyleMix;
		Sound->Style(StyleMix);
	}

	if (Dir.Phase == ETWPhase::Failed && FailClock > 0.0)
	{
		FailClock -= Dt;
		if (FailClock <= 0.0)
		{
			Pawn->MenuPanel()->Show(UTWMenuPanel::EPage::Failed, Pawn->HeadLocation(), Pawn->HeadRotation());
		}
	}
	if (Dir.Phase == ETWPhase::Victory && Pawn->IsDead())
	{
		RespawnPlayer();                        // 勝った後に倒れても、作戦は失敗に戻らない
	}
	if (Dir.Phase == ETWPhase::Victory && ResultClock > 0.0)
	{
		ResultClock -= Dt;
		if (ResultClock <= 0.0)
		{
			Pawn->MenuPanel()->Show(UTWMenuPanel::EPage::Result, Pawn->HeadLocation(), Pawn->HeadRotation());
		}
	}
}

void ATWGameMode::Meet(ATWPawn& Pawn)
{
	bMet = true;
	StartFeet = Pawn.Mover().Feet;
	StartYaw = static_cast<float>(Pawn.HeadRotation().Yaw);
	if (UTWSfx* const Sound = Sfx())
	{
		Sound->Music(TEXT("M_Hub_Loop"), 0.45f);
		Ambience = Sound->Loop(TEXT("S_Amb_City_Loop"), Pawn.GetRootComponent(), 0.35f, 20000.0f);
		WaterBed = Sound->Loop(TEXT("S_Amb_Water_Loop"), Pawn.GetRootComponent(), 0.0f, 20000.0f);
	}
	// 効果と敵弾の受け持ちは、最初の一発で引っ掛からないよう先に作っておく
	if (UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		Registry->Vfx();
	}
	ATWBolts::Get(this);
	if (ATWGimmick* const Desk = Console(TWGameMode_HubConsole))
	{
		Desk->Signal(TEXT("Power"), 1.0);
	}
	if (NavData() == nullptr)
	{
		UE_LOG(LogTideWall, Warning, TEXT("ATWNavData がありません。敵の出現位置と目標は代わりの値になります"));
	}
}

void ATWGameMode::TickMessages(double Dt)
{
	if (Queue.Num() == 0)
	{
		return;
	}
	Queue[0].Left -= Queue.Num() > 1 ? 1.25 * Dt : Dt;  // 次が控えていれば少し早める
	if (Queue[0].Left <= 0.0)
	{
		Queue.RemoveAt(0, 1, EAllowShrinking::No);
	}
}

void ATWGameMode::TickCoach(double Dt, const ATWPawn& Pawn)
{
	UTWSave* const Save = Pawn.Settings();
	if (Save == nullptr || Save->Clears > 0 || Pawn.IsDead() || Pawn.MenuPanel()->IsShown())
	{
		return;
	}
	ATWWeapon* Gun = nullptr;
	for (int32 Side = 1; Side >= 0 && Gun == nullptr; --Side)
	{
		const UTWHand* const Hand = Pawn.Hand(Side);
		Gun = Hand != nullptr ? Cast<ATWWeapon>(Hand->HeldItem()) : nullptr;
	}

	// 字幕を読んだかではなく、実際にできたかで数える
	const ETWMove Mode = Pawn.Mover().Mode;
	int32 Did = Pawn.Mover().IsHooked() ? ETWLesson::Hook : 0;
	Did |= Mode == ETWMove::WallRun || Mode == ETWMove::WallClimb ? ETWLesson::Wall : 0;
	Did |= Pawn.Feats();
	ETWAction Action = ETWAction::Striker;
	int32 Rounds = 0;
	bool bReady = false;
	if (Gun != nullptr)
	{
		const FTWGun& Mech = Gun->Gun();
		Action = Mech.Config().Action;
		Rounds = Mech.TotalRounds();
		bReady = Action == ETWAction::Revolver ? !Mech.IsCylinderOpen() : Mech.Chamber() == ETWRound::Live;
		Did |= ETWLesson::Draw;
		if (CoachGun.Get() != Gun)
		{
			bCoachFed = false;
		}
		else if (Rounds > CoachRounds)
		{
			bCoachFed = true;
			CoachClock = FMath::Min(CoachClock, 1.5);
		}
		else if (Rounds == CoachRounds - 1 && !Mech.IsCylinderOpen())
		{
			Did |= ETWLesson::Shoot;
			CoachClock = Rounds == 0 ? 0.0 : CoachClock;
		}
		Did |= bCoachFed && bReady ? ETWLesson::Reload : 0;
	}
	CoachGun = Gun;
	CoachRounds = Rounds;

	UTWSfx* const Sound = Sfx();
	const FLinearColor Tint = TWInk::Teal();        // 無線と見分けられる色。この色の字幕は手ほどきだけ
	const bool bFlat = Pawn.IsFlat();
	const int32 Fresh = Did & ~Save->Lessons;
	if (Fresh != 0)
	{
		Save->Lessons |= Fresh;
		Save->Store();
		CoachClock = 1.0;
		CoachTold = 0;
		if (Queue.Num() > 0 && Queue[0].Color == Tint)
		{
			Queue[0].Left = FMath::Min(Queue[0].Left, 0.3);     // 済んだ説明は引っ込める
		}
		if (Sound != nullptr)
		{
			Sound->Play2D(TEXT("S_UI_Confirm"), 0.4f);
		}
		if ((Fresh & ETWLesson::Hook) != 0)
		{
			Say(bFlat ? INVTEXT("押している間は巻き取る。S を押すと止まって振り子になる。") : INVTEXT("深く引くと巻き取り、緩めると振り子。腕を強く手前へ引けば加速する。"), Tint, 5.0);
		}
		else if ((Fresh & ETWLesson::Kick) != 0)
		{
			Say(INVTEXT("軽い敵はフックで手元へ引き寄せられる。照準の印が橙になったら撃て。"), Tint, 5.0);
		}
	}

	CoachClock -= Dt;
	if (CoachClock > 0.0 || Queue.Num() > 0)
	{
		return;
	}
	const bool bHub = Dir.Phase == ETWPhase::Hub && !Dir.IsStarted();
	const bool bCalm = Dir.Phase == ETWPhase::Hub || Dir.Phase == ETWPhase::Travel;
	const int32 Todo = ETWLesson::All & ~Save->Lessons;
	FText Line;
	if (bCalm && (Todo & ETWLesson::Draw) != 0)
	{
		// 装備の頁で替えられるので、今そこにある物の名前を言う
		const UTWRig* const Rig = Pawn.Rig();
		const FText Name = FText::FromString((Rig != nullptr ? Rig->IssuedIn(ETWSlot::HipRight) : FName(TEXT("P9"))).ToString());
		Line = FText::Format(bFlat ? INVTEXT("数字の 1 で拳銃 {0} を抜け。2 から 6 で持ち替える。") : INVTEXT("右の腰へ手を伸ばし、グリップを握って拳銃 {0} を抜け。"), Name);
	}
	else if (bHub && (Todo & ETWLesson::Shoot) != 0)
	{
		Line = bFlat ? INVTEXT("的を狙い、左クリックで撃て。") : INVTEXT("的を狙い、引き金で撃て。残弾は左の手首に出る。");
	}
	else if (Gun != nullptr && (Todo & ETWLesson::Reload) != 0 && (bHub || Rounds == 0 || (bCoachFed && !bReady)))
	{
		if (bFlat)
		{
			Line = INVTEXT("R で弾を込めろ。");
		}
		else if (bCoachFed && !bReady)
		{
			Line = Action == ETWAction::Pump ? INVTEXT("先台を手前へ引き、前へ戻せ。")
				: (Action == ETWAction::Revolver ? INVTEXT("手首を振って弾倉を閉じろ。A か X でもよい。") : INVTEXT("遊底を引いて放せ。後ろで止まっていれば A か X でもよい。"));
		}
		else
		{
			Line = Action == ETWAction::Pump ? INVTEXT("左前の腰から弾を取り、銃の下から込めろ。")
				: (Action == ETWAction::Revolver ? INVTEXT("A か X で弾倉を開け、銃口を上げて薬莢を捨てろ。弾は左前の腰だ。") : INVTEXT("A か X で弾倉を落とし、左前の腰の弾倉を差し込め。"));
		}
	}
	else if (bCalm && (Todo & ETWLesson::Hook) != 0)
	{
		Line = bFlat ? INVTEXT("壁か屋根を見て、Q か E を押し続けろ。フックが飛ぶ。") : INVTEXT("空の手を壁か屋根へ向け、引き金でフックを撃て。");
	}
	else if (bCalm && (Todo & ETWLesson::Dash) != 0)
	{
		Line = bFlat ? INVTEXT("跳んだら、進みたい向きのキーを押してもう一度 Space。空中ダッシュだ。") : INVTEXT("跳んだら移動スティックを倒し、もう一度ジャンプ。空中ダッシュだ。");
	}
	else if ((bHub || Dir.Phase == ETWPhase::Tower) && (Todo & ETWLesson::Focus) != 0 && Pawn.Focus().CanStart())
	{
		Line = bFlat ? INVTEXT("V で集中。敵と敵の弾だけが遅くなる。") : (Save->bLeftHanded ? INVTEXT("左スティックを押し込め。敵と敵の弾だけが遅くなる。") : INVTEXT("右スティックを押し込め。敵と敵の弾だけが遅くなる。"));
	}
	else if (Dir.Phase == ETWPhase::Tower && Dir.Alive > 0 && (Todo & ETWLesson::Kick) != 0)
	{
		Line = INVTEXT("敵へ勢いよく飛び込め。ぶつかる瞬間に蹴りが出る。");
	}
	else if (bCalm && !bHub && (Todo & ETWLesson::Wall) != 0)
	{
		Line = INVTEXT("壁へ斜めに走り、当たる手前で跳べ。そのまま壁を走れる。");
	}
	else if (bHub && !bCoachSent)
	{
		bCoachSent = true;
		Line = bFlat ? INVTEXT("準備ができたら開始レバーだ。F で握ったまま下を向け。") : INVTEXT("準備ができたら開始レバーを握り、手前へ引け。手首の矢印が指す先だ。");
	}
	if (Line.IsEmpty())
	{
		return;
	}
	CoachClock = 14.0 + 10.0 * FMath::Min(CoachTold, 5);
	++CoachTold;
	Say(Line, Tint, 6.0);
	if (Sound != nullptr)
	{
		Sound->Play2D(TEXT("S_UI_Click"), 0.3f, 1.2f);
	}
}

void ATWGameMode::TickAlarm(double Dt)
{
	if (IsValid(Alarm))
	{
		// 着いた直後だけはっきり鳴らし、戦いの間は遠くに退かせる
		AlarmTime += Dt;
		Alarm->SetVolumeMultiplier(static_cast<float>(FMath::Lerp(0.5, 0.1, FMath::Clamp((AlarmTime - 5.0) / 4.0, 0.0, 1.0))));
	}
	GullClock -= Dt;
	const ATWPawn* const Pawn = Player();
	if (GullClock <= 0.0 && Pawn != nullptr)
	{
		GullClock = Rng.Range(18.0, 42.0);
		UTWSfx* const Sound = Sfx();
		if (Sound != nullptr && Dir.Phase != ETWPhase::Boss)
		{
			const double A = Rng.Range(0.0, 2.0 * UE_DOUBLE_PI);
			Sound->Play(TEXT("S_Gulls"), Pawn->HeadLocation() + FVector(2600.0 * FMath::Cos(A), 2600.0 * FMath::Sin(A), 1800.0), 0.5f, 1.0f, 9000.0f);
		}
	}
}

void ATWGameMode::TickWater(double Dt)
{
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	const ATWPawn* const Pawn = Player();
	if (!IsValid(WaterBed) || Registry == nullptr || Pawn == nullptr)
	{
		return;
	}
	double Near = 1.0e8;
	for (const TWeakObjectPtr<ATWZone>& One : Registry->Zones())
	{
		const ATWZone* const Zone = One.Get();
		if (Zone != nullptr && Zone->ZoneKind == ETWZoneKind::Water)
		{
			Near = FMath::Min(Near, Zone->Distance(Pawn->HeadLocation()));
		}
	}
	const double Want = 0.5 * FMath::Square(FMath::Clamp(1.0 - Near / 3000.0, 0.0, 1.0));
	WaterLevel += (Want - WaterLevel) * TWExpAlpha(2.0, Dt);
	WaterBed->SetVolumeMultiplier(static_cast<float>(WaterLevel));
}

void ATWGameMode::SetAlarm(bool bOn)
{
	if (IsValid(Alarm))
	{
		Alarm->bAutoDestroy = true;             // 消え終わったら部品ごと片付ける。塔をやり直すたびに溜まっていく
		Alarm->FadeOut(0.6f, 0.0f);
	}
	Alarm = nullptr;
	const ATWGimmick* const Desk = bOn ? Console(Dir.Stage) : nullptr;
	UTWSfx* const Sound = Sfx();
	if (Desk != nullptr && Sound != nullptr)
	{
		AlarmTime = 0.0;
		Alarm = Sound->Loop(TEXT("S_Alarm_Loop"), Desk->GetRootComponent(), 0.5f, 7000.0f);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 段階の移り変わり

void ATWGameMode::WatchPhase()
{
	UTWSfx* const Sound = Sfx();
	if (Dir.Phase != ShownPhase)
	{
		const ETWPhase From = ShownPhase;
		ShownPhase = Dir.Phase;
		ShownWave = Dir.Wave;
		EnterPhase(From);
	}
	else if (Dir.Phase == ETWPhase::Tower && Dir.Wave != ShownWave)
	{
		ShownWave = Dir.Wave;
		if (Sound != nullptr)
		{
			Sound->Play2D(TEXT("S_Wave"), 0.8f);
		}
		Radio(Dir.Wave >= 2 ? INVTEXT("最後の波だ。ここを凌げ。") : INVTEXT("次の波が来る。予備弾を確かめろ。"), 3.0);
	}

	// 制御盤: 片付いたら電源を入れ、レバーを引けるようにする
	const bool bLever = Dir.CanThrowLever();
	if (bLever != bLeverShown)
	{
		bLeverShown = bLever;
		if (ATWGimmick* const Desk = Console(Dir.Stage))
		{
			Desk->Signal(TEXT("Power"), bLever ? 1.0 : 0.0);
		}
		if (bLever)
		{
			if (Sound != nullptr)
			{
				Sound->Play2D(TEXT("S_UI_Confirm"), 0.8f);
			}
			Radio(INVTEXT("静かになった。制御盤のレバーを引き切れ。"));
		}
	}
	if (Dir.Phase == ETWPhase::Tower && FMath::Abs(Dir.Console01 - ShownRepair) > 0.01)
	{
		ShownRepair = Dir.Console01;
		if (ATWGimmick* const Desk = Console(Dir.Stage))
		{
			Desk->Signal(TEXT("Progress"), ShownRepair);
		}
	}

	const int32 Rank = Dir.Rank();
	if (Rank > ShownRank && Sound != nullptr)
	{
		if (Rank >= 4)
		{
			Sound->Play2D(Rank >= 5 ? TEXT("S_Rank_SS") : TEXT("S_Rank_S"), 0.8f);
		}
		else
		{
			Sound->Play2D(TEXT("S_Rank_Up"), 0.5f, 1.0f + 0.06f * static_cast<float>(Rank));
		}
	}
	ShownRank = Rank;
}

void ATWGameMode::EnterPhase(ETWPhase From)
{
	UTWSfx* const Sound = Sfx();
	const bool bAgain = From == ETWPhase::Failed;
	ShownRepair = -1.0;
	SetAlarm(Dir.Phase == ETWPhase::Tower);
	switch (Dir.Phase)
	{
	case ETWPhase::Hub:
		if (Sound != nullptr)
		{
			Sound->Music(TEXT("M_Hub_Loop"), 0.45f);
		}
		if (bAgain)
		{
			Radio(Dir.IsStarted() ? INVTEXT("無事だな。第一制御塔へ向かえ。") : INVTEXT("無事だな。無理はするな。"));
		}
		break;

	case ETWPhase::Tower:
	{
		const FText Arrive[] = {
			INVTEXT("着いたな。番機を片付け、制御盤を取り戻せ。"),
			INVTEXT("時計塔だ。頭上の見張り番に気をつけろ。"),
			INVTEXT("大堰の回廊だ。ここを取り返せば水門は閉まる。") };
		if (Sound != nullptr)
		{
			Sound->Music(TEXT("M_Combat_Loop"), 0.55f);
			Sound->Play2D(TEXT("S_Wave"), 0.8f);
		}
		Radio(bAgain ? INVTEXT("もう一度だ。動き続ければ当たらない。") : Arrive[FMath::Clamp(Dir.Stage, 0, 2)]);
		break;
	}

	case ETWPhase::Travel:
		if (Sound != nullptr)
		{
			Sound->Music(TEXT("M_Hub_Loop"), 0.4f);
		}
		// レバーを引いたのと同じフレームで倒れると、この段階は再挑戦で初めて見える。門はどちらの道でも閉める
		SignalAll(TEXT("Close"), 1.0, TWGameMode_Gate(Dir.Stage - 1));
		if (bAgain)
		{
			Radio(INVTEXT("慌てるな。息を整えて次の塔へ。"));
			break;
		}
		if (Sound != nullptr)
		{
			Sound->Play2D(TEXT("S_Heal"), 0.6f);
		}
		if (Dir.Stage == 1)
		{
			Radio(INVTEXT("第一制御塔、復旧。水が引き始めた。"), 3.2);
			Radio(INVTEXT("次は時計塔だ。屋根を渡って制御室へ上がれ。"));
		}
		else
		{
			Radio(INVTEXT("第二制御塔、復旧。残るは大堰だけだ。"), 3.2);
			Radio(INVTEXT("水道橋を越えて、大堰の回廊へ。フックを使え。"));
		}
		break;

	case ETWPhase::Boss:
		SignalAll(TEXT("Open"), 1.0, TWGameMode_Gate(0));
		SignalAll(TEXT("Open"), 1.0, TWGameMode_Gate(1));
		SignalAll(TEXT("Open"), 1.0, TWGameMode_Gate(2));
		BossTries = 0;
		BossClock = 0.0;
		bBossBeaten = false;
		SpawnBoss();
		if (Sound != nullptr)
		{
			Sound->Music(TEXT("M_Boss_Loop"), 0.6f);
			Sound->Play2D(TEXT("S_Boss_Horn"), 0.9f);
		}
		if (!bAgain)
		{
			Radio(INVTEXT("三塔とも復旧……待て、水門が勝手に開く。"), 3.4);
		}
		Radio(INVTEXT("運河に水門番だ。体に取りつき、三つの弁を壊せ。"), 4.6);
		break;

	case ETWPhase::Victory:
	{
		ClearEnemies();
		SignalAll(TEXT("Close"), 1.0, TWGameMode_Gate(0));
		SignalAll(TEXT("Close"), 1.0, TWGameMode_Gate(1));
		SignalAll(TEXT("Close"), 1.0, TWGameMode_Gate(2));
		ResultClock = bAgain ? 2.0 : TWGameMode_ResultDelay;
		if (Sound != nullptr)
		{
			Sound->Music(TEXT("M_Victory"), 0.7f);
		}
		Queue.Reset();
		Radio(INVTEXT("水門番、沈黙。全水門の閉鎖を確認。"));
		Radio(INVTEXT("街は守られた。……見事だった。"));

		const ATWPawn* const Pawn = Player();
		if (UTWSave* const Save = Pawn != nullptr ? Pawn->Settings() : nullptr)
		{
			bNewBest = Dir.Score > Save->BestScore;
			Save->BestScore = FMath::Max(Save->BestScore, Dir.Score);
			Save->BestRank = FMath::Max(Save->BestRank, Dir.FinalRank());
			const float Seconds = static_cast<float>(Dir.Time);
			Save->BestTime = Save->BestTime > 0.0f ? FMath::Min(Save->BestTime, Seconds) : Seconds;
			++Save->Clears;
			Save->Store();
		}
		break;
	}

	case ETWPhase::Failed:
		FailClock = TWGameMode_FailDelay;
		Queue.Reset();
		if (Sound != nullptr)
		{
			Sound->Music(TEXT(""));
			Sound->Play2D(TEXT("S_Low"), 0.9f);
		}
		break;
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 敵

bool ATWGameMode::FindSpawn(int32 Stage, ETWEnemy Kind, FVector& Out)
{
	const ATWPawn* const Pawn = Player();
	const ATWNavData* const Nav = NavData();
	const FVector Feet = Pawn != nullptr ? Pawn->Mover().Feet : FVector::ZeroVector;
	const FVector Look = Pawn != nullptr ? Pawn->HeadRotation().Vector() : FVector::ForwardVector;
	if (Nav == nullptr)
	{
		return false;
	}
	if (Nav->PickSpawn(Stage, static_cast<int32>(Kind), Feet, Look, ++SpawnSeed, Out))
	{
		return true;
	}
	if (!Nav->Objectives.IsValidIndex(Stage))
	{
		return false;
	}
	// 出現表が空なら、目標の近くの節点で代える
	const FVector Around = Nav->Objectives[Stage];
	TArray<int32> Near;
	Nav->Graph().Within(Around, 5000.0, TWGameMode_NavMask(Kind), Near);
	const int32 Shift = Near.Num() > 0 ? Rng.Index(Near.Num()) : 0;
	for (int32 I = 0; I < Near.Num(); ++I)
	{
		const FVector At = Nav->Graph().Nodes[Near[(I + Shift) % Near.Num()]].Pos;
		if (FVector::DistSquared(At, Feet) > 1200.0 * 1200.0)
		{
			Out = At + FVector(0.0, 0.0, Kind == ETWEnemy::Drone ? 500.0 : 0.0);
			return true;
		}
	}
	Out = Around;
	return Kind == ETWEnemy::Lockmaster;
}

bool ATWGameMode::Spawn(const FTWSpawnRequest& Request)
{
	UWorld* const World = GetWorld();
	UClass* const Class = TWGameMode_Class(Request.Kind);
	const ATWPawn* const Pawn = Player();
	FVector At = FVector::ZeroVector;
	if (World == nullptr || Class == nullptr || Pawn == nullptr || !FindSpawn(Request.Stage, Request.Kind, At))
	{
		return false;
	}
	FActorSpawnParameters Params;
	Params.SpawnCollisionHandlingOverride = ESpawnActorCollisionHandlingMethod::AlwaysSpawn;
	const FVector Feet = Pawn->Mover().Feet;
	const FRotator Facing(0.0, static_cast<double>((Feet - At).Rotation().Yaw), 0.0);
	ATWEnemy* const Enemy = World->SpawnActor<ATWEnemy>(Class, At, Facing, Params);
	if (Enemy == nullptr)
	{
		return false;
	}
	Enemy->Wake();
	Enemy->Hear(Feet);
	if (ATWLockmaster* const Big = Cast<ATWLockmaster>(Enemy))
	{
		Boss = Big;
	}
	return true;
}

void ATWGameMode::SpawnBoss()
{
	if (!Boss.IsValid())
	{
		FTWSpawnRequest Request;
		Request.Kind = ETWEnemy::Lockmaster;
		Request.Stage = TWGameMode_BossStage;
		++BossTries;
		Spawn(Request);
	}
}

void ATWGameMode::ClearEnemies()
{
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	if (Registry == nullptr)
	{
		return;
	}
	// 沈んでいく最中の水門番だけは、最後まで見せる
	const bool bKeepWreck = Dir.Phase == ETWPhase::Victory;
	const TArray<TWeakObjectPtr<ATWEnemy>> All = Registry->Enemies();
	for (const TWeakObjectPtr<ATWEnemy>& One : All)
	{
		ATWEnemy* const Enemy = One.Get();
		if (Enemy != nullptr && !(bKeepWreck && !Enemy->IsAlive()))
		{
			Enemy->Destroy();
		}
	}
	if (!bKeepWreck)
	{
		Boss.Reset();
	}
	// 飛んでいる弾が、再出撃した直後のプレイヤーに当たらないようにする
	if (ATWBolts* const Bolts = ATWBolts::Get(this))
	{
		Bolts->Clear();
	}
}

void ATWGameMode::WatchBoss(double Dt)
{
	if (Dir.Phase != ETWPhase::Boss)
	{
		return;
	}
	const ATWLockmaster* const Big = Boss.Get();
	if (Big != nullptr && Big->IsAlive())
	{
		BossClock = 0.0;
		return;
	}
	bBossBeaten = bBossBeaten || Big != nullptr;
	BossClock += Dt;
	if (bBossBeaten ? BossClock > 10.0 : (BossClock > 2.0 && BossTries >= 3))
	{
		Dir.BossDefeated();                     // 撃破の知らせが届かない、または出せない。先へ進める
	}
	else if (!bBossBeaten && BossClock > 2.0)
	{
		BossClock = 0.0;
		SpawnBoss();
	}
}

void ATWGameMode::WatchEnemies(double Dt)
{
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	const ATWPawn* const Pawn = Player();
	if (Dir.Phase != ETWPhase::Tower || Registry == nullptr || Pawn == nullptr)
	{
		MissingClock = 0.0;
		return;
	}
	HuntClock -= Dt;
	const bool bHunt = HuntClock <= 0.0 && bInTower && !Pawn->IsDead();
	if (HuntClock <= 0.0)
	{
		HuntClock = 5.0;
	}
	const FVector Feet = Pawn->Mover().Feet;
	int32 Living = 0;
	ATWEnemy* Lost = nullptr;
	for (const TWeakObjectPtr<ATWEnemy>& One : Registry->Enemies())
	{
		ATWEnemy* const Enemy = One.Get();
		if (Enemy == nullptr || !Enemy->IsAlive() || Enemy->Kind() == ETWEnemy::Lockmaster)
		{
			continue;
		}
		++Living;
		if (Enemy->Center().Z < TWGameMode_Bounds)
		{
			Lost = Enemy;
		}
		else if (bHunt)
		{
			Enemy->Hear(Feet);                  // 残りを探し回らせない。向こうから来させる
		}
	}
	if (Lost != nullptr)
	{
		Lost->Destroy();
		--Living;
	}
	// 撃破の知らせなしに消えた敵がいても、波が止まらないようにする
	MissingClock = Dir.Alive > Living ? MissingClock + Dt : 0.0;
	if (MissingClock > 2.0)
	{
		MissingClock = 0.0;
		Dir.Alive = Living;
	}
}

void ATWGameMode::HandOutTokens()
{
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	const ATWPawn* const Pawn = Player();
	if (Registry == nullptr || Pawn == nullptr)
	{
		return;
	}
	int32 Free = Pawn->IsDead() ? 0 : Dir.AttackTokens();
	const TArray<TWeakObjectPtr<ATWEnemy>>& All = Registry->Enemies();
	for (const TWeakObjectPtr<ATWEnemy>& One : All)
	{
		ATWEnemy* const Enemy = One.Get();
		if (Enemy == nullptr || !Enemy->bHasToken)
		{
			continue;
		}
		Enemy->bHasToken = Enemy->IsAlive() && Enemy->WantsToken() && Free > 0;
		Free -= Enemy->bHasToken ? 1 : 0;
	}
	const FVector Eye = Pawn->HeadLocation();
	const FVector Look = Pawn->HeadRotation().Vector();
	while (Free > 0)
	{
		ATWEnemy* Best = nullptr;
		double BestScore = TNumericLimits<double>::Max();
		for (const TWeakObjectPtr<ATWEnemy>& One : All)
		{
			ATWEnemy* const Enemy = One.Get();
			if (Enemy == nullptr || Enemy->bHasToken || !Enemy->IsAlive() || !Enemy->WantsToken())
			{
				continue;
			}
			// 見えない所からの一撃を減らすため、視界の中にいる敵を先にする
			const FVector To = Enemy->Center() - Eye;
			const double Facing = FVector::DotProduct(To.GetSafeNormal(), Look);
			const double Score = To.Size() * (Facing > 0.35 ? 1.0 : 1.8) * Rng.Range(0.8, 1.25);
			if (Score < BestScore)
			{
				BestScore = Score;
				Best = Enemy;
			}
		}
		if (Best == nullptr)
		{
			return;
		}
		Best->bHasToken = true;
		--Free;
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 知らせ

void ATWGameMode::NotifyKill(ATWEnemy* Enemy, const FTWDamage& Damage, const FVector& At)
{
	if (Enemy == nullptr)
	{
		return;
	}
	const ETWEnemy Kind = Enemy->Kind();
	Enemy->bHasToken = false;
	FTWKill Kill;
	Kill.Kind = Kind;
	Kill.Style = Damage.Style;
	Kill.Weapon = Damage.Weapon;
	Kill.SinceDraw = Damage.SinceDraw;
	Kill.bVortex = Damage.bVortex;
	const FTWScoreEvent Before = Last;
	Last = Dir.AddKill(Kill);
	if (LastAge <= 0.0)
	{
		// 同じ瞬間にまとめて倒した。先に付いた技名と昇段を、後の 1 体で消さない
		Last.Trick = Last.Trick != ETWTrick::None ? Last.Trick : Before.Trick;
		Last.bRankUp = Last.bRankUp || Before.bRankUp;
	}
	LastAge = 0.0;
	LastAt = At;
	ATWPawn* const Pawn = Player();
	if (Pawn != nullptr)
	{
		Pawn->Reward(Last);
	}
	if (Kind == ETWEnemy::Lockmaster)
	{
		bBossBeaten = true;
		if (Pawn != nullptr)
		{
			Pawn->Focus().Cancel();             // 沈んでいく姿は元の速さで見せる
		}
		Dir.BossDefeated();
	}
	else if (UTWSfx* const Sound = Sfx())
	{
		// 連続撃破ほど少しずつ高く、段位が高いほど強く鳴らす
		const float Pitch = 1.0f + 0.05f * static_cast<float>(FMath::Min(Dir.Chain - 1, 6));
		Sound->Play2D(TEXT("S_UI_Confirm"), 0.3f + 0.05f * static_cast<float>(Last.Rank), Pitch);
		if (Last.Trick != ETWTrick::None)
		{
			// 曲(ニ短調)の音に乗る高さだけで上げる: 0, 3, 5, 7, 10, 12 半音
			constexpr float Steps[6] = { 1.0f, 1.1892f, 1.3348f, 1.4983f, 1.7818f, 2.0f };
			Sound->Play2D(TEXT("S_Trick"), 0.45f + 0.07f * static_cast<float>(Last.Rank), Steps[FMath::Clamp(Last.Rank, 0, 5)]);
		}
	}
}

void ATWGameMode::NotifyMotion(double Speed, bool bLanded)
{
	Dir.PlayerSpeed = Speed;
	if (bLanded)
	{
		Dir.NotifyLanded();
	}
}

void ATWGameMode::NotifyFocus()
{
	Dir.NotifyFocus();
}

void ATWGameMode::NotifyHurt()
{
	Dir.OnDamaged();
}

void ATWGameMode::NotifyPlayerDead()
{
	Dir.PlayerDied();
}

void ATWGameMode::NotifyLever(int32 Stage)
{
	if (Stage == TWGameMode_HubConsole)
	{
		if (Dir.Phase == ETWPhase::Hub && !Dir.IsStarted())
		{
			StartMission();
		}
		return;
	}
	const bool bReady = Stage == Dir.Stage && Dir.CanThrowLever();
	Dir.ThrowLever(Stage);
	UTWSfx* const Sound = Sfx();
	if (!bReady && Sound != nullptr)
	{
		Sound->Play2D(TEXT("S_UI_Fail"), 0.7f);
	}
}

void ATWGameMode::NotifyValve(int32 Left)
{
	if (Dir.Phase != ETWPhase::Boss)
	{
		return;
	}
	if (Left == 2)
	{
		Radio(INVTEXT("一つ破壊。残る弁は二つ。"), 3.2);
	}
	else if (Left == 1)
	{
		Radio(INVTEXT("あと一つだ。膝をついた隙に登れ。"), 3.2);
	}
	if (ATWPawn* const Pawn = Player())
	{
		Pawn->Shake(0.7f);
	}
}

void ATWGameMode::AddFlow(double Amount)
{
	Dir.AddFlow(Amount);
}

void ATWGameMode::Say(const FText& Text, const FLinearColor& Color, double Seconds)
{
	if (Text.IsEmpty())
	{
		return;
	}
	if (Queue.Num() >= 4)
	{
		Queue.RemoveAt(1, 1, EAllowShrinking::No);      // 今出ている行は残し、古い順に捨てる
	}
	FTWMessage& Message = Queue.AddDefaulted_GetRef();
	Message.Text = Text;
	Message.Color = Color;
	Message.Life = FMath::Clamp(Seconds, 0.5, 12.0);
	Message.Left = Message.Life;
}

void ATWGameMode::Radio(const FText& Text, double Seconds)
{
	Say(Text, TWInk::Paper(), Seconds);
	if (UTWSfx* const Sound = Sfx())
	{
		Sound->Play2D(TEXT("S_UI_Click"), 0.3f, 0.7f);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// メニューから

void ATWGameMode::CloseMenu()
{
	bMenuPause = false;
	if (ATWPawn* const Pawn = Player())
	{
		if (Pawn->MenuPanel() != nullptr)
		{
			Pawn->MenuPanel()->Hide();
		}
		Pawn->SetPaused(false);
	}
}

void ATWGameMode::RespawnPlayer()
{
	ATWPawn* const Pawn = Player();
	if (Pawn == nullptr)
	{
		return;
	}
	// 0=工房 1..3=各塔 4=ボス。移動中に倒れたら、直前に取り返した塔から
	int32 Index = 0;
	switch (Dir.Phase)
	{
	case ETWPhase::Tower:
		Index = Dir.Stage + 1;
		break;
	case ETWPhase::Travel:
		Index = Dir.Stage;
		break;
	case ETWPhase::Boss:
	case ETWPhase::Victory:
		Index = 4;
		break;
	default:
		break;
	}
	const ATWNavData* const Nav = NavData();
	const bool bKnown = Nav != nullptr && Nav->RespawnPositions.IsValidIndex(Index);
	const float Yaw = bKnown && Nav->RespawnYaws.IsValidIndex(Index) ? Nav->RespawnYaws[Index] : StartYaw;
	if (Pawn->Rig() != nullptr)
	{
		Pawn->Rig()->GiveLoadout();             // 予備弾を満たし、置いてきた武器も腰へ戻す
	}
	Pawn->Respawn(bKnown ? Nav->RespawnPositions[Index] : StartFeet, Yaw);
}

void ATWGameMode::GoHub()
{
	SetAlarm(false);
	Queue.Reset();
	ClearEnemies();
	Boss.Reset();
	const ATWPawn* const Pawn = Player();
	const UTWSave* const Save = Pawn != nullptr ? Pawn->Settings() : nullptr;
	Dir.Init(++SpawnSeed, Save != nullptr ? Save->Difficulty : 1);
	StyleMix = 0.0;
	ShownPhase = ETWPhase::Hub;
	ShownWave = INDEX_NONE;
	ShownRank = 0;
	ShownRepair = -1.0;
	bLeverShown = false;
	bNewBest = false;
	bInTower = false;
	FailClock = 0.0;
	ResultClock = 0.0;
	LastAge = 100.0;
	SignalAll(TEXT("Reset"), 0.0);
	if (ATWGimmick* const Desk = Console(TWGameMode_HubConsole))
	{
		Desk->Signal(TEXT("Power"), 1.0);
	}
	RespawnPlayer();
	if (UTWSfx* const Sound = Sfx())
	{
		Sound->Music(TEXT("M_Hub_Loop"), 0.45f);
	}
}

void ATWGameMode::Begin()
{
	// 難易度はここで決まる。訓練中の変更も拾う
	ATWPawn* const Pawn = Player();
	const UTWSave* const Save = Pawn != nullptr ? Pawn->Settings() : nullptr;
	Dir.Init(++SpawnSeed, Save != nullptr ? Save->Difficulty : 1);
	Dir.StartMission();
	if (Pawn != nullptr)
	{
		Pawn->Focus().Init(Dir.Level() <= 0);
	}
	TitleClock = 0.0;
	bNewBest = false;
	if (Pawn != nullptr && Pawn->Rig() != nullptr)
	{
		Pawn->Rig()->GiveLoadout();             // 訓練で使った弾を戻す
	}
	for (int32 Stage = 0; Stage < 3; ++Stage)
	{
		SignalAll(TEXT("Open"), 1.0, TWGameMode_Gate(Stage));
	}
	if (ATWGimmick* const Desk = Console(TWGameMode_HubConsole))
	{
		Desk->Signal(TEXT("Power"), 0.0);
	}
	if (UTWSfx* const Sound = Sfx())
	{
		Sound->Play2D(TEXT("S_Wave"), 0.8f);
	}
	Queue.Reset();
	Radio(INVTEXT("こちら管制。三つの制御塔が番機に奪われた。"));
	Radio(INVTEXT("第一制御塔へ向かえ。方角は左の手首に出る。"));
	Radio(INVTEXT("的の横の滑車に跳びついてつかめ。塔まで一息だ。"));
}

void ATWGameMode::StartMission()
{
	CloseMenu();
	if (Dir.Phase == ETWPhase::Hub && Dir.IsStarted())
	{
		return;                                 // もう出撃している
	}
	if (Dir.Phase != ETWPhase::Hub)
	{
		GoHub();
	}
	Begin();
}

void ATWGameMode::Retry()
{
	CloseMenu();
	if (Dir.Phase != ETWPhase::Failed)
	{
		return;
	}
	ClearEnemies();
	Dir.Retry();
	FailClock = 0.0;
	bLeverShown = false;
	RespawnPlayer();
}

void ATWGameMode::ReturnToHub()
{
	if (Dir.Phase == ETWPhase::Failed && Dir.IsBossDown())
	{
		Retry();                                // 相討ち。ここで工房へ戻すと、勝ちと記録が消える
		return;
	}
	CloseMenu();
	GoHub();
	// 暗転が明けるころに題字を出す
	TitleClock = 0.8;
}

void ATWGameMode::SetPausedByMenu(bool bInPaused)
{
	if (bMenuPause != bInPaused)
	{
		bMenuPause = bInPaused;
		if (UTWSfx* const Sound = Sfx())
		{
			Sound->Play2D(TEXT("S_UI_Click"), 0.5f, bInPaused ? 0.8f : 1.0f);
		}
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 表示用

FText ATWGameMode::ObjectiveText() const
{
	const int32 Stage = FMath::Clamp(Dir.Stage, 0, 2);
	const FText Go[] = { INVTEXT("第一制御塔へ向かえ"), INVTEXT("時計塔の制御室へ"), INVTEXT("大堰の回廊へ") };
	switch (Dir.Phase)
	{
	case ETWPhase::Hub:
		return Dir.IsStarted() ? Go[0] : INVTEXT("開始レバーを引け");
	case ETWPhase::Travel:
		return Go[Stage];
	case ETWPhase::Tower:
		if (Dir.CanThrowLever())
		{
			return INVTEXT("制御盤のレバーを引き切れ");
		}
		return bInTower ? INVTEXT("番機を片付けろ") : INVTEXT("制御塔へ戻れ");
	case ETWPhase::Boss:
		return INVTEXT("水門番の弁を壊せ");
	case ETWPhase::Victory:
		return INVTEXT("街は守られた");
	case ETWPhase::Failed:
		return FText::GetEmpty();
	}
	return FText::GetEmpty();
}

bool ATWGameMode::ObjectivePoint(FVector& Out) const
{
	const ATWNavData* const Nav = NavData();
	const ATWGimmick* Desk = nullptr;
	int32 Index = FMath::Clamp(Dir.Stage, 0, 2);
	switch (Dir.Phase)
	{
	case ETWPhase::Hub:
		if (!Dir.IsStarted())
		{
			Desk = Console(TWGameMode_HubConsole);
			Out = Desk != nullptr ? Desk->GetActorLocation() + FVector(0.0, 0.0, 100.0) : FVector::ZeroVector;
			return Desk != nullptr;
		}
		break;
	case ETWPhase::Tower:
		if (bInTower && !Dir.CanThrowLever())
		{
			// 戦っている間は一番近い敵を指す
			const UTWRegistry* const Registry = UTWRegistry::Get(this);
			const ATWPawn* const Pawn = Player();
			double Best = TNumericLimits<double>::Max();
			if (Registry != nullptr && Pawn != nullptr)
			{
				for (const TWeakObjectPtr<ATWEnemy>& One : Registry->Enemies())
				{
					const ATWEnemy* const Enemy = One.Get();
					if (Enemy != nullptr && Enemy->IsAlive())
					{
						const FVector At = Enemy->Center();
						const double Away = FVector::DistSquared(At, Pawn->HeadLocation());
						if (Away < Best)
						{
							Best = Away;
							Out = At;
						}
					}
				}
			}
			if (Best < TNumericLimits<double>::Max())
			{
				return true;
			}
		}
		break;
	case ETWPhase::Boss:
		if (Boss.IsValid())
		{
			Out = Boss->Center();
			return true;
		}
		Index = TWGameMode_BossStage;
		break;
	case ETWPhase::Victory:
	case ETWPhase::Failed:
		return false;
	default:
		break;
	}
	if (Nav != nullptr && Nav->Objectives.IsValidIndex(Index))
	{
		Out = Nav->Objectives[Index];
		return true;
	}
	Desk = Console(Index);
	if (Desk != nullptr && Dir.Phase != ETWPhase::Boss)
	{
		Out = Desk->GetActorLocation() + FVector(0.0, 0.0, 100.0);
		return true;
	}
	return false;
}

int32 ATWGameMode::BossValves() const
{
	return Dir.Phase == ETWPhase::Boss && Boss.IsValid() ? Boss->ValvesLeft() : -1;
}
