// 部品で組み立てる模型の定義。中身は Tools/gen_defs.py が SourceAssets/Data の JSON から Generated/ に書き出す
#pragma once

#include "CoreMinimal.h"
#include "Core/TWGun.h"
#include "Core/TWBrain.h"

enum class ETWMotion : uint8 { None, Translate, Rotate };

struct FTWPartDef
{
	const TCHAR* Name = TEXT("");
	const TCHAR* Mesh = TEXT("");               // 例 SM_P9_Slide。空なら見えない軸だけ
	int32 Parent = INDEX_NONE;                  // 部品番号
	FVector Attach = FVector::ZeroVector;       // 親の原点からの位置 (cm)
	ETWMotion Motion = ETWMotion::None;
	FVector Axis = FVector::ForwardVector;      // UE 座標。回転は正の角度で動作方向
	double Min = 0.0;
	double Max = 0.0;                           // cm または度
};

struct FTWPointDef
{
	const TCHAR* Name = TEXT("");
	FVector P = FVector::ZeroVector;
};

struct FTWWeakDef
{
	int32 Part = INDEX_NONE;
	FVector Center = FVector::ZeroVector;       // 部品空間
	double Radius = 0.0;
};

struct FTWModelDef
{
	const TCHAR* Id = TEXT("");
	const TCHAR* DisplayJa = TEXT("");
	TArray<FTWPartDef> Parts;
	TArray<FTWPointDef> Points;                 // 模型空間
	TArray<FTWWeakDef> Weak;

	int32 FindPart(const TCHAR* InName) const;  // 無ければ INDEX_NONE
	bool FindPoint(const TCHAR* InName, FVector& Out) const;
};

enum class ETWItemKind : uint8 { Gun, Knife, Grenade };

struct FTWWeaponDef
{
	FTWModelDef Model;
	ETWItemKind Kind = ETWItemKind::Gun;
	FTWGunConfig Gun;

	// 弾倉
	const TCHAR* MagMesh = TEXT("");
	const TCHAR* RoundMesh = TEXT("");
	const TCHAR* CaseMesh = TEXT("");
	FVector MagSeat = FVector::ZeroVector;      // 装着時の弾倉原点(銃空間)
	TArray<FVector> MagRounds;                  // 見える弾の位置(弾倉空間)
	int32 SpareRounds = 0;                      // 開始時に携行する弾数(弾倉の外)

	// 音。空なら鳴らさない
	const TCHAR* FireSound = TEXT("");
	const TCHAR* BackSound = TEXT("");
	const TCHAR* ForwardSound = TEXT("");
	float FireVolume = 1.0f;
	float MuzzleScale = 1.0f;

	// 刃物・手榴弾
	TArray<FVector> Edge;                       // 刃の折れ線(武器空間)
	double BladeDamage = 0.0;
	double BlastDamage = 0.0;
	double BlastRadius = 0.0;
	double Fuse = 0.0;
	double PullRadius = 0.0;                    // 0 より大きければ、弾ける前に浮いて引き寄せる (V4)
	double PullTime = 0.0;
};

struct FTWEnemyDef
{
	FTWModelDef Model;
	FTWBrainConfig Brain;
	double Health = 100.0;
	double BoltDamage = 8.0;
	double Scale = 1.0;
};

/** Id は "H5" "P9" "R44" "L8" "C57" "S12" / "T1" "K1" "K2" / "V4" "G3"。素材がまだ無い物は nullptr */
const FTWWeaponDef* TWFindWeapon(const FName& Id);
const FTWEnemyDef* TWFindEnemy(ETWEnemy Kind);
/** ギミックや装備 (LG2_R, LG2_L, RIG, LIFT, WHEEL, CRANE, CONSOLE ...)。無ければ nullptr */
const FTWModelDef* TWFindModel(const FName& Id);
