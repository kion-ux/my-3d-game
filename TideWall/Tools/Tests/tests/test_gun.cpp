// 銃の機構と手の演算: 正しい操作と間違った操作の手順をそのまま試す
// TW_NEEDS: Gun HandMath
#include "test_framework.h"
#include "Core/TWGun.h"
#include "Core/TWHandMath.h"

namespace
{
	FTWGunConfig PistolCfg()
	{
		return FTWGunConfig();
	}
	FTWGunConfig RifleCfg()
	{
		FTWGunConfig C;
		C.Action = ETWAction::Gas;
		C.Capacity = 30;
		C.bHasAuto = true;
		C.bHasSafe = true;
		C.Rpm = 720.0;
		C.ActionTravel = 8.4;
		C.LockPos = 7.8;
		C.CycleTime = 0.055;
		return C;
	}
	FTWGunConfig PumpCfg()
	{
		FTWGunConfig C;
		C.Action = ETWAction::Pump;
		C.Capacity = 6;
		C.Rpm = 150.0;
		C.ActionTravel = 8.5;
		return C;
	}
	FTWGunConfig RevolverCfg()
	{
		FTWGunConfig C;
		C.Action = ETWAction::Revolver;
		C.Capacity = 6;
		C.Rpm = 300.0;
		return C;
	}

	/** 手順を短く書くための持ち手 */
	struct FRig
	{
		FTWGun G;
		double Dt = 1.0 / 72.0;

		FRig(const FTWGunConfig& C, bool bLoaded) { G.Init(C, bLoaded); }
		/** 時間を進め、その間の出来事を返す */
		FTWGunEvents Run(double Seconds, double Trigger = 0.0)
		{
			for (int32 N = FMath::Max(FMath::RoundToInt32(Seconds / Dt), 1); N > 0; --N)
			{
				G.Tick(Dt, Trigger);
			}
			return Take();
		}
		FTWGunEvents Take()
		{
			const FTWGunEvents E = G.Events;
			G.Events.Clear();
			return E;
		}
		/** 1 回引いて戻す */
		FTWGunEvents Pull()
		{
			for (double T = 0.0; T < 1.0; T += 0.2)
			{
				G.Tick(Dt, T);
			}
			G.Tick(Dt, 1.0);
			for (int32 N = 0; N < 16; ++N)
			{
				G.Tick(Dt, 0.0);
			}
			return Take();
		}
		/** 手で From から To (行程に対する割合)へ動かす。掴んだまま */
		FTWGunEvents Hand(double From, double To)
		{
			G.GrabAction(true);
			for (int32 N = 0; N <= 10; ++N)
			{
				G.PullAction(G.Config().ActionTravel * (From + (To - From) * N / 10.0));
				G.Tick(Dt, 0.0);
			}
			return Take();
		}
		FTWGunEvents Rack()
		{
			Hand(0.0, 1.0);
			G.GrabAction(false);
			return Run(0.1);
		}
		FTWGunEvents PumpOnce()
		{
			const FTWGunEvents A = Hand(0.0, 1.0);
			FTWGunEvents B = Hand(1.0, 0.0);
			B.EjectSpent += A.EjectSpent;
			B.EjectLive += A.EjectLive;
			B.bActionBack |= A.bActionBack;
			return B;
		}
	};
}

// ---------------------------------------------------------------- 自動拳銃

TW_TEST(Gun_StrikerFiresAndLocksOnEmpty)
{
	FRig R(PistolCfg(), true);
	TW_CHECK(R.G.TotalRounds() == 18 && R.G.HasMag() && R.G.ReadyToFire());
	for (int32 I = 0; I < 18; ++I)
	{
		const FTWGunEvents E = R.Pull();
		TW_CHECKF(E.Shots == 1 && E.EjectSpent == 1 && E.EjectLive == 0 && !E.bDry && E.bTriggerReset, "i=%d shots=%d", I, E.Shots);
		TW_CHECK(E.bLockedBack == (I == 17) && !E.bActionClosed && !E.bChambered);
		TW_CHECK(R.G.TotalRounds() == 17 - I);
	}
	TW_CHECK(R.G.IsLocked() && R.G.Chamber() == ETWRound::None);
	TW_NEAR(R.G.ActionPos(), 3.6, 1e-9);
	const FTWGunEvents E = R.Pull();
	TW_CHECK(E.Shots == 0 && !E.bDry);              // 開いたままなので撃針は落ちない
}

TW_TEST(Gun_StrikerReloadFromLock)
{
	FRig R(PistolCfg(), true);
	while (!R.G.IsLocked())
	{
		TW_REQUIRE(R.Pull().Shots == 1);
	}
	TW_CHECK(!R.G.InsertMag(17));                   // 空でも刺さっているうちは入らない
	int32 Left = -1;
	TW_CHECK(R.G.RemoveMag(Left) && Left == 0 && !R.G.RemoveMag(Left) && Left == 0);
	TW_CHECK(R.Take().bMagOut);
	TW_CHECK(R.G.InsertMag(17) && R.Take().bMagIn);
	R.Run(0.5);
	TW_CHECK(R.G.IsLocked() && R.G.Chamber() == ETWRound::None);          // 挿しただけでは閉じない
	TW_CHECK(R.Pull().Shots == 0);
	TW_CHECK(R.G.ReleaseLock() && !R.G.ReleaseLock());
	const FTWGunEvents E = R.Run(0.05);
	TW_CHECK(E.bActionClosed && E.bChambered && !E.bActionBack);
	TW_CHECK(R.G.TotalRounds() == 17 && R.G.MagRounds() == 16 && R.G.ReadyToFire());
	TW_CHECK(R.Pull().Shots == 1);
}

