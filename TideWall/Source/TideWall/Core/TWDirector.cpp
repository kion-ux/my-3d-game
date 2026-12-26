// ミッション進行: 塔 3 つ×波 3 つ、敵の出現間隔、スタイル得点、最終評価
#include "Core/TWDirector.h"
#include "Core/TWFocus.h"

namespace TWDirectorPrivate
{
	constexpr int32 NumStages = 3;
	constexpr int32 NumWaves = 3;
	constexpr int32 NumRanks = 6;
	constexpr double SpawnGap = 0.3;
	constexpr double MaxMeter = 6.0;
	constexpr double ChainTime = 6.0;
	constexpr double IdleLimit = 3.0;
	constexpr double RankFactor[NumRanks] = { 1.0, 1.2, 1.5, 1.9, 2.4, 3.0 };
	constexpr double RankFade[NumRanks] = { 1.0, 1.0, 1.0, 1.0, 1.5, 2.0 };      // 高い段位ほど早く冷める
	constexpr double FastSpeed = 700.0;
	constexpr double SwitchTime = 1.5;       // 持ち替えてから撃破までの秒
	constexpr double DrawTime = 0.6;         // 居合
	constexpr double VortexTime = 2.5;
	constexpr double Repeat[4] = { 1.0, 0.6, 0.35, 0.2 };

	struct FRow
	{
		int32 Drones;
		int32 Sentinels;
		int32 Crawlers;
		int32 MaxAlive;
		double Delay;
	};
	constexpr FRow Table[NumStages][NumWaves] = {
		{ { 4, 0, 0, 3, 1.0 }, { 4, 2, 0, 4, 1.4 }, { 5, 2, 3, 4, 1.6 } },
		{ { 5, 2, 2, 4, 1.0 }, { 3, 2, 6, 5, 1.4 }, { 6, 3, 4, 5, 1.6 } },
		{ { 6, 3, 4, 5, 1.0 }, { 5, 4, 7, 6, 1.6 }, { 8, 4, 6, 6, 1.8 } }
	};

	static int32 BaseScore(ETWEnemy Kind)
	{
		switch (Kind)
		{
		case ETWEnemy::Drone: return 100;
		case ETWEnemy::Sentinel: return 150;
		case ETWEnemy::Crawler: return 120;
		case ETWEnemy::Lockmaster: return 5000;
		}
		return 0;
	}

	static int32 ScaleCount(int32 Count, int32 InDifficulty)
	{
		const double Scale = InDifficulty == 0 ? 0.7 : (InDifficulty == 2 ? 1.35 : 1.0);
		return Count > 0 ? FMath::Max(FMath::RoundToInt32(Count * Scale), 1) : 0;
	}

	static FTWWave MakeWave(int32 InStage, int32 InWave, int32 InDifficulty)
	{
		const FRow& Row = Table[InStage][InWave];
		FTWWave W;
		W.Drones = ScaleCount(Row.Drones, InDifficulty);
		W.Sentinels = ScaleCount(Row.Sentinels, InDifficulty);
		W.Crawlers = ScaleCount(Row.Crawlers, InDifficulty);
		W.MaxAlive = FMath::Clamp(Row.MaxAlive + InDifficulty - 1, 2, 6);
		W.Delay = Row.Delay;
		return W;
	}

	static int32 CountStyles(uint32 Style)
	{
		int32 N = 0;
		for (uint32 Bits = Style & ETWStyle::All; Bits != 0u; Bits &= Bits - 1u)
		{
			++N;
		}
		return N;
	}
}

const TCHAR* TWTrickName(ETWTrick Trick)
{
	static const TCHAR* const Names[] = {
		TEXT(""), TEXT("燕返し"), TEXT("鉤蹴り"), TEXT("渦潮"), TEXT("貫き"), TEXT("静中動"), TEXT("空中三連"), TEXT("居合"), TEXT("壁走り斬り"),
		TEXT("紫電"), TEXT("天翔撃ち"), TEXT("飛燕刃"), TEXT("滑走撃ち"), TEXT("索道撃ち"), TEXT("振り子撃ち"), TEXT("疾風斬り")
	};
	static_assert(UE_ARRAY_COUNT(Names) == static_cast<int32>(ETWTrick::Count));
	return Trick < ETWTrick::Count ? Names[static_cast<int32>(Trick)] : TEXT("");
}

