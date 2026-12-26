// レベル内の登場物の名簿。毎フレームの全アクター走査を避け、各システムが互いを見つける唯一の窓口にする
#pragma once

#include "Engine/HitResult.h"
#include "Subsystems/WorldSubsystem.h"
#include "Systems/TWTypes.h"
#include "TWRegistry.generated.h"

class ATWEnemy;
class ATWGimmick;
class ATWNavData;
class ATWPawn;
class ATWVfx;
class ATWZone;
class ATWGameMode;
class UTWSfx;
class USceneComponent;

/** 動くものに付いたフック金具。Base が空なら At はワールド座標 */
struct FTWHookAnchor
{
	TWeakObjectPtr<USceneComponent> Base;
	FVector At = FVector::ZeroVector;
	bool bFixed = true;
};

UCLASS()
class TIDEWALL_API UTWRegistry : public UWorldSubsystem
{
	GENERATED_BODY()

public:
	static UTWRegistry* Get(const UObject* Context);

	// --- 登録(BeginPlay で足し、EndPlay で外す)
	void AddGrabbable(AActor* Actor);           // ITWGrabbable を実装していること
	void RemoveGrabbable(AActor* Actor);
	void AddEnemy(ATWEnemy* Enemy);
	void RemoveEnemy(ATWEnemy* Enemy);
	void AddGimmick(ATWGimmick* Gimmick);
	void RemoveGimmick(ATWGimmick* Gimmick);
	void AddZone(ATWZone* Zone);
	void RemoveZone(ATWZone* Zone);
	void AddHookPoint(USceneComponent* Base, const FVector& Local);
	void AddHookPoints(const TArray<FVector>& WorldPoints);
	void RemoveHookPoints(const USceneComponent* Base);

	// --- 参照
	const TArray<TWeakObjectPtr<AActor>>& Grabbables() const { return GrabList; }
	const TArray<TWeakObjectPtr<ATWEnemy>>& Enemies() const { return EnemyList; }
	const TArray<TWeakObjectPtr<ATWGimmick>>& Gimmicks() const { return GimmickList; }
	const TArray<TWeakObjectPtr<ATWZone>>& Zones() const { return ZoneList; }
	void GatherHookPoints(const FVector& Near, double Radius, TArray<FVector>& Out) const;

	TWeakObjectPtr<ATWPawn> Player;
	TWeakObjectPtr<ATWNavData> Nav;
	ATWGameMode* GameMode() const;
	/** 最初に呼ばれたときに生成する */
	ATWVfx* Vfx();
	UTWSfx* Sfx() const;

	// --- まとめ役の処理
	/** 命中を相手へ渡す。ITWShootable でなければ 0。弾痕と火花もここで出す */
	double DealShot(const FHitResult& Hit, FTWDamage& Damage);
	/** 爆発。遮蔽物の陰は半減。プレイヤーには威力の PlayerScale 倍と吹き飛ばしだけを与える。Weapon と bVortex は FTWDamage と同じ */
	void Blast(const FVector& At, double Radius, double Amount, uint32 Style, AActor* Source, double PlayerScale = 0.25, uint32 Weapon = 0, bool bVortex = false);
	/** 敵が聞き取る音 */
	void Noise(const FVector& At, double Radius);

	// --- 集中。敵・敵弾・効果だけを遅くする。体・手・武器・昇降機は元の速さのまま(SetGlobalTimeDilation は使わない)
	double WorldScale() const { return Pace; }
	void SetWorldScale(double Scale);
	/** その敵だけを実時間で Seconds 秒、止めたように見せる */
	void HitStop(ATWEnemy* Enemy, double Seconds);

private:
	TArray<TWeakObjectPtr<AActor>> GrabList;
	TArray<TWeakObjectPtr<ATWEnemy>> EnemyList;
	TArray<TWeakObjectPtr<ATWGimmick>> GimmickList;
	TArray<TWeakObjectPtr<ATWZone>> ZoneList;
	TArray<FTWHookAnchor> Anchors;
	double Pace = 1.0;

	UPROPERTY(Transient)
	TObjectPtr<ATWVfx> VfxActor;
};