TW_TEST(Gun_HandRackOnEmptyMagLocks)
{
	for (const FTWGunConfig& C : { PistolCfg(), RifleCfg() })
	{
		FRig R(C, false);
		TW_CHECK(R.G.InsertMag(0));
		R.G.GrabAction(true);
		R.G.PullAction(C.ActionTravel);
		R.G.GrabAction(false);
		FTWGunEvents E = R.Run(0.2);
		TW_CHECK(E.bActionBack && E.bLockedBack && !E.bActionClosed && !E.bChambered);
		TW_CHECK(R.G.IsLocked() && !R.G.ReadyToFire());
		TW_NEAR(R.G.ActionPos(), C.LockPos, 1e-9);
		// 引き直しても空の間はまた止まる。止め金を押せば閉じる
		R.G.GrabAction(true);
		R.G.PullAction(C.ActionTravel);
		R.G.PullAction(0.0);
		TW_CHECK(R.G.IsLocked());
		R.G.GrabAction(false);
		TW_CHECK(R.G.ReleaseLock());
		E = R.Run(0.2);
		TW_CHECK(E.bActionClosed && !E.bChambered && !R.G.IsLocked() && R.G.ActionPos() == 0.0);
		// 弾倉を抜いておけば、引いても止まらない
		int32 Left = 0;
		R.G.RemoveMag(Left);
		R.G.GrabAction(true);
		R.G.PullAction(C.ActionTravel);
		R.G.GrabAction(false);
		E = R.Run(0.2);
		TW_CHECK(E.bActionClosed && !E.bLockedBack && !R.G.IsLocked());
	}
}

TW_TEST(Gun_StrikerSlingshotFromLock)
{
	FRig R(PistolCfg(), false);
	TW_CHECK(R.G.InsertMag(1));
	TW_CHECK(R.Rack().bChambered);
	TW_CHECK(R.Pull().bLockedBack);
	int32 Left = 0;
	R.G.RemoveMag(Left);
	R.G.InsertMag(10);
	// 掴んだだけ、前へ押しただけでは外れない
	R.G.GrabAction(true);
	R.G.PullAction(3.6);
	R.G.PullAction(0.0);
	TW_NEAR(R.G.ActionPos(), 3.6, 1e-9);
	R.G.GrabAction(false);
	R.Run(0.2);
	TW_CHECK(R.G.IsLocked());
	// 少し引いて離せば閉じる
	R.G.GrabAction(true);
	R.G.PullAction(3.85);
	TW_CHECK(!R.G.IsLocked());
	R.G.GrabAction(false);
	R.Take();
	const FTWGunEvents E = R.Run(0.05);
	TW_CHECK(E.bChambered && E.bActionClosed && E.EjectLive == 0 && E.EjectSpent == 0);
	TW_CHECK(R.G.MagRounds() == 9 && R.G.ReadyToFire());
}

TW_TEST(Gun_StrikerWrongOperations)
{
	// 装填済みを引くと実包を捨てる
	FRig R(PistolCfg(), true);
	FTWGunEvents E = R.Hand(0.0, 1.0);
	TW_CHECK(E.EjectLive == 1 && E.EjectSpent == 0 && E.bActionBack && R.G.Chamber() == ETWRound::None);
	E = R.Hand(1.0, 0.5);
	E = R.Hand(0.5, 1.0);
	TW_CHECK(E.EjectLive == 0 && !E.bActionBack);   // 閉じないうちは二度捨てない
	R.G.GrabAction(false);
	E = R.Run(0.1);
	TW_CHECK(E.bChambered && R.G.TotalRounds() == 17);

	// 半端に引いて確かめるだけなら何も失わない
	E = R.Hand(0.0, 0.8);
	TW_CHECK(R.G.Chamber() == ETWRound::Live && E.EjectLive == 0 && !E.bActionBack && !R.G.ReadyToFire());
	R.G.GrabAction(false);
	E = R.Run(0.1);
	TW_CHECK(E.bActionClosed && !E.bChambered && R.G.TotalRounds() == 17 && R.G.ReadyToFire());

	// 弾倉だけ挿して引き忘れ: カチッと 1 度鳴り、撃針は起きていないので次は無音
	FRig N(PistolCfg(), false);
	N.Rack();
	N.G.InsertMag(17);
	E = N.Pull();
	TW_CHECK(E.bDry && E.Shots == 0);
	TW_CHECK(!N.Pull().bDry);
	N.Rack();
	TW_CHECK(N.Pull().Shots == 1);

	// 弾倉なしで薬室の 1 発だけ撃つ: 止まらずに閉じる
	FRig T(PistolCfg(), true);
	int32 Left = 0;
	TW_CHECK(T.G.RemoveMag(Left) && Left == 17 && T.G.TotalRounds() == 1);
	E = T.Pull();
	TW_CHECK(E.Shots == 1 && E.EjectSpent == 1 && !E.bLockedBack && !T.G.IsLocked());
	TW_NEAR(T.G.ActionPos(), 0.0, 0.0);
	TW_CHECK(T.Pull().bDry);

	// 1 発残して弾倉交換: 17+1 になる
	FRig U(PistolCfg(), true);
	U.Pull();
	U.G.RemoveMag(Left);
	TW_CHECK(Left == 16 && U.G.InsertMag(17) && U.G.TotalRounds() == 18);

	// 引いて止めている間に弾倉を挿しても、離せば入る
	FRig V(PistolCfg(), false);
	V.Hand(0.0, 1.0);
	V.G.InsertMag(5);
	V.G.GrabAction(false);
	TW_CHECK(V.Run(0.1).bChambered && V.G.MagRounds() == 4);
}

TW_TEST(Gun_TriggerDiscipline)
{
	FRig R(PistolCfg(), true);
	TW_CHECK(R.Run(1.0, 1.0).Shots == 1);           // 引きっぱなしは 1 発
	TW_CHECK(R.Run(0.1, 0.5).Shots == 0);           // 戻し切らない
	TW_CHECK(R.Run(0.3, 1.0).Shots == 0);
	TW_CHECK(R.Run(0.02, 0.41).bTriggerReset);
	TW_CHECK(R.Run(0.3, 0.71).Shots == 0);
	TW_CHECK(R.Run(0.3, 0.73).Shots == 1);
	TW_CHECK(R.Run(0.1, 0.0).bTriggerReset && !R.Run(0.1, 0.0).bTriggerReset);

	// 遊底を掴んでいる間は撃てず、引いたまま離しても暴発しない
	R.G.GrabAction(true);
	TW_CHECK(R.Run(0.2, 1.0).Shots == 0);
	R.G.GrabAction(false);
	TW_CHECK(R.Run(0.5, 1.0).Shots == 0);
	R.Run(0.05, 0.0);
	TW_CHECK(R.Run(0.1, 1.0).Shots == 1);

	// 止まった遊底を、引き金を引いたまま閉じても暴発しない
	FRig L(PistolCfg(), false);
	L.G.InsertMag(1);
	L.Rack();
	L.Pull();
	int32 Left = 0;
	L.G.RemoveMag(Left);
	L.G.InsertMag(5);
	L.Run(0.1, 1.0);
	L.G.ReleaseLock();
	TW_CHECK(L.Run(0.5, 1.0).Shots == 0 && L.G.ReadyToFire());

	// 速い連打: 間隔が明ける前に引いた分は、引いていれば明けしだい出る
	FRig F(PistolCfg(), true);
	F.Run(0.02, 1.0);
	F.Run(0.02, 0.0);
	TW_CHECK(F.Run(0.02, 1.0).Shots == 0);
	TW_CHECK(F.Run(0.12, 1.0).Shots == 1);
}

