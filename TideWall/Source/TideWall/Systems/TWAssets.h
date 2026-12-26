// アセットを名前で引く窓口。見つからないときは警告を 1 度だけ出し、エンジン付属の形で代用する
#pragma once

#include "CoreMinimal.h"

class UStaticMesh;
class UMaterialInterface;
class USoundBase;
class UTexture2D;

namespace TWAssets
{
	/** 例: Mesh(TEXT("SM_P9_Slide")) -> /Game/TideWall/Meshes/SM_P9_Slide */
	UStaticMesh* Mesh(const FString& Name);
	/** 無くても代用しない(任意部品の有無を調べる) */
	UStaticMesh* MeshOrNull(const FString& Name);
	UMaterialInterface* Material(const FString& Name);     // /Game/TideWall/Materials/
	UTexture2D* Texture(const FString& Name);              // /Game/TideWall/Textures/
	USoundBase* Sound(const FString& Name);                // /Game/TideWall/Audio/ 無ければ nullptr
	/** 「無かった」という記憶を捨てる。素材を作り直した後や、早すぎて読めなかったときに備え、世界の開始時に呼ぶ */
	void ForgetMissing();
}
