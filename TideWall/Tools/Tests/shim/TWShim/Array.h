// TArray とその確保方式。範囲外・自分の要素の追加・走査中の増減を UE と同じく検出する
#pragma once

#include <algorithm>
#include <cstdlib>
#include <cstring>

#include "TWShim/Templates.h"

enum class EAllowShrinking : uint8 { No, Yes, Default = Yes };

struct FDefaultAllocator
{
	static constexpr int32 InlineNum = 0;
};
using FHeapAllocator = FDefaultAllocator;

/** N 個までは配列の中に置く */
template<uint32 N>
struct TInlineAllocator
{
	static constexpr int32 InlineNum = static_cast<int32>(N);
};

namespace TWShim
{
	/** 走査中に要素数が変わったら知らせる */
	template<typename T>
	struct TCheckedIterator
	{
		T* Ptr;
		const int32* CurrentNum;
		int32 InitialNum;

		T& operator*() const { return *Ptr; }
		TCheckedIterator& operator++()
		{
			++Ptr;
			return *this;
		}
		friend bool operator!=(const TCheckedIterator& A, const TCheckedIterator& B)
		{
			ensureMsgf(*A.CurrentNum == A.InitialNum, TEXT("範囲 for の途中で配列の要素数が変わった"));
			return A.Ptr != B.Ptr;
		}
	};

	template<typename T, int32 N>
	struct TInlineStorage
	{
		alignas(T) unsigned char Bytes[sizeof(T) * static_cast<SIZE_T>(N)];
		T* Get() { return reinterpret_cast<T*>(Bytes); }
	};
	template<typename T>
	struct TInlineStorage<T, 0>
	{
		T* Get() { return nullptr; }
	};

	/** ポインターの配列では、並べ替えの述語に参照を渡すのが UE の約束 */
	template<typename T, typename Pred>
	struct TDerefPred
	{
		const Pred& P;
		bool operator()(const T& A, const T& B) const
		{
			if constexpr (std::is_pointer_v<T>)
			{
				return P(*A, *B);
			}
			else
			{
				return P(A, B);
			}
		}
	};
}

template<typename InElementType, typename InAllocatorType = FDefaultAllocator>
class TArray
{
public:
	using ElementType = InElementType;
	using AllocatorType = InAllocatorType;
	using SizeType = int32;

	static_assert(!std::is_const_v<ElementType> && !std::is_reference_v<ElementType>, "要素に const や参照は使えない");

	TArray() { Data = Inline.Get(); ArrayMax = InlineNum; }
	TArray(std::initializer_list<ElementType> Init) : TArray() { Append(Init); }
	TArray(const ElementType* Ptr, int32 Count) : TArray() { Append(Ptr, Count); }
	TArray(const TArray& Other) : TArray() { Append(Other.Data, Other.ArrayNum); }
	template<typename OtherAllocator>
	explicit TArray(const TArray<ElementType, OtherAllocator>& Other) : TArray() { Append(Other.GetData(), Other.Num()); }
	TArray(TArray&& Other) : TArray() { TakeFrom(Other); }
	~TArray()
	{
		DestructItems(Data, ArrayNum);
		FreeHeap();
	}

	TArray& operator=(const TArray& Other)
	{
		if (this != &Other)
		{
			Reset(Other.ArrayNum);
			Append(Other.Data, Other.ArrayNum);
		}
		return *this;
	}
	TArray& operator=(TArray&& Other)
	{
		if (this != &Other)
		{
			TakeFrom(Other);
		}
		return *this;
	}
	TArray& operator=(std::initializer_list<ElementType> Init)
	{
		Reset(static_cast<int32>(Init.size()));
		Append(Init);
		return *this;
	}

