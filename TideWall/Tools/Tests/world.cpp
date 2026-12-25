// 掃引の要点: 直立カプセルと三角形の衝突は「球」と「三角形を上下に引き延ばした角柱」の衝突に等しい。
// 角柱を半径ぶん膨らませた形は、面の平行移動・辺の円柱・頂点の球の和なので、線との交点が閉じた式で求まる。
#include "world.h"

#include <algorithm>
#include <cmath>
#include <limits>

namespace
{
	constexpr double TouchTolerance = 1e-4;
	constexpr double Huge = 1e30;

	struct FAabb
	{
		FVector Min = FVector(Huge);
		FVector Max = FVector(-Huge);

		void Add(const FVector& P)
		{
			Min = FVector::Min(Min, P);
			Max = FVector::Max(Max, P);
		}
		void Add(const FAabb& B)
		{
			Add(B.Min);
			Add(B.Max);
		}
		FVector Center() const { return (Min + Max) * 0.5; }
		bool Overlaps(const FVector& P, const FVector& Ext) const
		{
			return P.X + Ext.X >= Min.X && P.X - Ext.X <= Max.X && P.Y + Ext.Y >= Min.Y && P.Y - Ext.Y <= Max.Y && P.Z + Ext.Z >= Min.Z && P.Z - Ext.Z <= Max.Z;
		}
		/** Ext だけ膨らませた箱に、線分 P + D*[0, TMax] が触れるか */
		bool Hits(const FVector& P, const FVector& D, const FVector& Ext, double TMax) const
		{
			double T0 = 0.0;
			double T1 = TMax;
			const double Lo[3] = { Min.X - Ext.X - P.X, Min.Y - Ext.Y - P.Y, Min.Z - Ext.Z - P.Z };
			const double Hi[3] = { Max.X + Ext.X - P.X, Max.Y + Ext.Y - P.Y, Max.Z + Ext.Z - P.Z };
			const double V[3] = { D.X, D.Y, D.Z };
			for (int I = 0; I < 3; ++I)
			{
				if (std::fabs(V[I]) < 1e-12)
				{
					if (Lo[I] > 0.0 || Hi[I] < 0.0)
					{
						return false;
					}
					continue;
				}
				const double A = Lo[I] / V[I];
				const double B = Hi[I] / V[I];
				T0 = std::max(T0, std::min(A, B));
				T1 = std::min(T1, std::max(A, B));
			}
			return T0 <= T1;
		}
	};

	/** 中央値で割る単純な BVH */
	struct FBvh
	{
		struct FNode
		{
			FAabb Box;
			int32 First = 0;                                 // 葉: Order の先頭 / 節: 右の子(左の子は次の番号)
			int32 Count = 0;                                 // 0 なら節
		};
		std::vector<FNode> Nodes;
		std::vector<int32> Order;

		void Build(const std::vector<FAabb>& Boxes)
		{
			Nodes.clear();
			Order.resize(Boxes.size());
			for (size_t I = 0; I < Order.size(); ++I)
			{
				Order[I] = static_cast<int32>(I);
			}
			if (!Order.empty())
			{
				Split(Boxes, 0, static_cast<int32>(Order.size()));
			}
		}
		void Split(const std::vector<FAabb>& Boxes, int32 First, int32 Count)
		{
			const size_t Self = Nodes.size();
			Nodes.emplace_back();
			FAabb Box;
			FAabb Centers;
			for (int32 I = First; I < First + Count; ++I)
			{
				Box.Add(Boxes[static_cast<size_t>(Order[static_cast<size_t>(I)])]);
				Centers.Add(Boxes[static_cast<size_t>(Order[static_cast<size_t>(I)])].Center());
			}
			Nodes[Self].Box = Box;
			if (Count <= 4)
			{
				Nodes[Self].First = First;
				Nodes[Self].Count = Count;
				return;
			}
			const FVector Size = Centers.Max - Centers.Min;
			const int32 Axis = Size.X >= Size.Y && Size.X >= Size.Z ? 0 : (Size.Y >= Size.Z ? 1 : 2);
			const int32 Half = Count / 2;
			std::nth_element(Order.begin() + First, Order.begin() + First + Half, Order.begin() + First + Count,
				[&](int32 A, int32 B) { return Boxes[static_cast<size_t>(A)].Center()[Axis] < Boxes[static_cast<size_t>(B)].Center()[Axis]; });
			Split(Boxes, First, Half);
			Nodes[Self].First = static_cast<int32>(Nodes.size());
			Split(Boxes, First + Half, Count - Half);
		}
		/** TMax は呼び先が縮めてよい */
		template<typename F>
		void Query(const FVector& P, const FVector& D, const FVector& Ext, const double& TMax, F&& Visit) const
		{
			if (Nodes.empty())
			{
				return;
			}
			int32 Stack[64];
			int32 Num = 0;
			Stack[Num++] = 0;
			while (Num > 0)
			{
				const int32 At = Stack[--Num];
				const FNode& Node = Nodes[static_cast<size_t>(At)];
				if (!Node.Box.Hits(P, D, Ext, TMax))
				{
					continue;
				}
				if (Node.Count > 0)
				{
					for (int32 I = 0; I < Node.Count; ++I)
					{
						Visit(Order[static_cast<size_t>(Node.First + I)]);
					}
					continue;
				}
				Stack[Num++] = Node.First;
				Stack[Num++] = At + 1;
			}
		}
	};

	struct FTri
	{
		FVector A;
		FVector B;
		FVector C;
		FVector N;                                           // 外向き
	};

