// 試験用の世界そのものの検証。表面を細かく打った点と、形の定義式だけを使う総当たりを正解とする
#include "world.h"

#include "test_framework.h"

namespace
{
	/** 多角柱をアフィン変換した立体。解析的な内外判定・表面の点群・三角形を、世界の実装とは別に作る */
	struct FSolid
	{
		TArray<FVector2D> Foot;                              // 反時計回り。凹んでいてもよい
		TArray<int32> Cap;                                   // 底面の三角形
		double Z0 = 0.0;
		double Z1 = 0.0;
		FVector Ax = FVector::ForwardVector;                 // 変換の列
		FVector Ay = FVector::RightVector;
		FVector Az = FVector::UpVector;
		FVector Origin = FVector::ZeroVector;
		TArray<FVector> Verts;
		TArray<int32> Tris;
		std::vector<double> Flat;                            // 表面の点。XYZ の並び

		FVector Map(const FVector& L) const { return Origin + Ax * L.X + Ay * L.Y + Az * L.Z; }
		FVector Unmap(const FVector& W) const
		{
			const FVector D = W - Origin;
			const double Det = Ax | (Ay ^ Az);
			return FVector(D | (Ay ^ Az), D | (Az ^ Ax), D | (Ax ^ Ay)) / Det;
		}
		bool Inside(const FVector& W) const
		{
			const FVector P = Unmap(W);
			if (P.Z < Z0 || P.Z > Z1)
			{
				return false;
			}
			bool bIn = false;
			for (int32 I = 0, J = Foot.Num() - 1; I < Foot.Num(); J = I++)
			{
				if ((Foot[I].Y > P.Y) != (Foot[J].Y > P.Y) && P.X < (Foot[J].X - Foot[I].X) * (P.Y - Foot[I].Y) / (Foot[J].Y - Foot[I].Y) + Foot[I].X)
				{
					bIn = !bIn;
				}
			}
			return bIn;
		}
		void Finish(double Spacing)
		{
			Verts.Reset();
			Tris.Reset();
			Flat.clear();
			const int32 N = Foot.Num();
			for (const FVector2D& F : Foot)
			{
				Verts.Add(Map(FVector(F, Z0)));
			}
			for (const FVector2D& F : Foot)
			{
				Verts.Add(Map(FVector(F, Z1)));
			}
			for (int32 I = 0; I < Cap.Num(); I += 3)
			{
				Tris.Append({ Cap[I], Cap[I + 2], Cap[I + 1], Cap[I] + N, Cap[I + 1] + N, Cap[I + 2] + N });
			}
			for (int32 I = 0; I < N; ++I)
			{
				const int32 J = (I + 1) % N;
				Tris.Append({ I, J, J + N, I, J + N, I + N });
			}
			for (int32 I = 0; Spacing > 0.0 && I < Tris.Num(); I += 3)
			{
				const FVector A = Verts[Tris[I]];
				const FVector E1 = Verts[Tris[I + 1]] - A;
				const FVector E2 = Verts[Tris[I + 2]] - A;
				const int32 K = FMath::CeilToInt32(FMath::Max3(E1.Size(), E2.Size(), (E1 - E2).Size()) / Spacing);
				for (int32 U = 0; U <= K; ++U)
				{
					for (int32 V = 0; V <= K - U; ++V)
					{
						const FVector P = A + E1 * (static_cast<double>(U) / K) + E2 * (static_cast<double>(V) / K);
						Flat.insert(Flat.end(), { P.X, P.Y, P.Z });
					}
				}
			}
		}
		/** 上下の線分から表面の点までの最短距離(本当の距離以上になる) */
		__attribute__((no_sanitize("address", "undefined"))) double Distance(const FVector& P, double H) const
		{
			// 試験時間のほとんどを占めるので、関数を呼ばずに書く
			double Best = 1e30;
			const double Px = P.X;
			const double Py = P.Y;
			const double Pz = P.Z;
			const double* At = Flat.data();
			for (const double* End = At + Flat.size(); At != End; At += 3)
			{
				const double Dx = At[0] - Px;
				const double Dy = At[1] - Py;
				double Dz = __builtin_fabs(At[2] - Pz) - H;
				Dz = Dz > 0.0 ? Dz : 0.0;
				const double D = Dx * Dx + Dy * Dy + Dz * Dz;
				Best = D < Best ? D : Best;
			}
			return FMath::Sqrt(Best);
		}
	};