	// --- 参照
	int32 Num() const { return ArrayNum; }
	int32 Max() const { return ArrayMax; }
	bool IsEmpty() const { return ArrayNum == 0; }
	int32 GetSlack() const { return ArrayMax - ArrayNum; }
	ElementType* GetData() { return Data; }
	const ElementType* GetData() const { return Data; }
	static constexpr uint32 GetTypeSize() { return sizeof(ElementType); }
	SIZE_T GetAllocatedSize() const { return IsHeap() ? static_cast<SIZE_T>(ArrayMax) * sizeof(ElementType) : 0; }
	bool IsValidIndex(int32 Index) const { return Index >= 0 && Index < ArrayNum; }
	ElementType& operator[](int32 Index) { RangeCheck(Index); return Data[Index]; }
	const ElementType& operator[](int32 Index) const { RangeCheck(Index); return Data[Index]; }
	ElementType& Last(int32 IndexFromTheEnd = 0) { RangeCheck(ArrayNum - IndexFromTheEnd - 1); return Data[ArrayNum - IndexFromTheEnd - 1]; }
	const ElementType& Last(int32 IndexFromTheEnd = 0) const { RangeCheck(ArrayNum - IndexFromTheEnd - 1); return Data[ArrayNum - IndexFromTheEnd - 1]; }
	ElementType& Top() { return Last(); }
	const ElementType& Top() const { return Last(); }

	TWShim::TCheckedIterator<ElementType> begin() { return { Data, &ArrayNum, ArrayNum }; }
	TWShim::TCheckedIterator<const ElementType> begin() const { return { Data, &ArrayNum, ArrayNum }; }
	TWShim::TCheckedIterator<ElementType> end() { return { Data + ArrayNum, &ArrayNum, ArrayNum }; }
	TWShim::TCheckedIterator<const ElementType> end() const { return { Data + ArrayNum, &ArrayNum, ArrayNum }; }

	// --- 追加
	int32 Add(const ElementType& Item) { CheckAddress(&Item); return Emplace(Item); }
	int32 Add(ElementType&& Item) { CheckAddress(&Item); return Emplace(MoveTemp(Item)); }
	ElementType& Add_GetRef(const ElementType& Item) { return Data[Add(Item)]; }
	ElementType& Add_GetRef(ElementType&& Item) { return Data[Add(MoveTemp(Item))]; }
	void Push(const ElementType& Item) { Add(Item); }
	void Push(ElementType&& Item) { Add(MoveTemp(Item)); }
	template<typename... Ts>
	int32 Emplace(Ts&&... Args)
	{
		const int32 Index = AddUninitialized();
		new (static_cast<void*>(Data + Index)) ElementType(::Forward<Ts>(Args)...);
		return Index;
	}
	template<typename... Ts>
	ElementType& Emplace_GetRef(Ts&&... Args) { return Data[Emplace(::Forward<Ts>(Args)...)]; }
	template<typename... Ts>
	void EmplaceAt(int32 Index, Ts&&... Args)
	{
		OpenGap(Index, 1);
		new (static_cast<void*>(Data + Index)) ElementType(::Forward<Ts>(Args)...);
	}
	int32 AddUnique(const ElementType& Item)
	{
		const int32 Found = Find(Item);
		return Found != INDEX_NONE ? Found : Add(Item);
	}
	int32 AddUninitialized(int32 Count = 1)
	{
		check(Count >= 0);
		const int32 Old = ArrayNum;
		if (Old + Count > ArrayMax)
		{
			// 1 個目は小さく、以後は約 3/8 ずつ余裕を足す
			const int32 Need = Old + Count;
			SetMax(Old == 0 && Need <= 4 ? 4 : Need + Need * 3 / 8 + 16);
		}
		ArrayNum += Count;
		Poison(Old, Count);
		return Old;
	}
	int32 AddZeroed(int32 Count = 1)
	{
		const int32 Old = AddUninitialized(Count);
		if (Count > 0)
		{
			std::memset(static_cast<void*>(Data + Old), 0, sizeof(ElementType) * static_cast<SIZE_T>(Count));
		}
		return Old;
	}
	int32 AddDefaulted(int32 Count = 1)
	{
		const int32 Old = AddUninitialized(Count);
		DefaultConstruct(Old, Count);
		return Old;
	}
	ElementType& AddDefaulted_GetRef() { return Data[AddDefaulted(1)]; }
	int32 Insert(const ElementType& Item, int32 Index) { CheckAddress(&Item); EmplaceAt(Index, Item); return Index; }
	int32 Insert(ElementType&& Item, int32 Index) { CheckAddress(&Item); EmplaceAt(Index, MoveTemp(Item)); return Index; }
	void Append(std::initializer_list<ElementType> Init) { Append(Init.begin(), static_cast<int32>(Init.size())); }
	void Append(const ElementType* Ptr, int32 Count)
	{
		check(Ptr != nullptr || Count == 0);
		const int32 Old = AddUninitialized(Count);
		for (int32 I = 0; I < Count; ++I)
		{
			new (static_cast<void*>(Data + Old + I)) ElementType(Ptr[I]);
		}
	}
	template<typename OtherAllocator>
	void Append(const TArray<ElementType, OtherAllocator>& Other)
	{
		check(static_cast<const void*>(this) != static_cast<const void*>(&Other));
		Append(Other.GetData(), Other.Num());
	}
	TArray& operator+=(const TArray& Other) { Append(Other); return *this; }
	TArray& operator+=(std::initializer_list<ElementType> Init) { Append(Init); return *this; }