const TCHAR* TWRankLetter(int32 Rank)
{
	static const TCHAR* const Letters[TWDirectorPrivate::NumRanks] = { TEXT("D"), TEXT("C"), TEXT("B"), TEXT("A"), TEXT("S"), TEXT("SS") };
	return Letters[FMath::Clamp(Rank, 0, TWDirectorPrivate::NumRanks - 1)];
}

const TCHAR* TWRankName(int32 Rank)
{
	static const TCHAR* const Names[TWDirectorPrivate::NumRanks] = { TEXT("凪"), TEXT("漣"), TEXT("波"), TEXT("荒波"), TEXT("怒涛"), TEXT("天翔") };
	return Names[FMath::Clamp(Rank, 0, TWDirectorPrivate::NumRanks - 1)];
}

void FTWDirector::Init(uint32 Seed, int32 InDifficulty)
{
	using namespace TWDirectorPrivate;
	Rng = FTWRandom(Seed);
	Difficulty = FMath::Clamp(InDifficulty, 0, 2);
	Phase = ETWPhase::Hub;
	FailedFrom = ETWPhase::Hub;
	Stage = 0;
	Wave = 0;
	Alive = 0;
	Score = 0;
	Time = 0.0;
	ResetFlow();
	Kills = 0;
	Deaths = 0;
	Console01 = 0.0;
	SpawnT = 0.0;
	WaveDelay = 0.0;
	IdleTime = 0.0;
	WaveTotal = 0;
	bStarted = false;
	bBossDown = false;
	Queue.Reset();
	for (int32 I = 0; I < NumStages; ++I)
	{
		bTowerSecured[I] = false;
		Waves[I].Reset();
		for (int32 J = 0; J < NumWaves; ++J)
		{
			Waves[I].Add(MakeWave(I, J, Difficulty));
		}
	}
}

void FTWDirector::StartMission()
{
	if (Phase != ETWPhase::Hub || bStarted)
	{
		return;
	}
	if (Waves[0].Num() == 0)
	{
		Init(1, Difficulty);                   // Init を忘れても進行不能にしない
	}
	// 練習中の撃破や転落は記録に残さない
	Score = 0;
	Kills = 0;
	Deaths = 0;
	Time = 0.0;
	ResetFlow();
	Alive = 0;
	bStarted = true;
}

void FTWDirector::ResetFlow()
{
	StyleMeter = 0.0;
	Chain = 0;
	ChainLeft = 0.0;
	NumSigns = 0;
	LastWeapon = 0;
	SinceKill = 1e9;
	SinceVortex = 1e9;
	VortexKills = 0;
	AirKills = 0;
	FocusKills = 0;
}

void FTWDirector::EnterTower(int32 InStage)
{
	if (!bStarted || InStage != Stage || (Phase != ETWPhase::Hub && Phase != ETWPhase::Travel))
	{
		return;
	}
	Phase = ETWPhase::Tower;
	Wave = 0;
	LoadWave();
}

void FTWDirector::LoadWave()
{
	const FTWWave& W = Waves[Stage][Wave];
	Queue.Reset();
	for (int32 I = 0; I < W.Drones; ++I)
	{
		Queue.Add(ETWEnemy::Drone);
	}
	for (int32 I = 0; I < W.Sentinels; ++I)
	{
		Queue.Add(ETWEnemy::Sentinel);
	}
	for (int32 I = 0; I < W.Crawlers; ++I)
	{
		Queue.Add(ETWEnemy::Crawler);
	}
	for (int32 I = Queue.Num() - 1; I > 0; --I)
	{
		const int32 J = Rng.Index(I + 1);
		const ETWEnemy Kept = Queue[I];
		Queue[I] = Queue[J];
		Queue[J] = Kept;
	}
	WaveTotal = Queue.Num();
	WaveDelay = W.Delay;
	Alive = 0;
	UpdateConsole();
}

