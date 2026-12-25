// TIDEWALL モジュール共通の宣言
#pragma once

#include "CoreMinimal.h"
#include "Engine/EngineTypes.h"

DECLARE_LOG_CATEGORY_EXTERN(LogTideWall, Log, All);

/**
 * 当たり判定は既定のオブジェクト型だけで組み立て、プロジェクト設定に依存しない。
 *   WorldStatic  = 建物・地面 (動かない)
 *   WorldDynamic = 動くギミック、ボスの甲板 (乗れる・フックできる)
 *   Pawn         = 敵の部品 (弾だけが当たる)
 *   PhysicsBody  = 落ちた銃・弾倉・薬莢
 * プレイヤーのカプセルは FTWMover の中にだけ存在し、敵弾との判定は解析的に行う。
 */
namespace TWChannel
{
	inline constexpr ECollisionChannel Static = ECC_WorldStatic;
	inline constexpr ECollisionChannel Moving = ECC_WorldDynamic;
	inline constexpr ECollisionChannel Enemy = ECC_Pawn;
	inline constexpr ECollisionChannel Loose = ECC_PhysicsBody;
}