	double Signed(FTWRandom& Rng, double R) { return Rng.Range(-R, R); }
	FVector RandomDir(FTWRandom& Rng)
	{
		return FRotator(FMath::RadiansToDegrees(FMath::Asin(Rng.Range(-1.0, 1.0))), Rng.Range(-180.0, 180.0), 0.0).Vector();
	}

	/** Kind: 0=直立した箱 1=傾いて歪んだ角柱 2=凹んだ L 字柱 */
	FSolid RandomSolid(FTWRandom& Rng, int32 Kind, double Spacing)
	{
		FSolid S;
		S.Z0 = -Rng.Range(4.0, 50.0);
		S.Z1 = Rng.Range(4.0, 50.0);
		const double X = Rng.Range(10.0, 50.0);
		const double Y = Rng.Range(10.0, 50.0);
		if (Kind == 2)
		{
			S.Foot = { FVector2D(-X, -Y), FVector2D(X, -Y), FVector2D(X, -Y * 0.2), FVector2D(-X * 0.3, -Y * 0.2), FVector2D(-X * 0.3, Y), FVector2D(-X, Y) };
			S.Cap = { 0, 1, 2, 0, 2, 3, 0, 3, 5, 3, 4, 5 };
		}
		else
		{
			const int32 N = Kind == 0 ? 4 : 3 + Rng.Index(5);
			for (int32 I = 0; I < N; ++I)
			{
				const double A = UE_DOUBLE_TWO_PI * (I + (Kind == 0 ? 0.5 : Rng.Range(0.1, 0.9))) / N;
				S.Foot.Add(FVector2D(X * FMath::Cos(A), Y * FMath::Sin(A)));
			}
			for (int32 I = 1; I + 1 < N; ++I)
			{
				S.Cap.Append({ 0, I, I + 1 });
			}
		}
		const FQuat Q = Kind == 0 ? FRotator(0.0, Signed(Rng, 180.0), 0.0).Quaternion() : FQuat(RandomDir(Rng), Signed(Rng, 3.0));
		const double Shear = Kind == 0 ? 0.0 : Signed(Rng, 0.6);
		S.Ax = Q.GetAxisX();
		S.Ay = Q.GetAxisY() + S.Ax * Shear;
		S.Az = Q.GetAxisZ();
		S.Origin = FVector(Signed(Rng, 3000.0), Signed(Rng, 3000.0), Signed(Rng, 800.0));
		S.Finish(Spacing);
		return S;
	}

	double SegPointDistance(const FVector& P, double H, const FVector& Q, FVector* OutDir = nullptr)
	{
		const FVector D(P.X - Q.X, P.Y - Q.Y, P.Z + FMath::Clamp(Q.Z - P.Z, -H, H) - Q.Z);
		if (OutDir)
		{
			*OutDir = D.GetSafeNormal();
		}
		return D.Size();
	}
}

