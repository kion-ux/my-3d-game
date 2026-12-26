// 街を実際に動いて確かめるボット。本番の FTWMover を、書き出した当たり判定の中で 1/72 秒ずつ動かす。
//
//   bot 入力.txt [分担 分担数] [-t 技 始点 終点]     -t は 1 本だけを 0.1 秒おきに書き出す
//
// 入力 (export_bot.py が作る。UE の cm)
//   C 印 屋根か 点数 x y z ...                        当たりの凸包。印 = ETWSurfaceFlags
//   L 始点 終点 技 出どころ  A  B  点数 [k x y z]...  技 = run jump hook wall zip vent climb
//   G 始点 終点 種類 A B                              敵の道。太さ 60・段差 45 のカプセルで掃く
// 出力
//   OK|KO 技 始点 終点 使った点 成功数/試行数 秒 わけ 出どころ
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <fstream>
#include <map>
#include <sstream>
#include <string>
#include <vector>

#include "Core/TWMover.h"
#include "world.h"

static constexpr double Dt = 1.0 / 72.0;
static constexpr double Deg = 57.29577951308232;
static constexpr double Grav = 1080.0;

struct FAnchor
{
	int K = -1;
	FVector P = FVector::ZeroVector;
};

struct FLeg
{
	int A = 0, B = 0;
	std::string How, Src;
	FVector From, To;
	std::vector<FAnchor> Points;
};

static FVector Flat(const FVector& V) { return FVector(V.X, V.Y, 0.0); }
static FVector Unit(const FVector& V) { return V.GetSafeNormal(); }

/** 今の速さで飛んで高さ Z に降りてくるまでの秒数。届かなければ負 */
static double FallTime(double Up, double Drop)
{
	const double Q = Up * Up + 2.0 * Grav * Drop;
	return Q < 0.0 ? -1.0 : (Up + std::sqrt(Q)) / Grav;
}

struct FTry
{
	bool bOk = false;
	double Time = 0.0;
	double Wall = 0.0;       // 壁を走った長さ
	double Land = 0.0;       // 一番強い着地
	const char* Why = "";
	FVector End;
};

/** 1 人のプレイヤー。目で見て分かることだけを使う */
class FBot
{
public:
	FBot(FTestWorld& InWorld, const FLeg& InLeg, int InStyle, bool bInTrace) : W(InWorld), L(InLeg), Style(InStyle), bTrace(bInTrace) {}