void FTWDirector::UpdateConsole()
{
	if (Phase == ETWPhase::Tower)
	{
		const double Left = FMath::Clamp(static_cast<double>(Queue.Num() + Alive) / FMath::Max(WaveTotal, 1), 0.0, 1.0);
		Console01 = (Wave + 1.0 - Left) / TWDirectorPrivate::NumWaves;
	}
	else if (Phase != ETWPhase::Failed)
	{
		Console01 = Phase == ETWPhase::Boss || Phase == ETWPhase::Victory ? 1.0 : 0.0;
	}
}

bool FTWDirector::IsWaveCleared() const
{
	return Phase == ETWPhase::Tower && Queue.Num() == 0 && Alive <= 0;
}

bool FTWDirector::CanThrowLever() const
{
	return IsWaveCleared() && Wave == TWDirectorPrivate::NumWaves - 1;
}

void FTWDirector::ThrowLever(int32 InStage)
{
	if (InStage != Stage || !CanThrowLever())
	{
		return;
	}
	bTowerSecured[Stage] = true;
	Wave = 0;
	Alive = 0;
	if (Stage < TWDirectorPrivate::NumStages - 1)
	{
		++Stage;
		Phase = ETWPhase::Travel;
	}
	else
	{
		Phase = ETWPhase::Boss;
	}
	UpdateConsole();
}

void FTWDirector::BossDefeated()
{
	if (Phase == ETWPhase::Boss)
	{
		Phase = ETWPhase::Victory;
	}
	else if (Phase == ETWPhase::Failed && FailedFrom == ETWPhase::Boss)
	{
		bBossDown = true;                      // 沈む間に倒されても、勝ちは勝ち
	}
}

void FTWDirector::PlayerDied()
{
	if (Phase == ETWPhase::Failed || Phase == ETWPhase::Victory)
	{
		return;
	}
	++Deaths;
	FailedFrom = Phase;
	Phase = ETWPhase::Failed;
}

void FTWDirector::Retry()
{
	if (Phase != ETWPhase::Failed)
	{
		return;
	}
	Phase = bBossDown ? ETWPhase::Victory : FailedFrom;
	ResetFlow();
	Alive = 0;
	if (Phase == ETWPhase::Tower)
	{
		LoadWave();
	}
	UpdateConsole();
}

void FTWDirector::Tick(double InDt, bool bPlayerInTowerZone, TArray<FTWSpawnRequest>& OutSpawns)
{
	using namespace TWDirectorPrivate;
	OutSpawns.Reset();
	if (!FMath::IsFinite(InDt) || InDt <= 0.0)
	{
		return;
	}
	const double Dt = FMath::Min(InDt, 10.0);
	SpawnT = FMath::Max(SpawnT - Dt, 0.0);
	if (Phase == ETWPhase::Failed || Phase == ETWPhase::Victory)
	{
		return;
	}
	if (bStarted)
	{
		Time += Dt;
	}

	const double Before = IdleTime;
	IdleTime += Dt;
	SinceKill += Dt;
	SinceVortex += Dt;
	const double Fade = 0.12 * RankFade[Rank()] * (PlayerSpeed > FastSpeed ? 0.6 : 1.0);
	StyleMeter = FMath::Max(StyleMeter - Fade * FMath::Max(IdleTime - FMath::Max(Before, IdleLimit), 0.0), 0.0);
	ChainLeft = FMath::Max(ChainLeft - Dt, 0.0);
	if (ChainLeft <= 0.0)
	{
		Chain = 0;
	}

	if (Phase != ETWPhase::Tower)
	{
		return;
	}
	if (IsWaveCleared() && Wave < NumWaves - 1)
	{
		++Wave;
		LoadWave();
	}
	// 塔を離れている間は波を進めない
	if (bPlayerInTowerZone)
	{
		if (WaveDelay > 0.0)
		{
			WaveDelay -= Dt;
		}
		else if (SpawnT <= 0.0 && Queue.Num() > 0 && Alive < Waves[Stage][Wave].MaxAlive)
		{
			FTWSpawnRequest Request;
			Request.Kind = Queue.Pop(EAllowShrinking::No);
			Request.Stage = Stage;
			OutSpawns.Add(Request);
			Alive = FMath::Max(Alive, 0) + 1;
			SpawnT = SpawnGap;
		}
	}
	UpdateConsole();
}

