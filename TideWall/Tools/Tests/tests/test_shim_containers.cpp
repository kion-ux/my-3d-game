// 配列・表・文字列・検査マクロ。UE で落ちる使い方がここでも落ちることを含めて確かめる
#include "Core/TWCoreTypes.h"
#include "test_framework.h"

namespace
{
	/** 生成と破棄の釣り合いを数える */
	struct FCounted
	{
		static int32 Alive;
		int32 Value = 7;
		FCounted() { ++Alive; }
		explicit FCounted(int32 V) : Value(V) { ++Alive; }
		FCounted(const FCounted& O) : Value(O.Value) { ++Alive; }
		FCounted& operator=(const FCounted&) = default;
		~FCounted() { --Alive; }
		bool operator==(const FCounted& O) const { return Value == O.Value; }
	};
	int32 FCounted::Alive = 0;

	template<typename... Ts>
	bool FormatsAs(const TCHAR* Expected, TWShim::TFmt<Ts...> Fmt, Ts... Args)
	{
		return FString::Printf<Ts...>(Fmt, Args...).Equals(Expected);
	}
}

TW_TEST(Shim_ArrayBasics)
{
	TArray<int32> A = { 5, 1, 4 };
	TW_CHECK(A.Add(9) == 3 && A.Num() == 4 && A.Last() == 9 && A.Last(1) == 4);
	A.RemoveAt(0);
	TW_CHECK(A == TArray<int32>({ 1, 4, 9 }));
	A.Insert(7, 1);
	TW_CHECK(A == TArray<int32>({ 1, 7, 4, 9 }));
	A.RemoveAtSwap(0);
	TW_CHECK(A == TArray<int32>({ 9, 7, 4 }));
	A.Sort();
	TW_CHECK(A == TArray<int32>({ 4, 7, 9 }));
	A.Sort([](const int32& L, const int32& R) { return L > R; });
	TW_CHECK(A[0] == 9 && A.Contains(7) && !A.Contains(8) && A.Find(4) == 2 && A.Find(8) == INDEX_NONE && A.AddUnique(4) == 2);
	A.SetNum(5);
	TW_CHECK(A.Num() == 5 && A[4] == 0);
	A.SetNum(2);
	TW_CHECK(A.Num() == 2 && A.IsValidIndex(1) && !A.IsValidIndex(2) && !A.IsValidIndex(-1));
	TW_CHECK(A.Pop() == 7 && A.Num() == 1);
	A.Append({ 9, 3, 9 });
	TW_CHECK(A.Remove(9) == 3 && A.Num() == 1 && A.IndexOfByPredicate([](int32 V) { return V == 3; }) == 0);
	A.Init(6, 3);
	TW_CHECK(A == TArray<int32>({ 6, 6, 6 }) && A.RemoveSingle(6) == 1 && A.Num() == 2);
	const TArray<int32> Moved = MoveTemp(A);
	TW_CHECK(Moved.Num() == 2 && A.Num() == 0);
	int32 V0 = 3;
	int32 V1 = 1;
	TArray<int32*> Ptrs = { &V0, &V1 };
	Ptrs.Sort([](const int32& L, const int32& R) { return L < R; });                  // ポインター配列の述語は参照を受ける
	TW_CHECK(Ptrs[0] == &V1);
}

TW_TEST(Shim_ArrayMisuseIsCaught)
{
	TArray<int32> A = { 1, 2, 3 };
	TW_TRIPS(A[3]);
	TW_TRIPS(A[-1]);
	TW_TRIPS(A.RemoveAt(2, 2));
	TW_TRIPS(A.Add(A[0]));
	TW_TRIPS([&]() { for (const int32 V : A) { A.Add(V + 1); } }());
	TArray<int32> Empty;
	TW_TRIPS(Empty.Last());
	TW_TRIPS(Empty.Pop());
	// 初期化しない要素は、使えば必ず分かる値になる
	TArray<FVector> V;
	V.SetNum(2);
	TW_CHECK(V[1].ContainsNaN());
	V.SetNumZeroed(4);
	TW_CHECK(V[3].IsZero());
}

