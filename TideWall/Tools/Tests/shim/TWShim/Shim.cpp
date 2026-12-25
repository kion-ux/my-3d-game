// シムの実体: 検査失敗の受け口、書式化、文字列、名前表
#include "CoreMinimal.h"

#include <cstdio>
#include <vector>

namespace TWShim
{
	int64& HeapAllocs()
	{
		static int64 Count = 0;
		return Count;
	}

	static void PrintFailure(EFailure Kind, const ANSICHAR* Expression, const ANSICHAR* File, int32 Line, const TCHAR* Message)
	{
		std::fprintf(stderr, "%s(%d): %s に失敗: %s %s\n", File, Line, Kind == EFailure::Check ? "check" : "ensure", Expression, Message ? ToUtf8(Message).c_str() : "");
	}

	static FFailureHandler GHandler = &PrintFailure;

	FFailureHandler SetFailureHandler(FFailureHandler Handler)
	{
		const FFailureHandler Old = GHandler;
		GHandler = Handler ? Handler : &PrintFailure;
		return Old;
	}

	void CheckFailed(const ANSICHAR* Expression, const ANSICHAR* File, int32 Line, const TCHAR* Message)
	{
		GHandler(EFailure::Check, Expression, File, Line, Message);
		std::abort();
	}

	bool EnsureFailed(const ANSICHAR* Expression, const ANSICHAR* File, int32 Line, const TCHAR* Message)
	{
		GHandler(EFailure::Ensure, Expression, File, Line, Message);
		return false;
	}

	static std::u16string FormatToWide(const TCHAR* Fmt, const FArg* Args, int32 Num)
	{
		std::u16string Out;
		FormatV([](void* Context, TCHAR Ch) { static_cast<std::u16string*>(Context)->push_back(Ch); }, &Out, Fmt, Args, Num);
		return Out;
	}

	void CheckFailedV(const ANSICHAR* Expression, const ANSICHAR* File, int32 Line, const TCHAR* Fmt, const FArg* Args, int32 Num)
	{
		CheckFailed(Expression, File, Line, FormatToWide(Fmt, Args, Num).c_str());
	}

	bool EnsureFailedV(const ANSICHAR* Expression, const ANSICHAR* File, int32 Line, const TCHAR* Fmt, const FArg* Args, int32 Num)
	{
		return EnsureFailed(Expression, File, Line, FormatToWide(Fmt, Args, Num).c_str());
	}

	void FormatV(void (*Sink)(void* Context, TCHAR Ch), void* Context, const TCHAR* Fmt, const FArg* Args, int32 Num)
	{
		int32 Next = 0;
		const auto Take = [&]() -> FArg { return Next < Num ? Args[Next++] : FArg(); };
		const auto Emit = [&](const std::u16string& Text)
		{
			for (const TCHAR C : Text)
			{
				Sink(Context, C);
			}
		};
		while (*Fmt)
		{
			if (*Fmt != u'%' || Fmt[1] == u'%')
			{
				Fmt += *Fmt == u'%' ? 1 : 0;
				Sink(Context, *Fmt++);
				continue;
			}
			FSpec Spec;
			Fmt = ParseSpec(Fmt + 1, Spec);
			if (Spec.bStarWidth)
			{
				Spec.Width = static_cast<int32>(Take().Int);
			}
			if (Spec.bStarPrecision)
			{
				Spec.Precision = static_cast<int32>(Take().Int);
			}
			const FArg A = Take();
			// 文字列は幅と精度だけを自前で扱い、数値は C の書式に任せる
			if (Spec.Type == u's' || Spec.Type == u'S' || Spec.Type == u'c')
			{
				std::u16string Text;
				if (Spec.Type == u'c')
				{
					Text.push_back(static_cast<TCHAR>(A.Int));
				}
				else if (!A.Ptr)
				{
					Text = u"(null)";
				}
				else
				{
					Text = A.Kind == EArg::Ansi ? ToUtf16(static_cast<const ANSICHAR*>(A.Ptr)) : std::u16string(static_cast<const TCHAR*>(A.Ptr));
				}
				if (Spec.Precision >= 0 && Text.size() > static_cast<SIZE_T>(Spec.Precision))
				{
					Text.resize(static_cast<SIZE_T>(Spec.Precision));
				}
				const SIZE_T Pad = Spec.Width > 0 && Text.size() < static_cast<SIZE_T>(Spec.Width) ? static_cast<SIZE_T>(Spec.Width) - Text.size() : 0;
				const bool bLeft = std::strchr(Spec.Flags, '-') != nullptr;
				Emit(bLeft ? Text + std::u16string(Pad, u' ') : std::u16string(Pad, u' ') + Text);
				continue;
			}
			std::string F = std::string("%") + Spec.Flags;
			if (Spec.Width >= 0)
			{
				F += std::to_string(Spec.Width);
			}
			if (Spec.Precision >= 0)
			{
				F += "." + std::to_string(Spec.Precision);
			}
			ANSICHAR Buffer[512];
			const ANSICHAR Type = static_cast<ANSICHAR>(Spec.Type);
			_Pragma("clang diagnostic push")
			_Pragma("clang diagnostic ignored \"-Wformat-nonliteral\"")
			if (A.Kind == EArg::Real)
			{
				std::snprintf(Buffer, sizeof(Buffer), (F + Type).c_str(), A.Real);
			}
			else if (Type == 'p')
			{
				std::snprintf(Buffer, sizeof(Buffer), (F + Type).c_str(), A.Ptr);
			}
			else
			{
				// 32 bit の符号なし表示が 64 bit に広がらないようにする
				const bool bUnsigned = Type != 'd' && Type != 'i';
				const int64 V = A.Kind == EArg::Int32 && bUnsigned ? static_cast<int64>(static_cast<uint32>(A.Int)) : A.Int;
				std::snprintf(Buffer, sizeof(Buffer), (F + "ll" + Type).c_str(), V);
			}
			_Pragma("clang diagnostic pop")
			Emit(ToUtf16(Buffer));
		}
	}

