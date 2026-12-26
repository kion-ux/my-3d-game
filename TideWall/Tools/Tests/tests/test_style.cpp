// TW_NEEDS: Director Focus Gun HandMath Brain Limbs Nav
// 爽快さの部品: 集中のゲージ、技名、倒し方の変化、溜め撃ち、曲がる弾、刃と弾、大振り
#include <cstdio>
#include <cstring>

#include "Core/TWDirector.h"
#include "Core/TWFocus.h"
#include "Core/TWGun.h"
#include "Core/TWHandMath.h"
#include "test_framework.h"

namespace
{
	const double Rates[] = { 1.0 / 30.0, 1.0 / 72.0, 1.0 / 120.0 };

	FTWKill Make(uint32 Style, uint32 Weapon = 1, double SinceDraw = 1e9)
	{
		FTWKill K;
		K.Style = Style;
		K.Weapon = Weapon;
		K.SinceDraw = SinceDraw;
		return K;
	}
	/** まっさらな採点係に 1 回だけ倒させたときの技名 */
	ETWTrick Once(const FTWKill& K)
	{
		FTWDirector D;
		D.Init(1, 1);
		return D.AddKill(K).Trick;
	}
	FTWGunConfig Coil()
	{
		FTWGunConfig C;
		C.Action = ETWAction::Gas;
		C.Capacity = 6;
		C.Rpm = 110.0;
		C.ActionTravel = C.LockPos = 7.0;
		C.CycleTime = 0.2;
		C.ChargeTime = 0.38;
		return C;
	}
}

// ---------------------------------------------------------------- 集中

TW_TEST(Style_Focus_Timing)
{
	for (const double Dt : Rates)
	{
		FTWFocus F;
		F.Init(false);
		TW_NEAR(F.Meter, 50.0, 1e-9);
		F.Meter = 24.9;
		TW_CHECK(!F.Toggle());
		F.Tick(Dt);
		TW_CHECK(F.Events.bDenied && !F.bOn && F.Scale == 1.0);
		F.Meter = 50.0;
		TW_CHECK(F.Toggle());
		double T = 0.0, InAt = -1.0;
		while (F.bOn && T < 5.0)
		{
			F.Tick(Dt);
			T += Dt;
			TW_CHECK(F.Scale >= 0.28 - 1e-9 && F.Scale <= 1.0);
			InAt = InAt < 0.0 && F.Scale < 0.281 ? T : InAt;
		}
		TW_NEAR(T, 50.0 / 22.0, Dt + 1e-6);              // 毎秒 22 減る
		TW_NEAR(InAt, 0.12, Dt + 1e-6);
		TW_CHECK(F.Meter == 0.0);
		double Out = 0.0;
		while (F.Scale < 0.9999 && Out < 1.0)
		{
			F.Tick(Dt);
			Out += Dt;
		}
		TW_NEAR(Out, 0.25, 2.0 * Dt + 1e-6);
		TW_NEAR(F.Gravity(), 1.0, 1e-3);

		// すぐ切っても 0.4 秒は続く
		F.Meter = 100.0;
		TW_CHECK(F.Toggle() && F.Toggle() && F.bOn);
		for (T = 0.0; F.bOn && T < 3.0; T += Dt) { F.Tick(Dt); }
		TW_NEAR(T, 0.4, Dt + 1e-6);
		TW_CHECK(F.Meter > 100.0 - 22.0 * (0.4 + Dt) - 1e-6);
	}
	FTWFocus Easy;
	Easy.Init(true);
	TW_CHECK(Easy.Drain == 16.0);
}

TW_TEST(Style_Focus_Dodge)
{
	for (const double Dt : Rates)
	{
		FTWFocus F;
		F.Init(false);
		F.Meter = 0.0;
		TW_CHECK(F.TriggerDodge() && !F.TriggerDodge());
		double T = 0.0;
		for (; F.bOn && T < 3.0; T += Dt) { F.Tick(Dt); TW_CHECK(F.Meter == 0.0); }
		TW_NEAR(T, 0.9, Dt + 1e-6);
		while (!F.TriggerDodge() && T < 5.0) { F.Tick(Dt); T += Dt; }
		TW_NEAR(T, 2.5, Dt + 1e-6);
		// 無料の間に押すと、ゲージを使う集中へ引き継ぐ
		TW_CHECK(!F.Toggle());
		F.Gain(40.0);
		TW_CHECK(F.Toggle());
		for (T = 0.0; F.bOn && T < 6.0; T += Dt) { F.Tick(Dt); }
		TW_NEAR(T, 0.9 + 40.0 / 22.0, 2.0 * Dt);
	}
}

