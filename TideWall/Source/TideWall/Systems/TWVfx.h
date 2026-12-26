// 火花・煙・水しぶき・弾痕・薬莢。Quest で軽く保つため、粒子は種類ごとに 1 つのインスタンスメッシュへまとめる
#pragma once

#include "GameFramework/Actor.h"
#include "Core/TWCoreTypes.h"
#include "TWVfx.generated.h"

class UInstancedStaticMeshComponent;

UENUM()
enum class ETWFx : uint8 { Spark, Smoke, Dust, Muzzle, Glow, Ring, Splash, Tracer, Debris, Count };

UCLASS()
class TIDEWALL_API ATWVfx : public AActor
{
	GENERATED_BODY()

public:
	ATWVfx();
	virtual void BeginPlay() override;
	virtual void Tick(float DeltaSeconds) override;

	void Impact(ETWSurface Surface, const FVector& At, const FVector& Normal, const FVector& Dir, UPrimitiveComponent* On);
	void MuzzleFlash(const FTransform& Muzzle, float Scale);
	void Tracer(const FVector& From, const FVector& To, const FLinearColor& Color, float Width = 1.2f);
	void Sparks(const FVector& At, const FVector& Dir, int32 Count, float Speed, const FLinearColor& Color);
	void Smoke(const FVector& At, const FVector& Velocity, float Size, float Life, float Opacity, const FLinearColor& Color);
	void Glow(const FVector& At, float Size, float Life, const FLinearColor& Color);
	void Ring(const FVector& At, const FVector& Normal, float Radius, float Life, const FLinearColor& Color);
	void Splash(const FVector& At, float Size);
	void Debris(const FVector& At, const FVector& Normal, int32 Count, const FLinearColor& Color);
	void Explosion(const FVector& At, float Radius);
	/** 刃の軌跡。前のフレームの根元と切先 (A0, B0) から今 (A1, B1) まで。振っている間、毎フレーム呼ぶ */
	void Trail(const FVector& A0, const FVector& B0, const FVector& A1, const FVector& B1, const FLinearColor& Color, float Life);
	/** その場に残って消える光の線。コイル銃の弾道、風の筋 */
	void Beam(const FVector& From, const FVector& To, const FLinearColor& Color, float Width, float Life);
	/** 撃破。破片と火花を Dir の向きへ噴き出し、輪を広げる。Power は 1 で並、段位が高いほど大きく */
	void KillBurst(const FVector& At, const FVector& Dir, float Size, float Power, const FLinearColor& Color);
	/** 薬莢を飛ばす。Mesh は SM_Case_9mm など */
	void Casing(const TCHAR* Mesh, const FTransform& From, const FVector& Velocity);
	void Decal(const TCHAR* Material, const FVector& At, const FVector& Normal, float Size, UPrimitiveComponent* On);

private:
	struct FParticle
	{
		FVector P = FVector::ZeroVector;
		FVector V = FVector::ZeroVector;
		FVector Axis = FVector::ZeroVector;     // 帯状のもの(火花・曳光)の向き。零なら視線を向く
		FLinearColor Color = FLinearColor::White;
		float Age = 0.0f;
		float Life = 1.0f;
		float Size = 1.0f;
		float Grow = 0.0f;
		float Stretch = 0.0f;
		float Spin = 0.0f;
		float Gravity = 0.0f;
		float Drag = 0.0f;
		float Seed = 0.0f;
		float Length = 0.0f;                    // 0 でなければ、動かずにその場で消える帯。向きは Axis
		FVector Side = FVector::ZeroVector;     // その帯の幅の向き。零なら目の方へ回す
	};
	struct FPool
	{
		TArray<FParticle> Items;
		int32 Capacity = 0;
		int32 Shown = 0;
	};
	struct FCase
	{
		FVector P = FVector::ZeroVector;
		FVector V = FVector::ZeroVector;
		FVector From = FVector::ZeroVector;     // 前に当たりを調べた位置
		FQuat Q = FQuat::Identity;
		FVector W = FVector::ZeroVector;
		float Age = 0.0f;
		int32 Mesh = 0;
		int32 Bounces = 0;
		bool bRest = false;
		bool bSkip = false;                     // 当たりは 2 フレームに 1 度だけ調べる
	};

	UPROPERTY(Transient)
	TArray<TObjectPtr<UInstancedStaticMeshComponent>> FxLayers;   // ETWFx の順
	UPROPERTY(Transient)
	TArray<TObjectPtr<UInstancedStaticMeshComponent>> CaseLayers;
	UPROPERTY(Transient)
	TArray<TObjectPtr<UInstancedStaticMeshComponent>> DecalLayers;

	TArray<FPool> Pools;
	TArray<FCase> Cases;
	TArray<FName> CaseNames;
	TArray<FName> DecalNames;
	TArray<int32> DecalNext;
	TArray<int32> CaseShown;
	TArray<FTransform> Scratch;                 // 毎フレームの確保を避ける
	FTWRandom Rng;
	bool bCasesDirty = false;

	UInstancedStaticMeshComponent* MakeLayer(const TCHAR* Mesh, const TCHAR* Material, int32 Count, int32 Floats, int32 Priority);
	FVector Eye() const;
	FVector Scatter(const FVector& Dir, double Spread);
	void Bounce(FCase& Case, const FVector& At, const FVector& Normal, bool bMoving);

	FParticle* Emit(ETWFx Kind);
	void DrawPool(int32 Kind, const FVector& View);
	void TickCases(float Dt);
};