	// --- 削除
	void RemoveAt(int32 Index) { RemoveAt(Index, 1); }
	void RemoveAt(int32 Index, int32 Count, EAllowShrinking AllowShrinking = EAllowShrinking::Default)
	{
		check(Count >= 0 && Index >= 0 && Index + Count <= ArrayNum);
		for (int32 I = Index; I + Count < ArrayNum; ++I)
		{
			Data[I] = MoveTemp(Data[I + Count]);
		}
		DestructItems(Data + ArrayNum - Count, Count);
		ArrayNum -= Count;
		MaybeShrink(AllowShrinking);
	}
	void RemoveAtSwap(int32 Index, EAllowShrinking AllowShrinking = EAllowShrinking::Default) { RemoveAtSwap(Index, 1, AllowShrinking); }
	void RemoveAtSwap(int32 Index, int32 Count, EAllowShrinking AllowShrinking = EAllowShrinking::Default)
	{
		check(Count >= 0 && Index >= 0 && Index + Count <= ArrayNum);
		const int32 Tail = FMathMin(Count, ArrayNum - Index - Count);
		for (int32 I = 0; I < Tail; ++I)
		{
			Data[Index + I] = MoveTemp(Data[ArrayNum - Tail + I]);
		}
		DestructItems(Data + ArrayNum - Count, Count);
		ArrayNum -= Count;
		MaybeShrink(AllowShrinking);
	}
	int32 Remove(const ElementType& Item)
	{
		CheckAddress(&Item);
		return RemoveAll([&Item](const ElementType& E) { return E == Item; });
	}
	int32 RemoveSingle(const ElementType& Item)
	{
		const int32 Index = Find(Item);
		if (Index == INDEX_NONE)
		{
			return 0;
		}
		RemoveAt(Index);
		return 1;
	}
	int32 RemoveSwap(const ElementType& Item)
	{
		CheckAddress(&Item);
		return RemoveAllSwap([&Item](const ElementType& E) { return E == Item; });
	}
	int32 RemoveSingleSwap(const ElementType& Item)
	{
		const int32 Index = Find(Item);
		if (Index == INDEX_NONE)
		{
			return 0;
		}
		RemoveAtSwap(Index);
		return 1;
	}
	template<typename Predicate>
	int32 RemoveAll(const Predicate& Pred)
	{
		int32 Write = 0;
		for (int32 Read = 0; Read < ArrayNum; ++Read)
		{
			if (!Pred(Data[Read]))
			{
				if (Write != Read)
				{
					Data[Write] = MoveTemp(Data[Read]);
				}
				++Write;
			}
		}
		const int32 Removed = ArrayNum - Write;
		DestructItems(Data + Write, Removed);
		ArrayNum = Write;
		return Removed;
	}
	template<typename Predicate>
	int32 RemoveAllSwap(const Predicate& Pred, EAllowShrinking AllowShrinking = EAllowShrinking::Default)
	{
		int32 Removed = 0;
		for (int32 I = 0; I < ArrayNum;)
		{
			if (Pred(Data[I]))
			{
				RemoveAtSwap(I, 1, EAllowShrinking::No);
				++Removed;
			}
			else
			{
				++I;
			}
		}
		MaybeShrink(AllowShrinking);
		return Removed;
	}
	ElementType Pop(EAllowShrinking AllowShrinking = EAllowShrinking::Default)
	{
		RangeCheck(ArrayNum - 1);
		ElementType Result = MoveTemp(Data[ArrayNum - 1]);
		RemoveAt(ArrayNum - 1, 1, AllowShrinking);
		return Result;
	}