void FTWDirector::GainStyle(double Amount)
{
	StyleMeter = FMath::Clamp(StyleMeter + Amount, 0.0, TWDirectorPrivate::MaxMeter);
	IdleTime = 0.0;
}

double FTWDirector::TakeVariety(uint32 Weapon, uint32 Style)
{
	const uint64 Sign = (static_cast<uint64>(Weapon) << 32) | (Style & ETWStyle::All);
	int32 Same = 0;
	for (int32 I = 0; I < NumSigns; ++I)
	{
		Same += Signs[I] == Sign ? 1 : 0;
	}
	for (int32 I = MaxSigns - 1; I > 0; --I)
	{
		Signs[I] = Signs[I - 1];
	}
	Signs[0] = Sign;
	NumSigns = FMath::Min(NumSigns + 1, MaxSigns);
	return TWDirectorPrivate::Repeat[FMath::Min(Same, 3)];
}

ETWTrick FTWDirector::FindTrick(const FTWKill& Kill)
{
	using namespace TWDirectorPrivate;
	const auto Has = [&Kill](uint32 Bits)
	{
		return (Kill.Style & Bits) != 0u;
	};
	const bool bAloft = Has(ETWStyle::Air | ETWStyle::WallRun | ETWStyle::Zip | ETWStyle::Dash);
	const bool bThrown = Has(ETWStyle::Thrown);
	const bool bSlash = Has(ETWStyle::Blade) && !bThrown;
	const bool bShot = !Has(ETWStyle::Blade | ETWStyle::Thrown | ETWStyle::Blast);
	AirKills = bAloft ? AirKills + 1 : 0;
	FocusKills = Has(ETWStyle::Focus) ? FocusKills + 1 : 0;
	if (Kill.bVortex)
	{
		VortexKills = SinceVortex <= VortexTime ? VortexKills + 1 : 1;
		SinceVortex = 0.0;
	}

	if (Has(ETWStyle::Deflect)) { return ETWTrick::SwallowReturn; }
	if (Has(ETWStyle::Kick)) { return ETWTrick::HookKick; }
	if (Kill.bVortex && VortexKills >= 2) { return ETWTrick::Whirlpool; }
	if (Has(ETWStyle::Pierce)) { return ETWTrick::Skewer; }
	if (FocusKills > 0 && FocusKills % 3 == 0) { return ETWTrick::StillWater; }
	if (AirKills > 0 && AirKills % 3 == 0) { return ETWTrick::AirTriple; }
	if (bSlash && Kill.SinceDraw <= DrawTime) { return ETWTrick::QuickDraw; }
	if (bSlash && Has(ETWStyle::WallRun)) { return ETWTrick::WallSlash; }
	if (bSlash && Has(ETWStyle::Dash)) { return ETWTrick::Lightning; }
	if (Has(ETWStyle::Dash) && Has(ETWStyle::Weak)) { return ETWTrick::SkyShot; }
	if (bThrown && bAloft) { return ETWTrick::FlyingEdge; }
	if (bShot && Has(ETWStyle::Slide)) { return ETWTrick::SlideShot; }
	if (bShot && Has(ETWStyle::Zip)) { return ETWTrick::ZipShot; }
	if (bShot && Has(ETWStyle::Hooked) && Has(ETWStyle::Weak)) { return ETWTrick::PendulumShot; }
	if (bSlash && Has(ETWStyle::Fast)) { return ETWTrick::GaleSlash; }
	return ETWTrick::None;
}

FTWScoreEvent FTWDirector::AddKill(ETWEnemy Kind, uint32 Style)
{
	FTWKill Kill;
	Kill.Kind = Kind;
	Kill.Style = Style;
	return AddKill(Kill);
}

