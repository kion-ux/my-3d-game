// printf 形式の書式。UE 5 と同じく、書式と引数の食い違いをコンパイル時に弾く
#pragma once

#include "TWShim/Platform.h"

namespace TWShim
{
	enum class EArg : uint8 { Int32, Int64, Real, Wide, Ansi, Pointer };

	struct FArg
	{
		EArg Kind = EArg::Int32;
		int64 Int = 0;
		double Real = 0.0;
		const void* Ptr = nullptr;
	};

	template<typename T>
	constexpr bool bIsFormatArg = std::is_arithmetic_v<T> || std::is_pointer_v<T> || std::is_null_pointer_v<T>
		|| (std::is_enum_v<T> && std::is_convertible_v<T, int64>);

	template<typename T>
	constexpr EArg KindOf()
	{
		if constexpr (std::is_floating_point_v<T>)
		{
			return EArg::Real;
		}
		else if constexpr (std::is_same_v<T, const TCHAR*> || std::is_same_v<T, TCHAR*>)
		{
			return EArg::Wide;
		}
		else if constexpr (std::is_same_v<T, const ANSICHAR*> || std::is_same_v<T, ANSICHAR*>)
		{
			return EArg::Ansi;
		}
		else if constexpr (std::is_pointer_v<T> || std::is_null_pointer_v<T>)
		{
			return EArg::Pointer;
		}
		else
		{
			return sizeof(T) <= 4 ? EArg::Int32 : EArg::Int64;
		}
	}

	template<typename T>
	FArg MakeArg(T Value)
	{
		FArg A;
		A.Kind = KindOf<T>();
		if constexpr (std::is_floating_point_v<T>)
		{
			A.Real = static_cast<double>(Value);
		}
		else if constexpr (std::is_null_pointer_v<T>)
		{
			A.Ptr = nullptr;
		}
		else if constexpr (std::is_pointer_v<T>)
		{
			A.Ptr = reinterpret_cast<const void*>(Value);
		}
		else
		{
			A.Int = static_cast<int64>(Value);
		}
		return A;
	}

	enum class EFormatError : uint8
	{
		None,
		TooFewArguments,
		TooManyArguments,
		UnknownSpecifier,
		Expected32BitInteger,
		Expected64BitInteger,
		ExpectedFloatingPoint,
		ExpectedTCharPointer,
		ExpectedAnsiPointer,
		ExpectedPointer
	};

	/** 1 つの変換指定。Fmt は '%' の次を指し、読み終えた位置まで進む */
	struct FSpec
	{
		ANSICHAR Flags[8] = {};
		int32 NumFlags = 0;
		int32 Width = -1;
		int32 Precision = -1;
		bool bStarWidth = false;
		bool bStarPrecision = false;
		int32 Long = 0;              // l の数。z, j, t は 2 とみなす
		int32 Half = 0;              // h の数
		TCHAR Type = 0;
	};

	constexpr const TCHAR* ParseSpec(const TCHAR* Fmt, FSpec& Out)
	{
		while (*Fmt == u'-' || *Fmt == u'+' || *Fmt == u' ' || *Fmt == u'#' || *Fmt == u'0')
		{
			if (Out.NumFlags < 7)
			{
				Out.Flags[Out.NumFlags++] = static_cast<ANSICHAR>(*Fmt);
			}
			++Fmt;
		}
		const auto ReadInt = [&Fmt](int32& Value, bool& bStar)
		{
			if (*Fmt == u'*')
			{
				bStar = true;
				++Fmt;
				return;
			}
			while (*Fmt >= u'0' && *Fmt <= u'9')
			{
				Value = (Value < 0 ? 0 : Value) * 10 + (*Fmt - u'0');
				++Fmt;
			}
		};
		ReadInt(Out.Width, Out.bStarWidth);
		if (*Fmt == u'.')
		{
			++Fmt;
			Out.Precision = 0;
			ReadInt(Out.Precision, Out.bStarPrecision);
		}
		for (;; ++Fmt)
		{
			if (*Fmt == u'l')
			{
				++Out.Long;
			}
			else if (*Fmt == u'h')
			{
				++Out.Half;
			}
			else if (*Fmt == u'z' || *Fmt == u'j' || *Fmt == u't')
			{
				Out.Long = 2;
			}
			else
			{
				break;
			}
		}
		Out.Type = *Fmt;
		return *Fmt ? Fmt + 1 : Fmt;
	}