	FTry Run(int Pick)
	{
		FTry R;
		FTWHit Hit;
		FVector A = L.From;
		if (W.LineTrace(A + FVector(0, 0, 120), A - FVector(0, 0, 220), Hit))
		{
			A = Hit.Location;
		}
		M.Teleport(A + FVector(0, 0, 2));
		if (Pick < (int)L.Points.size())
		{
			H = L.Points[Pick].P;
			M.HookPoints.Add(H);
		}
		In.bJumpHeld = true;
		In.bSprint = true;
		for (int i = 0; i < 6; ++i)
		{
			Step(FVector::ZeroVector, false);      // 立つ
		}
		const bool bHook = L.How == "hook";
		const double Limit = bHook ? 9.0 : L.How == "climb" ? 40.0 : L.How == "zip" ? 40.0 : 7.0 + FVector::Dist(L.From, L.To) / 420.0;
		if (L.How == "wall" && !FindWall())
		{
			R.Why = "nowall";
			return R;
		}
		if (L.How == "zip")
		{
			TArray<FVector> Line;
			for (const FAnchor& P : L.Points) { Line.Add(P.P); }
			M.StartZip(Line, 120.0, 2, Style == 1);
		}
		if (L.How == "vent")
		{
			M.Launch(H, true);
		}
		double Near = 1e9, NearT = 0.0;
		int Good = 0;
		while (T < Limit)
		{
			if (bHook) { Hook(); }
			else if (L.How == "wall") { Wall(); }
			else if (L.How == "climb") { Climb(); }
			else if (L.How == "zip" && M.Mode == ETWMove::Zip) { Step(FVector::ZeroVector, false); }
			else { Walk(); }
			R.Land = std::max(R.Land, M.Events.bLanded ? M.Events.LandSpeed : 0.0);
			const FVector D = L.To - M.Feet;
			const double Hd = D.Size2D();
			if (bTrace && ++Tick % 7 == 0)
			{
				std::printf("  %5.2f mode%d feet %.0f %.0f %.0f vel %.0f %.0f %.0f left %.0f %.0f hook%d tip %.0f stage%d\n", T, (int)M.Mode, M.Feet.X, -M.Feet.Y, M.Feet.Z, M.Velocity.X, -M.Velocity.Y, M.Velocity.Z, Hd, D.Z,
					(int)M.Hooks[1].State, FVector::Dist(M.Center(), H), Stage);
			}
			const bool bDone = !bHook || Stage >= 3;
			if (bDone && M.IsGrounded() && Hd < (bHook ? 330.0 : 200.0) && std::fabs(D.Z) < 230.0 && (L.How != "wall" || WallRun > 300.0))
			{
				if (++Good > 6) { R.bOk = true; break; }
			}
			else { Good = 0; }
			if (Hd + std::fabs(D.Z) < Near - 25.0) { Near = Hd + std::fabs(D.Z); NearT = T; }
			// 着地してから近づけなくなったら終わり
			if (bDone && M.IsGrounded() && T - NearT > 2.2) { break; }
		}
		R.Time = T;
		R.End = M.Feet;
		R.Wall = WallRun;
		if (!R.bOk)
		{
			R.Why = bHook && Stage < 2 ? (bBlocked ? "blocked" : "miss") : bHook && Stage == 2 ? "hang" : M.Feet.Z < L.To.Z - 300.0 ? "fell" : "short";
		}
		return R;
	}

private:
	FTestWorld& W;
	const FLeg& L;
	int Style;
	bool bTrace;
	FTWMover M;
	FTWMoveInput In;
	double T = 0.0, StallT = 0.0, HangT = 0.0, WallRun = 0.0;
	int Stage = 0, Tick = 0;
	bool bBlocked = false;
	FVector Stall = FVector::ZeroVector;
	FVector H = FVector::ZeroVector;
	FVector Wn = FVector::ZeroVector, Wp = FVector::ZeroVector, Wt = FVector::ZeroVector;      // 壁の向き・面の点・走る向き

	/** 倒す向き(ワールド)で 1 フレーム進める */
	void Step(const FVector& Push, bool bJump)
	{
		const double Mag = std::min(1.0, Push.Size2D());
		const FVector See = L.How == "hook" && Stage < 3 ? H - M.Feet : L.To - M.Feet;
		const double Yaw = std::atan2(See.Y, See.X);
		In.ViewYaw = Mag > 0.05 ? std::atan2(Push.Y, Push.X) * Deg : Yaw * Deg;
		In.Stick = FVector2D(0.0, Mag);
		In.bJumpPressed = bJump;
		const double C = std::cos(Yaw), S = std::sin(Yaw);
		for (int h = 0; h < 2; ++h)
		{
			if (L.How == "climb") { break; }
			const double Side = h ? 22.0 : -22.0;
			FTWHandInput& X = In.Hands[h];
			X.bTracked = true;
			X.Pos = X.AimOrigin = M.Feet + FVector(C * 34.0 - S * Side, S * 34.0 + C * Side, 128.0);
			X.AimDir = Unit(H - X.AimOrigin);
			X.bGrip = false;
		}
		const FVector Was = M.Feet;
		M.Tick(Dt, In, W);
		In.Hands[1].bHookPressed = false;
		T += Dt;
		if (M.Mode == ETWMove::WallRun) { WallRun += FVector::Dist(Was, M.Feet); }
		if (FVector::Dist(M.Feet, Stall) > 14.0) { Stall = M.Feet; StallT = T; }
	}

