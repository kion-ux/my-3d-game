// 経路グラフ: 格子による近傍検索と A*
#include "Core/TWNav.h"

namespace TWNavPrivate
{
	constexpr int32 MaxCells = 256;            // 1 辺の格子数の上限
	constexpr double LinkCost[4] = { 1.0, 1.4, 2.2, 1.1 };   // Walk Jump Climb Drop

	static bool InMask(uint32 Mask, uint8 Bit)
	{
		return Bit < 32 && ((Mask >> Bit) & 1u) != 0u;
	}
}

void FTWNavGraph::Reset()
{
	Nodes.Reset();
	Grid.Reset();
	NX = 0;
	NY = 0;
	BuiltNodes = 0;
}

int32 FTWNavGraph::AddNode(const FVector& P, ETWNavKind Kind)
{
	FTWNavNode Node;
	Node.Pos = P;
	Node.Kind = Kind;
	return Nodes.Add(MoveTemp(Node));
}

void FTWNavGraph::AddLink(int32 A, int32 B, ETWNavLink Via, bool bTwoWay)
{
	if (!Nodes.IsValidIndex(A) || !Nodes.IsValidIndex(B) || A == B)
	{
		return;
	}
	FTWNavNode& From = Nodes[A];
	bool bKnown = false;
	for (int32 I = 0; I < From.To.Num() && I < From.Via.Num(); ++I)
	{
		bKnown |= From.To[I] == B && From.Via[I] == static_cast<uint8>(Via);
	}
	if (!bKnown)
	{
		From.To.Add(B);
		From.Via.Add(static_cast<uint8>(Via));
	}
	if (bTwoWay)
	{
		AddLink(B, A, Via, false);
	}
}

int32 FTWNavGraph::CellX(double X) const
{
	// 範囲外や巨大な値でも整数に収まるよう、先に切り詰める
	return FMath::FloorToInt32(FMath::Clamp((X - Origin.X) / Cell, 0.0, NX - 1.0));
}

int32 FTWNavGraph::CellY(double Y) const
{
	return FMath::FloorToInt32(FMath::Clamp((Y - Origin.Y) / Cell, 0.0, NY - 1.0));
}

void FTWNavGraph::Build(double CellSize)
{
	Grid.Reset();
	NX = 0;
	NY = 0;
	BuiltNodes = 0;
	FVector Min = FVector::ZeroVector;
	FVector Max = FVector::ZeroVector;
	bool bAny = false;
	for (const FTWNavNode& Node : Nodes)
	{
		if (Node.Pos.ContainsNaN())
		{
			continue;
		}
		Min = bAny ? Min.ComponentMin(Node.Pos) : Node.Pos;
		Max = bAny ? Max.ComponentMax(Node.Pos) : Node.Pos;
		bAny = true;
	}
	if (!bAny)
	{
		return;
	}
	const FVector Extent = Max - Min;
	Cell = FMath::IsFinite(CellSize) ? FMath::Max(CellSize, 1.0) : 800.0;
	Cell = FMath::Max(Cell, FMath::Max(Extent.X, Extent.Y) / (TWNavPrivate::MaxCells - 1.0));
	Origin = Min;
	NX = FMath::Clamp(FMath::FloorToInt32(Extent.X / Cell) + 1, 1, TWNavPrivate::MaxCells);
	NY = FMath::Clamp(FMath::FloorToInt32(Extent.Y / Cell) + 1, 1, TWNavPrivate::MaxCells);
	Grid.SetNum(NX * NY);
	for (int32 I = 0; I < Nodes.Num(); ++I)
	{
		if (!Nodes[I].Pos.ContainsNaN())
		{
			Grid[CellY(Nodes[I].Pos.Y) * NX + CellX(Nodes[I].Pos.X)].Add(I);
		}
	}
	BuiltNodes = Nodes.Num();
}

int32 FTWNavGraph::Nearest(const FVector& P, uint32 KindMask, double MaxDist) const
{
	if (P.ContainsNaN() || !(MaxDist >= 0.0))
	{
		return INDEX_NONE;
	}
	int32 Best = INDEX_NONE;
	double BestSq = MaxDist * MaxDist;
	const auto Consider = [&](int32 I)
	{
		const FTWNavNode& Node = Nodes[I];
		if (!TWNavPrivate::InMask(KindMask, static_cast<uint8>(Node.Kind)))
		{
			return;
		}
		const double Sq = FVector::DistSquared(P, Node.Pos);
		// 同じ距離なら番号の小さい方
		if (Sq < BestSq || (Sq == BestSq && (Best == INDEX_NONE || I < Best)))
		{
			Best = I;
			BestSq = Sq;
		}
	};
	if (!HasGrid())
	{
		for (int32 I = 0; I < Nodes.Num(); ++I)
		{
			Consider(I);
		}
		return Best;
	}
	const int32 CX = CellX(P.X);
	const int32 CY = CellY(P.Y);
	const int32 Rings = FMath::Max(NX, NY);
	for (int32 R = 0; R < Rings; ++R)
	{
		// 輪 R の節点は、少なくとも (R-1) 升ぶん離れている
		if (R > 1 && FMath::Square((R - 1) * Cell) > BestSq)
		{
			break;
		}
		const int32 Y0 = FMath::Max(CY - R, 0);
		const int32 Y1 = FMath::Min(CY + R, NY - 1);
		for (int32 Y = Y0; Y <= Y1; ++Y)
		{
			const bool bEdge = Y == CY - R || Y == CY + R;
			const int32 Skip = bEdge || R == 0 ? 1 : 2 * R;
			for (int32 X = CX - R; X <= CX + R; X += Skip)
			{
				if (X < 0 || X >= NX)
				{
					continue;
				}
				for (const int32 I : Grid[Y * NX + X])
				{
					Consider(I);
				}
			}
		}
	}
	return Best;
}

