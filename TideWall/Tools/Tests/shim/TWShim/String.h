// FString / FName の基本。比較は UE と同じく既定で大文字小文字を区別しない
#pragma once

#include <string>

#include "TWShim/Array.h"

namespace ESearchCase
{
	enum Type { CaseSensitive, IgnoreCase };
}

struct FCString
{
	static int32 Strlen(const TCHAR* S);
	static int32 Strcmp(const TCHAR* A, const TCHAR* B);
	static int32 Stricmp(const TCHAR* A, const TCHAR* B);
	static int32 Atoi(const TCHAR* S);
	static double Atod(const TCHAR* S);
	static float Atof(const TCHAR* S) { return static_cast<float>(Atod(S)); }
	static TCHAR ToUpper(TCHAR C) { return C >= u'a' && C <= u'z' ? static_cast<TCHAR>(C - 32) : C; }
	static TCHAR ToLower(TCHAR C) { return C >= u'A' && C <= u'Z' ? static_cast<TCHAR>(C + 32) : C; }
};

namespace TWShim
{
	std::string ToUtf8(const TCHAR* S);
	std::u16string ToUtf16(const ANSICHAR* S);

	struct FUtf8Text
	{
		std::string Text;
		const ANSICHAR* operator*() const { return Text.c_str(); }
		operator const ANSICHAR*() const { return Text.c_str(); }
	};
	struct FWideText
	{
		std::u16string Text;
		operator const TCHAR*() const { return Text.c_str(); }
	};
}

// 一時オブジェクトなので、式の中でだけ使う
#define TCHAR_TO_UTF8(str) static_cast<const ANSICHAR*>(::TWShim::FUtf8Text{ ::TWShim::ToUtf8(str) })
#define TCHAR_TO_ANSI(str) TCHAR_TO_UTF8(str)
#define UTF8_TO_TCHAR(str) static_cast<const TCHAR*>(::TWShim::FWideText{ ::TWShim::ToUtf16(str) })
#define ANSI_TO_TCHAR(str) UTF8_TO_TCHAR(str)

class FString
{
public:
	FString() = default;
	FString(const TCHAR* In) : S(In ? In : u"") {}
	explicit FString(const ANSICHAR* In) : S(TWShim::ToUtf16(In)) {}
	FString(int32 Count, const TCHAR* In) : S(In, static_cast<SIZE_T>(Count)) {}

	int32 Len() const { return static_cast<int32>(S.size()); }
	bool IsEmpty() const { return S.empty(); }
	bool IsValidIndex(int32 I) const { return I >= 0 && I < Len(); }
	const TCHAR* operator*() const { return S.c_str(); }
	TCHAR& operator[](int32 I) { check(IsValidIndex(I)); return S[static_cast<SIZE_T>(I)]; }
	const TCHAR& operator[](int32 I) const { check(IsValidIndex(I)); return S[static_cast<SIZE_T>(I)]; }
	void Empty(int32 /*Slack*/ = 0) { S.clear(); }
	void Reset(int32 /*NewReservedSize*/ = 0) { S.clear(); }

	FString& operator+=(const FString& R) { S += R.S; return *this; }
	FString& operator+=(const TCHAR* R) { S += R; return *this; }
	FString& operator+=(TCHAR R) { S += R; return *this; }
	FString& Append(const FString& R) { return *this += R; }
	FString& Append(const TCHAR* R) { return *this += R; }
	FString& AppendChar(TCHAR C) { return *this += C; }
	void AppendInt(int32 N) { *this += FromInt(N); }
	friend FString operator+(FString A, const FString& B) { A += B; return A; }
	friend FString operator+(FString A, const TCHAR* B) { A += B; return A; }
	friend FString operator+(const TCHAR* A, const FString& B) { FString R(A); R += B; return R; }
	friend FString operator/(const FString& A, const TCHAR* B) { return A + TEXT("/") + B; }