	/** 空中: 降りる時刻に B の上にいる速さへ寄せる */
	FVector AirPush(const FVector& B) const
	{
		const FVector D = Flat(B - M.Feet);
		const double t = std::max(0.22, FallTime(M.Velocity.Z, M.Feet.Z - B.Z));
		FVector Want = D / t;
		if (Want.Size() > 760.0) { Want = Unit(Want) * 760.0; }
		const FVector C = Want - Flat(M.Velocity);
		return C.Size() > 45.0 ? Unit(C) : D.Size() > 60.0 ? Unit(D) : FVector::ZeroVector;
	}

	/** 地面: まっすぐ寄り、切れ目で跳び、詰まっても跳ぶ */
	void Walk()
	{
		const FVector D = L.To - M.Feet;
		const double Hd = D.Size2D();
		if (!M.IsGrounded())
		{
			Step(AirPush(L.To), false);
			return;
		}
		bool bJump = false;
		if (Hd > 110.0)
		{
			const FVector F = Unit(Flat(D)) * (35.0 + 35.0 * (Style % 5));
			FTWHit G;
			const bool bFloor = W.LineTrace(M.Feet + F + FVector(0, 0, 60), M.Feet + F - FVector(0, 0, 110), G);
			// 低い所へは、縁から歩いて降りるほうが近いこともある
			bJump = (!bFloor && L.To.Z > M.Feet.Z - (Style < 3 ? 400.0 : 1500.0)) || T - StallT > 0.3;
			if (bJump) { StallT = T; }
		}
		Step(Hd > 25.0 ? Unit(Flat(D)) * FMath::Clamp(Hd / 160.0, 0.35, 1.0) : FVector::ZeroVector, bJump);
	}

	// ----------------------------------------------------------------------------------------------------------------
	// フック。型: 0 根元まで巻いて乗る / 1 行き先へ倒しながら巻く / 2 弾道が届く所で放す / 3,4 跳んでから 0,2 / 5〜7 決まった距離で放す
	void Hook()
	{
		FTWHandInput& R = In.Hands[1];
		const FVector ToTip = H - M.Center();
		const FVector D = L.To - M.Feet;
		if (Stage == 0)
		{
			// 狙いが塞がっていたら、縁まで寄って覗く
			const FVector O = M.Feet + FVector(0, 0, 128) + Unit(Flat(H - M.Feet)) * 34.0;
			FTWHit G;
			const bool bSee = !W.LineTrace(O, H + (O - H).GetSafeNormal() * 30.0, G);
			const bool bLeap = Style == 3 || Style == 4;
			if (bSee || T > 1.4)
			{
				bBlocked = !bSee;
				if (bLeap && M.IsGrounded()) { Step(Unit(Flat(H - M.Feet)), true); return; }
				if (!bLeap || M.Velocity.Z < 160.0)
				{
					Stage = 1;
					StallT = T;
					R.bHookPressed = R.bHookHeld = true;
					R.Reel = 1.0;
					Step(FVector::ZeroVector, false);
					return;
				}
				Step(FVector::ZeroVector, false);
				return;
			}
			const FVector F = Unit(Flat(H - M.Feet)) * 45.0;
			const bool bFloor = W.LineTrace(M.Feet + F + FVector(0, 0, 60), M.Feet + F - FVector(0, 0, 80), G);
			Step(bFloor ? F / 45.0 * 0.5 : FVector::ZeroVector, false);
			if (!bFloor && T < 1.35) { T = 1.35; }
			return;
		}
		if (Stage == 1)
		{
			if (M.Hooks[1].State == ETWHookState::Attached)
			{
				if (FVector::Dist(M.Hooks[1].Tip, H) > 90.0) { bBlocked = true; T = 99.0; }
				else { Stage = 2; }
			}
			else if (M.Hooks[1].State != ETWHookState::Flying && T - StallT > 0.1) { T = 99.0; }
			Step(FVector::ZeroVector, false);
			return;
		}
		if (Stage == 2)
		{
			if (M.Hooks[1].State != ETWHookState::Attached)
			{
				Stage = 3;                                      // 乗り越えに入ると自分で外れる
				R.bHookHeld = false;
				Step(Unit(Flat(D)), false);
				return;
			}
			const double Dist = ToTip.Size();
			bool bLet = false, bJump = false;
			if (Style == 2 || Style == 4)
			{
				const double t = FallTime(M.Velocity.Z + 160.0, M.Feet.Z - L.To.Z - 25.0);
				bLet = t > 0.12 && (Flat(D) - Flat(M.Velocity) * t).Size() < 90.0 + 160.0 * t;
			}
			else if (Style >= 5)
			{
				const double At[] = { 330.0, 560.0, 900.0 };
				bLet = Dist < At[Style - 5];
			}
			if (Dist < 200.0 && M.Velocity.Size() < 260.0) { HangT += Dt; }
			if (HangT > 0.25) { bJump = true; }                 // ぶら下がったら跳び出す
			if (bLet) { R.bHookHeld = false; Stage = 3; }
			FVector Push = Style == 1 || HangT > 0.0 ? Unit(Flat(D)) : Unit(Flat(ToTip));
			if (Flat(ToTip).Size() < 40.0 || Flat(D).Size() < 40.0) { Push = Unit(Flat(D)); }
			if (bLet) { Push = AirPush(L.To); }
			Step(Push, bJump);
			if (bJump) { Stage = 3; R.bHookHeld = false; }
			return;
		}
		Walk();
	}

