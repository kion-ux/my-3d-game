// 腰と胸の装備の実装: 体の向きの推定、差し込み口の位置、武器の支給、予備弾
#include "Player/TWRig.h"

#include "Components/StaticMeshComponent.h"
#include "Engine/StaticMesh.h"
#include "Engine/World.h"
#include "Player/TWHand.h"
#include "Player/TWPawn.h"
#include "Player/TWPlayerParts.h"
#include "Player/TWTracking.h"
#include "Systems/TWAssets.h"
#include "Systems/TWModelDef.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSfx.h"
#include "Weapons/TWAmmo.h"
#include "Weapons/TWBlade.h"
#include "Weapons/TWGrenade.h"
#include "Weapons/TWWeapon.h"

namespace
{
	constexpr int32 TWRig_SlotCount = static_cast<int32>(ETWSlot::Count);
	constexpr double TWRig_BeltHeight = 0.58;   // 目の高さに対する腰の高さ
	constexpr double TWRig_BeltBack = 8.0;      // 頭の軸より後ろ (cm)
	constexpr int32 TWRig_Grenades = 3;

	/** 差し込み口の位置。Height は目の高さに対する割合、Up はそこからの cm、XY は体の軸からの cm */
	struct FTWRigSlot
	{
		FVector2D At;
		double Height;
		double Up;
		FQuat Rot;                              // 差してある武器の向き (+X が銃口・+Z が背)
		double Reach;                           // 手が届く距離
	};

	const FTWRigSlot& TWRig_Slot(ETWSlot Slot)
	{
		static const FTWRigSlot Table[TWRig_SlotCount] = {
			// 帯に付く物は SM_Rig_Belt の革袋の位置 (SourceAssets/Data/RIG.json) に合わせる
			{ FVector2D(-5.2, 20.9), TWRig_BeltHeight, 6.0, FRotator(-96.0, 0.0, 0.0).Quaternion(), 15.0 },     // HipRight: 革の銃嚢。銃口は下
			{ FVector2D(-12.0, 17.0), 0.90, 0.0, FRotator(-78.0, 0.0, 12.0).Quaternion(), 22.0 },               // BackRight: 肩越しに握りへ届く
			{ FVector2D(-12.0, -17.0), 0.90, 0.0, FRotator(-78.0, 0.0, -12.0).Quaternion(), 22.0 },
			{ FVector2D(12.0, -8.0), 0.76, 0.0, FRotator(0.0, -90.0, 180.0).Quaternion(), 13.0 },               // Chest: 柄が上
			{ FVector2D(-17.0, 5.0), TWRig_BeltHeight, 0.0, FRotator(0.0, 198.0, 90.0).Quaternion(), 14.0 },    // Belt: 帯の後ろに沿わせて横差し。柄は右
			{ FVector2D(-6.0, -23.5), TWRig_BeltHeight, 4.0, FRotator(-96.0, 0.0, 0.0).Quaternion(), 14.0 },    // HipLeft: 散弾の列の外側
			{ FVector2D(11.5, -14.3), TWRig_BeltHeight, -1.0, FRotator(90.0, 0.0, 0.0).Quaternion(), 14.0 },    // Ammo: 2 つの弾倉入れの間
			{ FVector2D(14.0, 13.0), TWRig_BeltHeight, -2.7, FQuat(-0.850763, 0.525549, 0.0, 0.0), 11.0 },      // Grenade
		};
		return Table[static_cast<int32>(Slot)];
	}

	const FName TWRig_GrenadeId(TEXT("G3"));

	/** 支給品と、その戻り先 */
	struct FTWRigIssue
	{
		const TCHAR* Id;
		ETWSlot Slot;
	};
	const FTWRigIssue TWRig_Loadout[] = {
		{ TEXT("P9"), ETWSlot::HipRight },
		{ TEXT("C57"), ETWSlot::BackRight },
		{ TEXT("S12"), ETWSlot::BackLeft },
		{ TEXT("R44"), ETWSlot::HipLeft },
		{ TEXT("K1"), ETWSlot::Chest },
		{ TEXT("K2"), ETWSlot::Belt },
	};
}