TW_TEST(World_SweepsMatchBruteForce)
{
	FTWRandom Rng(101);
	const double Spacing = 2.5;
	int32 Hits = 0;
	int32 Misses = 0;
	int32 Starts = 0;
	for (int32 Case = 0; Case < 450; ++Case)
	{
		const int32 Kind = Case % 3;
		const FSolid S = RandomSolid(Rng, Kind, Spacing);
		FTestWorld Mesh;
		Mesh.AddMesh(S.Verts, S.Tris);
		FTestWorld Hull;
		if (Kind != 2)
		{
			Hull.AddConvex(S.Verts);
		}
		const double R = Rng.Range(12.0, 34.0);
		const double Half = Case % 5 == 0 ? R : R + Rng.Range(5.0, 60.0);
		const double H = Half - R;
		const FVector From = S.Origin + RandomDir(Rng) * Rng.Range(20.0, 220.0);
		const FVector Aim = S.Origin + RandomDir(Rng) * Rng.Range(0.0, 110.0);
		const FVector To = Case % 7 == 0 ? FVector(From.X, From.Y, From.Z + Signed(Rng, 300.0)) : From + (Aim - From) * Rng.Range(0.3, 2.5);
		FTWHit Hit;
		const bool bHit = Case % 5 == 0 ? Mesh.SweepSphere(From, To, R, Hit) : Mesh.SweepCapsule(From, To, R, Half, Hit);
		TW_CHECK(bHit == Hit.bHit);
		if (Kind != 2)
		{
			FTWHit Other;
			TW_CHECK(Hull.SweepCapsule(From, To, R, Half, Other) == bHit);
			TW_CHECKF(FMath::Abs(Other.Time - Hit.Time) < 1e-9 && Other.bStartPenetrating == Hit.bStartPenetrating, "Case=%d %.12f %.12f", Case, Other.Time, Hit.Time);
			TW_CHECK(Hit.bStartPenetrating || (Other.Normal - Hit.Normal).Size() < 1e-6);
		}
		// 開始時の重なり
		const double D0 = S.Distance(From, H);
		bool bCore = false;                                  // 軸が立体に入っている
		for (int32 I = -20; I <= 20; ++I)
		{
			bCore = bCore || S.Inside(From + FVector(0.0, 0.0, H * I / 20.0));
		}
		const double Coarse = FMath::Sqrt(R * R + 0.5 * Spacing * Spacing) - R + 0.02;
		if (Hit.bStartPenetrating)
		{
			++Starts;
			TW_CHECKF(bCore || D0 < R + Coarse, "Case=%d D0=%f R=%f", Case, D0, R);
			TW_CHECK(Hit.Time == 0.0 && Hit.Depth > 0.0 && Hit.Normal.IsUnit(1e-9));
			continue;
		}
		TW_CHECKF(!bCore && D0 >= R - 2e-4, "Case=%d Kind=%d D0=%f R=%f", Case, Kind, D0, R);
		// 途中で食い込まないこと
		const double End = bHit ? Hit.Time : 1.0;
		for (int32 I = 1; I <= 20; ++I)
		{
			const FVector P = From + (To - From) * (End * I / 20.0);
			const double D = S.Distance(P, H);
			TW_CHECKF(D >= R - 1e-6, "Case=%d Kind=%d t=%f D=%f R=%f", Case, Kind, End * I / 20.0, D, R);
		}
		if (!bHit)
		{
			++Misses;
			TW_NEAR(Hit.Location, To, 0.0);
			continue;
		}
		++Hits;
		TW_NEAR(Hit.Location, From + (To - From) * Hit.Time, 1e-9);
		const double AtHit = S.Distance(Hit.Location, H);
		TW_CHECKF(AtHit <= R + Coarse, "Case=%d Kind=%d D=%f R=%f", Case, Kind, AtHit, R);
		FVector Away;
		TW_NEAR(SegPointDistance(Hit.Location, H, Hit.Point, &Away), R, 1e-6);
		TW_NEAR(Hit.Normal, Away, 1e-6);
		TW_CHECK((Hit.Normal | (To - From)) < 0.0);
		TW_CHECK(S.Distance(Hit.Point, 0.0) < Spacing);
	}
	TW_CHECKF(Hits > 120 && Misses > 60 && Starts > 60, "偏り: 当たり %d 外れ %d 重なり %d", Hits, Misses, Starts);
}

