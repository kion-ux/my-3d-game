// 基本の型とコンパイラ用マクロ。UE が公開している名前のうち本作が使うものを、API の知識だけから自作したもの
#pragma once

#include <cfloat>
#include <cstddef>
#include <cstdint>
#include <initializer_list>
#include <limits>
#include <new>
#include <type_traits>
#include <utility>

// --- ビルド構成。試験は「Linux の開発ビルド、エディターなし」とみなす
#define PLATFORM_WINDOWS 0
#define PLATFORM_LINUX 1
#define PLATFORM_ANDROID 0
#define PLATFORM_MAC 0
#define PLATFORM_64BITS 1
#define PLATFORM_LITTLE_ENDIAN 1
#define UE_BUILD_DEBUG 0
#define UE_BUILD_DEVELOPMENT 1
#define UE_BUILD_TEST 0
#define UE_BUILD_SHIPPING 0
#define WITH_EDITOR 0
#define WITH_EDITORONLY_DATA 0
#define DO_CHECK 1
#define DO_ENSURE 1
#define DO_GUARD_SLOW 1

#define FORCEINLINE inline __attribute__((always_inline))
#define FORCENOINLINE __attribute__((noinline))
#define FORCEINLINE_DEBUGGABLE FORCEINLINE
#define UE_FORCEINLINE_HINT inline
#define UE_NODISCARD [[nodiscard]]
#define UE_NORETURN [[noreturn]]
#define UE_DEPRECATED(Version, Message) [[deprecated(Message)]]
#define RESTRICT __restrict
#define LIKELY(x) __builtin_expect(!!(x), 1)
#define UNLIKELY(x) __builtin_expect(!!(x), 0)
#define CORE_API

typedef unsigned char uint8;
typedef unsigned short int uint16;
typedef unsigned int uint32;
typedef unsigned long long uint64;
typedef signed char int8;
typedef signed short int int16;
typedef signed int int32;
typedef signed long long int64;

typedef char ANSICHAR;
typedef char16_t WIDECHAR;
typedef WIDECHAR TCHAR;
enum UTF8CHAR : unsigned char {};

typedef std::size_t SIZE_T;
typedef std::ptrdiff_t SSIZE_T;
typedef std::uintptr_t UPTRINT;
typedef std::intptr_t PTRINT;

static_assert(sizeof(int32) == 4 && sizeof(int64) == 8 && sizeof(TCHAR) == 2, "型の幅が UE と違う");

#define TW_SHIM_TEXT_PASTE(x) u##x
#define TEXT(x) TW_SHIM_TEXT_PASTE(x)

enum { INDEX_NONE = -1 };
enum EForceInit { ForceInit, ForceInitToZero };
enum ENoInit { NoInit };
enum EInPlace { InPlace };

#define MIN_int8 (static_cast<int8>(-128))
#define MIN_int16 (static_cast<int16>(-32768))
#define MIN_int32 (static_cast<int32>(0x80000000))
#define MIN_int64 (static_cast<int64>(0x8000000000000000))
#define MAX_uint8 (static_cast<uint8>(0xff))
#define MAX_uint16 (static_cast<uint16>(0xffff))
#define MAX_uint32 (static_cast<uint32>(0xffffffff))
#define MAX_uint64 (static_cast<uint64>(0xffffffffffffffff))
#define MAX_int8 (static_cast<int8>(0x7f))
#define MAX_int16 (static_cast<int16>(0x7fff))
#define MAX_int32 (static_cast<int32>(0x7fffffff))
#define MAX_int64 (static_cast<int64>(0x7fffffffffffffff))
#define MIN_flt (1.175494351e-38F)
#define MAX_flt (3.402823466e+38F)
#define MIN_dbl (2.2250738585072014e-308)
#define MAX_dbl (1.7976931348623158e+308)

/** 実数の Min() は「最小の正の数」。負の端は Lowest() */
template<typename NumericType>
struct TNumericLimits
{
	static constexpr NumericType Min() { return std::numeric_limits<NumericType>::min(); }
	static constexpr NumericType Max() { return std::numeric_limits<NumericType>::max(); }
	static constexpr NumericType Lowest() { return std::numeric_limits<NumericType>::lowest(); }
};

namespace TWShim
{
	/** 静的変数の初期化順に左右されない定数を作るための目印。公開コンストラクターは UE と同じく constexpr にしない */
	enum EConstTag { Const };

	/**
	 * UE では初期化されない値の代わりに入れるもの。NaN なので、初期化忘れが必ず計算結果に現れる。
	 */
	template<typename T>
	constexpr T Garbage()
	{
		if constexpr (std::is_floating_point_v<T>)
		{
			return std::numeric_limits<T>::quiet_NaN();
		}
		else
		{
			return static_cast<T>(0xCDCDCDCDCDCDCDCDull);
		}
	}

	/** コンテナーがヒープを確保した回数。「定常状態で確保しない」ことの試験に使う */
	int64& HeapAllocs();
}