UTWRig::UTWRig()
{
	PrimaryComponentTick.bCanEverTick = false;
	Slots.SetNum(TWRig_SlotCount);
}

ATWPawn* UTWRig::Pawn() const
{
	return Cast<ATWPawn>(GetOwner());
}

void UTWRig::Update(double Dt, const FVector& Head, const FRotator& HeadRot, const FVector& Feet, const FVector& Travel)
{
	if (bPlaced)
	{
		// 追跡空間の子なので、スティックで回ったぶんは既に回っている。そこを起点にすると胴だけ取り残されない
		BodyYaw = TWTracking::Heading(GetComponentQuat(), BodyYaw);
	}
	const FQuat View = HeadRot.Quaternion();
	const double HeadYaw = TWTracking::Heading(View, BodyYaw);
	Eye = FMath::Clamp(Head.Z - Feet.Z, 60.0, 210.0);

	const ATWPawn* Body = Pawn();
	double Want = HeadYaw;
	double Rate = 0.5;
	if (Body != nullptr)
	{
		// 両手が前に出ていれば、胴はその真ん中を向いている
		const UTWHand* L = Body->Hand(0);
		const UTWHand* R = Body->Hand(1);
		if (L != nullptr && R != nullptr && L->IsTracked() && R->IsTracked())
		{
			const FVector Mid = TWHorizontal((L->Palm() + R->Palm()) * 0.5 - Head);
			if (Mid.Size() > 22.0)
			{
				const double Off = TWTracking::Wrap(FMath::RadiansToDegrees(FMath::Atan2(Mid.Y, Mid.X)) - HeadYaw);
				if (FMath::Abs(Off) < 70.0)
				{
					Want += 0.4 * Off;
				}
			}
		}
		for (int32 Side = 0; Side < 2; ++Side)
		{
			const UTWHand* H = Body->Hand(Side);
			if (const ATWWeapon* Gun = H != nullptr ? Cast<ATWWeapon>(H->HeldItem()) : nullptr)
			{
				LastGun = Gun->ItemId;
			}
		}
	}
	if (Travel.Size2D() > 150.0)
	{
		Rate = 2.5;
	}
	// 腰の物を探して見下ろしている間は、目標が逃げないよう胴を止める
	const double Down = -View.RotateVector(FVector::ForwardVector).Z;
	const bool bLookingDown = Down > 0.5;
	if (!bPlaced)
	{
		bPlaced = true;
		BodyYaw = HeadYaw;
	}
	else
	{
		BodyYaw = TWTracking::FollowYaw(BodyYaw, Want, bLookingDown ? 70.0 : 40.0, bLookingDown ? 0.0 : Rate, Dt);
	}

	const FQuat Turn = TWTracking::YawQuat(BodyYaw);
	// うつむくと HMD は首を軸に前へ出る。そのぶんも引いて胴の軸を求める
	const double Back = TWRig_BeltBack + 9.0 * FMath::Clamp(Down, 0.0, 1.0);
	const FVector Axis = TWHorizontal(Head) - Turn.RotateVector(FVector::ForwardVector) * Back;
	SetWorldLocationAndRotation(FVector(Axis.X, Axis.Y, Feet.Z + Eye * TWRig_BeltHeight), Turn, false, nullptr, ETeleportType::None);

	if (BeltMesh == nullptr)
	{
		if (UStaticMesh* Mesh = TWAssets::MeshOrNull(TEXT("SM_Rig_Belt")))
		{
			BeltMesh = TWAddPart(this, Mesh, false);
		}
		else
		{
			BeltMesh = TWAddPart(this, nullptr, false);      // 無いと分かったら探し直さない
		}
		// 鞘は K1 と同じ原点で作ってあり、抜いた後も胸に残る
		SheathMesh = TWAddPart(this, TWAssets::MeshOrNull(TEXT("SM_K1_Sheath")), false);
	}
	if (SheathMesh != nullptr)
	{
		const FTransform At = SlotWorld(ETWSlot::Chest);
		SheathMesh->SetWorldLocationAndRotation(At.GetLocation(), At.GetRotation(), false, nullptr, ETeleportType::None);
	}
}

