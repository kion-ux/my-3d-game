// ミッション進行: 塔 3 つ×波 3 つ、敵の出現間隔、スタイル得点、最終評価
#include "Core/TWDirector.h"

namespace TWDirectorPrivate
{
	constexpr int32 NumStages = 3;
	constexpr int32 NumWaves = 3;
	constexpr double SpawnGap = 0.35;
	constexpr double MaxMeter = 5.0;
	constexpr double ChainTime = 6.0;
	constexpr double IdleLimit = 3.0;
	constexpr double RankFactor[5] = { 1.0, 1.2, 1.5, 1.9, 2.4 };

	struct FRow
	{
		int32 Drones;
		int32 Sentinels;
		int32 Crawlers;
		int32 MaxAlive;
		double Delay;
	};
	constexpr FRow Table[NumStages][NumWaves] = {
		{ { 3, 0, 0, 3, 2.0 }, { 2, 2, 0, 4, 3.0 }, { 3, 2, 2, 4, 3.0 } },
		{ { 3, 2, 2, 4, 2.0 }, { 2, 2, 4, 5, 3.0 }, { 4, 3, 3, 5, 3.5 } },
		{ { 4, 3, 3, 5, 2.0 }, { 3, 4, 5, 6, 3.5 }, { 6, 4, 5, 6, 4.0 } }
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
		for (uint32 Bits = Style & 0x3FFu; Bits != 0u; Bits &= Bits - 1u)
		{
			++N;
		}
		return N;
	}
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
	StyleMeter = 0.0;
	Chain = 0;
	ChainLeft = 0.0;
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
	StyleMeter = 0.0;
	Chain = 0;
	ChainLeft = 0.0;
	Alive = 0;
	bStarted = true;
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
	StyleMeter = 0.0;
	Chain = 0;
	ChainLeft = 0.0;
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
	StyleMeter = FMath::Max(StyleMeter - 0.12 * FMath::Max(IdleTime - FMath::Max(Before, IdleLimit), 0.0), 0.0);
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

FTWScoreEvent FTWDirector::AddKill(ETWEnemy Kind, uint32 Style)
{
	using namespace TWDirectorPrivate;
	const int32 Styles = CountStyles(Style);
	FTWScoreEvent E;
	E.Style = Style;
	// 段位はこの撃破の前のものを使う
	E.Multiplier = (1.0 + 0.25 * Styles) * RankFactor[Rank()];
	E.Points = FMath::RoundToInt32(BaseScore(Kind) * E.Multiplier);
	Score = Score > MAX_int32 - E.Points ? MAX_int32 : Score + E.Points;
	++Kills;
	++Chain;
	ChainLeft = ChainTime;
	GainStyle(0.15 + 0.3 * Styles + 0.05 * FMath::Min(Chain - 1, 5));
	// 水門番は波の数に入っていない
	if (Kind != ETWEnemy::Lockmaster)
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
	return FMath::Clamp(FMath::FloorToInt32(StyleMeter), 0, 4);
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
	double Points = 2.0 * FMath::Clamp(Score / Par - 1.0, 0.0, 2.0);
	Points += Time <= 900.0 ? 1.0 : (Time <= 1500.0 ? 0.5 : (Time <= 2400.0 ? 0.0 : -0.5));
	Points -= 0.5 * FMath::Min(Deaths, 6);
	return FMath::Clamp(FMath::FloorToInt32(Points), 0, Deaths > 0 ? 3 : 4);
}
