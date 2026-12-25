// 銃の機構の乱数試験: でたらめな操作を 20 万回。弾数の保存、ありえない状態からの発射、行き詰まりを調べる
// TW_NEEDS: Gun
#include "test_framework.h"
#include "Core/TWGun.h"

namespace
{
	/** 銃の外側から見た記録。中の実装には頼らない */
	struct FLedger
	{
		int64 In = 0;
		int64 Fired = 0;
		int64 Spent = 0;
		int64 Lost = 0;
		int64 Taken = 0;       // 弾倉ごと抜いた
	};

	FTWGunConfig FuzzCfg(ETWAction Kind, bool bAuto)
	{
		FTWGunConfig C;
		C.Action = Kind;
		C.bHasAuto = bAuto;
		C.bHasSafe = bAuto;
		if (Kind == ETWAction::Pump || Kind == ETWAction::Revolver)
		{
			C.Capacity = 6;
			C.Rpm = 240.0;
			C.ActionTravel = 8.5;
			C.LockPos = 8.0;
		}
		else if (Kind == ETWAction::Gas)
		{
			C.Capacity = 30;
			C.Rpm = 720.0;
			C.ActionTravel = 8.4;
			C.LockPos = 7.8;
			C.CycleTime = 0.055;
		}
		return C;
	}

	/** 知っている人が普通にやり直せば、どんな状態からでも必ず 1 発撃てる */
	bool Recover(FTWGun& G, FLedger& L)
	{
		const auto Wait = [&](int32 Frames, double Trigger)
		{
			for (int32 N = 0; N < Frames; ++N)
			{
				G.Tick(1.0 / 72.0, Trigger);
			}
		};
		const FTWGunConfig& C = G.Config();
		G.GrabAction(false);
		Wait(40, 0.0);
		while (G.Selector() != ETWSelector::Semi)
		{
			G.CycleSelector();
		}
		int32 Out = 0;
		if (C.Action == ETWAction::Revolver)
		{
			G.OpenCylinder();
			G.EjectCylinder(Out);
			while (G.LoadCylinder())
			{
				++L.In;
			}
			G.CloseCylinder();
		}
		else
		{
			if (C.Action == ETWAction::Pump)
			{
				L.In += G.LoadTube() ? 1 : 0;
			}
			else
			{
				G.RemoveMag(Out);
				L.Taken += Out;
				G.InsertMag(C.Capacity);
				L.In += C.Capacity;
			}
			G.GrabAction(true);
			G.PullAction(C.ActionTravel);
			G.PullAction(0.0);
			G.GrabAction(false);
		}
		Wait(4, 0.0);
		const bool bReady = G.ReadyToFire();
		const int32 Before = G.Events.Shots;
		Wait(20, 1.0);
		return bReady && G.Events.Shots == Before + 1;
	}