FTransform UTWRig::SlotWorld(ETWSlot Slot) const
{
	if (static_cast<int32>(Slot) >= TWRig_SlotCount)
	{
		return GetComponentTransform();
	}
	const FTWRigSlot& Def = TWRig_Slot(Slot);
	const FVector Local(Def.At.X, Def.At.Y, Eye * (Def.Height - TWRig_BeltHeight) + Def.Up);
	return FTransform(Def.Rot.GetNormalized(), Local) * FTransform(GetComponentQuat(), GetComponentLocation());
}

// ---------------------------------------------------------------------------------------------------------------------
// 出し入れ

ETWSlot UTWRig::HomeOf(const ATWItem* Item) const
{
	if (Item == nullptr)
	{
		return ETWSlot::Count;
	}
	if (Cast<ATWAmmo>(Item) != nullptr)
	{
		return ETWSlot::Ammo;                   // ItemId は銃と同じなので先に見分ける
	}
	if (Item->ItemId == TWRig_GrenadeId)
	{
		return ETWSlot::Grenade;
	}
	for (const FTWRigIssue& Issue : TWRig_Loadout)
	{
		if (Item->ItemId == FName(Issue.Id))
		{
			return Issue.Slot;
		}
	}
	return ETWSlot::Count;
}

bool UTWRig::Fits(const ATWItem* Item, ETWSlot Slot) const
{
	const ETWSlot Own = HomeOf(Item);
	const auto IsPair = [Own, Slot](ETWSlot A, ETWSlot B) { return (Own == A || Own == B) && (Slot == A || Slot == B); };
	return Own != ETWSlot::Count && Own != ETWSlot::Ammo
		&& (Own == Slot || IsPair(ETWSlot::HipRight, ETWSlot::HipLeft) || IsPair(ETWSlot::BackRight, ETWSlot::BackLeft) || IsPair(ETWSlot::Chest, ETWSlot::Belt));
}

ATWItem* UTWRig::ItemIn(ETWSlot Slot) const
{
	const int32 I = static_cast<int32>(Slot);
	ATWItem* Item = Slots.IsValidIndex(I) ? Slots[I].Get() : nullptr;
	return IsValid(Item) && Item->ItemState() == ETWItemState::Holstered ? Item : nullptr;
}

bool UTWRig::Holster(ATWItem* Item, ETWSlot Slot)
{
	if (!IsValid(Item) || !Fits(Item, Slot))
	{
		return false;
	}
	const ATWItem* There = ItemIn(Slot);
	if (There == Item)
	{
		return true;
	}
	if (There != nullptr)
	{
		if (Slot != ETWSlot::Grenade)
		{
			return false;
		}
		// 手榴弾の袋には何個でも戻せる
		AddReserve(TWRig_GrenadeId, 1);
		Item->Vanish();
		return true;
	}
	Slots[static_cast<int32>(Slot)] = Item;
	Item->SetHolstered(this);
	return true;
}

ATWItem* UTWRig::TakeOut(ETWSlot Slot)
{
	ATWItem* Item = ItemIn(Slot);
	if (Slots.IsValidIndex(static_cast<int32>(Slot)))
	{
		Slots[static_cast<int32>(Slot)] = nullptr;
	}
	return Item;
}

int32 UTWRig::Reserve(FName WeaponId) const
{
	const int32* Found = Reserves.Find(WeaponId);
	return Found != nullptr ? *Found : 0;
}

void UTWRig::AddReserve(FName WeaponId, int32 Rounds)
{
	int32& Count = Reserves.FindOrAdd(WeaponId);
	Count = FMath::Max(0, Count + Rounds);
	if (WeaponId == TWRig_GrenadeId)
	{
		RefillGrenade();
	}
}