	/** 掃引の途中経過。T は「今までで一番早い接触」 */
	struct FBest
	{
		double T = 1.0;
		bool bHit = false;
		FVector N = FVector::ZeroVector;

		void Take(double InT, const FVector& InN)
		{
			// ちょうど終点での接触も当たりに数える
			if (InT < T || (!bHit && InT <= T))
			{
				T = InT;
				N = InN;
				bHit = true;
			}
		}
	};

	/** 線 P+D*t が、A を角とする平行四辺形(bQuad)または三角形を R だけ離した面に入る瞬間 */
	void RayFace(const FVector& P, const FVector& D, double R, const FVector& A, const FVector& E1, const FVector& E2, bool bQuad, FBest& Best)
	{
		FVector N = E1 ^ E2;
		const double Area = N.Size();
		if (Area < 1e-9)
		{
			return;                                          // つぶれた面。辺と頂点が受け持つ
		}
		N /= Area;
		double S = (P - A) | N;
		if (S < 0.0)
		{
			N = -N;
			S = -S;
		}
		const double Vn = D | N;
		if (Vn >= -1e-9 * D.Size())
		{
			return;
		}
		const double T = std::max(0.0, (R - S) / Vn);
		if (T > Best.T)
		{
			return;
		}
		const FVector Q = P + D * T - A;
		const double D11 = E1 | E1;
		const double D12 = E1 | E2;
		const double D22 = E2 | E2;
		const double Q1 = Q | E1;
		const double Q2 = Q | E2;
		const double Det = D11 * D22 - D12 * D12;
		const double U = (Q1 * D22 - Q2 * D12) / Det;
		const double V = (Q2 * D11 - Q1 * D12) / Det;
		if (U < 0.0 || V < 0.0 || (bQuad ? (U > 1.0 || V > 1.0) : U + V > 1.0))
		{
			return;
		}
		Best.Take(T, N);
	}

	/** M + V*t の長さが R になる最初の瞬間。離れていくなら負 */
	double RayBall(const FVector& M, const FVector& V, double R)
	{
		const double A = V | V;
		const double B = M | V;
		const double C = (M | M) - R * R;
		if (A < 1e-24 || B >= -1e-9 * R * std::sqrt(A))
		{
			return -1.0;
		}
		if (C <= 0.0)
		{
			return 0.0;
		}
		// かすめるだけの接触は数えない。食い込みは最大でも R*5e-13 で、床の継ぎ目に引っかかるのを防げる
		const double Disc = B * B - A * C;
		return Disc < 1e-12 * A * R * R ? -1.0 : std::max(0.0, C / (-B + std::sqrt(Disc)));      // 桁落ちしない形の根
	}

	void RayEdge(const FVector& P, const FVector& D, double R, const FVector& A, const FVector& E, FBest& Best)
	{
		const double Ee = E | E;
		if (Ee < 1e-18)
		{
			return;
		}
		const FVector M = P - A;
		const FVector Mp = M - E * ((M | E) / Ee);
		const FVector Dp = D - E * ((D | E) / Ee);
		const double T = RayBall(Mp, Dp, R);
		if (T < 0.0 || T > Best.T)
		{
			return;
		}
		const double U = ((M + D * T) | E) / Ee;
		if (U >= 0.0 && U <= 1.0)
		{
			Best.Take(T, (Mp + Dp * T).GetSafeNormal());
		}
	}

	void RayCorner(const FVector& P, const FVector& D, double R, const FVector& A, FBest& Best)
	{
		const double T = RayBall(P - A, D, R);
		if (T >= 0.0 && T <= Best.T)
		{
			Best.Take(T, (P + D * T - A).GetSafeNormal());
		}
	}

	void SweepTri(const FVector& P, const FVector& D, double R, double H, const FTri& Tri, FBest& Best)
	{
		const FVector V[3] = { Tri.A, Tri.B, Tri.C };
		const int32 Layers = H > 0.0 ? 2 : 1;
		for (int32 L = 0; L < Layers; ++L)
		{
			const FVector Up(0.0, 0.0, L == 0 ? H : -H);
			RayFace(P, D, R, V[0] + Up, V[1] - V[0], V[2] - V[0], false, Best);
			for (int32 I = 0; I < 3; ++I)
			{
				RayEdge(P, D, R, V[I] + Up, V[(I + 1) % 3] - V[I], Best);
				RayCorner(P, D, R, V[I] + Up, Best);
			}
		}
		for (int32 I = 0; H > 0.0 && I < 3; ++I)
		{
			const FVector Low = V[I] - FVector(0.0, 0.0, H);
			const FVector Tall(0.0, 0.0, 2.0 * H);
			RayFace(P, D, R, Low, V[(I + 1) % 3] - V[I], Tall, true, Best);
			RayEdge(P, D, R, Low, Tall, Best);
		}
	}