TW_TEST(Style_Focus_Bounds)
{
	FTWRandom Rng(5);
	FTWFocus F;
	F.Init(false);
	for (int32 I = 0; I < 200000; ++I)
	{
		switch (Rng.Index(12))
		{
		case 0: F.Gain(Rng.Range(-20.0, 60.0)); break;
		case 1: F.Toggle(); break;
		case 2: F.TriggerDodge(); break;
		case 3: if (Rng.Index(50) == 0) { F.Cancel(); TW_CHECK(F.Scale == 1.0 && !F.bOn); } break;
		case 4: F.Gain(NAN); break;
		default: break;
		}
		const double Was = F.Scale;
		const double Dt = Rng.Index(100) == 0 ? (Rng.Index(2) ? NAN : -1.0) : Rng.Range(0.0, 0.03);
		F.Tick(Dt);
		TW_CHECK(F.Meter >= 0.0 && F.Meter <= 100.0);
		TW_CHECK(F.Scale >= F.SlowScale - 1e-12 && F.Scale <= 1.0 && F.Gravity() >= 0.45 - 1e-12 && F.Gravity() <= 1.0);
		TW_CHECK(FMath::Abs(F.Scale - Was) < 0.3);      // 飛ばない
	}
	F.Cancel();
	TW_CHECK(F.Meter01() <= 1.0 && F.Alpha() == 0.0);
}

TW_TEST(Style_Focus_Graze)
{
	FTWRandom Rng(9);
	for (const double Dt : Rates)
	{
		int32 Miss = 0;
		for (int32 I = 0; I < 3000; ++I)
		{
			// 頭上 170 cm・胸 120 cm の人が動き、弾が距離 Off で通り過ぎる
			const double Off = Rng.Range(5.0, 140.0);
			const FVector V(Rng.Range(-900.0, 900.0), Rng.Range(-900.0, 900.0), Rng.Range(-300.0, 300.0));
			const FVector Shot = FVector(Rng.Range(-1.0, 1.0), Rng.Range(-1.0, 1.0), 0.0).GetSafeNormal() * 2600.0;
			const FVector Rel = Shot - TWHorizontal(V);
			const FVector Side = FVector(-Rel.Y, Rel.X, 0.0).GetSafeNormal();
			const double T0 = Rng.Range(-0.4, -0.2);
			int32 Hits = 0;
			for (double T = T0; T < 0.3; T += Dt)
			{
				const auto Body = [&](double At) { return V * At; };
				const auto Bolt = [&](double At) { return Body(0.0) + Side * Off + FVector(0.0, 0.0, 145.0) + FVector(Shot.X, Shot.Y, V.Z) * At; };
				const FVector Lo(0.0, 0.0, 120.0), Hi(0.0, 0.0, 170.0);
				Hits += TWBoltGrazed(Bolt(T), Bolt(T + Dt), Body(T) + Lo, Body(T) + Hi, Body(T + Dt) + Lo, Body(T + Dt) + Hi) ? 1 : 0;
			}
			TW_CHECK(Hits <= 1);
			Miss += Hits != (Off <= 70.0 ? 1 : 0) && FMath::Abs(Off - 70.0) > 1.5 ? 1 : 0;
		}
		TW_CHECKF(Miss == 0, "%d", Miss);
	}
}

// ---------------------------------------------------------------- 技名・段位・変化