	// --- 大きさ
	void Reserve(int32 Number)
	{
		check(Number >= 0);
		if (Number > ArrayMax)
		{
			SetMax(Number);
		}
	}
	/** 中身を消すが、確保した領域は残す */
	void Reset(int32 NewSize = 0)
	{
		DestructItems(Data, ArrayNum);
		ArrayNum = 0;
		Reserve(NewSize);
	}
	/** 中身も領域も捨てる */
	void Empty(int32 Slack = 0)
	{
		DestructItems(Data, ArrayNum);
		ArrayNum = 0;
		if (ArrayMax != Slack)
		{
			SetMax(Slack);
		}
	}
	void Shrink() { SetMax(ArrayNum); }
	void SetNum(int32 NewNum, EAllowShrinking AllowShrinking = EAllowShrinking::Default)
	{
		if (NewNum > ArrayNum)
		{
			AddDefaulted(NewNum - ArrayNum);
		}
		else
		{
			RemoveAt(NewNum, ArrayNum - NewNum, AllowShrinking);
		}
	}
	void SetNumZeroed(int32 NewNum, EAllowShrinking AllowShrinking = EAllowShrinking::Default)
	{
		if (NewNum > ArrayNum)
		{
			AddZeroed(NewNum - ArrayNum);
		}
		else
		{
			RemoveAt(NewNum, ArrayNum - NewNum, AllowShrinking);
		}
	}
	void SetNumUninitialized(int32 NewNum, EAllowShrinking AllowShrinking = EAllowShrinking::Default)
	{
		if (NewNum > ArrayNum)
		{
			AddUninitialized(NewNum - ArrayNum);
		}
		else
		{
			RemoveAt(NewNum, ArrayNum - NewNum, AllowShrinking);
		}
	}
	void Init(const ElementType& Element, int32 Number)
	{
		CheckAddress(&Element);
		Reset(Number);
		for (int32 I = 0; I < Number; ++I)
		{
			Emplace(Element);
		}
	}

	// --- 検索
	int32 Find(const ElementType& Item) const
	{
		for (int32 I = 0; I < ArrayNum; ++I)
		{
			if (Data[I] == Item)
			{
				return I;
			}
		}
		return INDEX_NONE;
	}
	bool Find(const ElementType& Item, int32& Index) const
	{
		Index = Find(Item);
		return Index != INDEX_NONE;
	}
	int32 FindLast(const ElementType& Item) const
	{
		for (int32 I = ArrayNum - 1; I >= 0; --I)
		{
			if (Data[I] == Item)
			{
				return I;
			}
		}
		return INDEX_NONE;
	}
	template<typename KeyType>
	int32 IndexOfByKey(const KeyType& Key) const
	{
		return IndexOfByPredicate([&Key](const ElementType& E) { return E == Key; });
	}
	template<typename Predicate>
	int32 IndexOfByPredicate(Predicate Pred) const
	{
		for (int32 I = 0; I < ArrayNum; ++I)
		{
			if (Pred(Data[I]))
			{
				return I;
			}
		}
		return INDEX_NONE;
	}
	template<typename KeyType>
	ElementType* FindByKey(const KeyType& Key) { const int32 I = IndexOfByKey(Key); return I == INDEX_NONE ? nullptr : Data + I; }
	template<typename KeyType>
	const ElementType* FindByKey(const KeyType& Key) const { const int32 I = IndexOfByKey(Key); return I == INDEX_NONE ? nullptr : Data + I; }
	template<typename Predicate>
	ElementType* FindByPredicate(Predicate Pred) { const int32 I = IndexOfByPredicate(Pred); return I == INDEX_NONE ? nullptr : Data + I; }
	template<typename Predicate>
	const ElementType* FindByPredicate(Predicate Pred) const { const int32 I = IndexOfByPredicate(Pred); return I == INDEX_NONE ? nullptr : Data + I; }
	template<typename Predicate>
	TArray FilterByPredicate(Predicate Pred) const
	{
		TArray Result;
		for (int32 I = 0; I < ArrayNum; ++I)
		{
			if (Pred(Data[I]))
			{
				Result.Add(Data[I]);
			}
		}
		return Result;
	}
	template<typename ComparisonType>
	bool Contains(const ComparisonType& Item) const { return IndexOfByKey(Item) != INDEX_NONE; }
	template<typename Predicate>
	bool ContainsByPredicate(Predicate Pred) const { return IndexOfByPredicate(Pred) != INDEX_NONE; }