	FVector ClosestOnTri(const FVector& P, const FTri& T)
	{
		// 面の内側に落ちればその足、そうでなければ 3 辺のうち近い点
		const FVector E1 = T.B - T.A;
		const FVector E2 = T.C - T.A;
		const FVector Q = P - T.A;
		const double D11 = E1 | E1;
		const double D12 = E1 | E2;
		const double D22 = E2 | E2;
		const double Det = D11 * D22 - D12 * D12;
		if (Det > 1e-18)
		{
			const double U = ((Q | E1) * D22 - (Q | E2) * D12) / Det;
			const double V = ((Q | E2) * D11 - (Q | E1) * D12) / Det;
			if (U >= 0.0 && V >= 0.0 && U + V <= 1.0)
			{
				return T.A + E1 * U + E2 * V;
			}
		}
		const FVector C[3] = { FMath::ClosestPointOnSegment(P, T.A, T.B), FMath::ClosestPointOnSegment(P, T.B, T.C), FMath::ClosestPointOnSegment(P, T.C, T.A) };
		int32 Near = 0;
		for (int32 I = 1; I < 3; ++I)
		{
			Near = FVector::DistSquared(P, C[I]) < FVector::DistSquared(P, C[Near]) ? I : Near;
		}
		return C[Near];
	}

	/** 線分どうしの最短点 */
	void ClosestSegSeg(const FVector& P1, const FVector& D1, const FVector& P2, const FVector& D2, FVector& C1, FVector& C2)
	{
		const FVector R = P1 - P2;
		const double A = D1 | D1;
		const double E = D2 | D2;
		const double F = D2 | R;
		const double C = D1 | R;
		const double B = D1 | D2;
		const double Denom = A * E - B * B;
		double S = Denom > 1e-12 * A * E ? FMath::Clamp((B * F - C * E) / Denom, 0.0, 1.0) : 0.5;
		double T = E > 1e-18 ? (B * S + F) / E : 0.0;
		if (T < 0.0 || T > 1.0 || E <= 1e-18)
		{
			T = FMath::Clamp(T, 0.0, 1.0);
			S = A > 1e-18 ? FMath::Clamp((B * T - C) / A, 0.0, 1.0) : 0.0;
		}
		C1 = P1 + D1 * S;
		C2 = P2 + D2 * T;
	}

	/** 上下の線分(中心 P, 半分の長さ H)と三角形の最短距離。同じ近さなら中心の高さに近い点を選ぶ */
	double SegTriDistance(const FVector& P, double H, const FTri& Tri, FVector& OnSeg, FVector& OnTri)
	{
		OnSeg = P;
		OnTri = ClosestOnTri(P, Tri);
		double Best = FVector::Dist(OnSeg, OnTri);
		if (H <= 0.0)
		{
			return Best;
		}
		const auto Offer = [&](const FVector& S, const FVector& Q)
		{
			const double Dist = FVector::Dist(S, Q);
			if (Dist < Best - 1e-9)
			{
				Best = Dist;
				OnSeg = S;
				OnTri = Q;
			}
		};
		const FVector Low = P - FVector(0.0, 0.0, H);
		const FVector Span(0.0, 0.0, 2.0 * H);
		Offer(Low, ClosestOnTri(Low, Tri));
		Offer(Low + Span, ClosestOnTri(Low + Span, Tri));
		const FVector V[3] = { Tri.A, Tri.B, Tri.C };
		for (int32 I = 0; I < 3; ++I)
		{
			FVector S;
			FVector Q;
			ClosestSegSeg(Low, Span, V[I], V[(I + 1) % 3] - V[I], S, Q);
			Offer(S, Q);
		}
		if (std::fabs(Tri.N.Z) > 1e-12)
		{
			const double T = ((Tri.A - Low) | Tri.N) / (Span.Z * Tri.N.Z);
			if (T >= 0.0 && T <= 1.0)
			{
				const FVector S = Low + Span * T;
				Offer(S, ClosestOnTri(S, Tri));
			}
		}
		return Best;
	}
}

struct FTestPiece
{
	std::vector<FTri> Tris;
	FAabb Box;
	bool bConvex = false;
	bool bClosed = true;
	bool bEnabled = true;
	std::vector<FVector> Verts;                              // 凸のときだけ
	/** 凸のときだけ: 上下に引き延ばした形の面になりうる向きと、その向きの支持値 */
	std::vector<FVector> Dirs;
	std::vector<double> Support;
	std::vector<FAabb> TriBoxes;
	FBvh Tree;                                               // 三角形が多いときだけ
	FTestMaterial Material;
	int32 Body = INDEX_NONE;

	void AddTri(const FVector& A, const FVector& B, const FVector& C, const FVector& Outward)
	{
		const FVector N = ((B - A) ^ (C - A)).GetSafeNormal(1e-20);
		if (!N.IsZero())
		{
			Tris.push_back({ A, B, C, Outward.IsZero() || (N | Outward) > 0.0 ? N : -N });
		}
	}
	void AddDir(const FVector& Raw)
	{
		const FVector N = Raw.GetSafeNormal(1e-20);
		if (N.IsZero())
		{
			return;
		}
		for (const FVector& D : Dirs)
		{
			if ((D | N) > 1.0 - 1e-13)
			{
				return;
			}
		}
		double S = -Huge;
		for (const FVector& V : Verts)
		{
			S = std::max(S, V | N);
		}
		Dirs.push_back(N);
		Support.push_back(S);
	}
	void Finish()
	{
		Box = FAabb();
		TriBoxes.clear();
		for (const FTri& T : Tris)
		{
			FAabb B;
			B.Add(T.A);
			B.Add(T.B);
			B.Add(T.C);
			TriBoxes.push_back(B);
			Box.Add(B);
		}
		if (Tris.size() > 24)
		{
			Tree.Build(TriBoxes);
		}
	}
	template<typename F>
	void ForTris(const FVector& P, const FVector& D, const FVector& Ext, const double& TMax, F&& Visit) const
	{
		if (!Tree.Nodes.empty())
		{
			Tree.Query(P, D, Ext, TMax, [&](int32 I)
			{
				if (TriBoxes[static_cast<size_t>(I)].Hits(P, D, Ext, TMax))
				{
					Visit(Tris[static_cast<size_t>(I)]);
				}
			});
			return;
		}
		for (size_t I = 0; I < Tris.size(); ++I)
		{
			if (TriBoxes[I].Hits(P, D, Ext, TMax))
			{
				Visit(Tris[I]);
			}
		}
	}