	void Fuzz(ETWAction Kind, bool bAuto, uint32 Seed)
	{
		FTWRandom Rng(Seed);
		FTWGun G;
		FLedger L;
		const FTWGunConfig C = FuzzCfg(Kind, bAuto);
		G.Init(C, true);
		L.In = G.TotalRounds();

		double Trigger = 0.0;
		double Clock = 0.0;
		double LastShot = -10.0;
		bool bArmed = true;                 // 前の発射のあと、引き金が戻った
		double HandAt = 0.0;
		int32 Dry = 0;
		int32 Counts[8] = {};
		bool bCalm = true;                  // 撃つことに専念する区間と、いじり回す区間を行き来する
		const double Period = 60.0 / C.Rpm;
		const int64 Heap = TWShim::HeapAllocs();

		for (int32 Op = 0; Op < 200000; ++Op)
		{
			const FTWGunEvents None;
			G.Events = None;
			if (Op % 50 == 0)
			{
				bCalm = Rng.Index(2) == 0;
				if (bCalm)
				{
					G.GrabAction(false);
					while (Rng.Index(4) != 0 && G.LoadCylinder())
					{
						++L.In;
					}
					G.CloseCylinder();
				}
			}
			if (bCalm && Kind == ETWAction::Pump && Rng.Index(8) == 0)
			{
				G.GrabAction(true);
				G.PullAction(C.ActionTravel);
				G.PullAction(0.0);
				HandAt = 0.0;
			}
			int32 Out = 0;
			const int32 Before = G.TotalRounds();
			const ETWRound ChamberBefore = G.Chamber();
			// 時間と引き金を多めに、残りは手の操作を均等に
			switch (bCalm && Rng.Index(12) != 0 ? 23 : Rng.Index(24))
			{
			case 0:
				G.GrabAction(true);
				HandAt = G.ActionPos();
				break;
			case 1:
				G.GrabAction(false);
				break;
			case 2:
				G.PullAction(Rng.Range(-2.0, C.ActionTravel + 2.0));
				break;
			case 3:
			case 4:
				HandAt = FMath::Clamp(HandAt + Rng.Range(-3.0, 3.0), 0.0, C.ActionTravel);
				G.PullAction(HandAt);
				break;
			case 5:
				G.PullAction(Rng.Index(2) == 0 ? 0.0 : C.ActionTravel);
				break;
			case 6:
				if (G.RemoveMag(Out))
				{
					TW_CHECK(Out == Before - G.TotalRounds());
					L.Taken += Out;
				}
				break;
			case 7:
			{
				const int32 Load = Rng.Index(2) == 0 ? Rng.Index(C.Capacity + 1) : Rng.Index(4);
				const bool bCan = G.CanInsertMag();
				const bool bDid = G.InsertMag(Load);
				TW_CHECK(bCan == bDid && G.TotalRounds() == Before + (bDid ? Load : 0));
				L.In += bDid ? Load : 0;
				break;
			}
			case 8:
				G.ReleaseLock();
				break;
			case 9:
				L.In += Rng.Index(3) == 0 && G.LoadTube() ? 1 : 0;
				break;
			case 10:
				if (G.LoadChamber())
				{
					TW_CHECK(ChamberBefore == ETWRound::None && G.ActionAlpha() > 0.5 && Kind != ETWAction::Revolver);
					++L.In;
				}
				break;
			case 11:
				G.OpenCylinder();
				break;
			case 12:
				G.CloseCylinder();
				break;
			case 13:
				L.In += G.LoadCylinder(Rng.Index(3) == 0 ? Rng.Index(9) - 1 : INDEX_NONE) ? 1 : 0;
				break;
			case 14:
				if (Rng.Index(4) == 0)
				{
					const bool bOpen = G.IsCylinderOpen();
					const int32 All = G.EjectCylinder(Out);
					TW_CHECK(All >= Out && (bOpen || All == 0) && Out == Before - G.TotalRounds());
				}
				break;
			case 15:
				G.CockHammer();
				break;
			case 16:
				if (Rng.Index(3) == 0)
				{
					G.CycleSelector();
				}
				break;
			default:
			{
				if (Rng.Index(2) == 0)
				{
					const int32 Pick = Rng.Index(4);
					Trigger = Pick == 0 ? 0.0 : (Pick == 1 ? 1.0 : Rng.Unit());
				}
				const double Dt = Rng.Index(12) == 0 ? Rng.Range(0.0, 0.2) : Rng.Range(0.0, 1.0 / 60.0);
				const bool bWasOpen = G.IsCylinderOpen();
				const bool bWasLocked = G.IsLocked();
				const bool bReady = G.ReadyToFire();
				const bool bCycling = G.ActionPos() > 0.0;
				bArmed |= Trigger < 0.42;
				G.Tick(Dt, Trigger);
				Clock += Dt;
				const int32 Shots = G.Events.Shots;
				if (Shots > 0)
				{
					TW_CHECK(Trigger >= (Kind == ETWAction::Revolver ? 0.35 : 0.72));
					TW_CHECK(G.Selector() != ETWSelector::Safe && !bWasOpen && !bWasLocked);
					TW_CHECK(Kind == ETWAction::Pump || !G.IsActionGrabbed());
					// 自動往復の途中なら、このフレームの中で閉じてから撃ったことになる
					TW_CHECK(bReady || ((bCycling || ChamberBefore == ETWRound::Spent) && Kind != ETWAction::Pump && Kind != ETWAction::Revolver));
					TW_CHECK(Before >= Shots);
					TW_CHECK(Kind != ETWAction::Pump || (ChamberBefore == ETWRound::Live && G.Chamber() == ETWRound::Spent));
					TW_CHECK(G.Selector() == ETWSelector::Auto || (Shots == 1 && bArmed));
					// 前に撃ったのはそのフレームの始まり以降なので、必ずこれだけは空いている
					TW_CHECKF(Clock - LastShot >= Period * Shots - 1.0 / 240.0 - 1e-9, "op=%d gap=%g", Op, Clock - LastShot);
					LastShot = Clock - Dt;
					bArmed = false;
				}
				Counts[0] += Shots;
				Dry += G.Events.bDry ? 1 : 0;
				Counts[1] += G.Events.bLockedBack ? 1 : 0;
				Counts[2] += G.Events.bChambered ? 1 : 0;
				TW_CHECK(!(bWasOpen && G.Events.bDry));
				break;
			}
			}

			L.Fired += G.Events.Shots;
			L.Spent += G.Events.EjectSpent;
			L.Lost += G.Events.EjectLive;
			Counts[3] += G.Events.EjectLive;
			Counts[4] += G.Events.bActionClosed ? 1 : 0;

			// 不変条件
			const int32 Inside = G.TotalRounds();
			TW_CHECKF(L.In == L.Fired + L.Lost + L.Taken + Inside, "op=%d in=%lld fired=%lld lost=%lld taken=%lld inside=%d", Op,
				static_cast<long long>(L.In), static_cast<long long>(L.Fired), static_cast<long long>(L.Lost), static_cast<long long>(L.Taken), Inside);
			int32 Cases = G.Chamber() == ETWRound::Spent ? 1 : 0;
			for (int32 Slot = 0; Slot < C.Capacity; ++Slot)
			{
				Cases += G.CylinderAt(Slot) == ETWRound::Spent ? 1 : 0;
			}
			TW_CHECK(L.Fired == L.Spent + Cases);                          // 空薬莢も 1 つも消えない
			TW_CHECK(G.MagRounds() >= 0 && G.MagRounds() <= C.Capacity && (G.HasMag() || Kind == ETWAction::Pump || G.MagRounds() == 0));
			TW_CHECK(G.ActionPos() >= 0.0 && G.ActionPos() <= C.ActionTravel);
			TW_CHECK(G.Hammer() >= 0.0 && G.Hammer() <= 1.0 && FMath::IsFinite(G.CylinderAngle()));
			TW_CHECK(!G.IsLocked() || (G.ActionPos() >= C.LockPos - 1e-9 && !G.ReadyToFire()));
			TW_CHECK(bAuto || G.Selector() == ETWSelector::Semi);
			TW_CHECK(!(G.IsCylinderOpen() && G.ReadyToFire()));

			if (Op % 1000 == 999)
			{
				const FTWGunEvents Zero;
				G.Events = Zero;
				TW_CHECKF(Recover(G, L), "op=%d: やり直しても撃てない", Op);
				L.Fired += G.Events.Shots;
				L.Spent += G.Events.EjectSpent;
				L.Lost += G.Events.EjectLive;
				Trigger = 1.0;
				LastShot = Clock;
				Clock += 1.0;
				bArmed = false;
			}
		}
		TW_CHECK(TWShim::HeapAllocs() == Heap);     // 操作中に確保しない
		// 操作が実際にいろいろな所へ届いていること
		TW_CHECKF(Counts[0] > (Kind == ETWAction::Pump ? 500 : 1500) && Dry > 50, "shots=%d dry=%d", Counts[0], Dry);
		if (Kind == ETWAction::Striker || Kind == ETWAction::Gas)
		{
			TW_CHECKF(Counts[1] > 50 && Counts[2] > 50 && Counts[3] > 50 && Counts[4] > 50, "lock=%d chambered=%d live=%d", Counts[1], Counts[2], Counts[3]);
		}
	}
}