TW_TEST(World_PenetrationIsMinimalPushOut)
{
	FTWRandom Rng(102);
	int32 Deep = 0;
	int32 Shallow = 0;
	for (int32 Case = 0; Case < 900; ++Case)
	{
		const int32 Kind = Case % 3;
		const FSolid S = RandomSolid(Rng, Kind, 0.0);
		FTestWorld W;
		if (Kind == 2)
		{
			W.AddMesh(S.Verts, S.Tris);
		}
		else
		{
			W.AddConvex(S.Verts);
		}
		const double R = Rng.Range(12.0, 34.0);
		const double Half = R + Rng.Range(0.0, 60.0);
		FVector P = S.Origin + RandomDir(Rng) * Rng.Range(0.0, 90.0);
		FTWHit Hit;
		const double Depth = W.Penetration(P, R, Half, &Hit);
		if (Depth <= 0.0)
		{
			TW_CHECK(W.Clearance(P, R, Half) >= 0.0);
			continue;
		}
		(Depth > R ? Deep : Shallow)++;
		TW_NEAR(W.Clearance(P, R, Half), -Depth, 0.0);
		if (Kind == 2)
		{
			// 凹みでは 1 回で抜けるとは限らないが、繰り返せば必ず抜ける
			int32 Steps = 0;
			while (W.Penetration(P, R, Half, &Hit) > 0.0 && Steps < 60)
			{
				P += Hit.Normal * (Hit.Depth + 1e-3);
				++Steps;
			}
			TW_CHECKF(Steps < 60, "Case=%d", Case);
			continue;
		}
		TW_CHECKF(W.Penetration(P + Hit.Normal * (Depth + 1e-3), R, Half) == 0.0, "Case=%d Depth=%f", Case, Depth);
		TW_CHECKF(W.Penetration(P + Hit.Normal * (Depth * 0.98), R, Half) > 0.0, "Case=%d Depth=%f", Case, Depth);
		for (int32 I = 0; I < 40; ++I)
		{
			TW_CHECKF(W.Penetration(P + RandomDir(Rng) * (Depth * 0.98), R, Half) > 0.0, "Case=%d: もっと浅い抜け道がある Depth=%f R=%f", Case, Depth, R);
		}
	}
	TW_CHECKF(Deep > 60 && Shallow > 60, "偏り: 深い %d 浅い %d", Deep, Shallow);
}

TW_TEST(World_LineTracesMatchBruteForce)
{
	FTWRandom Rng(103);
	int32 Hits = 0;
	for (int32 Case = 0; Case < 1500; ++Case)
	{
		const int32 Kind = Case % 3;
		const FSolid S = RandomSolid(Rng, Kind, 0.0);
		FTestWorld W;
		if (Kind == 2 || Case % 2)
		{
			W.AddMesh(S.Verts, S.Tris);
		}
		else
		{
			W.AddConvex(S.Verts);
		}
		const FVector From = S.Origin + RandomDir(Rng) * Rng.Range(0.0, 150.0);
		const FVector To = S.Origin + RandomDir(Rng) * Rng.Range(0.0, 150.0);
		TW_CHECK(W.IsInsideSolid(From) == S.Inside(From));
		FTWHit Hit;
		const bool bHit = W.LineTrace(From, To, Hit);
		TW_CHECK(Hit.bStartPenetrating == S.Inside(From));
		const int32 Steps = 600;
		int32 First = -1;
		for (int32 I = 0; I <= Steps && First < 0; ++I)
		{
			First = S.Inside(From + (To - From) * (static_cast<double>(I) / Steps)) ? I : -1;
		}
		if (First < 0)
		{
			// 角をかすめる短い区間は総当たりが見落とすので、当たったと言うなら少し奥が中であること
			TW_CHECK(!bHit || S.Inside(Hit.Point - Hit.Normal * 1e-3 + (To - From).GetSafeNormal() * 1e-5));
			continue;
		}
		TW_REQUIRE(bHit);
		++Hits;
		TW_CHECKF(Hit.Time <= static_cast<double>(First) / Steps + 1e-9, "Case=%d", Case);
		if (!Hit.bStartPenetrating)
		{
			TW_CHECK(S.Inside(Hit.Point - Hit.Normal * 1e-4) && !S.Inside(Hit.Point + Hit.Normal * 1e-4));
			TW_CHECK((Hit.Normal | (To - From)) < 0.0);
		}
	}
	TW_CHECK(Hits > 400);
}