	bool Contains(const FVector& P) const
	{
		if (!bClosed || !Box.Overlaps(P, FVector::ZeroVector))
		{
			return false;
		}
		if (bConvex)
		{
			return Separation(P, 0.0, nullptr) < 0.0;
		}
		// 斜めの線が面を出入りする回数の差。辺をかすめる不運に備えて 3 本の多数決
		const FVector Rays[3] = { FVector(0.5377, 0.2131, 0.8157), FVector(-0.3412, 0.8829, 0.3227), FVector(0.1873, -0.4519, -0.8722) };
		int32 Votes = 0;
		for (const FVector& Ray : Rays)
		{
			const FVector D = Ray * ((Box.Max - Box.Min).Size() * 1.5 + 1.0);
			int32 Winding = 0;
			const double One = 1.0;
			ForTris(P, D, FVector(1e-6), One, [&](const FTri& T)
			{
				double Time = 0.0;
				if (RayTri(P, D, T, Time))
				{
					Winding += (T.N | D) > 0.0 ? 1 : -1;
				}
			});
			Votes += Winding != 0 ? 1 : 0;
		}
		return Votes >= 2;
	}

	/** 凸: 上下の線分との符号つき距離の下限。0 以下なら、線分が中にあって正確なめり込み量になる */
	double Separation(const FVector& P, double H, FVector* OutDir) const
	{
		double Best = -Huge;
		for (size_t I = 0; I < Dirs.size(); ++I)
		{
			const double S = (Dirs[I] | P) - H * std::fabs(Dirs[I].Z) - Support[I];
			if (S > Best)
			{
				Best = S;
				if (OutDir)
				{
					*OutDir = Dirs[I];
				}
			}
		}
		return Best;
	}

	static bool RayTri(const FVector& P, const FVector& D, const FTri& T, double& OutT)
	{
		const double Vn = D | T.N;
		if (std::fabs(Vn) < 1e-12 * D.Size())
		{
			return false;
		}
		OutT = ((T.A - P) | T.N) / Vn;
		if (OutT < 0.0 || OutT > 1.0)
		{
			return false;
		}
		const FVector Q = P + D * OutT;
		// 隣の三角形とのあいだに隙間を作らないよう、ごくわずかに広く取る
		const double Slack = -1e-9;
		const FVector V[3] = { T.A, T.B, T.C };
		const double Winding = (((T.B - T.A) ^ (T.C - T.A)) | T.N) > 0.0 ? 1.0 : -1.0;
		for (int32 I = 0; I < 3; ++I)
		{
			const FVector E = V[(I + 1) % 3] - V[I];
			if (Winding * ((E ^ (Q - V[I])) | T.N) < Slack * E.Size())
			{
				return false;
			}
		}
		return true;
	}

	/** 重なっていれば深さ(>0)。OutN*深さ だけ動かすと離れる */
	double Overlap(const FVector& P, double R, double H, FVector& OutN, FVector& OutPoint) const
	{
		const FVector Ext(R, R, R + H);
		if (!Box.Overlaps(P, Ext))
		{
			return 0.0;
		}
		if (bConvex)
		{
			const double S = Separation(P, H, &OutN);
			if (S >= R - TouchTolerance)
			{
				return 0.0;
			}
			if (S <= 1e-7)
			{
				OutPoint = P - OutN * (S + H * std::fabs(OutN.Z));
				return R - S;
			}
		}
		double Best = Huge;
		FVector OnSeg = P;
		FVector OnTri = P;
		const double One = 1.0;
		ForTris(P, FVector::ZeroVector, Ext, One, [&](const FTri& T)
		{
			FVector S;
			FVector Q;
			const double Dist = SegTriDistance(P, H, T, S, Q);
			if (Dist < Best)
			{
				Best = Dist;
				OnSeg = S;
				OnTri = Q;
			}
		});
		if (!bConvex && (Best < 1e-7 || Contains(P)))
		{
			return DeepExit(P, R, H, OutN, OutPoint);
		}
		if (Best >= R - TouchTolerance)
		{
			return 0.0;
		}
		OutN = (OnSeg - OnTri) / Best;
		OutPoint = OnTri;
		return R - Best;
	}

	/** 凹んだメッシュに軸まで埋まった場合: 外から逆向きに掃引し、一番近い「確実に空いている」位置を探す */
	double DeepExit(const FVector& P, double R, double H, FVector& OutN, FVector& OutPoint) const
	{
		std::vector<FVector> Tries = { FVector::UpVector, FVector::DownVector };
		for (int32 I = 0; I < 8; ++I)
		{
			Tries.push_back(FVector::ForwardVector.RotateAngleAxis(45.0 * I, FVector::UpVector));
		}
		const double One = 1.0;
		ForTris(P, FVector::ZeroVector, FVector(R, R, R + H), One, [&](const FTri& T)
		{
			for (const FVector& D : Tries)
			{
				if ((D | T.N) > 0.9999)
				{
					return;
				}
			}
			if (Tries.size() < 40)
			{
				Tries.push_back(T.N);
				if (!bClosed)
				{
					Tries.push_back(-T.N);
				}
			}
		});
		const double Reach = (Box.Max - Box.Min).Size() + 2.0 * (R + H) + 1.0;
		double Best = Huge;
		for (const FVector& D : Tries)
		{
			FBest Hit;
			const FVector Start = P + D * Reach;
			SweepAll(Start, D * -Reach, R, H, Hit);
			const double Exit = Hit.bHit ? Reach * (1.0 - Hit.T) : 0.0;
			if (Hit.bHit && Exit < Best)
			{
				Best = Exit;
				OutN = D;
				OutPoint = P + D * (Exit - R - H * std::fabs(D.Z));
			}
		}
		return Best < Huge ? Best : 0.0;
	}