void UTWRig::ResetReserves()
{
	for (const FTWRigIssue& Issue : TWRig_Loadout)
	{
		const FName Id(Issue.Id);
		const FTWWeaponDef* Def = TWFindWeapon(Id);
		if (Def != nullptr && Def->Kind == ETWItemKind::Gun)
		{
			Reserves.Add(Id, Def->SpareRounds);
		}
	}
	// 袋に入っている 1 個も数に含める
	Reserves.Add(TWRig_GrenadeId, TWRig_Grenades - (ItemIn(ETWSlot::Grenade) != nullptr ? 1 : 0));
	RefillGrenade();
}

ATWItem* UTWRig::SpawnItem(FName Id)
{
	UWorld* World = GetWorld();
	const FTWWeaponDef* Def = TWFindWeapon(Id);
	if (World == nullptr || Def == nullptr)
	{
		return nullptr;
	}
	FActorSpawnParameters Params;
	Params.Owner = GetOwner();
	Params.SpawnCollisionHandlingOverride = ESpawnActorCollisionHandlingMethod::AlwaysSpawn;
	const FTransform At(GetComponentQuat(), GetComponentLocation());
	if (Def->Kind == ETWItemKind::Gun)
	{
		ATWWeapon* Gun = World->SpawnActor<ATWWeapon>(ATWWeapon::StaticClass(), At, Params);
		if (Gun != nullptr)
		{
			Gun->Setup(Id, true);
		}
		return Gun;
	}
	if (Def->Kind == ETWItemKind::Knife)
	{
		ATWBlade* Blade = World->SpawnActor<ATWBlade>(ATWBlade::StaticClass(), At, Params);
		if (Blade != nullptr)
		{
			Blade->Setup(Id);
		}
		return Blade;
	}
	ATWGrenade* Grenade = World->SpawnActor<ATWGrenade>(ATWGrenade::StaticClass(), At, Params);
	if (Grenade != nullptr)
	{
		Grenade->Setup();
	}
	return Grenade;
}

void UTWRig::RefillGrenade()
{
	if (ItemIn(ETWSlot::Grenade) != nullptr || Reserve(TWRig_GrenadeId) <= 0)
	{
		return;
	}
	if (ATWItem* Next = SpawnItem(TWRig_GrenadeId))
	{
		--Reserves.FindOrAdd(TWRig_GrenadeId);
		Next->ItemId = TWRig_GrenadeId;
		Holster(Next, ETWSlot::Grenade);
	}
}

void UTWRig::GiveLoadout()
{
	for (const FTWRigIssue& Issue : TWRig_Loadout)
	{
		const FName Id(Issue.Id);
		ATWItem* Item = nullptr;
		for (const TObjectPtr<ATWItem>& Old : Issued)
		{
			if (IsValid(Old) && Old->ItemState() != ETWItemState::Gone && Old->ItemId == Id)
			{
				Item = Old;
			}
		}
		if (Item == nullptr)
		{
			Item = SpawnItem(Id);
			if (Item != nullptr)
			{
				Item->ItemId = Id;
				Issued.Add(Item);
			}
		}
		if (Item == nullptr || Item->ItemState() == ETWItemState::Held || Item->ItemState() == ETWItemState::Holstered)
		{
			continue;
		}
		if (!Holster(Item, Issue.Slot))
		{
			// 自分の場所が予備の武器で埋まっているなら、対になる場所へ
			for (int32 I = 0; I < TWRig_SlotCount; ++I)
			{
				if (Holster(Item, static_cast<ETWSlot>(I)))
				{
					break;
				}
			}
		}
	}
	Issued.RemoveAll([](const TObjectPtr<ATWItem>& Old) { return !IsValid(Old); });
	ResetReserves();
}

// ---------------------------------------------------------------------------------------------------------------------
// 弾

