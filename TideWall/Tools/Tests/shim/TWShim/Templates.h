// MoveTemp / Forward / 比較 / TPair / TOptional / TFunction / TUniquePtr とハッシュ
#pragma once

#include <functional>
#include <memory>
#include <optional>

#include "TWShim/Assert.h"

template<typename T>
constexpr std::remove_reference_t<T>&& MoveTemp(T&& Obj) noexcept
{
	static_assert(std::is_lvalue_reference_v<T>, "MoveTemp は左辺値に使う");
	static_assert(!std::is_const_v<std::remove_reference_t<T>>, "MoveTemp に const は渡せない");
	return static_cast<std::remove_reference_t<T>&&>(Obj);
}

template<typename T>
constexpr T&& Forward(std::remove_reference_t<T>& Obj) noexcept
{
	return static_cast<T&&>(Obj);
}

template<typename T>
constexpr T&& Forward(std::remove_reference_t<T>&& Obj) noexcept
{
	return static_cast<T&&>(Obj);
}

template<typename T>
constexpr void Swap(T& A, T& B)
{
	T Temp = MoveTemp(A);
	A = MoveTemp(B);
	B = MoveTemp(Temp);
}

template<typename T, SIZE_T N>
constexpr int32 TWShimArrayCount(const T (&)[N])
{
	return static_cast<int32>(N);
}
#define UE_ARRAY_COUNT(array) TWShimArrayCount(array)

template<typename EnumType>
constexpr std::underlying_type_t<EnumType> ToUnderlying(EnumType E)
{
	return static_cast<std::underlying_type_t<EnumType>>(E);
}

template<typename T = void>
struct TLess
{
	bool operator()(const T& A, const T& B) const { return A < B; }
};
template<>
struct TLess<void>
{
	template<typename T, typename U>
	bool operator()(const T& A, const U& B) const { return A < B; }
};
template<typename T = void>
struct TGreater
{
	bool operator()(const T& A, const T& B) const { return B < A; }
};
template<>
struct TGreater<void>
{
	template<typename T, typename U>
	bool operator()(const T& A, const U& B) const { return B < A; }
};

// --- ハッシュ
inline uint32 HashCombine(uint32 A, uint32 C)
{
	return A ^ (C + 0x9e3779b9u + (A << 6) + (A >> 2));
}
inline uint32 HashCombineFast(uint32 A, uint32 B) { return A * 31u + B; }

template<typename T>
	requires(std::is_integral_v<T> || std::is_enum_v<T>)
constexpr uint32 GetTypeHash(T Value)
{
	const uint64 V = static_cast<uint64>(Value);
	return static_cast<uint32>(V) + static_cast<uint32>(V >> 32) * 23u;
}
inline uint32 GetTypeHash(double Value)
{
	const uint64 V = __builtin_bit_cast(uint64, Value);
	return GetTypeHash(V);
}
inline uint32 GetTypeHash(float Value) { return __builtin_bit_cast(uint32, Value); }
template<typename T>
uint32 GetTypeHash(const T* Ptr)
{
	return GetTypeHash(static_cast<uint64>(reinterpret_cast<UPTRINT>(Ptr) >> 4));
}

// --- 組
template<typename KeyType, typename ValueType>
struct TPair
{
	KeyType Key;
	ValueType Value;

	TPair() = default;
	template<typename K, typename V>
	explicit(false) TPair(K&& InKey, V&& InValue) : Key(::Forward<K>(InKey)), Value(::Forward<V>(InValue)) {}

	friend bool operator==(const TPair& A, const TPair& B) { return A.Key == B.Key && A.Value == B.Value; }
	friend bool operator<(const TPair& A, const TPair& B) { return A.Key < B.Key || (!(B.Key < A.Key) && A.Value < B.Value); }
	friend uint32 GetTypeHash(const TPair& P) { return HashCombine(GetTypeHash(P.Key), GetTypeHash(P.Value)); }
};

// --- 値があるかもしれない
struct FNullOpt
{
	explicit constexpr FNullOpt(int) {}
};
inline constexpr FNullOpt NullOpt{ 0 };