// ---------------------------------------------------------------- 自動小銃

TW_TEST(Gun_AutoRateIsExactAtAnyFrameRate)
{
	for (const double Fps : { 144.0, 90.0, 72.0, 45.0, 20.0, 7.0 })
	{
		for (const double Rpm : { 480.0, 720.0, 950.0 })
		{
			FTWGunConfig C = RifleCfg();
			C.Rpm = Rpm;
			C.Capacity = 1000;
			FRig R(C, true);
			R.G.CycleSelector();
			TW_REQUIRE(R.G.Selector() == ETWSelector::Auto);
			R.Dt = 1.0 / Fps;
			int32 Shots = 0;
			int32 Most = 0;
			for (int32 N = FMath::RoundToInt32(20.0 * Fps); N > 0; --N)
			{
				R.G.Tick(R.Dt, 1.0);
				Shots += R.G.Events.Shots;
				Most = FMath::Max(Most, R.G.Events.Shots);
				R.G.Events.Clear();
			}
			TW_CHECKF(FMath::Abs(Shots - Rpm / 3.0) <= 1.5, "fps=%g rpm=%g shots=%d", Fps, Rpm, Shots);
			TW_CHECKF(Most <= FMath::CeilToInt32(Rpm / 60.0 / Fps), "fps=%g rpm=%g most=%d", Fps, Rpm, Most);
		}
	}
}

TW_TEST(Gun_AutoBurstToEmptyAndSwitching)
{
	FRig R(RifleCfg(), true);
	R.G.CycleSelector();
	TW_CHECK(R.Take().bSelector);
	FTWGunEvents E = R.Run(5.0, 1.0);
	TW_CHECK(E.Shots == 31 && E.EjectSpent == 31 && E.bLockedBack && !E.bDry && R.G.IsLocked());
	int32 Left = 0;
	R.Run(0.1);
	R.G.RemoveMag(Left);
	R.G.InsertMag(30);
	R.G.ReleaseLock();
	R.Run(0.1);
	TW_CHECK(R.G.TotalRounds() == 30);
	// 連射中に切り替えると止まり、引き直すまで撃たない
	TW_CHECK(R.Run(0.3, 1.0).Shots >= 3);
	R.G.CycleSelector();
	TW_CHECK(R.G.Selector() == ETWSelector::Safe);
	TW_CHECK(R.Run(0.5, 1.0).Shots == 0);
	R.G.CycleSelector();
	TW_CHECK(R.G.Selector() == ETWSelector::Semi && R.Run(0.5, 1.0).Shots == 0);
	R.Run(0.05, 0.0);
	TW_CHECK(R.Run(0.5, 1.0).Shots == 1);

	// 時間が進まないうちに切り替えても、安全装置のない銃で全自動から単発へ戻しても同じ
	FTWGunConfig NoSafe = RifleCfg();
	NoSafe.bHasSafe = false;
	for (const FTWGunConfig& C : { RifleCfg(), NoSafe })
	{
		FRig Q(C, true);
		Q.G.CycleSelector();
		TW_CHECK(Q.Run(0.3, 1.0).Shots >= 3);
		while (Q.G.Selector() != ETWSelector::Semi)
		{
			Q.G.CycleSelector();
		}
		TW_CHECK(Q.Run(0.5, 1.0).Shots == 0 && Q.G.ReadyToFire());
		Q.G.CycleSelector();                        // 引いたまま全自動へ入れても撃ち出さない
		TW_CHECK(Q.Run(0.5, 1.0).Shots == 0);
	}

	// 安全装置: 撃てず、空撃ちの音もしない。手で引いて装填はできる
	FRig S(RifleCfg(), false);
	S.G.CycleSelector();
	S.G.CycleSelector();
	S.G.InsertMag(30);
	E = S.Pull();
	TW_CHECK(!E.bDry && E.Shots == 0 && !S.G.ReadyToFire());
	TW_CHECK(S.Rack().bChambered && !S.G.ReadyToFire());
	TW_CHECK(S.Pull().Shots == 0);
	S.G.CycleSelector();
	TW_CHECK(S.G.ReadyToFire() && S.Pull().Shots == 1);

	// 位置が 1 つしかない銃では何も起きない
	FRig P(PistolCfg(), true);
	P.G.CycleSelector();
	TW_CHECK(P.G.Selector() == ETWSelector::Semi && !P.Take().bSelector);
	// 弾倉を抜いて全自動: 薬室の 1 発のあと 1 度だけカチッと鳴る
	FRig A(RifleCfg(), true);
	A.G.CycleSelector();
	A.G.RemoveMag(Left);
	E = A.Run(0.3, 1.0);
	TW_CHECK(E.Shots == 1 && E.bDry && !A.Run(0.5, 1.0).bDry);
}

// ---------------------------------------------------------------- 散弾銃