TW_TEST(World_ConcaveMeshEqualsUnionOfBoxes)
{
	// 同じ階段を「1 つの閉じたメッシュ」と「箱の集まり」で作り、結果が一致することを見る
	FTWRandom Rng(104);
	const int32 N = 8;
	const double Run = 30.0;
	const double Rise = 18.0;
	const double Width = 200.0;
	TArray<FVector> V;
	TArray<int32> T;
	FTestWorld Boxes;
	for (int32 I = 0; I < N; ++I)
	{
		Boxes.AddBoxMinMax(FVector(Run * I, -Width * 0.5, 0.0), FVector(Run * (I + 1), Width * 0.5, Rise * (I + 1)));
	}
	// 断面: (0,0) → (L,0) → (L,H) → 段々に下りて戻る
	TArray<FVector2D> Loop = { FVector2D(0.0, 0.0), FVector2D(Run * N, 0.0), FVector2D(Run * N, Rise * N) };
	for (int32 I = N - 1; I >= 1; --I)
	{
		Loop.Add(FVector2D(Run * I, Rise * (I + 1)));
		Loop.Add(FVector2D(Run * I, Rise * I));
	}
	Loop.Add(FVector2D(0.0, Rise));
	for (const double Y : { -Width * 0.5, Width * 0.5 })
	{
		for (const FVector2D& P : Loop)
		{
			V.Add(FVector(P.X, Y, P.Y));
		}
	}
	const int32 M = Loop.Num();
	for (int32 I = 0; I < M; ++I)
	{
		const int32 J = (I + 1) % M;
		T.Append({ I, J, J + M, I, J + M, I + M });
	}
	// 側面は、段ごとの縦の帯に分ける(T 字の継ぎ目はあるが、形は閉じている)
	for (int32 Side = 0; Side < 2; ++Side)
	{
		for (int32 I = 0; I < N; ++I)
		{
			const double Y = Side == 0 ? -Width * 0.5 : Width * 0.5;
			const int32 B = V.Num();
			V.Append({ FVector(Run * I, Y, 0.0), FVector(Run * (I + 1), Y, 0.0), FVector(Run * (I + 1), Y, Rise * (I + 1)), FVector(Run * I, Y, Rise * (I + 1)) });
			if (Side == 0)
			{
				T.Append({ B, B + 2, B + 1, B, B + 3, B + 2 });
			}
			else
			{
				T.Append({ B, B + 1, B + 2, B, B + 2, B + 3 });
			}
		}
	}
	FTestWorld Mesh;
	Mesh.AddMesh(V, T);
	int32 Hits = 0;
	for (int32 Case = 0; Case < 4000; ++Case)
	{
		const FVector From(Rng.Range(-150.0, 400.0), Signed(Rng, 180.0), Rng.Range(-120.0, 380.0));
		const FVector To(Rng.Range(-150.0, 400.0), Signed(Rng, 180.0), Rng.Range(-120.0, 380.0));
		FTWHit A;
		FTWHit B;
		TW_CHECKF(Boxes.SweepCapsule(From, To, 26.0, 85.0, A) == Mesh.SweepCapsule(From, To, 26.0, 85.0, B), "Case=%d", Case);
		TW_CHECK(A.bStartPenetrating == B.bStartPenetrating);
		TW_CHECKF(FMath::Abs(A.Time - B.Time) < 1e-9, "Case=%d %.12f %.12f", Case, A.Time, B.Time);
		TW_CHECK(A.bStartPenetrating || (A.Normal - B.Normal).Size() < 1e-6);
		TW_CHECK(Boxes.IsInsideSolid(From) == Mesh.IsInsideSolid(From));
		TW_CHECK(Boxes.LineTrace(From, To, A) == Mesh.LineTrace(From, To, B) && FMath::Abs(A.Time - B.Time) < 1e-9);
		Hits += A.bHit ? 1 : 0;
	}
	TW_CHECK(Hits > 1000);
}