	const FTri* SweepAll(const FVector& P, const FVector& D, double R, double H, FBest& Best) const
	{
		const FTri* Hit = nullptr;
		const double Pad = 1e-3;
		ForTris(P, D, FVector(R + Pad, R + Pad, R + H + Pad), Best.T, [&](const FTri& T)
		{
			const double Old = Best.T;
			const bool bHad = Best.bHit;
			SweepTri(P, D, R, H, T, Best);
			if (Best.T < Old || (Best.bHit && !bHad))
			{
				Hit = &T;
			}
		});
		return Hit;
	}
};

namespace
{
	/** 点群の凸包。全ての 3 点の組を試すので、数十点までの部品用 */
	std::unique_ptr<FTestPiece> MakeHull(const std::vector<FVector>& Points)
	{
		auto Piece = std::make_unique<FTestPiece>();
		Piece->bConvex = true;
		Piece->Verts = Points;
		FAabb Bounds;
		for (const FVector& P : Points)
		{
			Bounds.Add(P);
		}
		const double Eps = 1e-9 * ((Bounds.Max - Bounds.Min).Size() + Bounds.Max.GetAbsMax() + Bounds.Min.GetAbsMax()) + 1e-9;
		struct FFace
		{
			FVector N;
			double D;
		};
		std::vector<FFace> Faces;
		const size_t Num = Points.size();
		for (size_t I = 0; I < Num; ++I)
		{
			for (size_t J = I + 1; J < Num; ++J)
			{
				for (size_t K = J + 1; K < Num; ++K)
				{
					FVector N = (Points[J] - Points[I]) ^ (Points[K] - Points[I]);
					const double Area = N.Size();
					if (Area < 1e-6)
					{
						continue;
					}
					N /= Area;
					double Lo = 0.0;
					double Hi = 0.0;
					for (const FVector& P : Points)
					{
						const double S = (P - Points[I]) | N;
						Lo = std::min(Lo, S);
						Hi = std::max(Hi, S);
					}
					if (Hi > Eps && Lo < -Eps)
					{
						continue;
					}
					N = Hi > Eps ? -N : N;
					const double D = N | Points[I];
					bool bKnown = false;
					for (const FFace& F : Faces)
					{
						bKnown = bKnown || ((F.N | N) > 1.0 - 1e-9 && std::fabs(F.D - D) < Eps * 4.0);
					}
					if (!bKnown)
					{
						Faces.push_back({ N, D });
					}
				}
			}
		}
		checkf(Faces.size() >= 4, TEXT("凸包がつぶれている (点 %d 個)"), static_cast<int32>(Num));
		for (const FFace& F : Faces)
		{
			std::vector<FVector> Ring;
			FVector Mid = FVector::ZeroVector;
			for (const FVector& P : Points)
			{
				if (std::fabs((P | F.N) - F.D) < Eps * 4.0)
				{
					Ring.push_back(P);
					Mid += P;
				}
			}
			Mid /= static_cast<double>(Ring.size());
			FVector U;
			FVector V;
			F.N.FindBestAxisVectors(U, V);
			std::sort(Ring.begin(), Ring.end(), [&](const FVector& A, const FVector& B)
			{
				return std::atan2((A - Mid) | V, (A - Mid) | U) < std::atan2((B - Mid) | V, (B - Mid) | U);
			});
			Piece->AddDir(F.N);
			for (size_t I = 0; I < Ring.size(); ++I)
			{
				const FVector& Next = Ring[(I + 1) % Ring.size()];
				if (I + 1 < Ring.size())
				{
					Piece->AddTri(Ring[0], Ring[I], Next, F.N);
				}
				// 隣の面が同じ辺を逆向きにたどるので、反対向きもそちらで加わる
				Piece->AddDir((Next - Ring[I]) ^ FVector::UpVector);
			}
		}
		Piece->Finish();
		return Piece;
	}

	std::vector<FVector> ToStd(const TArray<FVector>& In)
	{
		return std::vector<FVector>(In.GetData(), In.GetData() + In.Num());
	}

	std::vector<FVector> BoxCorners(const FVector& E)
	{
		std::vector<FVector> C;
		for (int32 I = 0; I < 8; ++I)
		{
			C.push_back(FVector((I & 1) ? E.X : -E.X, (I & 2) ? E.Y : -E.Y, (I & 4) ? E.Z : -E.Z));
		}
		return C;
	}
}

struct FTestWorld::FBody
{
	std::vector<FVector> Local;
	FTransform Pose;
	FVector Velocity = FVector::ZeroVector;
	FVector Spin = FVector::ZeroVector;
	TFunction<FTransform(double)> Path;
	FTestMaterial Material;
	std::unique_ptr<FTestPiece> Piece;
	bool bValid = true;
	int32 Index = INDEX_NONE;
};