TW_TEST(Gun_PumpStories)
{
	FRig R(PumpCfg(), true);
	TW_CHECK(R.G.TotalRounds() == 7 && R.G.MagRounds() == 6 && !R.G.HasMag() && !R.G.CanInsertMag() && !R.G.InsertMag(3));
	R.G.GrabAction(true);                           // 先台は握ったまま撃てる
	FTWGunEvents E = R.Pull();
	TW_CHECK(E.Shots == 1 && E.EjectSpent == 0 && R.G.Chamber() == ETWRound::Spent);
	TW_NEAR(R.G.ActionPos(), 0.0, 0.0);
	E = R.Pull();
	TW_CHECK(E.Shots == 0 && !E.bDry);              // 引き忘れ
	E = R.Hand(0.0, 0.7);                           // 半端に引いて戻す: 空薬莢が残る
	E = R.Hand(0.7, 0.0);
	TW_CHECK(E.EjectSpent == 0 && !E.bChambered && E.bActionClosed && R.G.Chamber() == ETWRound::Spent);
	TW_CHECK(R.Pull().Shots == 0);
	E = R.PumpOnce();
	TW_CHECK(E.EjectSpent == 1 && E.EjectLive == 0 && E.bActionBack && E.bChambered && R.G.MagRounds() == 5);
	TW_CHECK(R.Pull().Shots == 1);

	// ばねがないので、離した所に残る。開いている間は撃てない
	R.Hand(0.0, 0.6);
	R.G.GrabAction(false);
	R.Run(1.0);
	TW_NEAR(R.G.ActionPos(), 0.6 * 8.5, 1e-9);
	TW_CHECK(R.Pull().Shots == 0);
	// 握り直して続きから
	R.Hand(0.6, 1.0);
	E = R.Hand(1.0, 0.0);
	TW_CHECK(E.bChambered && R.G.ReadyToFire());

	// 装填済みを送ると実包を捨てる
	E = R.PumpOnce();
	TW_CHECK(E.EjectLive == 1 && E.EjectSpent == 0 && E.bChambered);

	// 手の震えでは開かない
	for (int32 I = 0; I < 200; ++I)
	{
		R.G.PullAction(8.5 * 0.14 * (I % 2));
		R.G.Tick(R.Dt, 0.0);
	}
	E = R.Take();
	TW_CHECK(R.G.ActionPos() <= 0.0 && !E.bActionClosed && R.G.ReadyToFire());
}

TW_TEST(Gun_PumpLoading)
{
	FRig R(PumpCfg(), false);
	TW_CHECK(!R.G.LoadChamber());                   // 閉じている
	for (int32 I = 0; I < 6; ++I)
	{
		TW_CHECK(R.G.LoadTube() && R.Take().bShellIn);
	}
	TW_CHECK(!R.G.LoadTube() && R.G.MagRounds() == 6);
	TW_CHECK(R.Pull().Shots == 0);                  // 送らないと薬室は空
	TW_CHECK(R.PumpOnce().bChambered);
	TW_CHECK(R.G.LoadTube() && R.G.TotalRounds() == 7);                   // 薬室に送った分の補充

	// 緊急装填: 開いた薬室へ直接。閉じるとき管状弾倉からは送られない
	FRig Q(PumpCfg(), false);
	Q.G.LoadTube();
	Q.Hand(0.0, 0.8);
	TW_CHECK(!Q.G.CanLoadChamber() && !Q.G.LoadChamber());               // まだ引き切っていない
	Q.Hand(0.8, 1.0);
	TW_CHECK(Q.G.CanLoadChamber());
	TW_CHECK(Q.G.LoadTube());                       // 開いていても管には入る
	TW_CHECK(Q.G.LoadChamber() && !Q.G.LoadChamber());
	FTWGunEvents E = Q.Hand(1.0, 0.75);             // 奥で手が揺れても、入れた弾は落ちない
	E = Q.Hand(0.75, 1.0);
	TW_CHECK(E.EjectLive == 0 && Q.G.Chamber() == ETWRound::Live);
	E = Q.Hand(1.0, 0.0);
	TW_CHECK(E.bActionClosed && !E.bChambered && Q.G.MagRounds() == 2 && Q.G.TotalRounds() == 3);
	TW_CHECK(Q.Pull().Shots == 1);

	// 引き金を引いたまま送っても暴発しない
	FRig S(PumpCfg(), true);
	TW_CHECK(S.Run(0.5, 1.0).Shots == 1);
	S.G.GrabAction(true);
	for (int32 I = 0; I <= 40; ++I)
	{
		S.G.PullAction(8.5 * (1.0 - FMath::Abs(I / 20.0 - 1.0)));
		S.G.Tick(S.Dt, 1.0);
	}
	TW_CHECK(S.Run(0.5, 1.0).Shots == 0);
	TW_CHECK(S.G.ReadyToFire() && S.Pull().Shots == 1);

	// 1 フレームで引き切って戻す極端な入力でも手順は飛ばない
	FRig X(PumpCfg(), true);
	X.G.GrabAction(true);
	X.G.PullAction(100.0);
	X.G.PullAction(-100.0);
	E = X.Take();
	TW_CHECK(E.EjectLive == 1 && E.bChambered && X.G.TotalRounds() == 6 && X.G.ReadyToFire());
}

// ---------------------------------------------------------------- 回転式