	// ----------------------------------------------------------------------------------------------------------------
	/** 道の脇に、続いた壁があるか */
	bool FindWall()
	{
		const FVector D = Flat(L.To - L.From);
		const double Len = D.Size();
		Wt = Unit(D);
		int Best = 0;
		for (const double Sg : { 1.0, -1.0 })
		{
			const FVector S = FVector(-Wt.Y, Wt.X, 0.0) * Sg;
			for (const double Up : { 130.0, 230.0 })
			{
				int N = 0;
				FVector Sum = FVector::ZeroVector, First;
				for (double s = 200.0; s < Len - 100.0; s += 50.0)
				{
					FTWHit G;
					const FVector P = L.From + Wt * s + FVector(0, 0, Up + std::min(0.0, L.To.Z - L.From.Z) * 0.3 * s / Len);
					if (W.LineTrace(P, P + S * 330.0, G) && !G.bStartPenetrating && std::fabs(G.Normal.Z) < 0.1 && (G.Flags & ETWSurfaceFlags::NoWallRun) == 0 && std::fabs(FVector::DotProduct(G.Normal, Wt)) < 0.32)
					{
						if (!N++) { First = G.Point; Sum = G.Normal; }
						else if (std::fabs(FVector::DotProduct(G.Point - First, Sum)) > 45.0) { --N; }
					}
				}
				if (N > Best) { Best = N; Wn = Unit(Flat(Sum)); Wp = First; }
			}
		}
		return Best * 50.0 > std::max(300.0, Len * 0.38);
	}