FName UTWRig::AmmoFor(const UTWHand& Hand) const
{
	const UTWHand* Other = Hand.Other();
	const ATWWeapon* Gun = Other != nullptr ? Cast<ATWWeapon>(Other->HeldItem()) : nullptr;
	return Gun != nullptr ? Gun->ItemId : LastGun;
}

bool UTWRig::GiveAmmo(UTWHand& Hand)
{
	const FName Id = AmmoFor(Hand);
	const FTWWeaponDef* Def = Id.IsNone() ? nullptr : TWFindWeapon(Id);
	UWorld* World = GetWorld();
	const int32 Left = Reserve(Id);
	if (Def == nullptr || World == nullptr || Left <= 0)
	{
		const UTWRegistry* Registry = UTWRegistry::Get(this);
		if (UTWSfx* Sfx = Registry != nullptr ? Registry->Sfx() : nullptr)
		{
			Sfx->Play2D(TEXT("S_UI_Fail"), 0.6f);
		}
		return false;
	}

	ETWAmmoKind Kind = ETWAmmoKind::Magazine;
	int32 Rounds = FMath::Min(Left, Def->Gun.Capacity);
	if (Def->Gun.Action == ETWAction::Pump)
	{
		Kind = ETWAmmoKind::Round;
		Rounds = FMath::Min(Left, 2);
	}
	else if (Def->Gun.Action == ETWAction::Revolver)
	{
		Kind = ETWAmmoKind::Loader;
	}
	FActorSpawnParameters Params;
	Params.Owner = GetOwner();
	Params.SpawnCollisionHandlingOverride = ESpawnActorCollisionHandlingMethod::AlwaysSpawn;
	ATWAmmo* Ammo = World->SpawnActor<ATWAmmo>(ATWAmmo::StaticClass(), Hand.GetComponentTransform(), Params);
	if (Ammo == nullptr)
	{
		return false;
	}
	AddReserve(Id, -Rounds);
	Ammo->Setup(Id, Kind, Rounds);
	if (!Hand.Grab(Ammo, 0))
	{
		AddReserve(Id, Rounds);
		Ammo->Vanish();
		return false;
	}
	return true;
}

// ---------------------------------------------------------------------------------------------------------------------
// ITWGrabbable

bool UTWRig::QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const
{
	bool bFound = false;
	const FVector Palm = Hand.Palm();
	for (int32 I = 0; I < TWRig_SlotCount; ++I)
	{
		const ETWSlot Slot = static_cast<ETWSlot>(I);
		const bool bOffer = Slot == ETWSlot::Ammo ? !AmmoFor(Hand).IsNone() : ItemIn(Slot) != nullptr;
		if (!bOffer)
		{
			continue;
		}
		const FVector At = SlotWorld(Slot).GetLocation();
		const double Distance = FVector::Dist(Palm, At);
		if (Distance < TWRig_Slot(Slot).Reach && Distance < Out.Score)
		{
			Out.Point = I;
			Out.Score = Distance;
			Out.At = At;
			bFound = true;
		}
	}
	return bFound;
}

bool UTWRig::BeginGrab(UTWHand& Hand, int32 Point)
{
	const ETWSlot Slot = static_cast<ETWSlot>(FMath::Clamp(Point, 0, TWRig_SlotCount - 1));
	if (Slot == ETWSlot::Ammo)
	{
		return GiveAmmo(Hand);
	}
	ATWItem* Item = TakeOut(Slot);
	if (Item == nullptr)
	{
		return false;
	}
	if (!Hand.Grab(Item, 0))
	{
		Holster(Item, Slot);
		return false;
	}
	if (Slot == ETWSlot::Grenade)
	{
		RefillGrenade();
	}
	return true;
}

void UTWRig::TickGrab(UTWHand& /*Hand*/, int32 /*Point*/, float /*Dt*/)
{
}

void UTWRig::EndGrab(UTWHand& /*Hand*/, int32 /*Point*/)
{
}