TW_TEST(Gun_RevolverDoubleAction)
{
	FRig R(RevolverCfg(), true);
	TW_CHECK(R.G.TotalRounds() == 6 && R.G.ReadyToFire() && !R.G.CanInsertMag() && !R.G.LoadTube() && !R.G.LoadChamber());
	// 撃鉄と弾倉は引き金に連れて動く
	R.Run(0.1, 0.41);
	TW_NEAR(R.G.Hammer(), 0.5, 1e-9);
	TW_CHECK(R.G.CylinderAngle() > 20.0 && R.G.CylinderAngle() < 55.0);
	R.Run(0.1, 0.0);
	TW_NEAR(R.G.CylinderAngle(), 0.0, 1e-9);        // 途中で戻せば元の穴
	for (int32 I = 1; I <= 6; ++I)
	{
		const FTWGunEvents E = R.Pull();
		TW_CHECKF(E.Shots == 1 && !E.bDry && E.EjectSpent == 0, "i=%d", I);
		TW_NEAR(R.G.CylinderAngle(), 60.0 * I, 1e-9);
		TW_CHECK(R.G.CylinderAt(I % 6) == ETWRound::Spent && R.G.TotalRounds() == 6 - I);
	}
	TW_CHECK(!R.G.ReadyToFire());
	for (int32 I = 0; I < 3; ++I)
	{
		const FTWGunEvents E = R.Pull();
		TW_CHECK(E.bDry && E.Shots == 0);           // 引くたびに撃鉄は落ちる
	}
	TW_CHECK(R.Run(0.5, 1.0).bDry && !R.Run(0.5, 1.0).bDry);

	// 1 フレームで引き切っても同じ順に出る
	FRig F(RevolverCfg(), true);
	F.G.Tick(F.Dt, 1.0);
	TW_CHECK(F.G.Events.Shots == 1 && F.G.CylinderAt(1) == ETWRound::Spent);

	// 落ちる寸前で戻すと、次の引きは 1 つ飛ばす(実包は失わない)
	FRig S(RevolverCfg(), true);
	S.Run(0.1, 0.7);
	S.Run(0.1, 0.0);
	TW_CHECK(S.Pull().Shots == 1 && S.G.CylinderAt(1) == ETWRound::Live && S.G.CylinderAt(2) == ETWRound::Spent);

	// 撃発のあと浅く戻しただけの速い連射でも、撃鉄はその位置から起き直す
	FRig Q(RevolverCfg(), true);
	int32 Shots = 0;
	for (int32 I = 0; I < 6; ++I)
	{
		Shots += Q.Run(0.25, 0.8).Shots;
		Q.G.Tick(Q.Dt, 0.4);
		TW_NEAR(Q.G.Hammer(), 0.0, 1e-9);
	}
	TW_CHECK(Shots == 6);
}

TW_TEST(Gun_RevolverSingleAction)
{
	FRig R(RevolverCfg(), true);
	TW_CHECK(R.G.CockHammer() && !R.G.CockHammer() && R.Take().bHammer);
	R.Run(0.2);
	TW_NEAR(R.G.Hammer(), 1.0, 1e-9);
	TW_NEAR(R.G.CylinderAngle(), 60.0, 1e-9);
	TW_CHECK(R.Run(0.1, 0.34).Shots == 0);
	TW_CHECK(R.Run(0.1, 0.36).Shots == 1 && R.G.CylinderAt(1) == ETWRound::Spent);
	TW_CHECK(R.Run(0.1, 0.36).Shots == 0 && R.G.Hammer() <= 0.0);

	// 引き金に指を掛けたまま起こしても落ちない
	R.Run(0.3, 1.0);
	TW_REQUIRE(R.G.CockHammer());
	TW_CHECK(R.Run(0.3, 1.0).Shots == 0 && R.Run(0.3, 0.38).Shots == 0);
	TW_CHECK(R.Run(0.1, 0.2).bTriggerReset);
	TW_CHECK(R.Run(0.3, 0.4).Shots == 1);

	// 軽い引きで落ちたあと、指が最後まで引き切っても 2 発目は出ない
	FRig F(RevolverCfg(), true);
	F.G.CockHammer();
	int32 Shots = 0;
	for (double T = 0.0; T <= 1.0; T += 0.03)
	{
		Shots += F.Run(0.02, T).Shots;
	}
	Shots += F.Run(0.5, 1.0).Shots;
	Shots += F.Run(0.5, 0.3).Shots;
	Shots += F.Run(0.5, 1.0).Shots;
	TW_CHECK(Shots == 1);
	F.Run(0.05, 0.2);
	TW_CHECK(F.Run(0.3, 1.0).Shots == 1);

	// 引きかけで親指を使っても 1 穴しか進まない
	FRig H(RevolverCfg(), true);
	H.Run(0.1, 0.7);
	H.G.CockHammer();
	H.Run(0.1, 0.0);
	TW_NEAR(H.G.CylinderAngle(), 60.0, 1e-9);
	TW_CHECK(H.Run(0.1, 0.5).Shots == 1 && H.G.CylinderAt(1) == ETWRound::Spent);
}

TW_TEST(Gun_RevolverReload)
{
	FRig R(RevolverCfg(), true);
	int32 Live = -1;
	TW_CHECK(R.G.EjectCylinder(Live) == 0 && Live == 0 && !R.G.LoadCylinder() && !R.G.CloseCylinder());
	R.Pull();
	R.Pull();
	R.Pull();
	// 半分撃って開く。閉じ直せば残りを撃てる
	TW_CHECK(R.G.OpenCylinder() && !R.G.OpenCylinder() && R.G.IsCylinderOpen() && R.Take().bCylinderOpen);
	FTWGunEvents E = R.Pull();
	TW_CHECK(E.Shots == 0 && !E.bDry && R.G.Hammer() <= 0.0 && !R.G.CockHammer() && !R.G.ReadyToFire());
	TW_CHECK(!R.G.LoadCylinder());                  // 空薬莢が残っている穴には入らない
	TW_CHECK(!R.G.LoadCylinder(1) && !R.G.LoadCylinder(6) && !R.G.LoadCylinder(-7));
	TW_CHECK(R.G.CloseCylinder() && R.Take().bCylinderClose);
	TW_CHECK(R.Pull().Shots == 1);

	// 押し出すと残りの実包も落ちる
	R.G.OpenCylinder();
	TW_CHECK(R.G.EjectCylinder(Live) == 6 && Live == 2);
	E = R.Take();
	TW_CHECK(E.EjectLive == 2 && E.EjectSpent == 4 && R.G.TotalRounds() == 0);
	// 2 発だけ込めて閉じる: 次の引きから続けて出る
	TW_CHECK(R.G.LoadCylinder() && R.G.LoadCylinder() && R.G.CylinderAt(0) == ETWRound::Live && R.G.CylinderAt(1) == ETWRound::Live);
	R.G.CloseCylinder();
	TW_CHECK(R.G.ReadyToFire() && R.Pull().Shots == 1 && R.Pull().Shots == 1 && R.Pull().bDry);

	// 引いたまま開閉しても、起こしたまま開いても暴発しない
	FRig S(RevolverCfg(), true);
	S.Run(0.1, 0.7);
	S.G.OpenCylinder();
	S.G.CloseCylinder();
	TW_CHECK(S.Run(0.3, 1.0).Shots == 0);
	S.Run(0.1, 0.0);
	S.G.CockHammer();
	S.G.OpenCylinder();
	S.G.CloseCylinder();
	TW_CHECK(S.Run(0.3, 0.5).Shots == 0);
	S.Run(0.1, 0.0);
	TW_CHECK(S.Pull().Shots == 1);
}

