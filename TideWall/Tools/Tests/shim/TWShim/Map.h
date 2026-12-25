// TMap / TSet の基本。並び順には意味がない(UE でも保証されない)
#pragma once

#include "TWShim/Array.h"

namespace TWShim
{
	/** 要素を詰めて置き、番号の鎖で引くハッシュ表 */
	template<typename ElementType, typename KeyType, typename GetKey>
	class THashStore
	{
	public:
		TArray<ElementType> Items;

		int32 Find(const KeyType& Key) const
		{
			if (Buckets.Num() == 0)
			{
				return INDEX_NONE;
			}
			int32 I = Buckets[Slot(Key)];
			while (I != INDEX_NONE && !(GetKey()(Items[I]) == Key))
			{
				I = Next[I];
			}
			return I;
		}
		int32 Insert(ElementType&& Element)
		{
			const int32 I = Items.Emplace(MoveTemp(Element));
			Next.Add(INDEX_NONE);
			if (Items.Num() > Buckets.Num())
			{
				Rehash(Items.Num());
			}
			else
			{
				Link(I);
			}
			return I;
		}
		void RemoveIndex(int32 I)
		{
			Items.RemoveAtSwap(I);
			Next.RemoveAtSwap(I);
			Rehash(Items.Num());
		}
		void Rehash(int32 Num)
		{
			int32 Size = Buckets.Num() > 0 ? Buckets.Num() : 8;
			while (Size < Num)
			{
				Size *= 2;
			}
			Buckets.Init(INDEX_NONE, Size);
			for (int32 I = 0; I < Items.Num(); ++I)
			{
				Link(I);
			}
		}
		void Clear(int32 Slack, bool bKeep)
		{
			if (bKeep)
			{
				Items.Reset();
				Next.Reset();
				Buckets.Init(INDEX_NONE, Buckets.Num());
			}
			else
			{
				Items.Empty(Slack);
				Next.Empty(Slack);
				Buckets.Empty();
			}
		}

	private:
		TArray<int32> Next;
		TArray<int32> Buckets;

		int32 Slot(const KeyType& Key) const { return static_cast<int32>(GetTypeHash(Key) & static_cast<uint32>(Buckets.Num() - 1)); }
		void Link(int32 I)
		{
			int32& Head = Buckets[Slot(GetKey()(Items[I]))];
			Next[I] = Head;
			Head = I;
		}
	};
}

template<typename KeyType, typename ValueType>
class TMap
{
public:
	using ElementType = TPair<KeyType, ValueType>;

	TMap() = default;
	TMap(std::initializer_list<ElementType> Init)
	{
		for (const ElementType& E : Init)
		{
			Add(E.Key, E.Value);
		}
	}

	int32 Num() const { return S.Items.Num(); }
	bool IsEmpty() const { return S.Items.IsEmpty(); }
	void Reserve(int32 Number) { S.Items.Reserve(Number); }
	void Empty(int32 Slack = 0) { S.Clear(Slack, false); }
	void Reset() { S.Clear(0, true); }