	/** 壁走り。型 % 3: 0 弾道が届けば跳ぶ / 1 壁の終わりまで走る / 2 跳ばずに離す。型 / 3: 踏み切りの早さ */
	void Wall()
	{
		const FVector T0 = Unit(TWPlanar(Wt, Wn, Wt));
		const FVector D = L.To - M.Feet;
		const double Off = FVector::DotProduct(M.Feet - Wp, Wn);
		if (M.Mode == ETWMove::WallRun)
		{
			Stage = 1;
			bool bJump = false;
			if (Style % 3 != 2 && M.WallTime > 0.12)
			{
				const FVector V = T0 * M.Velocity.Size2D() + Wn * 470.0;
				const double t = FallTime(560.0, M.Feet.Z - L.To.Z);
				bJump = t > 0.0 && (Flat(D) - V * t).Size() < 110.0 + 260.0 * t * t && FVector::DotProduct(D, T0) - M.Velocity.Size2D() * t < 60.0 && Style % 3 == 0;
				if (Style % 3 == 1)
				{
					FTWHit G;
					const FVector P = M.Center() + T0 * 60.0;
					bJump = !W.LineTrace(P, P - Wn * 110.0, G) || M.WallTime > 1.95;
				}
			}
			const bool bPast = FVector::DotProduct(D, T0) < 60.0;
			Step(bPast ? T0 * -1.0 : bJump ? Unit(T0 + Wn * 0.4) : T0, bJump);
			if (bJump) { Stage = 2; }
			return;
		}
		if (Stage >= 1)
		{
			Stage = 2;
			Walk();
			return;
		}
		if (!M.IsGrounded())
		{
			Step(Unit(T0 - Wn * (Off > 60.0 ? 0.55 : 0.25)), false);
			return;
		}
		// 壁ぎわ 40 cm の線へ寄せて走り、壁が始まっていたら跳ぶ
		const FVector Aim = M.Feet + T0 * 260.0 + Wn * (40.0 - Off);
		FTWHit G;
		const FVector Ahead = M.Feet + T0 * (45.0 + 35.0 * (Style / 3));
		const bool bFloor = W.LineTrace(Ahead + FVector(0, 0, 60), Ahead - FVector(0, 0, 90), G);
		const FVector C = M.Center() + FVector(0, 0, 60) + T0 * 120.0;
		const bool bWall = W.LineTrace(C, C - Wn * (Off + 40.0), G);
		const bool bJump = !bFloor || (bWall && Off < 95.0 && M.Velocity.Size2D() > 520.0 && T > 0.35 + 0.25 * (Style / 3)) || T - StallT > 0.3;
		if (bJump) { StallT = T; }
		Step(Unit(Flat(Aim - M.Feet)), bJump);
	}

	// ----------------------------------------------------------------------------------------------------------------
	/** はしご。両手で交互に掴んで引く。H = 段の面の点、Points[1] = 面の向き */
	void Climb()
	{
		const FVector N = L.Points[1].P;
		const double Cyc = 0.62;                                // 片手 1 回ぶんの秒
		const FVector Foot = Flat(H) + N * 34.0;
		const FVector D = Foot - Flat(M.Feet);
		if (Stage == 0)
		{
			if (D.Size() < 14.0) { Stage = 1; StallT = T; }
			for (FTWHandInput& X : In.Hands) { X.bTracked = true; X.bGrip = false; X.Pos = M.Feet + FVector(0, 0, 100); }
			Step(D.Size() < 14.0 ? FVector::ZeroVector : Unit(D) * std::min(1.0, D.Size() / 60.0 + 0.2), T - StallT > 0.5);
			return;
		}
		if (Stage == 2 || (M.IsGrounded() && M.Feet.Z > L.To.Z - 120.0) || M.Mode == ETWMove::Mantle)
		{
			Stage = 2;
			FTWHit G;
			if (M.IsGrounded() && M.Feet.Z < L.To.Z - 260.0 && W.LineTrace(M.Center(), M.Center() - N * 260.0, G) && (G.Flags & ETWSurfaceFlags::Climb) != 0)
			{
				H = G.Point;                                    // 途中の段に乗っただけ。続きのはしごへ戻る
				Stage = 0;
				StallT = T;
			}
			for (FTWHandInput& X : In.Hands) { X.bGrip = false; X.Pos = M.Feet + FVector(0, 0, 100); }
			Walk();
			return;
		}
		// 位相 0〜1 で手が胸の上 60 → 下 -25 へ動く。2 本は半周ずれる
		const FVector Side(-N.Y, N.X, 0.0);
		for (int h = 0; h < 2; ++h)
		{
			FTWHandInput& X = In.Hands[h];
			const double P = std::fmod((T - StallT) / Cyc * 0.5 + 0.5 * h, 1.0);
			const bool bPull = P < 0.56;
			const double Z = bPull ? 188.0 - 80.0 * (P / 0.56) : 108.0 + 80.0 * ((P - 0.56) / 0.44);
			X.bTracked = true;
			X.bGrip = bPull && P > 0.03;
			// 壁に沿って傾くはしごもあるので、手の高さごとに面を見て掴む
			const FVector Eye = Flat(M.Feet) + Side * (h ? 14.0 : -14.0) + FVector(0, 0, M.Feet.Z + Z);
			FTWHit G;
			const bool bSee = W.LineTrace(Eye, Eye - N * 130.0, G) && (G.Flags & ETWSurfaceFlags::Climb) != 0;
			const FVector Rung = bSee ? G.Point : Flat(H) + Side * (h ? 14.0 : -14.0) + FVector(0, 0, M.Feet.Z + Z);
			X.Pos = Rung + N * (bPull ? 2.0 : 16.0);
		}
		Step(N * -0.4, false);
	}
};