TW_TEST(Style_TrickTable)
{
	using namespace ETWStyle;
	const struct { FTWKill K; ETWTrick Want; const char* Name; } Rows[] = {
		{ Make(None), ETWTrick::None, "" },
		{ Make(Weak | Air), ETWTrick::None, "" },
		{ Make(Deflect | Air | Focus), ETWTrick::SwallowReturn, "燕返し" },
		{ Make(Kick | Hooked | Air | Fast), ETWTrick::HookKick, "鉤蹴り" },
		{ Make(Pierce | Dash | Weak), ETWTrick::Skewer, "貫き" },
		{ Make(Blade | WallRun, 2, 0.5), ETWTrick::QuickDraw, "居合" },
		{ Make(Blade | WallRun | Fast, 2, 0.7), ETWTrick::WallSlash, "壁走り斬り" },
		{ Make(Blade | Dash | Air | Fast), ETWTrick::Lightning, "紫電" },
		{ Make(Dash | Weak | Air), ETWTrick::SkyShot, "天翔撃ち" },
		{ Make(Blade | Thrown | Air, 2, 0.2), ETWTrick::FlyingEdge, "飛燕刃" },
		{ Make(Slide | Fast), ETWTrick::SlideShot, "滑走撃ち" },
		{ Make(Zip | Air), ETWTrick::ZipShot, "索道撃ち" },
		{ Make(Zip | Air | Blast), ETWTrick::None, "" },
		{ Make(Hooked | Weak | Air), ETWTrick::PendulumShot, "振り子撃ち" },
		{ Make(Blade | Fast), ETWTrick::GaleSlash, "疾風斬り" },
	};
	for (const auto& Row : Rows)
	{
		const ETWTrick Got = Once(Row.K);
		TW_CHECKF(Got == Row.Want, "0x%x %s != %s", Row.K.Style, TCHAR_TO_UTF8(TWTrickName(Got)), Row.Name);
		TW_CHECK(std::strcmp(TCHAR_TO_UTF8(TWTrickName(Row.Want)), Row.Name) == 0);
	}
	for (int32 I = 1; I < static_cast<int32>(ETWTrick::Count); ++I)
	{
		TW_CHECK(TWTrickName(static_cast<ETWTrick>(I))[0] != 0);
	}
	TW_CHECK(TWTrickName(ETWTrick::Count)[0] == 0);

	TArray<FTWSpawnRequest> Spawns;
	FTWDirector D;
	D.Init(1, 1);
	// 渦潮: 同じ渦で 2 体目から。間が空けば別の渦
	FTWKill Vortex = Make(Blast);
	Vortex.bVortex = true;
	TW_CHECK(D.AddKill(Vortex).Trick == ETWTrick::None);
	TW_CHECK(D.AddKill(Vortex).Trick == ETWTrick::Whirlpool);
	D.Tick(3.0, false, Spawns);
	TW_CHECK(D.AddKill(Vortex).Trick == ETWTrick::None);
	// 静中動: 1 回の集中で 3 体
	D.Init(1, 1);
	TW_CHECK(D.AddKill(Make(Focus)).Trick == ETWTrick::None && D.AddKill(Make(Focus)).Trick == ETWTrick::None);
	D.NotifyFocus();
	TW_CHECK(D.AddKill(Make(Focus)).Trick == ETWTrick::None && D.AddKill(Make(Focus)).Trick == ETWTrick::None);
	TW_CHECK(D.AddKill(Make(Focus)).Trick == ETWTrick::StillWater);
	// 空中三連: 着地で数え直し
	D.Init(1, 1);
	D.AddKill(Make(Air));
	D.AddKill(Make(WallRun));
	D.NotifyLanded();
	TW_CHECK(D.AddKill(Make(Air)).Trick == ETWTrick::None && D.AddKill(Make(WallRun)).Trick == ETWTrick::None);
	TW_CHECK(D.AddKill(Make(Air | Fast)).Trick == ETWTrick::AirTriple);
	TW_CHECK(D.AddKill(Make(None)).Trick == ETWTrick::None);

	TW_CHECK(TWRankLetter(-3)[0] == 'D' && TWRankLetter(5)[1] == 'S' && TWRankLetter(99)[1] == 'S' && TWRankLetter(4)[1] == 0);
	TW_CHECK(std::strcmp(TCHAR_TO_UTF8(TWRankName(5)), "天翔") == 0);
}