TW_TEST(Gun_InitAndBadInput)
{
	FRig R(PistolCfg(), true);
	R.Pull();
	R.G.Init(R.G.Config(), true);                   // 自分の諸元で作り直す
	TW_CHECK(R.G.TotalRounds() == 18 && R.G.Events.Shots == 0 && R.G.Config().Capacity == 17);
	R.G.Tick(FMath::Sqrt(-1.0), FMath::Sqrt(-1.0));
	R.G.Tick(-1.0, 1.0e300);
	TW_CHECK(R.G.Events.Shots == 1 && FMath::IsFinite(R.G.ActionPos()));
	R.G.GrabAction(true);
	R.Run(0.2);
	R.G.PullAction(FMath::Sqrt(-1.0));
	TW_CHECK(FMath::IsFinite(R.G.ActionPos()));
	// 長い停止のあと、弾をまとめて吐かない
	FRig A(RifleCfg(), true);
	A.G.CycleSelector();
	A.G.Tick(10.0, 1.0);
	TW_CHECK(A.G.Events.Shots <= 4);
	// ひどい諸元でも割り算が壊れない
	FTWGunConfig Bad;
	Bad.Capacity = 0;
	Bad.Rpm = 0.0;
	Bad.ActionTravel = 0.0;
	Bad.LockPos = 0.0;
	Bad.CycleTime = 0.0;
	for (const ETWAction Kind : { ETWAction::Striker, ETWAction::Gas, ETWAction::Pump, ETWAction::Revolver })
	{
		Bad.Action = Kind;
		FRig B(Bad, true);
		B.Pull();
		B.Rack();
		TW_CHECK(FMath::IsFinite(B.G.ActionPos()) && FMath::IsFinite(B.G.CylinderAngle()) && FMath::IsFinite(B.G.ActionAlpha()));
	}
}

// ---------------------------------------------------------------- 反動・弾道

TW_TEST(Gun_RecoilPeaksAndSettles)
{
	const FTWGunConfig C = PistolCfg();
	double Peaks[2] = { 0.0, 0.0 };
	for (int32 Two = 0; Two < 2; ++Two)
	{
		FTWRandom Rng(7);
		FTWRecoil Fine;
		FTWRecoil Coarse;
		Fine.Kick(C, Two == 1, Rng);
		Coarse = Fine;
		const double First = Fine.Rot.Y;
		for (int32 I = 0; I < 1000; ++I)
		{
			Fine.Tick(0.001, C.Recover);
			Peaks[Two] = FMath::Max(Peaks[Two], Fine.Rot.Y);
			TW_CHECK(Fine.Pos.X <= 1e-9 && Fine.Rot.Y >= -1e-9);          // 行き過ぎない
		}
		for (int32 I = 0; I < 20; ++I)
		{
			Coarse.Tick(0.05, C.Recover);
		}
		TW_NEAR(Fine.Rot, Coarse.Rot, 1e-9);        // フレームレートに依らない
		TW_NEAR(Fine.Pos, Coarse.Pos, 1e-9);
		TW_CHECK(First > 0.4 * Peaks[Two] && Fine.Rot.Size() < 0.001 && Fine.Pos.Size() < 0.001);
	}
	TW_CHECK(Peaks[0] > 0.88 * C.KickPitch && Peaks[0] < 1.12 * C.KickPitch);
	TW_NEAR(Peaks[1] / Peaks[0], C.TwoHandMul, 1e-6);

	// 全自動を続けても頭打ちになる
	FTWRandom Rng(3);
	FTWRecoil R;
	double Highest = 0.0;
	for (int32 I = 0; I < 720; ++I)
	{
		if (I % 6 == 0)
		{
			R.Kick(C, false, Rng);
		}
		R.Tick(1.0 / 72.0, C.Recover);
		Highest = FMath::Max(Highest, R.Rot.Y);
	}
	TW_CHECKF(Highest < 2.5 * C.KickPitch, "highest=%g", Highest);
	for (int32 I = 0; I < 5000; ++I)
	{
		R.Kick(C, false, Rng);
	}
	R.Tick(0.03, C.Recover);
	TW_CHECK(FMath::Abs(R.Rot.Y) < 8.0 * C.KickPitch && FMath::Abs(R.Pos.X) < 8.0 * C.KickBack);
}

TW_TEST(Gun_DamageAndSpread)
{
	FTWGunConfig C;
	TW_NEAR(TWDamageAt(C, 0.0), 34.0, 1e-12);
	TW_NEAR(TWDamageAt(C, 2500.0), 34.0, 1e-12);
	TW_NEAR(TWDamageAt(C, 4750.0), 34.0 * 0.725, 1e-9);
	TW_NEAR(TWDamageAt(C, 1.0e6), 34.0 * 0.45, 1e-9);
	C.FalloffEnd = C.FalloffStart;
	TW_NEAR(TWDamageAt(C, 2500.0), 34.0, 1e-12);
	TW_NEAR(TWDamageAt(C, 2500.1), 34.0 * 0.45, 1e-9);

	FTWRandom Rng(11);
	for (const FVector& Dir : { FVector(1, 0, 0), FVector(0, 0, 1), FVector(0, 0, -5), FVector(1, 2, 3), FVector(0, 0, 0) })
	{
		const FVector Axis = Dir.GetSafeNormal(1e-8, FVector::ForwardVector);
		const double CosLimit = FMath::Cos(FMath::DegreesToRadians(2.6));
		int32 Inner = 0;
		FVector Sum = FVector::ZeroVector;
		const int32 Count = 20000;
		for (int32 I = 0; I < Count; ++I)
		{
			const FVector S = TWSpreadDir(Dir, 2.6, Rng);
			TW_CHECK(S.IsNormalized() && FVector::DotProduct(S, Axis) >= CosLimit - 1e-12);
			Inner += FVector::DotProduct(S, Axis) > FMath::Cos(FMath::DegreesToRadians(1.3)) ? 1 : 0;
			Sum += S;
		}
		TW_NEAR(static_cast<double>(Inner) / Count, 0.25, 0.015);          // 面積に比例
		TW_NEAR(Sum / Count, Axis, 0.002);
		TW_NEAR(TWSpreadDir(Dir, 0.0, Rng), Axis, 1e-9);
	}
}