FTWScoreEvent FTWDirector::AddKill(const FTWKill& Kill)
{
	using namespace TWDirectorPrivate;
	const int32 Styles = CountStyles(Kill.Style);
	const int32 RankWas = Rank();
	FTWScoreEvent E;
	E.Style = Kill.Style;
	E.Trick = FindTrick(Kill);
	E.Variety = TakeVariety(Kill.Weapon, Kill.Style);
	const bool bOther = LastWeapon != 0 && Kill.Weapon != LastWeapon && SinceKill <= SwitchTime;
	E.bSwitch = Kill.Weapon != 0 && (Kill.SinceDraw <= SwitchTime || bOther);
	E.Focus = FTWFocus::KillGain(Styles);
	E.Heal = RankWas >= 3 ? 8 : 0;
	LastWeapon = Kill.Weapon;
	SinceKill = 0.0;
	// 段位はこの撃破の前のものを使う
	const double Extra = E.Trick != ETWTrick::None ? 1.0 : 0.0;
	E.Multiplier = (1.0 + 0.25 * Styles + 0.5 * Extra) * RankFactor[RankWas];
	E.Points = FMath::RoundToInt32(BaseScore(Kill.Kind) * E.Multiplier);
	Score = Score > MAX_int32 - E.Points ? MAX_int32 : Score + E.Points;
	++Kills;
	++Chain;
	ChainLeft = ChainTime;
	GainStyle((0.15 + 0.3 * Styles + 0.3 * Extra + 0.05 * FMath::Min(Chain - 1, 5)) * E.Variety * (E.bSwitch ? 1.25 : 1.0));
	E.Rank = Rank();
	E.bRankUp = E.Rank > RankWas;
	// 水門番は波の数に入っていない
	if (Kill.Kind != ETWEnemy::Lockmaster)
	{
		Alive = FMath::Max(Alive - 1, 0);
		UpdateConsole();
	}
	return E;
}

void FTWDirector::AddFlow(double Amount)
{
	if (!FMath::IsFinite(Amount) || Amount <= 0.0)
	{
		return;
	}
	GainStyle(FMath::Min(Amount, TWDirectorPrivate::MaxMeter));
	if (Chain > 0)
	{
		ChainLeft = FMath::Max(ChainLeft, 2.0);
	}
}

void FTWDirector::OnDamaged()
{
	StyleMeter = FMath::Max(StyleMeter - 1.2, 0.0);
}

int32 FTWDirector::AttackTokens() const
{
	switch (Phase)
	{
	case ETWPhase::Failed:
	case ETWPhase::Victory:
		return 0;
	case ETWPhase::Boss:
		return 1;
	default:
		return 1 + Difficulty + (Stage >= 2 ? 1 : 0);
	}
}

int32 FTWDirector::Rank() const
{
	return FMath::Clamp(FMath::FloorToInt32(StyleMeter), 0, TWDirectorPrivate::NumRanks - 1);
}

double FTWDirector::RankAlpha() const
{
	return FMath::Clamp(StyleMeter - Rank(), 0.0, 1.0);
}

int32 FTWDirector::FinalRank() const
{
	using namespace TWDirectorPrivate;
	// 全員を素っ気なく倒したときの得点を 1 とする
	double Par = BaseScore(ETWEnemy::Lockmaster);
	for (const TArray<FTWWave>& Tower : Waves)
	{
		for (const FTWWave& W : Tower)
		{
			Par += W.Drones * BaseScore(ETWEnemy::Drone) + W.Sentinels * BaseScore(ETWEnemy::Sentinel) + W.Crawlers * BaseScore(ETWEnemy::Crawler);
		}
	}
	const double Ratio = Score / Par;
	if (Ratio >= 3.6 && Time <= 900.0 && Deaths == 0)
	{
		return NumRanks - 1;                   // ほぼ SS のまま駆け抜けた
	}
	double Points = 2.0 * FMath::Clamp(Ratio - 1.0, 0.0, 2.0);
	Points += Time <= 900.0 ? 1.0 : (Time <= 1500.0 ? 0.5 : (Time <= 2400.0 ? 0.0 : -0.5));
	Points -= 0.5 * FMath::Min(Deaths, 6);
	return FMath::Clamp(FMath::FloorToInt32(Points), 0, Deaths > 0 ? 3 : 4);
}