struct FTestWorld::FImpl
{
	std::vector<std::unique_ptr<FTestPiece>> Pieces;
	std::vector<std::unique_ptr<FBody>> Bodies;
	mutable FBvh Tree;
	mutable bool bDirty = true;

	template<typename F>
	void ForPieces(const FVector& P, const FVector& D, const FVector& Ext, const double& TMax, F&& Visit) const
	{
		if (bDirty)
		{
			std::vector<FAabb> Boxes;
			for (const auto& Piece : Pieces)
			{
				Boxes.push_back(Piece->Box);
			}
			Tree.Build(Boxes);
			bDirty = false;
		}
		Tree.Query(P, D, Ext, TMax, [&](int32 I)
		{
			const FTestPiece& Piece = *Pieces[static_cast<size_t>(I)];
			if (Piece.bEnabled && Piece.Box.Hits(P, D, Ext, TMax))
			{
				Visit(Piece);
			}
		});
		for (const auto& Body : Bodies)
		{
			if (Body->bValid && Body->Piece->Box.Hits(P, D, Ext, TMax))
			{
				Visit(*Body->Piece);
			}
		}
	}
	FBody& Get(int32 Body) const
	{
		check(Body >= 0 && Body < static_cast<int32>(Bodies.size()));
		return *Bodies[static_cast<size_t>(Body)];
	}
};

FTestWorld::FTestWorld() : Impl(std::make_unique<FImpl>()) {}
FTestWorld::~FTestWorld() = default;

int32 FTestWorld::AddPiece(std::unique_ptr<FTestPiece> Piece, FTestMaterial Material)
{
	Piece->Material = Material;
	Impl->Pieces.push_back(std::move(Piece));
	Impl->bDirty = true;
	return static_cast<int32>(Impl->Pieces.size()) - 1;
}

int32 FTestWorld::AddBox(const FVector& Center, const FVector& HalfExtent, const FQuat& Rotation, FTestMaterial Material)
{
	std::vector<FVector> C = BoxCorners(HalfExtent);
	for (FVector& V : C)
	{
		V = Center + Rotation.RotateVector(V);
	}
	return AddPiece(MakeHull(C), Material);
}

int32 FTestWorld::AddBoxMinMax(const FVector& Min, const FVector& Max, FTestMaterial Material)
{
	return AddBox((Min + Max) * 0.5, (Max - Min) * 0.5, FQuat::Identity, Material);
}

int32 FTestWorld::AddGround(double Z, double HalfSize, FTestMaterial Material)
{
	return AddBox(FVector(0.0, 0.0, Z - 500.0), FVector(HalfSize, HalfSize, 500.0), FQuat::Identity, Material);
}

int32 FTestWorld::AddConvex(const TArray<FVector>& Points, FTestMaterial Material)
{
	return AddPiece(MakeHull(ToStd(Points)), Material);
}

int32 FTestWorld::AddPrism(const TArray<FVector2D>& Footprint, double Z0, double Z1, FTestMaterial Material)
{
	std::vector<FVector> P;
	for (const FVector2D& V : Footprint)
	{
		P.push_back(FVector(V, Z0));
		P.push_back(FVector(V, Z1));
	}
	return AddPiece(MakeHull(P), Material);
}

int32 FTestWorld::AddColumn(const FVector& Base, double Radius, double Height, int32 Sides, FTestMaterial Material)
{
	TArray<FVector2D> Foot;
	for (int32 I = 0; I < Sides; ++I)
	{
		Foot.Add(FVector2D(Base) + FVector2D(Radius, 0.0).GetRotated(360.0 * I / Sides));
	}
	return AddPrism(Foot, Base.Z, Base.Z + Height, Material);
}

int32 FTestWorld::AddRamp(const FVector& Base, double YawDeg, double Length, double Rise, double Width, FTestMaterial Material)
{
	const FQuat Q = FRotator(0.0, YawDeg, 0.0).Quaternion();
	std::vector<FVector> P;
	for (const double Y : { -Width * 0.5, Width * 0.5 })
	{
		for (const FVector& V : { FVector(0.0, Y, 0.0), FVector(Length, Y, 0.0), FVector(Length, Y, Rise) })
		{
			P.push_back(Base + Q.RotateVector(V));
		}
	}
	return AddPiece(MakeHull(P), Material);
}

int32 FTestWorld::AddMesh(const TArray<FVector>& Vertices, const TArray<int32>& Triangles, FTestMaterial Material, bool bClosed)
{
	check(Triangles.Num() % 3 == 0);
	auto Piece = std::make_unique<FTestPiece>();
	Piece->bClosed = bClosed;
	double Volume = 0.0;
	for (int32 I = 0; I < Triangles.Num(); I += 3)
	{
		const FVector& A = Vertices[Triangles[I]];
		const FVector& B = Vertices[Triangles[I + 1]];
		const FVector& C = Vertices[Triangles[I + 2]];
		const FVector& O = Vertices[Triangles[0]];
		Volume += (A - O) | ((B - O) ^ (C - O));
		Piece->AddTri(A, B, C, FVector::ZeroVector);
	}
	if (bClosed && Volume < 0.0)
	{
		for (FTri& T : Piece->Tris)
		{
			T.N = -T.N;
		}
	}
	Piece->Finish();
	return AddPiece(std::move(Piece), Material);
}

void FTestWorld::SetPieceEnabled(int32 Piece, bool bEnabled)
{
	check(Piece >= 0 && Piece < NumPieces());
	Impl->Pieces[static_cast<size_t>(Piece)]->bEnabled = bEnabled;
}

