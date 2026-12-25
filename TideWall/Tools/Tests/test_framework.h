// 小さな単体テストの枠組み。
//   TW_TEST(Mover_WalksUpStairs) { TW_CHECK(X > 0.0); TW_NEAR(Pos, FVector(1, 2, 3), 1e-3); }
// 実行: core_tests [名前の一部...] [-l 一覧] [-v 全件表示]。失敗が 1 つでもあれば終了コード 1
#pragma once

#include "CoreMinimal.h"

namespace TWTest
{
	struct FRegister
	{
		FRegister(const char* Name, const char* File, void (*Func)());
	};

	/** 失敗を記録する。同じ試験では最初の 12 件だけ表示する */
	void Fail(const char* File, int Line, const char* Format, ...) __attribute__((format(printf, 3, 4)));
	void CountCheck();
	[[noreturn]] void Abort();

	inline double Deviation(double A, double B) { return FMath::Abs(A - B); }
	inline double Deviation(const FVector& A, const FVector& B) { return (A - B).Size(); }
	inline double Deviation(const FVector2D& A, const FVector2D& B) { return (A - B).Size(); }
	/** 符号違いの四元数は同じ回転とみなす */
	inline double Deviation(const FQuat& A, const FQuat& B) { return FMath::Min((A - B).Size(), (A + B).Size()); }
	inline double Deviation(const FRotator& A, const FRotator& B)
	{
		const FRotator D = (A - B).GetNormalized();
		return FMath::Max3(FMath::Abs(D.Pitch), FMath::Abs(D.Yaw), FMath::Abs(D.Roll));
	}
	inline FString Show(double V) { return FString::Printf(TEXT("%.9g"), V); }
	inline FString Show(const FVector& V) { return FString::Printf(TEXT("(%.6f, %.6f, %.6f)"), V.X, V.Y, V.Z); }
	inline FString Show(const FVector2D& V) { return FString::Printf(TEXT("(%.6f, %.6f)"), V.X, V.Y); }
	inline FString Show(const FQuat& V) { return V.ToString(); }
	inline FString Show(const FRotator& V) { return V.ToString(); }

	template<typename T>
	bool NearImpl(const char* File, int Line, const char* Text, const T& A, const T& B, double Tolerance)
	{
		CountCheck();
		const double D = Deviation(A, B);
		if (D <= Tolerance)                                  // NaN は必ず失敗になる
		{
			return true;
		}
		Fail(File, Line, "%s : %s != %s (差 %.6g > %.6g)", Text, TCHAR_TO_UTF8(*Show(A)), TCHAR_TO_UTF8(*Show(B)), D, Tolerance);
		return false;
	}
	/** 数値はすべて double として、幾何型はそのまま比べる */
	template<typename T>
	bool Near(const char* File, int Line, const char* Text, const T& A, const std::type_identity_t<T>& B, double Tolerance)
	{
		if constexpr (std::is_arithmetic_v<T>)
		{
			return NearImpl<double>(File, Line, Text, static_cast<double>(A), static_cast<double>(B), Tolerance);
		}
		else
		{
			return NearImpl<T>(File, Line, Text, A, B, Tolerance);
		}
	}

	/** Func の中で check / ensure が失敗したら true。失敗は試験の失敗に数えない */
	bool Trips(TFunctionRef<void()> Func);
	/** 実行にかかった秒 */
	double Seconds();
}

#define TW_TEST(Name) \
	static void TWTest_##Name(); \
	static const ::TWTest::FRegister TWTestRegister_##Name(#Name, __FILE__, &TWTest_##Name); \
	static void TWTest_##Name()

#define TW_CHECK(...) \
	do \
	{ \
		::TWTest::CountCheck(); \
		if (!(__VA_ARGS__)) \
		{ \
			::TWTest::Fail(__FILE__, __LINE__, "%s", #__VA_ARGS__); \
		} \
	} while (false)
/** 説明つき。書式は char の printf: TW_CHECKF(A < B, "i=%d A=%f", I, A) */
#define TW_CHECKF(Expr, Format, ...) \
	do \
	{ \
		::TWTest::CountCheck(); \
		if (!(Expr)) \
		{ \
			::TWTest::Fail(__FILE__, __LINE__, "%s : " Format, #Expr __VA_OPT__(,) __VA_ARGS__); \
		} \
	} while (false)
/** 失敗したら、その試験を打ち切る */
#define TW_REQUIRE(...) \
	do \
	{ \
		::TWTest::CountCheck(); \
		if (!(__VA_ARGS__)) \
		{ \
			::TWTest::Fail(__FILE__, __LINE__, "%s", #__VA_ARGS__); \
			::TWTest::Abort(); \
		} \
	} while (false)
#define TW_NEAR(A, B, Tolerance) ::TWTest::Near(__FILE__, __LINE__, #A " == " #B, A, B, Tolerance)
/** 式が check / ensure に引っかかることを確かめる */
#define TW_TRIPS(...) TW_CHECK(::TWTest::Trips([&]() { static_cast<void>(__VA_ARGS__); }))