TW_TEST(Style_Variety)
{
	using namespace ETWStyle;
	TArray<FTWSpawnRequest> Spawns;
	FTWDirector D;
	D.Init(1, 1);
	const double Want[] = { 1.0, 0.6, 0.35, 0.2, 0.2, 0.2 };
	for (const double W : Want)
	{
		TW_NEAR(D.AddKill(Make(Weak, 7)).Variety, W, 1e-12);
	}
	TW_NEAR(D.AddKill(Make(Weak, 8)).Variety, 1.0, 1e-12);         // 武器が違えば別の倒し方
	TW_NEAR(D.AddKill(Make(Weak | Fast, 7)).Variety, 1.0, 1e-12);  // 技が違っても
	TW_NEAR(D.AddKill(Make(Weak, 7)).Variety, 0.35, 1e-12);
	D.AddKill(Make(Blade, 1)); D.AddKill(Make(Kick, 2)); D.AddKill(Make(Zip, 3)); D.AddKill(Make(Slide, 4));
	TW_NEAR(D.AddKill(Make(Weak, 7)).Variety, 1.0, 1e-12);         // 4 回前より昔は忘れる

	// 同じ撃ち方の繰り返しより、混ぜたほうがずっと早く上がる
	FTWDirector Same, Mixed;
	Same.Init(1, 1);
	Mixed.Init(1, 1);
	const uint32 Mix[] = { Weak | Air, Blade | Dash | Air, Kick | Hooked, Thrown | Air, Slide | Weak, Deflect | Focus };
	int32 At = 0;
	for (int32 I = 0; I < 6; ++I)
	{
		Same.AddKill(Make(Weak | Air, 1));
		Mixed.AddKill(Make(Mix[I], 1 + I % 4));
		At = At == 0 && Mixed.Rank() == 5 ? I + 1 : At;
	}
	std::printf("    6 体の後のゲージ: 同じ撃ち方 %.2f (%s), 混ぜる %.2f (%s), SS まで %d 体\n", Same.StyleMeter, TCHAR_TO_UTF8(TWRankLetter(Same.Rank())), Mixed.StyleMeter, TCHAR_TO_UTF8(TWRankLetter(Mixed.Rank())), At);
	TW_CHECK(Same.Rank() <= 3 && Mixed.Rank() == 5 && Mixed.StyleMeter <= 6.0);

	// 持ち替え
	D.Init(1, 1);
	TW_CHECK(D.AddKill(Make(Weak, 1, 1.4)).bSwitch);
	TW_CHECK(!D.AddKill(Make(Weak, 1)).bSwitch);
	TW_CHECK(D.AddKill(Make(Weak, 2)).bSwitch);                    // 両手の武器を続けて使う
	D.Tick(2.0, false, Spawns);
	TW_CHECK(!D.AddKill(Make(Weak, 1)).bSwitch);
	D.Init(1, 1);
	D.AddKill(Make(Weak, 1, 1.0));
	TW_NEAR(D.StyleMeter, 0.45 * 1.25, 1e-9);

	// 褒美: A 以上で体力、毎回の集中ゲージ
	D.Init(1, 1);
	D.StyleMeter = 2.9;
	FTWScoreEvent E = D.AddKill(Make(Weak | Air, 1));
	TW_CHECK(E.Heal == 0 && E.bRankUp && E.Rank == 3 && E.Focus == 12.0);
	E = D.AddKill(Make(Weak | Air, 1));
	TW_CHECK(E.Heal == 8);

	// 速く動いている間は冷めにくく、高い段位は早く冷める
	const auto Fade = [&](double Meter, double Speed)
	{
		D.Init(1, 1);
		D.AddFlow(Meter);
		D.PlayerSpeed = Speed;
		D.Tick(3.0, false, Spawns);
		D.Tick(0.5, false, Spawns);
		return Meter - D.StyleMeter;
	};
	TW_NEAR(Fade(2.5, 0.0), 0.06, 1e-9);
	TW_NEAR(Fade(2.5, 900.0), 0.036, 1e-9);
	TW_NEAR(Fade(5.9, 0.0), 0.12, 1e-9);
	TW_NEAR(Fade(9.0, 0.0), 3.12, 1e-9);                            // 6 で頭打ち
	D.StyleMeter = 5.25;
	TW_NEAR(D.RankAlpha(), 0.25, 1e-9);
	D.StyleMeter = 6.0;
	TW_CHECK(D.Rank() == 5 && D.RankAlpha() == 1.0);
}