TW_TEST(World_TreeMatchesOneByOne)
{
	FTWRandom Rng(105);
	FTestWorld All;
	TArray<TUniquePtr<FTestWorld>> Singles;
	for (int32 I = 0; I < 150; ++I)
	{
		FSolid S = RandomSolid(Rng, I % 3, 0.0);
		S.Origin = S.Origin * 0.15;
		S.Finish(0.0);
		TUniquePtr<FTestWorld> One = MakeUnique<FTestWorld>();
		for (FTestWorld* W : { &All, One.Get() })
		{
			W->AddMesh(S.Verts, S.Tris, FTestMaterial(static_cast<ETWSurface>(I % 7)));
		}
		Singles.Add(MoveTemp(One));
	}
	for (int32 Case = 0; Case < 300; ++Case)
	{
		const FVector From(Signed(Rng, 600.0), Signed(Rng, 600.0), Signed(Rng, 250.0));
		const FVector To(Signed(Rng, 600.0), Signed(Rng, 600.0), Signed(Rng, 250.0));
		FTWHit Whole;
		All.SweepCapsule(From, To, 26.0, 80.0, Whole);
		FTWHit Best;
		for (const TUniquePtr<FTestWorld>& One : Singles)
		{
			FTWHit H;
			One->SweepCapsule(From, To, 26.0, 80.0, H);
			if (H.bHit && (!Best.bHit || H.Time < Best.Time || H.Depth > Best.Depth))
			{
				Best = H;
			}
		}
		TW_CHECK(Whole.bHit == Best.bHit && Whole.Surface == Best.Surface);
		TW_NEAR(Whole.Time, Best.Time, 1e-12);
		TW_NEAR(Whole.Depth, Best.Depth, 1e-12);
	}
}

TW_TEST(World_KnownContacts)
{
	FTestWorld W;
	W.AddGround(0.0, 50000.0, FTestMaterial(ETWSurface::Wood));
	const int32 Glass = W.AddBoxMinMax(FVector(500.0, -100.0, 0.0), FVector(501.0, 100.0, 300.0), FTestMaterial(ETWSurface::Metal, ETWSurfaceFlags::NoHook));
	FTWHit H;
	TW_CHECK(W.SweepCapsule(FVector(0.0, 0.0, 500.0), FVector(0.0, 0.0, -500.0), 26.0, 85.0, H));
	TW_NEAR(H.Location, FVector(0.0, 0.0, 85.0), 1e-9);
	TW_NEAR(H.Point, FVector::ZeroVector, 1e-9);
	TW_NEAR(H.Normal, FVector::UpVector, 1e-12);
	TW_CHECK(H.Surface == ETWSurface::Wood && H.Body == INDEX_NONE && !H.bStartPenetrating);
	// 厚さ 1 cm の壁を 1 回の長い掃引で貫かない
	TW_CHECK(W.SweepCapsule(FVector(-9000.0, 0.0, 90.0), FVector(9000.0, 0.0, 90.0), 26.0, 85.0, H));
	TW_NEAR(H.Location.X, 474.0, 1e-9);
	TW_NEAR(H.Normal, FVector::BackwardVector, 1e-12);
	TW_NEAR(H.Point, FVector(500.0, 0.0, 90.0), 1e-9);                                // 沿って触れるときは中心の高さ
	TW_CHECK(H.Flags == ETWSurfaceFlags::NoHook && H.Surface == ETWSurface::Metal);
	// 球と箱の上の辺: 45 度で触れる
	TW_CHECK(W.SweepSphere(FVector(400.0, 0.0, 300.0 + 10.0 * UE_DOUBLE_SQRT_2 / 2.0), FVector(500.0, 0.0, 300.0 + 10.0 * UE_DOUBLE_SQRT_2 / 2.0), 10.0, H));
	TW_NEAR(H.Normal, FVector(-UE_DOUBLE_SQRT_2 / 2.0, 0.0, UE_DOUBLE_SQRT_2 / 2.0), 1e-9);
	TW_NEAR(H.Location.X, 500.0 - 10.0 * UE_DOUBLE_SQRT_2 / 2.0, 1e-9);
	TW_CHECK(W.LineTrace(FVector(0.0, 0.0, 100.0), FVector(1000.0, 0.0, 100.0), H));
	TW_NEAR(H.Time, 0.5, 1e-12);
	W.SetPieceEnabled(Glass, false);
	TW_CHECK(!W.LineTrace(FVector(0.0, 0.0, 100.0), FVector(1000.0, 0.0, 100.0), H) && !H.bHit && H.Time == 1.0);
	// 30 度の坂に落ちる
	W.AddRamp(FVector(0.0, 1000.0, 0.0), 0.0, 1000.0, 1000.0 * FMath::Tan(FMath::DegreesToRadians(30.0)), 400.0);
	TW_CHECK(W.SweepCapsule(FVector(500.0, 1000.0, 900.0), FVector(500.0, 1000.0, 0.0), 26.0, 85.0, H));
	TW_NEAR(H.Normal, FVector(-0.5, 0.0, FMath::Sqrt(3.0) / 2.0), 1e-9);
	TW_NEAR(H.Location.Z - 85.0, 500.0 * FMath::Tan(FMath::DegreesToRadians(30.0)) + 26.0 * (2.0 / FMath::Sqrt(3.0) - 1.0), 1e-9);
}

