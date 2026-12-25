// 試験の登録・実行・集計
#include "test_framework.h"

#include <chrono>
#include <cstdarg>
#include <cstdio>
#include <exception>
#include <string>
#include <vector>

namespace TWTest
{
	struct FAbort
	{
	};
	struct FTest
	{
		const char* Name;
		const char* File;
		void (*Func)();
	};

	static std::vector<FTest>& Tests()
	{
		static std::vector<FTest> List;
		return List;
	}
	static int GFailures = 0;                                // 実行中の試験の失敗数
	static long GChecks = 0;
	static int GExpecting = 0;                               // Trips の内側

	FRegister::FRegister(const char* Name, const char* File, void (*Func)())
	{
		Tests().push_back({ Name, File, Func });
	}

	double Seconds()
	{
		return std::chrono::duration<double>(std::chrono::steady_clock::now().time_since_epoch()).count();
	}

	void CountCheck()
	{
		++GChecks;
	}

	void Abort()
	{
		throw FAbort();
	}

	void Fail(const char* File, int Line, const char* Format, ...)
	{
		if (++GFailures > 12)
		{
			return;
		}
		const char* Base = std::strrchr(File, '/');
		std::fprintf(stderr, "    %s:%d: ", Base ? Base + 1 : File, Line);
		va_list Args;
		va_start(Args, Format);
		std::vfprintf(stderr, Format, Args);
		va_end(Args);
		std::fprintf(stderr, "\n");
	}

	/** check は試験を打ち切り、ensure は記録して続ける */
	static void OnFailure(TWShim::EFailure Kind, const ANSICHAR* Expression, const ANSICHAR* File, int32 Line, const TCHAR* Message)
	{
		if (GExpecting > 0)
		{
			throw FAbort();
		}
		const bool bCheck = Kind == TWShim::EFailure::Check;
		Fail(File, Line, "%s(%s) %s", bCheck ? "check" : "ensure", Expression, Message ? TWShim::ToUtf8(Message).c_str() : "");
		if (bCheck)
		{
			throw FAbort();
		}
	}

	bool Trips(TFunctionRef<void()> Func)
	{
		++GExpecting;
		bool bTripped = false;
		try
		{
			Func();
		}
		catch (const FAbort&)
		{
			bTripped = true;
		}
		--GExpecting;
		return bTripped;
	}

	static bool RunOne(const FTest& Test)
	{
		GFailures = 0;
		GExpecting = 0;
		try
		{
			Test.Func();
		}
		catch (const FAbort&)
		{
		}
		catch (const std::exception& E)
		{
			Fail(Test.File, 0, "例外: %s", E.what());
		}
		return GFailures == 0;
	}
}

int main(int Argc, char** Argv)
{
	using namespace TWTest;
	std::vector<std::string> Filters;
	bool bList = false;
	bool bVerbose = false;
	for (int I = 1; I < Argc; ++I)
	{
		const std::string Arg = Argv[I];
		if (Arg == "-l")
		{
			bList = true;
		}
		else if (Arg == "-v")
		{
			bVerbose = true;
		}
		else if (Arg.rfind("-", 0) == 0)
		{
			std::fprintf(stderr, "知らない引数: %s\n", Arg.c_str());
			return 2;
		}
		else
		{
			Filters.push_back(Arg);
		}
	}
	TWShim::SetFailureHandler(&OnFailure);
	int Ran = 0;
	std::vector<std::string> Failed;
	const double Start = Seconds();
	for (const FTest& Test : Tests())
	{
		const std::string Name = Test.Name;
		bool bWanted = Filters.empty();
		for (const std::string& F : Filters)
		{
			bWanted = bWanted || Name.find(F) != std::string::npos;
		}
		if (!bWanted)
		{
			continue;
		}
		if (bList)
		{
			std::printf("%s\n", Test.Name);
			continue;
		}
		++Ran;
		const double T0 = Seconds();
		const bool bOk = RunOne(Test);
		const double T = Seconds() - T0;
		if (!bOk)
		{
			Failed.push_back(Name);
			std::fprintf(stderr, "FAIL %s (%d 件, %.2f 秒)\n", Test.Name, GFailures, T);
		}
		else if (bVerbose || T > 2.0)
		{
			std::printf("ok   %s (%.2f 秒)\n", Test.Name, T);
		}
		std::fflush(stdout);
	}
	if (bList)
	{
		return 0;
	}
	if (Ran == 0)
	{
		std::fprintf(stderr, "該当する試験がない\n");
		return 2;
	}
	std::printf("%s: %d / %d 件成功, 検査 %ld 回, %.1f 秒\n", Failed.empty() ? "PASS" : "FAILED", Ran - static_cast<int>(Failed.size()), Ran, GChecks, Seconds() - Start);
	for (const std::string& Name : Failed)
	{
		std::printf("  失敗: %s\n", Name.c_str());
	}
	return Failed.empty() ? 0 : 1;
}