	std::string ToUtf8(const TCHAR* S)
	{
		std::string Out;
		while (S && *S)
		{
			uint32 C = *S++;
			if (C >= 0xD800 && C < 0xDC00 && *S >= 0xDC00 && *S < 0xE000)
			{
				C = 0x10000 + ((C - 0xD800) << 10) + (*S++ - 0xDC00u);
			}
			if (C < 0x80)
			{
				Out += static_cast<char>(C);
				continue;
			}
			const int32 Extra = C < 0x800 ? 1 : (C < 0x10000 ? 2 : 3);
			const uint32 Lead[4] = { 0, 0xC0, 0xE0, 0xF0 };
			Out += static_cast<char>(Lead[Extra] | (C >> (6 * Extra)));
			for (int32 I = Extra - 1; I >= 0; --I)
			{
				Out += static_cast<char>(0x80 | ((C >> (6 * I)) & 0x3F));
			}
		}
		return Out;
	}

	std::u16string ToUtf16(const ANSICHAR* S)
	{
		std::u16string Out;
		while (S && *S)
		{
			const uint8 Lead = static_cast<uint8>(*S++);
			const int32 Extra = Lead < 0x80 ? 0 : (Lead < 0xE0 ? 1 : (Lead < 0xF0 ? 2 : 3));
			uint32 C = Extra == 0 ? Lead : (Lead & (0x3Fu >> Extra));
			for (int32 I = 0; I < Extra && *S; ++I)
			{
				C = (C << 6) | (static_cast<uint8>(*S++) & 0x3Fu);
			}
			if (C >= 0x10000)
			{
				Out += static_cast<TCHAR>(0xD800 + ((C - 0x10000) >> 10));
				C = 0xDC00 + ((C - 0x10000) & 0x3FF);
			}
			Out += static_cast<TCHAR>(C);
		}
		return Out;
	}
}

int32 FCString::Strlen(const TCHAR* S)
{
	return static_cast<int32>(std::char_traits<TCHAR>::length(S));
}

int32 FCString::Strcmp(const TCHAR* A, const TCHAR* B)
{
	for (; *A && *A == *B; ++A, ++B)
	{
	}
	return static_cast<int32>(*A) - static_cast<int32>(*B);
}

int32 FCString::Stricmp(const TCHAR* A, const TCHAR* B)
{
	for (; *A && ToUpper(*A) == ToUpper(*B); ++A, ++B)
	{
	}
	return static_cast<int32>(ToUpper(*A)) - static_cast<int32>(ToUpper(*B));
}

int32 FCString::Atoi(const TCHAR* S)
{
	return static_cast<int32>(std::strtol(TWShim::ToUtf8(S).c_str(), nullptr, 10));
}

double FCString::Atod(const TCHAR* S)
{
	return std::strtod(TWShim::ToUtf8(S).c_str(), nullptr);
}

bool FString::Equals(const FString& Other, ESearchCase::Type Case) const
{
	return Case == ESearchCase::CaseSensitive ? S == Other.S : Len() == Other.Len() && FCString::Stricmp(**this, *Other) == 0;
}

int32 FString::Find(const FString& Sub, ESearchCase::Type Case) const
{
	const SIZE_T At = Case == ESearchCase::CaseSensitive ? S.find(Sub.S) : ToUpper().S.find(Sub.ToUpper().S);
	return Sub.IsEmpty() || At == std::u16string::npos ? INDEX_NONE : static_cast<int32>(At);
}

