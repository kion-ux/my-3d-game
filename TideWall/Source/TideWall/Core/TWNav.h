// 屋根・街路・回廊をつなぐ経路グラフ。市街を手続き生成しているので歩ける面は既知であり、NavMesh の焼き込みが要らない
#pragma once

#include "Core/TWCoreTypes.h"

enum class ETWNavKind : uint8 { Street, Roof, Gallery, Perch, Air };
enum class ETWNavLink : uint8 { Walk, Jump, Climb, Drop };

struct FTWNavNode
{
	FVector Pos = FVector::ZeroVector;
	ETWNavKind Kind = ETWNavKind::Street;
	TArray<int32> To;
	TArray<uint8> Via;                 // ETWNavLink。To と同じ並び
};

struct FTWPathPoint
{
	FVector Pos = FVector::ZeroVector;
	ETWNavLink Via = ETWNavLink::Walk; // この点へ来る手段
	int32 Node = INDEX_NONE;
};

class FTWNavGraph
{
public:
	TArray<FTWNavNode> Nodes;

	void Reset();
	int32 AddNode(const FVector& P, ETWNavKind Kind);
	void AddLink(int32 A, int32 B, ETWNavLink Via, bool bTwoWay);
	/** 近傍検索用の格子を作る。ノード追加後に 1 度呼ぶ */
	void Build(double CellSize = 800.0);

	/** KindMask は (1<<ETWNavKind) の和 */
	int32 Nearest(const FVector& P, uint32 KindMask, double MaxDist) const;
	void Within(const FVector& P, double Radius, uint32 KindMask, TArray<int32>& Out) const;
	/** LinkMask は (1<<ETWNavLink) の和。Out は Start を先頭に含む。見つからなければ空にして false。ゲームスレッド専用 */
	bool FindPath(int32 Start, int32 Goal, uint32 KindMask, uint32 LinkMask, TArray<FTWPathPoint>& Out, int32 MaxExpand = 2000) const;

private:
	double Cell = 800.0;
	FVector Origin = FVector::ZeroVector;
	int32 NX = 0;
	int32 NY = 0;
	TArray<TArray<int32>> Grid;
	int32 BuiltNodes = 0;              // Build 時の節点数。食い違えば総当たりに戻る

	struct FOpen
	{
		double F = 0.0;
		int32 Node = INDEX_NONE;
	};
	struct FScratch
	{
		double G = 0.0;
		int32 Parent = INDEX_NONE;
		uint32 Stamp = 0;
		uint8 Via = 0;
		bool bClosed = false;
	};
	// 探索のたびに確保しないよう使い回す
	mutable TArray<FOpen> Open;
	mutable TArray<FScratch> Scratch;
	mutable uint32 Stamp = 0;

	bool HasGrid() const { return BuiltNodes > 0 && BuiltNodes == Nodes.Num(); }
	int32 CellX(double X) const;
	int32 CellY(double Y) const;
};