TW_TEST(Shim_ArrayLifetimeAndAllocation)
{
	{
		TArray<FCounted> A;
		TArray<FCounted, TInlineAllocator<4>> B;
		for (int32 I = 0; I < 100; ++I)
		{
			A.Emplace(I);
			B.Emplace(I);
		}
		TW_CHECK(FCounted::Alive == 200 && A[99].Value == 99 && B[0].Value == 0);
		A.RemoveAll([](const FCounted& C) { return C.Value % 2 == 0; });
		B.RemoveAt(10, 50);
		A.Insert(FCounted(1000), 25);
		TW_CHECK(FCounted::Alive == 101 && A[25].Value == 1000 && B[10].Value == 60);
		TArray<FCounted, TInlineAllocator<4>> C = MoveTemp(B);
		TArray<FCounted> D = A;
		A = MoveTemp(D);
		C.SetNum(3);
		TW_CHECK(FCounted::Alive == 54 && C.Num() == 3);
	}
	TW_CHECK(FCounted::Alive == 0);
	TArray<double> Work;
	Work.Reserve(64);
	const int64 Before = TWShim::HeapAllocs();
	for (int32 Frame = 0; Frame < 10; ++Frame)
	{
		Work.Reset();
		for (int32 I = 0; I < 64; ++I)
		{
			Work.Add(I);
		}
		TArray<int32, TInlineAllocator<8>> Small;
		Small.AddZeroed(8);
	}
	TW_CHECK(TWShim::HeapAllocs() == Before);                                         // Reset と内蔵領域は確保しない
	Work.Add(1.0);
	TW_CHECK(TWShim::HeapAllocs() == Before + 1);
}

TW_TEST(Shim_ArrayHeap)
{
	FTWRandom Rng(5);
	TArray<int32> H;
	TArray<int32> All;
	for (int32 I = 0; I < 500; ++I)
	{
		const int32 V = Rng.Index(1000);
		H.HeapPush(V);
		All.Add(V);
	}
	All.Sort();
	for (const int32 Want : All)
	{
		int32 Got = -1;
		H.HeapPop(Got, EAllowShrinking::No);
		TW_CHECK(Got == Want);
	}
	H = { 3, 9, 1 };
	H.Heapify([](int32 L, int32 R) { return L > R; });
	TW_CHECK(H.HeapTop() == 9);
}

TW_TEST(Shim_MapAndSet)
{
	FTWRandom Rng(6);
	TMap<int32, FString> M;
	TArray<FString> Ref;
	Ref.SetNum(300);
	for (int32 I = 0; I < 5000; ++I)
	{
		const int32 K = Rng.Index(300);
		if (Rng.Unit() < 0.4)
		{
			TW_CHECK(M.Remove(K) == (Ref[K].IsEmpty() ? 0 : 1));
			Ref[K].Empty();
		}
		else
		{
			Ref[K] = FString::FromInt(I);
			M.Add(K, Ref[K]);
		}
	}
	int32 Live = 0;
	for (int32 K = 0; K < Ref.Num(); ++K)
	{
		Live += Ref[K].IsEmpty() ? 0 : 1;
		TW_CHECK(M.Contains(K) == !Ref[K].IsEmpty() && M.FindRef(K) == Ref[K]);
	}
	TW_CHECK(M.Num() == Live);
	int32 Seen = 0;
	for (const TPair<int32, FString>& Pair : M)
	{
		Seen += Ref[Pair.Key] == Pair.Value ? 1 : 0;
	}
	TW_CHECK(Seen == Live);
	M.Reset();
	TW_CHECK(M.IsEmpty() && M.Find(1) == nullptr);
	TW_TRIPS(M.FindChecked(1));
	M.FindOrAdd(2) += TEXT("a");
	TW_CHECK(M[2] == TEXT("a"));
	TSet<FName> S = { TEXT("Roof"), TEXT("roof"), TEXT("Wall") };
	TW_CHECK(S.Num() == 2 && S.Contains(TEXT("ROOF")) && S.Remove(TEXT("Wall")) == 1 && S.Num() == 1);
}