	template<typename K, typename V>
	ValueType& Emplace(K&& InKey, V&& InValue)
	{
		KeyType Key(::Forward<K>(InKey));
		const int32 I = S.Find(Key);
		if (I != INDEX_NONE)
		{
			S.Items[I].Value = ValueType(::Forward<V>(InValue));
			return S.Items[I].Value;
		}
		return S.Items[S.Insert(ElementType(MoveTemp(Key), ::Forward<V>(InValue)))].Value;
	}
	ValueType& Add(const KeyType& Key, const ValueType& Value) { return Emplace(Key, Value); }
	ValueType& Add(const KeyType& Key, ValueType&& Value) { return Emplace(Key, MoveTemp(Value)); }
	ValueType& Add(const KeyType& Key) { return Emplace(Key, ValueType()); }
	ValueType* Find(const KeyType& Key) { const int32 I = S.Find(Key); return I == INDEX_NONE ? nullptr : &S.Items[I].Value; }
	const ValueType* Find(const KeyType& Key) const { const int32 I = S.Find(Key); return I == INDEX_NONE ? nullptr : &S.Items[I].Value; }
	ValueType FindRef(const KeyType& Key) const { const ValueType* V = Find(Key); return V ? *V : ValueType(); }
	ValueType& FindOrAdd(const KeyType& Key) { ValueType* V = Find(Key); return V ? *V : Add(Key); }
	ValueType& FindOrAdd(const KeyType& Key, const ValueType& Value) { ValueType* V = Find(Key); return V ? *V : Add(Key, Value); }
	ValueType& FindChecked(const KeyType& Key) { ValueType* V = Find(Key); check(V != nullptr); return *V; }
	const ValueType& FindChecked(const KeyType& Key) const { const ValueType* V = Find(Key); check(V != nullptr); return *V; }
	ValueType& operator[](const KeyType& Key) { return FindChecked(Key); }
	const ValueType& operator[](const KeyType& Key) const { return FindChecked(Key); }
	bool Contains(const KeyType& Key) const { return S.Find(Key) != INDEX_NONE; }
	int32 Remove(const KeyType& Key)
	{
		const int32 I = S.Find(Key);
		if (I == INDEX_NONE)
		{
			return 0;
		}
		S.RemoveIndex(I);
		return 1;
	}
	bool RemoveAndCopyValue(const KeyType& Key, ValueType& OutValue)
	{
		const ValueType* V = Find(Key);
		if (!V)
		{
			return false;
		}
		OutValue = *V;
		Remove(Key);
		return true;
	}
	void GenerateKeyArray(TArray<KeyType>& Out) const
	{
		Out.Reset(Num());
		for (const ElementType& E : S.Items)
		{
			Out.Add(E.Key);
		}
	}
	void GenerateValueArray(TArray<ValueType>& Out) const
	{
		Out.Reset(Num());
		for (const ElementType& E : S.Items)
		{
			Out.Add(E.Value);
		}
	}

	auto begin() { return S.Items.begin(); }
	auto begin() const { return S.Items.begin(); }
	auto end() { return S.Items.end(); }
	auto end() const { return S.Items.end(); }

private:
	struct FGetKey
	{
		const KeyType& operator()(const ElementType& E) const { return E.Key; }
	};
	TWShim::THashStore<ElementType, KeyType, FGetKey> S;
};

template<typename InElementType>
class TSet
{
public:
	using ElementType = InElementType;

	TSet() = default;
	TSet(std::initializer_list<ElementType> Init)
	{
		for (const ElementType& E : Init)
		{
			Add(E);
		}
	}
	int32 Num() const { return S.Items.Num(); }
	bool IsEmpty() const { return S.Items.IsEmpty(); }
	void Reserve(int32 Number) { S.Items.Reserve(Number); }
	void Empty(int32 Slack = 0) { S.Clear(Slack, false); }
	void Reset() { S.Clear(0, true); }
	bool Contains(const ElementType& Key) const { return S.Find(Key) != INDEX_NONE; }
	void Add(const ElementType& Element, bool* bIsAlreadyInSetPtr = nullptr)
	{
		const bool bHave = Contains(Element);
		if (!bHave)
		{
			S.Insert(ElementType(Element));
		}
		if (bIsAlreadyInSetPtr)
		{
			*bIsAlreadyInSetPtr = bHave;
		}
	}
	const ElementType* Find(const ElementType& Key) const { const int32 I = S.Find(Key); return I == INDEX_NONE ? nullptr : &S.Items[I]; }
	int32 Remove(const ElementType& Key)
	{
		const int32 I = S.Find(Key);
		if (I == INDEX_NONE)
		{
			return 0;
		}
		S.RemoveIndex(I);
		return 1;
	}
	TArray<ElementType> Array() const { return S.Items; }

	auto begin() const { return S.Items.begin(); }
	auto end() const { return S.Items.end(); }

private:
	struct FGetKey
	{
		const ElementType& operator()(const ElementType& E) const { return E; }
	};
	TWShim::THashStore<ElementType, ElementType, FGetKey> S;
};