// ---------------------------------------------------------------- 銃

TW_TEST(Style_Gun_Charge)
{
	for (const double Dt : { 1.0 / 20.0, 1.0 / 30.0, 1.0 / 72.0, 1.0 / 120.0 })
	{
		FTWGun G;
		G.Init(Coil(), true);
		TW_CHECK(G.Charge01() == 0.0);
		double T = 0.0, Last = -1.0;
		while (G.Events.Shots == 0 && T < 2.0)
		{
			G.Tick(Dt, 1.0);
			T += Dt;
			TW_CHECK(G.Events.Shots > 0 || G.Charge01() > Last);
			Last = G.Charge01();
		}
		TW_CHECKF(T >= 0.38 - 1e-9 && T < 0.38 + Dt + 1e-6, "Dt=%f T=%f", Dt, T);
		TW_CHECK(G.Events.bChargeStart && !G.Events.bChargeCancel && G.Charge01() == 0.0);
		// 引いたままでは次を溜めない
		G.Events.Clear();
		for (T = 0.0; T < 1.5; T += Dt) { G.Tick(Dt, 1.0); TW_CHECK(!G.IsCharging()); }
		TW_CHECK(G.Events.Shots == 0 && G.Events.EjectSpent == 1 && G.TotalRounds() == 6);
		// 戻すと溜め直し
		for (int32 Pull = 0; Pull < 3; ++Pull)
		{
			G.Tick(Dt, 0.0);
			G.Events.Clear();
			for (T = 0.0; T < 0.3; T += Dt) { G.Tick(Dt, 1.0); }
			TW_CHECK(G.IsCharging() && G.Events.Shots == 0);
			G.Tick(Dt, 0.5);                                        // 指の震えでは切れない
			TW_CHECK(G.IsCharging() || Dt > 0.04);
			if (G.IsCharging())
			{
				G.Tick(Dt, 0.1);
				TW_CHECK(!G.IsCharging() && G.Events.bChargeCancel && G.Events.Shots == 0);
			}
		}
	}
	// 溜めている間に遊底を掴む・弾が無いときは溜めずに空撃ち
	FTWGun G;
	G.Init(Coil(), true);
	G.Tick(0.1, 1.0);
	TW_CHECK(G.IsCharging());
	G.GrabAction(true);
	G.Tick(0.01, 1.0);
	TW_CHECK(!G.IsCharging() && G.Events.bChargeCancel);
	G.GrabAction(false);
	G.Tick(1.0, 1.0);
	G.Tick(1.0, 1.0);
	TW_CHECK(G.Events.Shots == 0);
	int32 Shots = 0;
	for (int32 I = 0; I < 9; ++I)
	{
		G.Tick(0.05, 0.0);
		for (int32 J = 0; J < 60; ++J) { G.Tick(0.02, 1.0); }
	}
	Shots = G.Events.Shots;
	TW_CHECKF(Shots == 7, "%d", Shots);
	TW_CHECK(G.IsLocked() && G.Charge01() == 0.0);

	// ふつうの銃は今までどおり
	FTWGunConfig Plain;
	FTWGun P;
	P.Init(Plain, true);
	P.Tick(0.01, 1.0);
	TW_CHECK(P.Events.Shots == 1 && !P.Events.bChargeStart && P.Charge01() == 0.0);

	// 薬莢の無い弾
	FTWGunConfig H5;
	H5.Capacity = 40;
	H5.bHasAuto = true;
	H5.Rpm = 1080.0;
	H5.CycleTime = 0.03;
	H5.bCaseless = true;
	P.Init(H5, true);
	P.CycleSelector();
	double T = 0.0;
	while (!P.IsLocked() && T < 5.0) { P.Tick(1.0 / 72.0, 1.0); T += 1.0 / 72.0; }
	TW_CHECK(P.Events.Shots == 41 && P.Events.EjectSpent == 0 && P.Events.EjectLive == 0 && P.Chamber() == ETWRound::None);
	TW_NEAR(T, 40.0 * 60.0 / 1080.0, 0.06);
}