// --------------------------------------------------------------------------------------------------------------------
/** 敵の道: 太さ 60 のカプセルを、段差 45 を許して床に沿って掃く。頭の高さは 2.5 m */
static const char* Lane(const FTestWorld& W, FVector A, const FVector& B, double Radius, FVector& At)
{
	const FVector D = Flat(B - A);
	const double Len = D.Size();
	const int N = std::max(1, (int)std::ceil(Len / 30.0));
	const double Half = 102.0;
	auto Floor = [&](const FVector& P, double& Z)
	{
		FTWHit G;
		// 溝や石の継ぎ目に落ちないよう、足の幅で見て一番高い所を床とする
		bool bAny = false;
		double Top = -1e9;
		for (const FVector& O : { FVector(0, 0, 0), FVector(20, 0, 0), FVector(-20, 0, 0), FVector(0, 20, 0), FVector(0, -20, 0) })
		{
			if (W.LineTrace(FVector(P.X + O.X, P.Y + O.Y, P.Z + 48.0), FVector(P.X + O.X, P.Y + O.Y, P.Z - 80.0), G) && !G.bStartPenetrating && G.Normal.Z > 0.45) { bAny = true; Top = std::max(Top, G.Point.Z); }
		}
		Z = Top;
		return bAny;
	};
	double Z = A.Z;
	if (!Floor(A, Z)) { At = A; return "nofloor"; }
	FVector P(A.X, A.Y, Z);
	for (int i = 1; i <= N; ++i)
	{
		FVector Q = Flat(A) + D * ((double)i / N) + FVector(0, 0, P.Z);
		At = Q;
		if (!Floor(Q, Z)) { return "nofloor"; }
		Q.Z = Z;
		FTWHit G;
		const FVector Lift(0, 0, 46.0 + Half);
		if (W.SweepCapsule(P + Lift, Q + Lift, Radius, Half, G)) { At = G.Point; return "wall"; }
		P = Q;
	}
	return std::fabs(P.Z - B.Z) < 90.0 ? "" : "height";
}