	// --- 並べ替え
	void Sort() { Sort(TLess<>()); }
	template<typename Predicate>
	void Sort(const Predicate& Pred) { std::sort(Data, Data + ArrayNum, TWShim::TDerefPred<ElementType, Predicate>{ Pred }); }
	void StableSort() { StableSort(TLess<>()); }
	template<typename Predicate>
	void StableSort(const Predicate& Pred) { std::stable_sort(Data, Data + ArrayNum, TWShim::TDerefPred<ElementType, Predicate>{ Pred }); }
	void Swap(int32 A, int32 B)
	{
		RangeCheck(A);
		RangeCheck(B);
		if (A != B)
		{
			::Swap(Data[A], Data[B]);
		}
	}

	// --- 二分ヒープ(述語が「先に出すもの」)
	void Heapify() { Heapify(TLess<>()); }
	template<typename Predicate>
	void Heapify(const Predicate& Pred)
	{
		for (int32 I = ArrayNum / 2 - 1; I >= 0; --I)
		{
			SiftDown(I, Pred);
		}
	}
	int32 HeapPush(const ElementType& Item) { return HeapPush(Item, TLess<>()); }
	template<typename Predicate>
	int32 HeapPush(const ElementType& Item, const Predicate& Pred) { Add(Item); return SiftUp(ArrayNum - 1, Pred); }
	void HeapPop(ElementType& OutItem, EAllowShrinking AllowShrinking = EAllowShrinking::Default) { HeapPop(OutItem, TLess<>(), AllowShrinking); }
	template<typename Predicate>
		requires(!std::is_same_v<Predicate, EAllowShrinking>)
	void HeapPop(ElementType& OutItem, const Predicate& Pred, EAllowShrinking AllowShrinking = EAllowShrinking::Default)
	{
		RangeCheck(0);
		OutItem = MoveTemp(Data[0]);
		HeapRemoveAt(0, Pred, AllowShrinking);
	}
	template<typename Predicate>
	void HeapPopDiscard(const Predicate& Pred, EAllowShrinking AllowShrinking = EAllowShrinking::Default) { HeapRemoveAt(0, Pred, AllowShrinking); }
	template<typename Predicate>
	void HeapRemoveAt(int32 Index, const Predicate& Pred, EAllowShrinking AllowShrinking = EAllowShrinking::Default)
	{
		RemoveAtSwap(Index, 1, AllowShrinking);
		if (Index < ArrayNum)
		{
			SiftDown(Index, Pred);
			SiftUp(Index, Pred);
		}
	}
	const ElementType& HeapTop() const { return (*this)[0]; }
	ElementType& HeapTop() { return (*this)[0]; }

	friend bool operator==(const TArray& A, const TArray& B)
	{
		if (A.ArrayNum != B.ArrayNum)
		{
			return false;
		}
		for (int32 I = 0; I < A.ArrayNum; ++I)
		{
			if (!(A.Data[I] == B.Data[I]))
			{
				return false;
			}
		}
		return true;
	}

private:
	static constexpr int32 InlineNum = AllocatorType::InlineNum;

	ElementType* Data = nullptr;
	int32 ArrayNum = 0;
	int32 ArrayMax = 0;
	[[no_unique_address]] TWShim::TInlineStorage<ElementType, InlineNum> Inline;

	static constexpr int32 FMathMin(int32 A, int32 B) { return A < B ? A : B; }