TW_TEST(Style_Gun_SmartAim)
{
	TArray<FTWSmartTarget> List;
	const auto Add = [&](double X, double Deg, int32 Id)
	{
		FTWSmartTarget T;
		T.Pos = FVector(X * FMath::Cos(FMath::DegreesToRadians(Deg)), X * FMath::Sin(FMath::DegreesToRadians(Deg)), 0.0);
		T.Id = Id;
		List.Add(T);
	};
	const FVector Fwd = FVector::ForwardVector;
	const auto Open = [](int32) { return true; };
	FVector Out;
	TW_CHECK(TWSmartAim(FVector::ZeroVector, Fwd, List, 5.0, 4500.0, INDEX_NONE, Open, Out) == INDEX_NONE && Out == Fwd);
	Add(2000.0, 4.0, 10);
	Add(3000.0, -2.0, 11);
	Add(1000.0, 7.0, 12);
	Add(5000.0, 0.5, 13);
	TW_CHECK(TWSmartAim(FVector::ZeroVector, Fwd * 3.0, List, 5.0, 4500.0, INDEX_NONE, Open, Out) == 1);
	TW_NEAR(Out, List[1].Pos.GetSafeNormal(), 1e-9);
	// 壁の向こうは飛ばして次へ
	int32 Asked = 0;
	TW_CHECK(TWSmartAim(FVector::ZeroVector, Fwd, List, 5.0, 4500.0, INDEX_NONE, [&](int32 I) { ++Asked; return I != 1; }, Out) == 0);
	TW_CHECK(Asked == 2);
	Asked = 0;
	TW_CHECK(TWSmartAim(FVector::ZeroVector, Fwd, List, 5.0, 4500.0, INDEX_NONE, [&](int32) { ++Asked; return false; }, Out) == INDEX_NONE);
	TW_CHECK(Asked == 2 && Out == Fwd);
	// 前の的を少しだけ優先する
	List.Reset();
	Add(2000.0, 3.0, 20);
	Add(2000.0, -2.5, 21);
	TW_CHECK(TWSmartAim(FVector::ZeroVector, Fwd, List, 5.0, 4500.0, INDEX_NONE, Open, Out) == 1);
	TW_CHECK(TWSmartAim(FVector::ZeroVector, Fwd, List, 5.0, 4500.0, 20, Open, Out) == 0);
	// 狙い込んでいれば曲げない。前の的よりも優先
	Add(1500.0, 0.6, 22);
	TW_CHECK(TWSmartAim(FVector::ZeroVector, Fwd, List, 5.0, 4500.0, 20, Open, Out) == 2 && Out == Fwd);
	TW_CHECK(TWSmartAim(FVector::ZeroVector, Fwd, List, 0.0, 4500.0, 20, Open, Out) == INDEX_NONE);
}

// ---------------------------------------------------------------- 刃と弾

