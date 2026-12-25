// リフレクション用マクロ。試験では何もしない (*.generated.h は run_core_tests.sh が空で作る)
#pragma once

#define UCLASS(...)
#define USTRUCT(...)
#define UENUM(...)
#define UINTERFACE(...)
#define UPROPERTY(...)
#define UFUNCTION(...)
#define UPARAM(...)
#define UMETA(...)
#define GENERATED_BODY(...)
#define GENERATED_USTRUCT_BODY(...)
#define TIDEWALL_API

// ビット演算つき enum class
#define ENUM_CLASS_FLAGS(Enum) \
	inline Enum& operator|=(Enum& Lhs, Enum Rhs) { return Lhs = static_cast<Enum>(static_cast<__underlying_type(Enum)>(Lhs) | static_cast<__underlying_type(Enum)>(Rhs)); } \
	inline Enum& operator&=(Enum& Lhs, Enum Rhs) { return Lhs = static_cast<Enum>(static_cast<__underlying_type(Enum)>(Lhs) & static_cast<__underlying_type(Enum)>(Rhs)); } \
	inline constexpr Enum operator|(Enum Lhs, Enum Rhs) { return static_cast<Enum>(static_cast<__underlying_type(Enum)>(Lhs) | static_cast<__underlying_type(Enum)>(Rhs)); } \
	inline constexpr Enum operator&(Enum Lhs, Enum Rhs) { return static_cast<Enum>(static_cast<__underlying_type(Enum)>(Lhs) & static_cast<__underlying_type(Enum)>(Rhs)); } \
	inline constexpr bool operator!(Enum E) { return !static_cast<__underlying_type(Enum)>(E); } \
	inline constexpr Enum operator~(Enum E) { return static_cast<Enum>(~static_cast<__underlying_type(Enum)>(E)); }

template<typename Enum>
constexpr bool EnumHasAnyFlags(Enum Flags, Enum Contains)
{
	using U = std::underlying_type_t<Enum>;
	return (static_cast<U>(Flags) & static_cast<U>(Contains)) != 0;
}

template<typename Enum>
constexpr bool EnumHasAllFlags(Enum Flags, Enum Contains)
{
	using U = std::underlying_type_t<Enum>;
	return (static_cast<U>(Flags) & static_cast<U>(Contains)) == static_cast<U>(Contains);
}