	bool Equals(const FString& Other, ESearchCase::Type Case = ESearchCase::CaseSensitive) const;
	friend bool operator==(const FString& A, const FString& B) { return A.Equals(B, ESearchCase::IgnoreCase); }
	friend bool operator==(const FString& A, const TCHAR* B) { return A.Equals(FString(B), ESearchCase::IgnoreCase); }
	friend bool operator<(const FString& A, const FString& B) { return FCString::Stricmp(*A, *B) < 0; }

	int32 Find(const FString& Sub, ESearchCase::Type Case = ESearchCase::IgnoreCase) const;
	bool Contains(const FString& Sub, ESearchCase::Type Case = ESearchCase::IgnoreCase) const { return Find(Sub, Case) != INDEX_NONE; }
	bool StartsWith(const FString& Prefix, ESearchCase::Type Case = ESearchCase::IgnoreCase) const { return Left(Prefix.Len()).Equals(Prefix, Case); }
	bool EndsWith(const FString& Suffix, ESearchCase::Type Case = ESearchCase::IgnoreCase) const { return Right(Suffix.Len()).Equals(Suffix, Case); }
	FString Left(int32 Count) const { return Mid(0, Count); }
	FString Right(int32 Count) const { return Count >= Len() ? *this : Mid(Len() - (Count > 0 ? Count : 0)); }
	FString LeftChop(int32 Count) const { return Left(Len() - Count); }
	FString RightChop(int32 Count) const { return Mid(Count); }
	FString Mid(int32 Start, int32 Count = MAX_int32) const;
	FString ToUpper() const;
	FString ToLower() const;
	FString TrimStartAndEnd() const;
	FString Replace(const TCHAR* From, const TCHAR* To) const;
	bool Split(const FString& Separator, FString* Left, FString* Right) const;
	int32 ParseIntoArray(TArray<FString>& Out, const TCHAR* Delimiter, bool bCullEmpty = true) const;

	static FString FromInt(int32 N);
	static FString SanitizeFloat(double V, int32 MinFractionalDigits = 1);
	static FString ChrN(int32 Count, TCHAR C) { FString R; R.S.assign(static_cast<SIZE_T>(Count), C); return R; }
	static FString Join(const TArray<FString>& Parts, const TCHAR* Separator);
	template<typename... Ts>
	static FString Printf(TWShim::TFmt<Ts...> Fmt, Ts... Args)
	{
		const TWShim::FArg List[sizeof...(Ts) + 1] = { TWShim::MakeArg(Args)..., TWShim::FArg() };
		return FormatV(Fmt.Text, List, static_cast<int32>(sizeof...(Ts)));
	}

	friend uint32 GetTypeHash(const FString& V)
	{
		uint32 H = 2166136261u;
		for (const TCHAR C : V.S)
		{
			H = (H ^ FCString::ToUpper(C)) * 16777619u;
		}
		return H;
	}

private:
	std::u16string S;
	static FString FormatV(const TCHAR* Fmt, const TWShim::FArg* Args, int32 Num);
};

enum EName : uint32 { NAME_None = 0 };
enum EFindName { FNAME_Find, FNAME_Add };

/** 名前表の番号。大文字小文字を区別しない */
class FName
{
public:
	FName() = default;
	FName(EName N) : Index(static_cast<uint32>(N)) {}
	FName(const TCHAR* Name, EFindName FindType = FNAME_Add);
	FName(const ANSICHAR* Name, EFindName FindType = FNAME_Add) : FName(*FString(Name), FindType) {}
	explicit FName(const FString& Name) : FName(*Name) {}

	bool IsNone() const { return Index == 0; }
	FString ToString() const;
	bool LexicalLess(const FName& Other) const { return ToString() < Other.ToString(); }
	friend bool operator==(const FName& A, const FName& B) { return A.Index == B.Index; }
	friend bool operator==(const FName& A, EName B) { return A.Index == static_cast<uint32>(B); }
	friend uint32 GetTypeHash(const FName& N) { return N.Index; }

private:
	uint32 Index = 0;
};

inline FString LexToString(const FString& V) { return V; }
inline FString LexToString(bool V) { return V ? TEXT("true") : TEXT("false"); }
inline FString LexToString(int32 V) { return FString::FromInt(V); }
inline FString LexToString(double V) { return FString::SanitizeFloat(V); }