	constexpr EFormatError CheckFormat(const TCHAR* Fmt, const EArg* Kinds, int32 Num)
	{
		int32 Next = 0;
		while (*Fmt)
		{
			if (*Fmt++ != u'%')
			{
				continue;
			}
			if (*Fmt == u'%')
			{
				++Fmt;
				continue;
			}
			FSpec Spec;
			Fmt = ParseSpec(Fmt, Spec);
			for (int32 Star = (Spec.bStarWidth ? 1 : 0) + (Spec.bStarPrecision ? 1 : 0); Star > 0; --Star)
			{
				if (Next >= Num)
				{
					return EFormatError::TooFewArguments;
				}
				if (Kinds[Next++] != EArg::Int32)
				{
					return EFormatError::Expected32BitInteger;
				}
			}
			EFormatError Mismatch = EFormatError::None;
			bool (*Accept)(EArg) = nullptr;
			switch (Spec.Type)
			{
			case u'd': case u'i': case u'u': case u'x': case u'X': case u'o':
				if (Spec.Long > 0)
				{
					Accept = [](EArg K) { return K == EArg::Int64; };
					Mismatch = EFormatError::Expected64BitInteger;
				}
				else
				{
					Accept = [](EArg K) { return K == EArg::Int32; };
					Mismatch = EFormatError::Expected32BitInteger;
				}
				break;
			case u'c':
				Accept = [](EArg K) { return K == EArg::Int32; };
				Mismatch = EFormatError::Expected32BitInteger;
				break;
			case u'f': case u'F': case u'e': case u'E': case u'g': case u'G':
				Accept = [](EArg K) { return K == EArg::Real; };
				Mismatch = EFormatError::ExpectedFloatingPoint;
				break;
			case u's':
				if (Spec.Half > 0)
				{
					Accept = [](EArg K) { return K == EArg::Ansi; };
					Mismatch = EFormatError::ExpectedAnsiPointer;
				}
				else
				{
					Accept = [](EArg K) { return K == EArg::Wide; };
					Mismatch = EFormatError::ExpectedTCharPointer;
				}
				break;
			case u'S':
				Accept = [](EArg K) { return K == EArg::Ansi; };
				Mismatch = EFormatError::ExpectedAnsiPointer;
				break;
			case u'p':
				Accept = [](EArg K) { return K == EArg::Pointer || K == EArg::Wide || K == EArg::Ansi; };
				Mismatch = EFormatError::ExpectedPointer;
				break;
			default:
				return EFormatError::UnknownSpecifier;
			}
			if (Next >= Num)
			{
				return EFormatError::TooFewArguments;
			}
			if (!Accept(Kinds[Next++]))
			{
				return Mismatch;
			}
		}
		return Next == Num ? EFormatError::None : EFormatError::TooManyArguments;
	}

	// 定数式の中から呼ぶとコンパイルエラーになり、関数名がそのまま原因の説明になる
	void Format_error_too_few_arguments();
	void Format_error_too_many_arguments();
	void Format_error_unknown_specifier();
	void Format_error_expected_32bit_integer();
	void Format_error_expected_64bit_integer_use_lld();
	void Format_error_expected_floating_point();
	void Format_error_expected_TCHAR_pointer_did_you_forget_the_star();
	void Format_error_expected_ANSICHAR_pointer();
	void Format_error_expected_pointer();

	template<typename... Ts>
	struct TFormatString
	{
		const TCHAR* Text;

		template<SIZE_T N>
		consteval TFormatString(const TCHAR (&In)[N])
			: Text(In)
		{
			static_assert((bIsFormatArg<Ts> && ...), "書式の引数に使えない型 (FString は *Str で渡す、enum class は整数へ変換する)");
			const EArg Kinds[sizeof...(Ts) + 1] = { KindOf<Ts>()..., EArg::Int32 };
			switch (CheckFormat(In, Kinds, static_cast<int32>(sizeof...(Ts))))
			{
			case EFormatError::None: break;
			case EFormatError::TooFewArguments: Format_error_too_few_arguments(); break;
			case EFormatError::TooManyArguments: Format_error_too_many_arguments(); break;
			case EFormatError::UnknownSpecifier: Format_error_unknown_specifier(); break;
			case EFormatError::Expected32BitInteger: Format_error_expected_32bit_integer(); break;
			case EFormatError::Expected64BitInteger: Format_error_expected_64bit_integer_use_lld(); break;
			case EFormatError::ExpectedFloatingPoint: Format_error_expected_floating_point(); break;
			case EFormatError::ExpectedTCharPointer: Format_error_expected_TCHAR_pointer_did_you_forget_the_star(); break;
			case EFormatError::ExpectedAnsiPointer: Format_error_expected_ANSICHAR_pointer(); break;
			case EFormatError::ExpectedPointer: Format_error_expected_pointer(); break;
			}
		}
	};

	/** 引数の型だけから書式の型を決める(書式側からは推論させない) */
	template<typename... Ts>
	using TFmt = std::type_identity_t<TFormatString<Ts...>>;

	/** 書式化の本体。Sink には 1 文字ずつ渡る */
	void FormatV(void (*Sink)(void* Context, TCHAR Ch), void* Context, const TCHAR* Fmt, const FArg* Args, int32 Num);
}
