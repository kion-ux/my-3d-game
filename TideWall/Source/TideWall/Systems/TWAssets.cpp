// アセットを名前で引く窓口。一度読んだ物は覚え、無かった物も覚えて警告を 1 度で済ませる
#include "Systems/TWAssets.h"

#include "Engine/StaticMesh.h"
#include "Engine/Texture2D.h"
#include "Materials/MaterialInterface.h"
#include "Sound/SoundBase.h"
#include "TideWall.h"
#include "UObject/ObjectMacros.h"
#include "UObject/StrongObjectPtr.h"
#include "UObject/UObjectGlobals.h"
#include "UObject/WeakObjectPtr.h"

namespace
{
	struct FTWAssets_Entry
	{
		TWeakObjectPtr<UObject> Object;
#if !WITH_EDITOR
		// 製品版では読み直しの引っ掛かりを避けて握り続ける。エディターで握ると素材の作り直しを邪魔する
		TStrongObjectPtr<UObject> Keep;
#endif
		bool bMissing = false;
		bool bWarned = false;
	};

	TMap<FString, FTWAssets_Entry>& TWAssets_Cache()
	{
		// 終了時の破棄順に左右されないよう、わざと解放しない
		static TMap<FString, FTWAssets_Entry>* Cache = new TMap<FString, FTWAssets_Entry>();
		return *Cache;
	}

	UObject* TWAssets_Load(UClass* Class, const FString& Path, bool bWarn)
	{
		FTWAssets_Entry& Entry = TWAssets_Cache().FindOrAdd(Path);
		UObject* Object = Entry.Object.Get();
		if (Object == nullptr && !Entry.bMissing)
		{
			Object = StaticLoadObject(Class, nullptr, *Path, nullptr, static_cast<uint32>(LOAD_NoWarn | LOAD_Quiet));
			// 読み込みの途中で別の素材が引かれて表が伸びることがあるので、引き直す
			FTWAssets_Entry& Fresh = TWAssets_Cache().FindOrAdd(Path);
			Fresh.Object = Object;
			Fresh.bMissing = Object == nullptr;
#if !WITH_EDITOR
			Fresh.Keep = TStrongObjectPtr<UObject>(Object);
#endif
		}
		if (Object == nullptr && bWarn)
		{
			FTWAssets_Entry& Fresh = TWAssets_Cache().FindOrAdd(Path);
			if (!Fresh.bWarned)
			{
				Fresh.bWarned = true;
				UE_LOG(LogTideWall, Warning, TEXT("アセットがありません: %s"), *Path);
			}
		}
		return Object;
	}

	FString TWAssets_Path(const TCHAR* Folder, const FString& Name)
	{
		return FString::Printf(TEXT("/Game/TideWall/%s/%s.%s"), Folder, *Name, *Name);
	}
}

UStaticMesh* TWAssets::Mesh(const FString& Name)
{
	if (Name.IsEmpty())
	{
		return nullptr;
	}
	if (UStaticMesh* Found = Cast<UStaticMesh>(TWAssets_Load(UStaticMesh::StaticClass(), TWAssets_Path(TEXT("Meshes"), Name), true)))
	{
		return Found;
	}
	// 製品版に入っていないこともあるので、これも無いかもしれない
	return Cast<UStaticMesh>(TWAssets_Load(UStaticMesh::StaticClass(), TEXT("/Engine/BasicShapes/Cube.Cube"), true));
}

UStaticMesh* TWAssets::MeshOrNull(const FString& Name)
{
	return Name.IsEmpty() ? nullptr : Cast<UStaticMesh>(TWAssets_Load(UStaticMesh::StaticClass(), TWAssets_Path(TEXT("Meshes"), Name), false));
}

UMaterialInterface* TWAssets::Material(const FString& Name)
{
	// 無いときは nullptr。SetMaterial に渡せばメッシュ自身の材質のままになる
	return Name.IsEmpty() ? nullptr : Cast<UMaterialInterface>(TWAssets_Load(UMaterialInterface::StaticClass(), TWAssets_Path(TEXT("Materials"), Name), true));
}

UTexture2D* TWAssets::Texture(const FString& Name)
{
	return Name.IsEmpty() ? nullptr : Cast<UTexture2D>(TWAssets_Load(UTexture2D::StaticClass(), TWAssets_Path(TEXT("Textures"), Name), true));
}

USoundBase* TWAssets::Sound(const FString& Name)
{
	// 変種の有無を調べるためにも使うので、ここでは警告しない
	return Name.IsEmpty() ? nullptr : Cast<USoundBase>(TWAssets_Load(USoundBase::StaticClass(), TWAssets_Path(TEXT("Audio"), Name), false));
}

void TWAssets::ForgetMissing()
{
	for (TPair<FString, FTWAssets_Entry>& Pair : TWAssets_Cache())
	{
		Pair.Value.bMissing = false;
	}
}