template<typename T>
class TOptional
{
public:
	TOptional() = default;
	TOptional(FNullOpt) {}
	TOptional(const T& Value) : V(Value) {}
	TOptional(T&& Value) : V(MoveTemp(Value)) {}

	bool IsSet() const { return V.has_value(); }
	explicit operator bool() const { return IsSet(); }
	T& GetValue() { check(IsSet()); return *V; }
	const T& GetValue() const { check(IsSet()); return *V; }
	T& operator*() { return GetValue(); }
	const T& operator*() const { return GetValue(); }
	T* operator->() { return &GetValue(); }
	const T* operator->() const { return &GetValue(); }
	T* GetPtrOrNull() { return IsSet() ? &*V : nullptr; }
	const T* GetPtrOrNull() const { return IsSet() ? &*V : nullptr; }
	const T& Get(const T& Default) const { return IsSet() ? *V : Default; }
	void Reset() { V.reset(); }
	template<typename... Ts>
	T& Emplace(Ts&&... Args) { return V.emplace(::Forward<Ts>(Args)...); }

	friend bool operator==(const TOptional& A, const TOptional& B) { return A.V == B.V; }

private:
	std::optional<T> V;
};

// --- 関数オブジェクト
template<typename FuncType>
class TFunction;

template<typename Ret, typename... Params>
class TFunction<Ret(Params...)>
{
public:
	TFunction(std::nullptr_t = nullptr) {}
	template<typename F>
		requires(!std::is_same_v<std::remove_cvref_t<F>, TFunction> && std::is_invocable_r_v<Ret, std::remove_cvref_t<F>&, Params...>)
	TFunction(F&& Func) : Fn(::Forward<F>(Func)) { ++TWShim::HeapAllocs(); }

	Ret operator()(Params... Args) const
	{
		checkf(IsSet(), TEXT("空の TFunction を呼んだ"));
		return Fn(::Forward<Params>(Args)...);
	}
	bool IsSet() const { return static_cast<bool>(Fn); }
	explicit operator bool() const { return IsSet(); }
	void Reset() { Fn = nullptr; }
	friend bool operator==(const TFunction& F, std::nullptr_t) { return !F.IsSet(); }

private:
	std::function<Ret(Params...)> Fn;
};

/** 引数として渡すときだけ使う(寿命を延ばさない) */
template<typename FuncType>
class TFunctionRef;

template<typename Ret, typename... Params>
class TFunctionRef<Ret(Params...)>
{
public:
	template<typename F>
		requires(!std::is_same_v<std::remove_cvref_t<F>, TFunctionRef> && std::is_invocable_r_v<Ret, F&, Params...>)
	TFunctionRef(F&& Func)
		: Obj(const_cast<void*>(static_cast<const void*>(std::addressof(Func))))
		, Call([](void* O, Params... Args) -> Ret { return (*static_cast<std::remove_reference_t<F>*>(O))(::Forward<Params>(Args)...); })
	{
	}
	Ret operator()(Params... Args) const { return Call(Obj, ::Forward<Params>(Args)...); }

private:
	void* Obj;
	Ret (*Call)(void*, Params...);
};

// --- 単独所有
template<typename T>
class TUniquePtr
{
public:
	TUniquePtr(std::nullptr_t = nullptr) {}
	explicit TUniquePtr(T* InPtr) : P(InPtr) {}
	template<typename U>
		requires(std::is_convertible_v<U*, T*>)
	TUniquePtr(TUniquePtr<U>&& Other) : P(Other.Release()) {}
	T* Get() const { return P.get(); }
	T* Release() { return P.release(); }
	void Reset(T* InPtr = nullptr) { P.reset(InPtr); }
	bool IsValid() const { return P != nullptr; }
	explicit operator bool() const { return IsValid(); }
	T& operator*() const { check(IsValid()); return *P; }
	T* operator->() const { check(IsValid()); return P.get(); }

private:
	std::unique_ptr<T> P;
};

template<typename T, typename... Ts>
TUniquePtr<T> MakeUnique(Ts&&... Args)
{
	++TWShim::HeapAllocs();
	return TUniquePtr<T>(new T(::Forward<Ts>(Args)...));
}