TW_TEST(Style_BladeMeetsBolt)
{
	FTWRandom Rng(3);
	double Worst = 0.0;
	int32 Hits = 0;
	for (int32 I = 0; I < 4000; ++I)
	{
		const auto P = [&](double S) { return FVector(Rng.Range(-S, S), Rng.Range(-S, S), Rng.Range(-S, S)); };
		const FVector A0 = P(80), A1 = A0 + P(40), B0 = P(150), B1 = B0 + P(30);
		const FVector A2 = A0 + P(60), A3 = A1 + P(90);
		const FVector V = P(110);
		const double Radius = Rng.Range(2.0, 35.0);
		// 答えは細かい刻みで求める
		double Dense = 1e9;
		for (int32 K = 0; K <= 2000; ++K)
		{
			const double T = K / 2000.0;
			const auto L = [T](const FVector& X, const FVector& Y) { return X + (Y - X) * T; };
			const FVector S0 = L(A0, A2), S1 = L(A1, A3), Q0 = B0 + V * T, Q1 = B1 + V * T;
			for (int32 M = 0; M <= 1; ++M)                          // 粗い上界で足切り
			{
				Dense = FMath::Min(Dense, FVector::Dist(M ? S1 : S0, M ? Q1 : Q0));
			}
			FTWApproach Still = TWClosestApproach(S0, S1, S0, S1, Q0, Q1, Q0, Q1);
			Dense = FMath::Min(Dense, Still.Dist);
		}
		const FTWApproach Got = TWClosestApproach(A0, A1, A2, A3, B0, B1, B0 + V, B1 + V);
		Worst = FMath::Max(Worst, Got.Dist - Dense);
		TW_CHECK(Got.Dist > Dense - 0.2 && Got.T >= 0.0 && Got.T <= 1.0);
		TW_NEAR(FVector::Dist(Got.OnA, Got.OnB), Got.Dist, 1e-6);
		FTWApproach First;
		const bool bHit = TWBladeMeetsBolt(A0, A1, A2, A3, B0, B1, B0 + V, B1 + V, Radius, First);
		Hits += bHit;
		TW_CHECKF(bHit == (Dense <= Radius) || FMath::Abs(Dense - Radius) < 1.0, "%f %f", Dense, Radius);
		TW_CHECK(!bHit || (First.Dist <= Radius && First.T <= Got.T + 1e-9));
	}
	std::printf("    最接近の誤差 最大 %.3f cm, 命中 %d / 4000\n", Worst, Hits);
	TW_CHECK(Worst < 1.0);
	// 線分どうしの距離そのもの
	TW_NEAR(TWClosestApproach(FVector(-10, 0, 0), FVector(10, 0, 0), FVector(-10, 0, 0), FVector(10, 0, 0), FVector(3, -5, 4), FVector(3, 5, 4), FVector(3, -5, 4), FVector(3, 5, 4)).Dist, 4.0, 1e-9);
	TW_NEAR(TWClosestApproach(FVector(0, 0, 0), FVector(10, 0, 0), FVector(0, 0, 0), FVector(10, 0, 0), FVector(13, 4, 0), FVector(20, 4, 0), FVector(13, 4, 0), FVector(20, 4, 0)).Dist, 5.0, 1e-9);
	// 30 Hz で正面からすれ違う速い弾と薄い刃
	FTWApproach At;
	TW_CHECK(TWBladeMeetsBolt(FVector(40, 30, 120), FVector(98, 30, 120), FVector(40, -30, 120), FVector(98, -30, 120), FVector(200, 0, 120), FVector(160, 0, 120), FVector(-20, 0, 120), FVector(-60, 0, 120), 2.0, At));
}

TW_TEST(Style_FullSwing)
{
	for (const double Dt : Rates)
	{
		// 肩 → 手 60 cm → 切先 58 cm。Deg 度を Time 秒で、体は 1500 cm/s で飛んでいる
		const auto Swing = [&](double Deg, double Time, bool bTouch, bool bBack, FTWFullSwing& S)
		{
			int32 Waves = 0;
			const FVector Body(1500.0, 0.0, 0.0);
			const double End = bBack ? 2.0 * Time : Time;
			for (double T = -0.2; T < End + 0.2; T += Dt)
			{
				double U = FMath::Clamp(T / Time, 0.0, bBack ? 2.0 : 1.0);
				U = U > 1.0 ? 2.0 - U : U;
				const double A = FMath::DegreesToRadians(-0.5 * Deg + Deg * U);
				const FVector Dir(FMath::Cos(A), FMath::Sin(A), 0.0);
				const FVector At = Body * T + FVector(0.0, 0.0, 130.0);
				if (bTouch && U > 0.2 && U < 0.4) { S.Touch(); }
				Waves += S.Update(Dt, At + Dir * 60.0, At + Dir * 118.0, Body) ? 1 : 0;
			}
			return Waves;
		};
		FTWFullSwing S;
		TW_CHECK(Swing(130.0, 0.22, false, false, S) == 1);
		TW_NEAR(S.Axis, FVector::UpVector, 1e-6);
		TW_CHECKF(S.Forward.X > 0.8, "%f", S.Forward.X);
		TW_CHECK(Swing(40.0, 0.07, false, false, S) == 0);              // 小振り
		TW_CHECK(Swing(130.0, 0.6, false, false, S) == 0);              // 遅い
		TW_CHECK(Swing(130.0, 0.22, true, false, S) == 0);              // 途中で当たった
		TW_CHECK(Swing(130.0, 0.22, false, true, S) == 2);              // 切り返しは 2 振り
	}
}