void FTestWorld::Clear()
{
	Impl = std::make_unique<FImpl>();
	Now = 0.0;
}

int32 FTestWorld::NumPieces() const
{
	return static_cast<int32>(Impl->Pieces.size());
}

void FTestWorld::PlaceBody(FBody& Body)
{
	std::vector<FVector> P = Body.Local;
	for (FVector& V : P)
	{
		V = Body.Pose.TransformPosition(V);
	}
	Body.Piece = MakeHull(P);
	Body.Piece->Material = Body.Material;
	Body.Piece->Body = Body.Index;
}

int32 FTestWorld::AddBody(const FVector& HalfExtent, const FVector& Location, const FQuat& Rotation, FTestMaterial Material)
{
	TArray<FVector> Points;
	for (const FVector& V : BoxCorners(HalfExtent))
	{
		Points.Add(V);
	}
	return AddConvexBody(Points, Location, Rotation, Material);
}

int32 FTestWorld::AddConvexBody(const TArray<FVector>& LocalPoints, const FVector& Location, const FQuat& Rotation, FTestMaterial Material)
{
	auto Body = std::make_unique<FBody>();
	Body->Local = ToStd(LocalPoints);
	Body->Pose = FTransform(Rotation, Location);
	Body->Material = Material;
	Body->Index = static_cast<int32>(Impl->Bodies.size());
	PlaceBody(*Body);
	Impl->Bodies.push_back(std::move(Body));
	return static_cast<int32>(Impl->Bodies.size()) - 1;
}

void FTestWorld::SetBodyVelocity(int32 Body, const FVector& Velocity, const FVector& AngularVelocity)
{
	Impl->Get(Body).Velocity = Velocity;
	Impl->Get(Body).Spin = AngularVelocity;
}

void FTestWorld::SetBodyPath(int32 Body, TFunction<FTransform(double)> Path)
{
	FBody& B = Impl->Get(Body);
	B.Pose = Path(Now);
	B.Path = MoveTemp(Path);
	PlaceBody(B);
}

void FTestWorld::SetBodyPose(int32 Body, const FVector& Location, const FQuat& Rotation)
{
	FBody& B = Impl->Get(Body);
	B.Pose = FTransform(Rotation, Location);
	PlaceBody(B);
}

void FTestWorld::DestroyBody(int32 Body)
{
	Impl->Get(Body).bValid = false;
}

const FTransform& FTestWorld::BodyPose(int32 Body) const
{
	return Impl->Get(Body).Pose;
}

void FTestWorld::Advance(double Dt)
{
	check(Dt > 0.0);
	Now += Dt;
	for (const auto& Body : Impl->Bodies)
	{
		const FTransform Old = Body->Pose;
		if (Body->Path.IsSet())
		{
			Body->Pose = Body->Path(Now);
			FQuat Turn = Body->Pose.GetRotation() * Old.GetRotation().Inverse();
			Turn.EnforceShortestArcWith(FQuat::Identity);
			Body->Velocity = (Body->Pose.GetLocation() - Old.GetLocation()) / Dt;
			Body->Spin = Turn.ToRotationVector() / Dt;
		}
		else
		{
			const FQuat Turn = FQuat::MakeFromRotationVector(Body->Spin * Dt);
			Body->Pose = FTransform((Turn * Old.GetRotation()).GetNormalized(), Old.GetLocation() + Body->Velocity * Dt);
		}
		if (!Body->Velocity.IsZero() || !Body->Spin.IsZero())
		{
			PlaceBody(*Body);
		}
	}
}

double FTestWorld::Penetration(const FVector& Center, double Radius, double HalfHeight, FTWHit* Out) const
{
	const double H = FMath::Max(0.0, HalfHeight - Radius);
	double Deepest = 0.0;
	const double One = 1.0;
	Impl->ForPieces(Center, FVector::ZeroVector, FVector(Radius, Radius, Radius + H), One, [&](const FTestPiece& Piece)
	{
		FVector N = FVector::UpVector;
		FVector Point = Center;
		const double Depth = Piece.Overlap(Center, Radius, H, N, Point);
		if (Depth > Deepest)
		{
			Deepest = Depth;
			if (Out)
			{
				Out->bHit = true;
				Out->bStartPenetrating = true;
				Out->Time = 0.0;
				Out->Location = Center;
				Out->Point = Point;
				Out->Normal = N;
				Out->Depth = Depth;
				Out->Body = Piece.Body;
				Out->Surface = Piece.Material.Surface;
				Out->Flags = Piece.Material.Flags;
			}
		}
	});
	return Deepest;
}

double FTestWorld::Clearance(const FVector& Center, double Radius, double HalfHeight, double MaxDistance) const
{
	const double Depth = Penetration(Center, Radius, HalfHeight);
	if (Depth > 0.0)
	{
		return -Depth;
	}
	const double H = FMath::Max(0.0, HalfHeight - Radius);
	const double R = Radius + MaxDistance;
	double Best = R;
	const double One = 1.0;
	Impl->ForPieces(Center, FVector::ZeroVector, FVector(R, R, R + H), One, [&](const FTestPiece& Piece)
	{
		Piece.ForTris(Center, FVector::ZeroVector, FVector(R, R, R + H), One, [&](const FTri& T)
		{
			FVector S;
			FVector Q;
			Best = std::min(Best, SegTriDistance(Center, H, T, S, Q));
		});
	});
	return std::max(0.0, Best - Radius);
}