// ---------------------------------------------------------------- 手

TW_TEST(Hand_TwoHandAim)
{
	FTWRandom Rng(21);
	const FVector Support(28.0, 0.5, 4.0);
	bool bValid = false;
	for (int32 I = 0; I < 3000; ++I)
	{
		const FQuat Main = FRotator(Rng.Range(-89.0, 89.0), Rng.Range(-180.0, 180.0), Rng.Range(-180.0, 180.0)).Quaternion();
		const FVector At(Rng.Range(-500.0, 500.0), Rng.Range(-500.0, 500.0), Rng.Range(0.0, 300.0));
		// 支え手が決まりの位置にあれば、主手の向きそのもの
		FQuat Out = TWTwoHandAim(At, Main, At + Main.RotateVector(Support), Support, 45.0, bValid);
		TW_CHECK(bValid);
		TW_NEAR(Out, Main, 1e-6);
		// ずらせば、握り→支えの線が必ず支え手を通る。上方向は主手に最も近い
		const FVector Shift(Rng.Range(-8.0, 8.0), Rng.Range(-8.0, 8.0), Rng.Range(-8.0, 8.0));
		const FVector Off = At + Main.RotateVector(Support + Shift);
		Out = TWTwoHandAim(At, Main, Off, Support, 60.0, bValid);
		TW_REQUIRE(bValid && Out.IsNormalized());
		const FVector Line = (Off - At).GetSafeNormal();
		TW_NEAR(Out.RotateVector(Support).GetSafeNormal(), Line, 1e-6);
		const double Best = FVector::DotProduct(Out.GetAxisZ(), Main.GetAxisZ());
		TW_CHECK(Best >= FVector::DotProduct((FQuat(Line, 0.02) * Out).GetAxisZ(), Main.GetAxisZ()));
		TW_CHECK(Best >= FVector::DotProduct((FQuat(Line, -0.02) * Out).GetAxisZ(), Main.GetAxisZ()));
	}
	// 主手をひねれば銃も傾く
	const FQuat Rolled = FRotator(0.0, 0.0, 35.0).Quaternion();
	const FQuat Out = TWTwoHandAim(FVector::ZeroVector, Rolled, FVector(30, 0, 5), FVector(30, 0, 0), 45.0, bValid);
	TW_CHECK(bValid);
	TW_NEAR(Out.Rotator().Roll, 35.0, 0.5);
	TW_NEAR(Out.Rotator().Pitch, FMath::RadiansToDegrees(FMath::Atan2(5.0, 30.0)), 1e-6);
	// 支え手が離れ過ぎたら主手のまま
	const FQuat Same = TWTwoHandAim(FVector::ZeroVector, Rolled, FVector(20, 30, 0), FVector(30, 0, 0), 45.0, bValid);
	TW_CHECK(!bValid);
	TW_NEAR(Same, Rolled, 0.0);
	for (const FVector& Off : { FVector(0, 0, 0), FVector(1, 0, 0), FVector(-30, 0, 0) })
	{
		TW_CHECK(!TWTwoHandAim(FVector::ZeroVector, Rolled, Off, FVector(30, 0, 0), 180.0, bValid).ContainsNaN() && !bValid);
	}
	TWTwoHandAim(FVector::ZeroVector, Rolled, FVector(30, 0, 0), FVector::ZeroVector, 45.0, bValid);
	TW_CHECK(!bValid);
}

TW_TEST(Hand_ThrowVelocity)
{
	FTWRandom Rng(5);
	FTWThrowTracker Track;
	Track.Reset();
	TW_NEAR(Track.Velocity(), FVector::ZeroVector, 0.0);
	TW_NEAR(Track.AngularVelocity(), FVector::ZeroVector, 0.0);
	const FVector V(620.0, -180.0, 340.0);
	const FVector Spin(3.0, -14.0, 20.0);
	const auto Feed = [&](double Fps, double Noise, int32 BadAgo)
	{
		Track.Reset();
		for (int32 I = 0; I < 40; ++I)
		{
			const double Time = I / Fps;
			const FVector Jitter(Rng.Range(-Noise, Noise), Rng.Range(-Noise, Noise), Rng.Range(-Noise, Noise));
			const bool bBad = I == 39 - BadAgo;
			const FQuat Turn = FQuat(Spin.GetSafeNormal(), Spin.Size() * Time) * FRotator(20, 30, 40).Quaternion();
			Track.Push(1.0 / Fps, FVector(100, 50, 120) + V * Time + Jitter + (bBad ? FVector(-22, 9, 14) : FVector::ZeroVector),
				bBad ? Turn * FQuat(FVector(0, 1, 0), 0.7) : Turn);
		}
	};
	for (const double Fps : { 120.0, 90.0, 72.0, 45.0 })
	{
		Feed(Fps, 0.0, -1);
		TW_NEAR(Track.Velocity(), V, 1e-6);
		TW_NEAR(Track.AngularVelocity(), Spin, 1e-6);
		double Worst = 0.0;
		for (int32 I = 0; I < 300; ++I)
		{
			Feed(Fps, 0.25, -1);
			Worst = FMath::Max(Worst, (Track.Velocity() - V).Size());
		}
		TW_CHECKF(Worst < 0.06 * V.Size(), "fps=%g worst=%g", Fps, Worst);
		// どの標本が飛んでも(離す瞬間でも)引きずられない
		for (int32 Ago = 0; Ago < 5; ++Ago)
		{
			Feed(Fps, 0.1, Ago);
			TW_CHECKF((Track.Velocity() - V).Size() < 0.09 * V.Size(), "fps=%g ago=%d off=%g", Fps, Ago, (Track.Velocity() - V).Size());
			TW_CHECKF((Track.AngularVelocity() - Spin).Size() < 0.15 * Spin.Size(), "fps=%g ago=%d off=%g", Fps, Ago, (Track.AngularVelocity() - Spin).Size());
		}
	}
	// 振りの加速は飛びとみなさない: 直線の当てはめと同じ答えになる
	Track.Reset();
	for (int32 I = 0; I < 12; ++I)
	{
		const double Time = I / 72.0;
		Track.Push(1.0 / 72.0, FVector(0.5 * 4000.0 * Time * Time, 0, 0), FQuat::Identity);
	}
	const double End = 4000.0 * 11.0 / 72.0;
	TW_CHECKF(Track.Velocity().X > End - 4000.0 * 0.045 && Track.Velocity().X < End, "v=%g end=%g", Track.Velocity().X, End);
	// 同じ時刻の標本、NaN、少ない標本
	Track.Reset();
	Track.Push(0.0, FVector(1, 2, 3), FQuat::Identity);
	Track.Push(0.0, FVector(4, 5, 6), FQuat::Identity);
	TW_CHECK(Track.Count == 1);
	Track.Push(0.0125, FVector(FMath::Sqrt(-1.0), 0, 0), FQuat::Identity);
	Track.Push(0.01, FVector(5, 5, 6), FQuat::Identity);
	TW_NEAR(Track.Velocity(), FVector(100, 0, 0), 1e-6);
	Track.Push(0.01, FVector(40, 5, 6), FQuat::Identity);
	Track.Push(0.0, FVector(6, 5, 6), FQuat::Identity);
	TW_CHECK(Track.Count == 3);
	TW_NEAR(Track.Velocity(), FVector(100, 0, 0), 1e-6);
}

