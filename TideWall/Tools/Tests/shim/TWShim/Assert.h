// check / ensure / UE_LOG。失敗は登録された処理へ渡し、試験の枠組みが「その試験の失敗」として数える
#pragma once

#include "TWShim/Format.h"

namespace TWShim
{
	enum class EFailure : uint8 { Check, Ensure };

	/** Check は戻ってはならない(例外を投げるか終了する)。既定の処理は内容を表示して中断する */
	using FFailureHandler = void (*)(EFailure Kind, const ANSICHAR* Expression, const ANSICHAR* File, int32 Line, const TCHAR* Message);

	/** 差し替えて、それまでの処理を返す */
	FFailureHandler SetFailureHandler(FFailureHandler Handler);

	[[noreturn]] void CheckFailed(const ANSICHAR* Expression, const ANSICHAR* File, int32 Line, const TCHAR* Message = nullptr);
	/** 必ず false を返す */
	bool EnsureFailed(const ANSICHAR* Expression, const ANSICHAR* File, int32 Line, const TCHAR* Message = nullptr);

	[[noreturn]] void CheckFailedV(const ANSICHAR* Expression, const ANSICHAR* File, int32 Line, const TCHAR* Fmt, const FArg* Args, int32 Num);
	bool EnsureFailedV(const ANSICHAR* Expression, const ANSICHAR* File, int32 Line, const TCHAR* Fmt, const FArg* Args, int32 Num);

	template<typename... Ts>
	[[noreturn]] void CheckFailedF(const ANSICHAR* Expression, const ANSICHAR* File, int32 Line, TFmt<Ts...> Fmt, Ts... Args)
	{
		const FArg List[sizeof...(Ts) + 1] = { MakeArg(Args)..., FArg() };
		CheckFailedV(Expression, File, Line, Fmt.Text, List, static_cast<int32>(sizeof...(Ts)));
	}

	template<typename... Ts>
	bool EnsureFailedF(const ANSICHAR* Expression, const ANSICHAR* File, int32 Line, TFmt<Ts...> Fmt, Ts... Args)
	{
		const FArg List[sizeof...(Ts) + 1] = { MakeArg(Args)..., FArg() };
		return EnsureFailedV(Expression, File, Line, Fmt.Text, List, static_cast<int32>(sizeof...(Ts)));
	}

	/** 出力はしないが、書式の検査だけは行う */
	template<typename... Ts>
	void LogNothing(TFmt<Ts...> /*Fmt*/, Ts... /*Args*/)
	{
	}
}

#define check(expr) { if (UNLIKELY(!(expr))) { ::TWShim::CheckFailed(#expr, __FILE__, __LINE__); } }
#define checkf(expr, format, ...) { if (UNLIKELY(!(expr))) { ::TWShim::CheckFailedF(#expr, __FILE__, __LINE__, format __VA_OPT__(,) __VA_ARGS__); } }
#define checkSlow(expr) check(expr)
#define checkfSlow(expr, format, ...) checkf(expr, format __VA_OPT__(,) __VA_ARGS__)
#define checkCode(Code) do { Code; } while (false);
#define checkNoEntry() { ::TWShim::CheckFailed("checkNoEntry()", __FILE__, __LINE__); }
#define unimplemented() { ::TWShim::CheckFailed("unimplemented()", __FILE__, __LINE__); }
#define verify(expr) check(expr)
#define verifyf(expr, format, ...) checkf(expr, format __VA_OPT__(,) __VA_ARGS__)

#define ensure(InExpression) (LIKELY(!!(InExpression)) || ::TWShim::EnsureFailed(#InExpression, __FILE__, __LINE__))
#define ensureMsgf(InExpression, InFormat, ...) (LIKELY(!!(InExpression)) || ::TWShim::EnsureFailedF(#InExpression, __FILE__, __LINE__, InFormat __VA_OPT__(,) __VA_ARGS__))
#define ensureAlways(InExpression) ensure(InExpression)
#define ensureAlwaysMsgf(InExpression, InFormat, ...) ensureMsgf(InExpression, InFormat __VA_OPT__(,) __VA_ARGS__)

namespace ELogVerbosity
{
	enum Type : uint8
	{
		NoLogging = 0,
		Fatal,
		Error,
		Warning,
		Display,
		Log,
		Verbose,
		VeryVerbose,
		All = VeryVerbose
	};
}

struct FLogCategoryBase
{
};

#define DECLARE_LOG_CATEGORY_EXTERN(CategoryName, DefaultVerbosity, CompileTimeVerbosity) \
	extern struct FLogCategory##CategoryName : public FLogCategoryBase { } CategoryName
#define DEFINE_LOG_CATEGORY(CategoryName) FLogCategory##CategoryName CategoryName
#define DEFINE_LOG_CATEGORY_STATIC(CategoryName, DefaultVerbosity, CompileTimeVerbosity) \
	[[maybe_unused]] static struct FLogCategory##CategoryName : public FLogCategoryBase { } CategoryName

inline struct FLogCategoryLogTemp : public FLogCategoryBase { } LogTemp;

// 実行はしないが、分類名・重要度・書式はコンパイル時に検査される
#define UE_LOG(CategoryName, Verbosity, Format, ...) \
	do \
	{ \
		if (false) \
		{ \
			static_cast<void>(static_cast<const FLogCategoryBase&>(CategoryName)); \
			static_cast<void>(ELogVerbosity::Verbosity); \
			::TWShim::LogNothing(Format __VA_OPT__(,) __VA_ARGS__); \
		} \
	} while (false)
#define UE_CLOG(Condition, CategoryName, Verbosity, Format, ...) \
	do \
	{ \
		if (Condition) \
		{ \
			UE_LOG(CategoryName, Verbosity, Format __VA_OPT__(,) __VA_ARGS__); \
		} \
	} while (false)