int main(int Argc, char** Argv)
{
	if (Argc < 2) { std::puts("bot 入力.txt [分担 分担数] [-t 技 始点 終点]"); return 2; }
	int Part = 0, Parts = 1, Ta = -1, Tb = -1;
	std::string Tw;
	for (int i = 2; i < Argc; ++i)
	{
		if (!std::strcmp(Argv[i], "-t") && i + 3 < Argc) { Tw = Argv[i + 1]; Ta = std::atoi(Argv[i + 2]); Tb = std::atoi(Argv[i + 3]); i += 3; }
		else if (i + 1 < Argc) { Part = std::atoi(Argv[i]); Parts = std::atoi(Argv[i + 1]); ++i; }
	}
	FTestWorld W;
	std::ifstream F(Argv[1]);
	std::string Line;
	std::vector<FLeg> Legs, Lanes;
	auto Read = [](std::istringstream& S, FVector& P) { S >> P.X >> P.Y >> P.Z; };
	while (std::getline(F, Line))
	{
		std::istringstream S(Line);
		std::string K;
		S >> K;
		if (K == "C")
		{
			int Flag, Roof, N;
			S >> Flag >> Roof >> N;
			TArray<FVector> P;
			for (int i = 0; i < N; ++i) { FVector V; Read(S, V); P.Add(V); }
			W.AddConvex(P, FTestMaterial(Roof ? ETWSurface::Roof : ETWSurface::Stone, (uint8)Flag));
			continue;
		}
		FLeg L;
		int N = 0;
		S >> L.A >> L.B >> L.How;
		if (K == "L") { S >> L.Src; }
		Read(S, L.From);
		Read(S, L.To);
		if (K == "L") { S >> N; }
		for (int i = 0; i < N; ++i) { FAnchor P; S >> P.K; Read(S, P.P); L.Points.push_back(P); }
		(K == "L" ? Legs : Lanes).push_back(L);
	}
	if (Ta >= 0)
	{
		for (const FLeg& L : Legs)
		{
			if (L.A != Ta || L.B != Tb || L.How != Tw) { continue; }
			std::printf("%s %d->%d (%.0f %.0f %.0f) -> (%.0f %.0f %.0f)\n", L.How.c_str(), Ta, Tb, L.From.X, -L.From.Y, L.From.Z, L.To.X, -L.To.Y, L.To.Z);
			for (int p = 0; p < (L.How == "hook" ? (int)L.Points.size() : 1); ++p)
			{
				for (int v = 0; v < 8; ++v)
				{
					std::printf(" point %d style %d\n", p < (int)L.Points.size() ? L.Points[p].K : -1, v);
					const FTry R = FBot(W, L, v, true).Run(p);
					std::printf(" => %s %s wall %.0f end %.0f %.0f %.0f\n", R.bOk ? "OK" : "KO", R.Why, R.Wall, R.End.X, -R.End.Y, R.End.Z);
				}
			}
		}
		return 0;
	}
	for (size_t i = Part; i < Lanes.size(); i += Parts)
	{
		const FLeg& L = Lanes[i];
		FVector At;
		const char* Why = Lane(W, L.From, L.To, 60.0, At);
		std::printf("%s lane %d %d %s %.0f %.0f %.0f\n", *Why ? "KO" : "OK", L.A, L.B, *Why ? Why : "-", At.X, -At.Y, At.Z);
	}
	for (size_t i = Part; i < Legs.size(); i += Parts)
	{
		const FLeg& L = Legs[i];
		const int Styles = L.How == "hook" ? 8 : L.How == "wall" ? 9 : L.How == "zip" ? 2 : L.How == "climb" || L.How == "vent" ? 1 : 5;
		const int Picks = L.How == "hook" ? (int)L.Points.size() : 1;
		int Won = 0, Pick = 0, WonBest = -1;
		FTry Best;
		std::string Why;
		for (int p = 0; p < Picks; ++p)
		{
			Won = 0;
			std::map<std::string, int> Reason;
			FTry First;
			for (int v = 0; v < Styles; ++v)
			{
				const FTry R = FBot(W, L, v, false).Run(p);
				Won += R.bOk;
				if (R.bOk && !First.bOk) { First = R; }
				if (!First.bOk) { First.End = R.End; First.Wall = std::max(First.Wall, R.Wall); }
				if (!R.bOk) { ++Reason[R.Why]; }
				if (!R.bOk && (!std::strcmp(R.Why, "nowall") || !std::strcmp(R.Why, "blocked"))) { break; }
			}
			if (Won > WonBest)
			{
				WonBest = Won; Pick = p; Best = First;
				Why = "-";
				int Top = 0;
				for (const auto& r : Reason) { if (r.second > Top) { Top = r.second; Why = r.first; } }
			}
			if (Won >= 2) { break; }
		}
		std::printf("%s %s %d %d %d %d/%d %.1f %s %s %.0f %.0f %.0f %.0f %.0f\n", WonBest > 0 ? "OK" : "KO", L.How.c_str(), L.A, L.B, L.How == "hook" ? L.Points[Pick].K : -1, WonBest, Styles, Best.Time, Why.c_str(), L.Src.c_str(),
			Best.End.X, -Best.End.Y, Best.End.Z, Best.Wall, Best.Land);
		std::fflush(stdout);
	}
}