TW_TEST(GunFuzz_Striker) { Fuzz(ETWAction::Striker, false, 101); }
TW_TEST(GunFuzz_Gas) { Fuzz(ETWAction::Gas, true, 202); }
TW_TEST(GunFuzz_Pump) { Fuzz(ETWAction::Pump, false, 303); }
TW_TEST(GunFuzz_Revolver) { Fuzz(ETWAction::Revolver, false, 404); }

/** 諸元まで乱数にして、壊れた値や極端な値でも保存則と有限性が保たれること */
TW_TEST(GunFuzz_RandomConfigs)
{
	FTWRandom Rng(909);
	for (int32 Round = 0; Round < 300; ++Round)
	{
		FTWGunConfig C;
		C.Action = static_cast<ETWAction>(Rng.Index(4));
		C.Capacity = Rng.Index(9);
		C.bHasAuto = Rng.Index(2) == 0;
		C.bHasSafe = Rng.Index(2) == 0;
		C.Rpm = Rng.Range(1.0, 3000.0);
		C.ActionTravel = Rng.Range(0.05, 12.0);
		C.LockPos = Rng.Range(0.0, 13.0);
		C.CycleTime = Rng.Range(0.0, 0.3);
		FTWGun G;
		G.Init(C, Rng.Index(2) == 0);
		int64 In = G.TotalRounds();
		int32 Out = 0;
		for (int32 Op = 0; Op < 600; ++Op)
		{
			switch (Rng.Index(12))
			{
			case 0: G.GrabAction(Rng.Index(2) == 0); break;
			case 1: G.PullAction(Rng.Range(-1.0, 13.0)); break;
			case 2: In -= G.RemoveMag(Out) ? Out : 0; break;
			case 3:
				Out = Rng.Index(G.Config().Capacity + 1);
				In += G.InsertMag(Out) ? Out : 0;
				break;
			case 4: In += G.LoadTube() ? 1 : 0; break;
			case 5: In += G.LoadChamber() ? 1 : 0; break;
			case 6: G.OpenCylinder(); In += G.LoadCylinder() ? 1 : 0; break;
			case 7: G.CloseCylinder(); break;
			case 8: G.CycleSelector(); break;
			case 9: G.ReleaseLock(); break;
			default: G.Tick(Rng.Range(0.0, 0.05), Rng.Index(3) * 0.5); break;
			}
			TW_REQUIRE(In == G.Events.Shots + G.Events.EjectLive + G.TotalRounds());
			TW_REQUIRE(G.ActionPos() >= 0.0 && G.ActionPos() <= G.Config().ActionTravel && FMath::IsFinite(G.CylinderAngle()));
		}
	}
}