TW_TEST(Hand_BladeClassification)
{
	const FVector Blade(1, 0, 0);
	const FVector Edge(0, 0, -1);
	double Power = -1.0;
	TW_CHECK(TWClassifyBlade(FVector(380, 0, 0), Blade, Edge, Power) == ETWBladeHit::Stab);
	TW_NEAR(Power, 1.0, 1e-9);
	TW_CHECK(TWClassifyBlade(FVector(0, 0, -500), Blade, Edge, Power) == ETWBladeHit::Slash);
	TW_NEAR(Power, 1.0, 1e-9);
	TW_CHECK(TWClassifyBlade(FVector(0, 0, -5000), Blade, Edge, Power) == ETWBladeHit::Slash);
	TW_NEAR(Power, 2.0, 1e-9);
	TW_CHECK(TWClassifyBlade(FVector(0, 0, 500), Blade, Edge, Power) == ETWBladeHit::None);      // 峰打ち
	TW_NEAR(Power, 0.0, 0.0);
	TW_CHECK(TWClassifyBlade(FVector(0, 500, 0), Blade, Edge, Power) == ETWBladeHit::None);      // 平打ち
	TW_CHECK(TWClassifyBlade(FVector(-500, 0, 0), Blade, Edge, Power) == ETWBladeHit::None);     // 引き
	TW_CHECK(TWClassifyBlade(FVector(0, 0, -255), Blade, Edge, Power) == ETWBladeHit::None);
	TW_CHECK(TWClassifyBlade(FVector(215, 0, 0), Blade, Edge, Power) == ETWBladeHit::None);
	TW_CHECK(TWClassifyBlade(FVector::ZeroVector, Blade, Edge, Power) == ETWBladeHit::None);
	const auto At = [&](double Degrees, double Speed)
	{
		const double A = FMath::DegreesToRadians(Degrees);
		return TWClassifyBlade(FVector(FMath::Cos(A), 0.0, -FMath::Sin(A)) * Speed, Blade, Edge, Power);
	};
	TW_CHECK(At(31.5, 400.0) == ETWBladeHit::Stab && At(33.0, 400.0) == ETWBladeHit::None && At(46.0, 400.0) == ETWBladeHit::Slash);
	TW_CHECK(At(134.0, 400.0) == ETWBladeHit::Slash && At(136.0, 400.0) == ETWBladeHit::None);
}

TW_TEST(Hand_MagazineSeating)
{
	FTWMagSeat Seat;
	const FVector Mouth(10, 20, 100);
	const FVector Dir = FVector(0.2, 0.0, 1.0).GetSafeNormal();
	const FVector Side(0, 1, 0);
	TW_NEAR(Seat.Update(Mouth, Dir, Mouth - Dir * 7.5, Dir), 0.0, 0.0);
	TW_CHECK(!Seat.bCaptured);
	TW_CHECK(Seat.Update(Mouth, Dir, Mouth - Dir * 6.0, -Dir) <= 0.0 && !Seat.bCaptured);        // 逆さま
	TW_CHECK(Seat.Update(Mouth, Dir, Mouth - Dir * 6.0, Dir.RotateAngleAxis(43.0, Side)) <= 0.0 && !Seat.bCaptured);
	TW_CHECK(Seat.Update(Mouth, Dir, Mouth - Dir * 6.0, Dir.RotateAngleAxis(41.0, Side)) <= 0.0 && Seat.bCaptured);
	double Last = 0.0;
	for (double S = -6.0; S <= 7.05; S += 0.25)
	{
		const double Alpha = Seat.Update(Mouth, Dir, Mouth + Dir * S + Side * 2.0, Dir);
		TW_CHECK(Seat.bCaptured && Alpha >= Last && Alpha <= 1.0);
		TW_NEAR(Alpha, FMath::Clamp(S / 7.0, 0.0, 1.0), 1e-9);
		Last = Alpha;
	}
	TW_NEAR(Last, 1.0, 1e-9);
	TW_CHECK(Seat.Update(Mouth, Dir, Mouth + Dir * 30.0, Dir) >= 1.0 && Seat.bCaptured);          // 勢い余っても装着
	TW_NEAR(Seat.Update(Mouth, Dir, Mouth + Dir * 3.5, Dir), 0.5, 1e-9);                          // 途中で戻せる
	Seat.Update(Mouth, Dir, Mouth - Dir * 9.7, Dir);
	TW_CHECK(Seat.bCaptured);
	TW_CHECK(Seat.Update(Mouth, Dir, Mouth - Dir * 9.9, Dir) <= 0.0 && !Seat.bCaptured);
	Seat.Update(Mouth, Dir, Mouth, Dir);
	TW_CHECK(Seat.bCaptured);
	Seat.Update(Mouth, Dir, Mouth + Dir * 3.0 + Side * 9.9, Dir);
	TW_CHECK(!Seat.bCaptured);
}