TW_TEST(World_TouchingAndSeams)
{
	// 継ぎ目のある床と壁を、触れたまま・0.5 cm 浮かせて滑っても引っかからない
	FTestWorld W;
	for (int32 I = 0; I < 20; ++I)
	{
		W.AddBoxMinMax(FVector(100.0 * I, -200.0, -20.0), FVector(100.0 * (I + 1), 200.0, 0.0));
		W.AddBoxMinMax(FVector(100.0 * I, 200.0, 0.0), FVector(100.0 * (I + 1), 220.0, 300.0));
	}
	FTWHit H;
	for (const double Gap : { 0.0, 1e-6, 0.5 })
	{
		const FVector A(50.0, 200.0 - 26.0 - Gap, 85.0 + Gap);
		TW_CHECKF(!W.SweepCapsule(A, A + FVector(1800.0, 0.0, 0.0), 26.0, 85.0, H), "Gap=%g Time=%f", Gap, H.Time);
		TW_CHECK(!W.SweepCapsule(A, A + FVector(300.0, -50.0, 40.0), 26.0, 85.0, H));   // 離れる向き
		TW_CHECK(W.SweepCapsule(A, A + FVector(300.0, 0.0, -30.0), 26.0, 85.0, H) && !H.bStartPenetrating);
		TW_NEAR(H.Normal, FVector::UpVector, 1e-9);
		TW_NEAR(H.Time, Gap / 30.0, 1e-9);
		TW_CHECK(!W.SweepCapsule(A, A, 26.0, 85.0, H));                                 // 長さ 0
	}
	// 1 cm 埋まっていれば、離れる向きでも開始時の重なりとして報告する
	const FVector In(150.0, 0.0, 84.0);
	TW_CHECK(W.SweepCapsule(In, In + FVector(0.0, 0.0, 100.0), 26.0, 85.0, H) && H.bStartPenetrating);
	TW_NEAR(H.Depth, 1.0, 1e-9);
	TW_NEAR(H.Normal, FVector::UpVector, 1e-9);
	TW_TRIPS(W.LineTrace(FVector(), In, H));
	// 厚みのない両面の板
	FTestWorld Sheet;
	Sheet.AddMesh({ FVector(0.0, -50.0, -50.0), FVector(0.0, 50.0, -50.0), FVector(0.0, 0.0, 80.0) }, { 0, 1, 2 }, {}, false);
	for (const double Side : { -1.0, 1.0 })
	{
		TW_CHECK(Sheet.SweepSphere(FVector(100.0 * Side, 0.0, 0.0), FVector(-100.0 * Side, 0.0, 0.0), 10.0, H));
		TW_NEAR(H.Normal, FVector(Side, 0.0, 0.0), 1e-9);
		TW_CHECK(Sheet.LineTrace(FVector(100.0 * Side, 0.0, 0.0), FVector(-100.0 * Side, 0.0, 0.0), H) && H.Normal.X == Side);
	}
}