void FTWNavGraph::Within(const FVector& P, double Radius, uint32 KindMask, TArray<int32>& Out) const
{
	Out.Reset();
	if (P.ContainsNaN() || !(Radius >= 0.0))
	{
		return;
	}
	const double RadiusSq = Radius * Radius;
	const auto Consider = [&](int32 I)
	{
		if (TWNavPrivate::InMask(KindMask, static_cast<uint8>(Nodes[I].Kind)) && FVector::DistSquared(P, Nodes[I].Pos) <= RadiusSq)
		{
			Out.Add(I);
		}
	};
	if (!HasGrid())
	{
		for (int32 I = 0; I < Nodes.Num(); ++I)
		{
			Consider(I);
		}
		return;
	}
	const int32 X1 = CellX(P.X + Radius);
	const int32 Y1 = CellY(P.Y + Radius);
	for (int32 Y = CellY(P.Y - Radius); Y <= Y1; ++Y)
	{
		for (int32 X = CellX(P.X - Radius); X <= X1; ++X)
		{
			for (const int32 I : Grid[Y * NX + X])
			{
				Consider(I);
			}
		}
	}
	Out.Sort();
}

bool FTWNavGraph::FindPath(int32 Start, int32 Goal, uint32 KindMask, uint32 LinkMask, TArray<FTWPathPoint>& Out, int32 MaxExpand) const
{
	using namespace TWNavPrivate;
	Out.Reset();
	if (!Nodes.IsValidIndex(Start) || !Nodes.IsValidIndex(Goal) || Nodes[Start].Pos.ContainsNaN() || Nodes[Goal].Pos.ContainsNaN())
	{
		return false;
	}
	// 今いる節点の種類は問わない(吹き飛ばされて乗ることがある)。行き先は歩ける所だけ
	if (Start != Goal && !InMask(KindMask, static_cast<uint8>(Nodes[Goal].Kind)))
	{
		return false;
	}

	if (Scratch.Num() < Nodes.Num())
	{
		Scratch.SetNum(Nodes.Num());
	}
	if (++Stamp == 0u)                         // 一周したら印を消す
	{
		for (FScratch& Old : Scratch)
		{
			Old.Stamp = 0u;
		}
		Stamp = 1u;
	}
	double MinCost = LinkCost[2];
	for (uint8 Kind = 0; Kind < 4; ++Kind)
	{
		MinCost = InMask(LinkMask, Kind) ? FMath::Min(MinCost, LinkCost[Kind]) : MinCost;
	}
	const FVector GoalPos = Nodes[Goal].Pos;
	const auto Less = [](const FOpen& A, const FOpen& B)
	{
		return A.F != B.F ? A.F < B.F : A.Node < B.Node;
	};

	Open.Reset();
	FScratch& First = Scratch[Start];
	First = FScratch();
	First.Stamp = Stamp;
	FOpen Item;
	Item.Node = Start;
	Item.F = FVector::Dist(Nodes[Start].Pos, GoalPos) * MinCost;
	Open.HeapPush(Item, Less);

	bool bFound = false;
	int32 Expanded = 0;
	while (Open.Num() > 0)
	{
		Open.HeapPop(Item, Less, EAllowShrinking::No);
		const int32 At = Item.Node;
		FScratch& Here = Scratch[At];
		if (Here.bClosed)
		{
			continue;                          // より安く見つかった後に残った古い項目
		}
		if (At == Goal)
		{
			bFound = true;
			break;
		}
		if (++Expanded > MaxExpand)
		{
			break;
		}
		Here.bClosed = true;
		const FTWNavNode& Node = Nodes[At];
		const int32 NumLinks = FMath::Min(Node.To.Num(), Node.Via.Num());
		for (int32 L = 0; L < NumLinks; ++L)
		{
			const int32 To = Node.To[L];
			const uint8 Via = Node.Via[L];
			if (Via >= 4 || !InMask(LinkMask, Via) || !Nodes.IsValidIndex(To) || !InMask(KindMask, static_cast<uint8>(Nodes[To].Kind)))
			{
				continue;
			}
			FScratch& Next = Scratch[To];
			const double G = Here.G + FVector::Dist(Node.Pos, Nodes[To].Pos) * LinkCost[Via];
			if (!FMath::IsFinite(G) || (Next.Stamp == Stamp && (Next.bClosed || Next.G <= G)))
			{
				continue;
			}
			Next.G = G;
			Next.Parent = At;
			Next.Via = Via;
			Next.Stamp = Stamp;
			Next.bClosed = false;
			FOpen Push;
			Push.Node = To;
			Push.F = G + FVector::Dist(Nodes[To].Pos, GoalPos) * MinCost;
			Open.HeapPush(Push, Less);
		}
	}
	if (!bFound)
	{
		return false;
	}

	int32 Count = 0;
	for (int32 At = Goal; At != INDEX_NONE; At = Scratch[At].Parent)
	{
		++Count;
	}
	Out.SetNum(Count, EAllowShrinking::No);
	for (int32 At = Goal; At != INDEX_NONE; At = Scratch[At].Parent)
	{
		FTWPathPoint& Point = Out[--Count];
		Point.Pos = Nodes[At].Pos;
		Point.Node = At;
		Point.Via = static_cast<ETWNavLink>(Scratch[At].Via);
	}
	return true;
}