FString FString::Mid(int32 Start, int32 Count) const
{
	const int32 First = FMath::Clamp(Start, 0, Len());
	FString R;
	R.S = S.substr(static_cast<SIZE_T>(First), static_cast<SIZE_T>(FMath::Clamp(Count, 0, Len() - First)));
	return R;
}

FString FString::ToUpper() const
{
	FString R(*this);
	for (TCHAR& C : R.S)
	{
		C = FCString::ToUpper(C);
	}
	return R;
}

FString FString::ToLower() const
{
	FString R(*this);
	for (TCHAR& C : R.S)
	{
		C = FCString::ToLower(C);
	}
	return R;
}

FString FString::TrimStartAndEnd() const
{
	const auto IsSpace = [](TCHAR C) { return C == u' ' || (C >= u'\t' && C <= u'\r'); };
	int32 A = 0;
	int32 B = Len();
	while (A < B && IsSpace((*this)[A]))
	{
		++A;
	}
	while (B > A && IsSpace((*this)[B - 1]))
	{
		--B;
	}
	return Mid(A, B - A);
}

FString FString::Replace(const TCHAR* From, const TCHAR* To) const
{
	FString Out;
	FString Rest(*this);
	const int32 FromLen = FCString::Strlen(From);
	for (int32 At = Rest.Find(From); At != INDEX_NONE; At = Rest.Find(From))
	{
		Out += Rest.Left(At);
		Out += To;
		Rest = Rest.Mid(At + FromLen);
	}
	return Out + Rest;
}

bool FString::Split(const FString& Separator, FString* Left, FString* Right) const
{
	const int32 At = Find(Separator);
	if (At == INDEX_NONE)
	{
		return false;
	}
	// 出力先が自分自身でもよいように、先に取り出す
	const FString L = Mid(0, At);
	const FString R = Mid(At + Separator.Len());
	if (Left)
	{
		*Left = L;
	}
	if (Right)
	{
		*Right = R;
	}
	return true;
}

int32 FString::ParseIntoArray(TArray<FString>& Out, const TCHAR* Delimiter, bool bCullEmpty) const
{
	Out.Reset();
	FString Rest(*this);
	const auto Push = [&](const FString& Part)
	{
		if (!bCullEmpty || !Part.IsEmpty())
		{
			Out.Add(Part);
		}
	};
	const int32 DelimiterLen = FCString::Strlen(Delimiter);
	for (int32 At = Rest.Find(Delimiter); At != INDEX_NONE; At = Rest.Find(Delimiter))
	{
		Push(Rest.Left(At));
		Rest = Rest.Mid(At + DelimiterLen);
	}
	Push(Rest);
	return Out.Num();
}

FString FString::FromInt(int32 N)
{
	return FString(std::to_string(N).c_str());
}

FString FString::SanitizeFloat(double V, int32 MinFractionalDigits)
{
	ANSICHAR Buffer[400];
	std::snprintf(Buffer, sizeof(Buffer), "%f", V);
	std::string T(Buffer);
	const SIZE_T Dot = T.find('.');
	if (Dot != std::string::npos)
	{
		while (T.size() > Dot + 1 + static_cast<SIZE_T>(MinFractionalDigits) && T.back() == '0')
		{
			T.pop_back();
		}
		if (T.back() == '.')
		{
			T.pop_back();
		}
	}
	return FString(T.c_str());
}

FString FString::Join(const TArray<FString>& Parts, const TCHAR* Separator)
{
	FString Out;
	for (int32 I = 0; I < Parts.Num(); ++I)
	{
		Out += I > 0 ? Separator : TEXT("");
		Out += Parts[I];
	}
	return Out;
}

FString FString::FormatV(const TCHAR* Fmt, const TWShim::FArg* Args, int32 Num)
{
	FString Out;
	Out.S = TWShim::FormatToWide(Fmt, Args, Num);
	return Out;
}

static TArray<FString>& NameTable()
{
	static TArray<FString> Table = { TEXT("None") };
	return Table;
}

FName::FName(const TCHAR* Name, EFindName FindType)
{
	const FString Text(Name);
	if (Text.IsEmpty())
	{
		return;
	}
	TArray<FString>& Table = NameTable();
	int32 At = Table.Find(Text);
	if (At == INDEX_NONE && FindType == FNAME_Add)
	{
		At = Table.Add(Text);
	}
	Index = At == INDEX_NONE ? 0 : static_cast<uint32>(At);
}

FString FName::ToString() const
{
	return NameTable()[static_cast<int32>(Index)];
}