TW_TEST(World_MovingBodies)
{
	FTestWorld W;
	const int32 Lift = W.AddBody(FVector(100.0, 60.0, 10.0), FVector(0.0, 0.0, 100.0));
	const int32 Wheel = W.AddBody(FVector(300.0, 20.0, 20.0), FVector(2000.0, 0.0, 300.0), FQuat::Identity, FTestMaterial(ETWSurface::Metal));
	W.SetBodyVelocity(Lift, FVector(0.0, 0.0, 50.0));
	W.SetBodyPath(Wheel, [](double T) { return FTransform(FRotator(40.0 * T, 90.0 * T, 0.0), FVector(2000.0 + 100.0 * T, 0.0, 300.0)); });
	TW_CHECK(Lift == 0 && Wheel == 1 && W.IsBodyValid(Lift) && W.IsBodyValid(INDEX_NONE) && !W.IsBodyValid(7));
	const double Dt = 1.0 / 480.0;
	FTWHit H;
	for (int32 I = 0; I < 480; ++I)
	{
		// 体に固定した点は、速度の積分どおりに動く
		const FVector Local(250.0, 10.0, -5.0);
		const FVector Before = W.BodyToWorld(Wheel, Local);
		TW_NEAR(W.WorldToBody(Wheel, Before), Local, 1e-9);
		W.Advance(Dt);
		const FVector After = W.BodyToWorld(Wheel, Local);
		TW_NEAR(W.BodyVelocityAt(Wheel, (Before + After) * 0.5), (After - Before) / Dt, 1.0);
	}
	TW_NEAR(W.BodyPose(Lift).GetLocation(), FVector(0.0, 0.0, 150.0), 1e-9);
	TW_NEAR(W.BodyVelocityAt(Lift, FVector(90.0, 0.0, 160.0)), FVector(0.0, 0.0, 50.0), 1e-12);
	TW_CHECK(W.SweepCapsule(FVector(0.0, 0.0, 600.0), FVector(0.0, 0.0, 0.0), 26.0, 85.0, H) && H.Body == Lift);
	TW_NEAR(H.Location.Z, 160.0 + 85.0, 1e-9);
	TW_CHECK(W.LineTrace(FVector(2100.0, 0.0, 900.0), FVector(2100.0, 0.0, 0.0), H) && H.Body == Wheel && H.Surface == ETWSurface::Metal);
	W.DestroyBody(Lift);
	TW_CHECK(!W.IsBodyValid(Lift) && !W.SweepCapsule(FVector(0.0, 0.0, 600.0), FVector(0.0, 0.0, 0.0), 26.0, 85.0, H));
	TW_NEAR(W.BodyVelocityAt(Lift, FVector::ZeroVector), FVector::ZeroVector, 0.0);
}

TW_TEST(World_Speed)
{
	// 街 1 区画ぶんの規模で、移動の試験が現実的な時間で回ること
	FTWRandom Rng(106);
	FTestWorld W;
	W.AddGround();
	for (int32 I = 0; I < 1500; ++I)
	{
		W.AddBox(FVector(Signed(Rng, 6000.0), Signed(Rng, 6000.0), Rng.Range(0.0, 900.0)), FVector(Rng.Range(20.0, 300.0), Rng.Range(20.0, 300.0), Rng.Range(20.0, 300.0)), FRotator(0.0, Signed(Rng, 180.0), 0.0).Quaternion());
	}
	FTWHit H;
	W.LineTrace(FVector::ZeroVector, FVector::UpVector, H);                           // 木を作っておく
	const double T0 = TWTest::Seconds();
	const int32 N = 20000;
	int32 Hits = 0;
	for (int32 I = 0; I < N; ++I)
	{
		const FVector P(Signed(Rng, 5000.0), Signed(Rng, 5000.0), Rng.Range(100.0, 1200.0));
		Hits += W.SweepCapsule(P, P + RandomDir(Rng) * 30.0, 26.0, 85.0, H) ? 1 : 0;
	}
	const double Micro = (TWTest::Seconds() - T0) / N * 1e6;
	std::printf("     掃引 1 回 %.1f マイクロ秒 (当たり %d%%)\n", Micro, Hits * 100 / N);
	TW_CHECKF(Micro < 200.0, "%.1f", Micro);
}