bool FTestWorld::IsInsideSolid(const FVector& P) const
{
	bool bInside = false;
	const double One = 1.0;
	Impl->ForPieces(P, FVector::ZeroVector, FVector::ZeroVector, One, [&](const FTestPiece& Piece) { bInside = bInside || Piece.Contains(P); });
	return bInside;
}

bool FTestWorld::Sweep(const FVector& From, const FVector& To, double Radius, double SegHalf, FTWHit& Out) const
{
	checkf(!From.ContainsNaN() && !To.ContainsNaN(), TEXT("掃引に NaN が渡された"));
	++NumQueries;
	Out = FTWHit();
	Out.Location = To;
	Out.Point = To;
	if (Penetration(From, Radius, SegHalf + Radius, &Out) > 0.0)
	{
		return true;
	}
	const FVector D = To - From;
	if (D.SizeSquared() < 1e-20)
	{
		return false;
	}
	FBest Best;
	const FTri* HitTri = nullptr;
	const FTestPiece* HitPiece = nullptr;
	const double Pad = 1e-3;
	Impl->ForPieces(From, D, FVector(Radius + Pad, Radius + Pad, Radius + SegHalf + Pad), Best.T, [&](const FTestPiece& Piece)
	{
		if (const FTri* Hit = Piece.SweepAll(From, D, Radius, SegHalf, Best))
		{
			HitTri = Hit;
			HitPiece = &Piece;
		}
	});
	if (!HitTri)
	{
		return false;
	}
	FVector OnSeg;
	Out.bHit = true;
	Out.Time = Best.T;
	Out.Location = From + D * Best.T;
	Out.Normal = Best.N;
	SegTriDistance(Out.Location, SegHalf, *HitTri, OnSeg, Out.Point);
	Out.Body = HitPiece->Body;
	Out.Surface = HitPiece->Material.Surface;
	Out.Flags = HitPiece->Material.Flags;
	return true;
}

bool FTestWorld::SweepCapsule(const FVector& From, const FVector& To, double Radius, double HalfHeight, FTWHit& Out) const
{
	checkf(Radius > 0.0 && HalfHeight > 0.0, TEXT("カプセルの寸法がおかしい"));
	return Sweep(From, To, Radius, FMath::Max(0.0, HalfHeight - Radius), Out);
}

bool FTestWorld::SweepSphere(const FVector& From, const FVector& To, double Radius, FTWHit& Out) const
{
	return Radius <= 0.0 ? LineTrace(From, To, Out) : Sweep(From, To, Radius, 0.0, Out);
}

bool FTestWorld::LineTrace(const FVector& From, const FVector& To, FTWHit& Out) const
{
	checkf(!From.ContainsNaN() && !To.ContainsNaN(), TEXT("線に NaN が渡された"));
	++NumQueries;
	Out = FTWHit();
	Out.Location = To;
	Out.Point = To;
	const FVector D = To - From;
	const FTestPiece* HitPiece = nullptr;
	double Best = 1.0;
	Impl->ForPieces(From, D, FVector(1e-6), Best, [&](const FTestPiece& Piece)
	{
		if (Out.bStartPenetrating)
		{
			return;
		}
		if (Piece.Contains(From))
		{
			// 最寄りの面へ押し出す向きと距離
			double Near = Huge;
			for (const FTri& T : Piece.Tris)
			{
				const FVector Q = ClosestOnTri(From, T);
				if (FVector::Dist(Q, From) < Near)
				{
					Near = FVector::Dist(Q, From);
					Out.Normal = T.N;
				}
			}
			Out.bStartPenetrating = true;
			Out.Depth = Near;
			Best = 0.0;
			HitPiece = &Piece;
			return;
		}
		Piece.ForTris(From, D, FVector(1e-6), Best, [&](const FTri& T)
		{
			double Time = 0.0;
			if ((Piece.bClosed && (D | T.N) >= 0.0) || !FTestPiece::RayTri(From, D, T, Time) || Time > Best)
			{
				return;
			}
			Best = Time;
			HitPiece = &Piece;
			Out.Normal = (D | T.N) > 0.0 ? -T.N : T.N;
		});
	});
	if (!HitPiece)
	{
		return false;
	}
	Out.bHit = true;
	Out.Time = Best;
	Out.Location = From + D * Best;
	Out.Point = Out.Location;
	Out.Body = HitPiece->Body;
	Out.Surface = HitPiece->Material.Surface;
	Out.Flags = HitPiece->Material.Flags;
	return true;
}

FVector FTestWorld::BodyVelocityAt(int32 Body, const FVector& P) const
{
	if (!IsBodyValid(Body) || Body == INDEX_NONE)
	{
		return FVector::ZeroVector;
	}
	const FBody& B = Impl->Get(Body);
	return B.Velocity + (B.Spin ^ (P - B.Pose.GetLocation()));
}

FVector FTestWorld::WorldToBody(int32 Body, const FVector& World) const
{
	return Body == INDEX_NONE ? World : Impl->Get(Body).Pose.InverseTransformPosition(World);
}

FVector FTestWorld::BodyToWorld(int32 Body, const FVector& Local) const
{
	return Body == INDEX_NONE ? Local : Impl->Get(Body).Pose.TransformPosition(Local);
}

bool FTestWorld::IsBodyValid(int32 Body) const
{
	return Body == INDEX_NONE || (Body >= 0 && Body < static_cast<int32>(Impl->Bodies.size()) && Impl->Get(Body).bValid);
}