	bool IsHeap() const { return ArrayMax > InlineNum; }
	void RangeCheck(int32 Index) const
	{
		checkf(Index >= 0 && Index < ArrayNum, TEXT("配列の範囲外: %d / %d"), Index, ArrayNum);
	}
	/** 自分の要素への参照を渡すと、伸長で無効になる */
	void CheckAddress(const ElementType* Addr) const
	{
		checkf(Addr < Data || Addr >= Data + ArrayMax, TEXT("自分の要素を自分に追加しようとした"));
	}
	void Poison(int32 Index, int32 Count)
	{
		if (Count > 0)
		{
			std::memset(static_cast<void*>(Data + Index), 0xCD, sizeof(ElementType) * static_cast<SIZE_T>(Count));
		}
	}
	void DefaultConstruct(int32 Index, int32 Count)
	{
		for (int32 I = Index; I < Index + Count; ++I)
		{
			// UE は数値・列挙・ポインターだけを 0 で埋め、構造体は既定コンストラクターに任せる
			if constexpr (std::is_arithmetic_v<ElementType> || std::is_enum_v<ElementType> || std::is_pointer_v<ElementType>)
			{
				Data[I] = ElementType();
			}
			else
			{
				new (static_cast<void*>(Data + I)) ElementType;
			}
		}
	}
	static void DestructItems(ElementType* Ptr, int32 Count)
	{
		for (int32 I = 0; I < Count; ++I)
		{
			Ptr[I].~ElementType();
		}
	}
	void FreeHeap()
	{
		if (IsHeap())
		{
			::operator delete(static_cast<void*>(Data), std::align_val_t(alignof(ElementType)));
		}
		Data = Inline.Get();
		ArrayMax = InlineNum;
	}
	void SetMax(int32 NewMax)
	{
		NewMax = NewMax < ArrayNum ? ArrayNum : NewMax;
		NewMax = NewMax < InlineNum ? InlineNum : NewMax;
		if (NewMax == ArrayMax)
		{
			return;
		}
		ElementType* NewData = Inline.Get();
		if (NewMax > InlineNum)
		{
			NewData = static_cast<ElementType*>(::operator new(sizeof(ElementType) * static_cast<SIZE_T>(NewMax), std::align_val_t(alignof(ElementType))));
			++TWShim::HeapAllocs();
		}
		for (int32 I = 0; I < ArrayNum; ++I)
		{
			new (static_cast<void*>(NewData + I)) ElementType(MoveTemp(Data[I]));
		}
		DestructItems(Data, ArrayNum);
		FreeHeap();
		Data = NewData;
		ArrayMax = NewMax;
	}
	void MaybeShrink(EAllowShrinking AllowShrinking)
	{
		// 半分以上かつ 64 個より多く余ったときだけ縮める
		if (AllowShrinking == EAllowShrinking::Yes && IsHeap() && (ArrayNum == 0 || ArrayMax > ArrayNum * 2) && ArrayMax - ArrayNum > 64)
		{
			SetMax(ArrayNum);
		}
	}
	void TakeFrom(TArray& Other)
	{
		DestructItems(Data, ArrayNum);
		ArrayNum = 0;
		FreeHeap();
		if (Other.IsHeap())
		{
			Data = Other.Data;
			ArrayNum = Other.ArrayNum;
			ArrayMax = Other.ArrayMax;
			Other.Data = Other.Inline.Get();
			Other.ArrayMax = InlineNum;
		}
		else
		{
			for (int32 I = 0; I < Other.ArrayNum; ++I)
			{
				new (static_cast<void*>(Data + I)) ElementType(MoveTemp(Other.Data[I]));
			}
			ArrayNum = Other.ArrayNum;
			DestructItems(Other.Data, Other.ArrayNum);
		}
		Other.ArrayNum = 0;
	}
	void OpenGap(int32 Index, int32 Count)
	{
		check(Index >= 0 && Index <= ArrayNum);
		const int32 Old = AddUninitialized(Count);
		for (int32 I = Old - 1; I >= Index; --I)
		{
			new (static_cast<void*>(Data + I + Count)) ElementType(MoveTemp(Data[I]));
			Data[I].~ElementType();
		}
	}
	template<typename Predicate>
	int32 SiftUp(int32 Index, const Predicate& Pred)
	{
		const TWShim::TDerefPred<ElementType, Predicate> Before{ Pred };
		while (Index > 0)
		{
			const int32 Parent = (Index - 1) / 2;
			if (!Before(Data[Index], Data[Parent]))
			{
				break;
			}
			::Swap(Data[Index], Data[Parent]);
			Index = Parent;
		}
		return Index;
	}
	template<typename Predicate>
	void SiftDown(int32 Index, const Predicate& Pred)
	{
		const TWShim::TDerefPred<ElementType, Predicate> Before{ Pred };
		for (;;)
		{
			int32 Best = Index;
			for (int32 Child = Index * 2 + 1; Child <= Index * 2 + 2 && Child < ArrayNum; ++Child)
			{
				Best = Before(Data[Child], Data[Best]) ? Child : Best;
			}
			if (Best == Index)
			{
				return;
			}
			::Swap(Data[Index], Data[Best]);
			Index = Best;
		}
	}
};