TW_TEST(Shim_StringsAndNames)
{
	const FString S = TEXT("Tide Wall");
	TW_CHECK(S.Len() == 9 && S == TEXT("tide wall") && !S.Equals(TEXT("tide wall")) && S.Contains(TEXT("WALL")) && S.Find(TEXT("w")) == 5);
	TW_CHECK(S.Left(4) == TEXT("Tide") && S.Right(4) == TEXT("Wall") && S.Mid(5, 2) == TEXT("Wa") && S.RightChop(5) == TEXT("Wall") && S.LeftChop(5) == TEXT("Tide"));
	TW_CHECK(S.StartsWith(TEXT("tide")) && S.EndsWith(TEXT("ALL")) && S.Replace(TEXT("Wall"), TEXT("Pool")) == TEXT("Tide Pool"));
	TArray<FString> Parts;
	TW_CHECK(FString(TEXT("a,,b,c")).ParseIntoArray(Parts, TEXT(",")) == 3 && FString::Join(Parts, TEXT("-")) == TEXT("a-b-c"));
	FString L;
	FString R;
	TW_CHECK(FString(TEXT("key=1=2")).Split(TEXT("="), &L, &R) && L == TEXT("key") && R == TEXT("1=2"));
	TW_CHECK(FormatsAs(TEXT("[  7] 3.14 abc % 0x0ff 潮"), TEXT("[%3d] %.2f %s %% 0x%03x %s"), 7, 3.14159, TEXT("abc"), 255, TEXT("潮")));
	TW_CHECK(FormatsAs(TEXT("9000000000 ab  |"), TEXT("%lld %-4s|"), 9000000000ll, TEXT("ab")));
	TW_CHECK(FString::SanitizeFloat(1.5) == TEXT("1.5") && FString::SanitizeFloat(2.0) == TEXT("2.0") && FString::FromInt(-3) == TEXT("-3"));
	TW_CHECK(FCString::Atoi(TEXT("42")) == 42 && FCString::Atod(TEXT("2.5")) == 2.5);
	TW_CHECK(FString(TCHAR_TO_UTF8(TEXT("潮壁"))) == TEXT("潮壁"));
	TW_CHECK(FName(TEXT("Hook")) == FName(TEXT("hook")) && FName().IsNone() && FName(TEXT("Hook")).ToString() == TEXT("Hook") && FName(TEXT("None")) == NAME_None);
}

TW_TEST(Shim_FunctionsAndOptional)
{
	int32 Calls = 0;
	TFunction<int32(int32)> F;
	TW_CHECK(!F);
	TW_TRIPS(F(1));
	F = [&Calls](int32 V) { ++Calls; return V * 2; };
	TW_CHECK(F(4) == 8 && Calls == 1);
	const auto Apply = [](TFunctionRef<int32(int32)> G) { return G(3); };
	TW_CHECK(Apply([](int32 V) { return V + 1; }) == 4 && Apply(F) == 6);
	TOptional<FVector> O;
	TW_CHECK(!O.IsSet());
	TW_TRIPS(O.GetValue());
	O = FVector::UpVector;
	TW_CHECK(O->Z == 1.0);
	TUniquePtr<FCounted> P = MakeUnique<FCounted>(3);
	TW_CHECK(P->Value == 3 && FCounted::Alive == 1);
	P.Reset();
	TW_CHECK(!P && FCounted::Alive == 0);
	TW_TRIPS([&]() { checkf(Calls == 0, TEXT("%d"), Calls); }());
	TW_TRIPS(ensureMsgf(Calls == 0, TEXT("%d"), Calls));
	TW_CHECK(ensure(Calls >= 2));
	UE_LOG(LogTemp, Warning, TEXT("表示されない %d"), Calls);
}
