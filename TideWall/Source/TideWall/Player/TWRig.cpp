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
#include "Systems/TWSave.h"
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
	constexpr double TWRig_SwordHeight = 0.93;  // 柄を握る点。目の高さに対する割合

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

	/** 保存の並び (TWLoadout) と差し込み口の対応 */
	constexpr ETWSlot TWRig_Places[TWLoadout::Num] = { ETWSlot::HipRight, ETWSlot::HipLeft, ETWSlot::BackRight, ETWSlot::BackLeft, ETWSlot::Grenade };

	const FName TWRig_Sword(TEXT("T1"));

	/** 刀は柄が長い。掌の基準点から柄頭の方へこれだけの範囲ならどこでも握れる (cm) */
	constexpr double TWRig_SwordGrip = 9.0;

	/**
	 * 背に負った刀。柄は肩の少し上、耳の横に立つ。刃は背中を斜めに横切り、反対側の腰へ流れる。
	 * Side は 1=右肩 -1=左肩。鞘の金具 (belt_dir) が背中に当たる向きになる
	 */
	FTransform TWRig_SwordPose(double Side)
	{
		const auto Make = [](double S)
		{
			FVector Blade(0.309, 0.0, 0.951);
			FVector Belt = FVector::RightVector;
			if (const FTWWeaponDef* Def = TWFindWeapon(TWRig_Sword))
			{
				Def->Model.FindPoint(TEXT("blade_dir"), Blade);
				Def->Model.FindPoint(TEXT("belt_dir"), Belt);
			}
			Blade = Blade.GetSafeNormal(1.0e-8, FVector::UpVector);
			const FVector Down = FVector(-0.17, -0.40 * S, -0.90).GetSafeNormal(1.0e-8, -FVector::UpVector);
			return ATWItem::AlignAxes(Blade, TWPlanar(Belt, Blade, FVector::RightVector), Down, TWPlanar(FVector::ForwardVector, Down, FVector::RightVector));
		};
		static const FQuat Turn[2] = { Make(-1.0), Make(1.0) };
		return FTransform(Turn[Side > 0.0 ? 1 : 0], FVector(-8.0, 16.5 * Side, 0.0));
	}
}

UTWRig::UTWRig()
{
	PrimaryComponentTick.bCanEverTick = false;
	Slots.SetNum(TWRig_SlotCount);
	Kit.SetNum(TWRig_SlotCount);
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
		ScabbardMesh = TWAddPart(this, TWAssets::MeshOrNull(TEXT("SM_T1_Sheath")), false);
	}
	if (SheathMesh != nullptr)
	{
		const FTransform At = SlotWorld(ETWSlot::Chest);
		SheathMesh->SetWorldLocationAndRotation(At.GetLocation(), At.GetRotation(), false, nullptr, ETeleportType::None);
	}
	if (ScabbardMesh != nullptr)
	{
		const bool bWorn = IssuedIn(ETWSlot::BackLeft) == TWRig_Sword;
		if (ScabbardMesh->IsVisible() != bWorn)
		{
			ScabbardMesh->SetVisibility(bWorn, false);
		}
		if (bWorn)
		{
			// 小銃と入れ替えに右肩へ差したときは、鞘も右肩へ
			const ATWItem* const Right = ItemIn(ETWSlot::BackRight);
			const FTransform At = SlotWorld(Right != nullptr && Right->ItemId == TWRig_Sword ? ETWSlot::BackRight : ETWSlot::BackLeft);
			ScabbardMesh->SetWorldLocationAndRotation(At.GetLocation(), At.GetRotation(), false, nullptr, ETeleportType::None);
		}
	}
}

FTransform UTWRig::SlotWorld(ETWSlot Slot) const
{
	if (static_cast<int32>(Slot) >= TWRig_SlotCount)
	{
		return GetComponentTransform();
	}
	const FTransform Base(GetComponentQuat(), GetComponentLocation());
	if (Slot == ETWSlot::BackLeft || Slot == ETWSlot::BackRight)
	{
		const ATWItem* const There = ItemIn(Slot);
		if ((There != nullptr ? There->ItemId : IssuedIn(Slot)) == TWRig_Sword)
		{
			FTransform Pose = TWRig_SwordPose(Slot == ETWSlot::BackRight ? 1.0 : -1.0);
			Pose.AddToTranslation(FVector(0.0, 0.0, Eye * (TWRig_SwordHeight - TWRig_BeltHeight)));
			return Pose * Base;
		}
	}
	const FTWRigSlot& Def = TWRig_Slot(Slot);
	const FVector Local(Def.At.X, Def.At.Y, Eye * (Def.Height - TWRig_BeltHeight) + Def.Up);
	return FTransform(Def.Rot.GetNormalized(), Local) * Base;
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
	for (int32 I = 0; I < TWRig_SlotCount; ++I)
	{
		if (!Item->ItemId.IsNone() && Kit[I] == Item->ItemId)
		{
			return static_cast<ETWSlot>(I);
		}
	}
	return Allows(Item->ItemId, ETWSlot::Grenade) ? ETWSlot::Grenade : ETWSlot::Count;
}

bool UTWRig::Allows(FName Id, ETWSlot Slot)
{
	static const FName Hips[] = { FName(TEXT("H5")), FName(TEXT("P9")), FName(TEXT("R44")) };
	static const FName Back[] = { FName(TEXT("L8")), FName(TEXT("C57")), FName(TEXT("S12")), FName(TEXT("T1")) };
	static const FName Small[] = { FName(TEXT("K1")), FName(TEXT("K2")) };
	static const FName Pouch[] = { FName(TEXT("V4")), FName(TEXT("G3")) };
	const auto Has = [Id](const FName* List, int32 Num)
	{
		for (int32 I = 0; I < Num; ++I)
		{
			if (List[I] == Id)
			{
				return true;
			}
		}
		return false;
	};
	switch (Slot)
	{
	case ETWSlot::HipRight:
	case ETWSlot::HipLeft:
		return Has(Hips, UE_ARRAY_COUNT(Hips));
	case ETWSlot::BackRight:
	case ETWSlot::BackLeft:
		return Has(Back, UE_ARRAY_COUNT(Back));
	case ETWSlot::Chest:
	case ETWSlot::Belt:
		return Has(Small, UE_ARRAY_COUNT(Small));
	case ETWSlot::Grenade:
		return Has(Pouch, UE_ARRAY_COUNT(Pouch));
	default:
		return false;
	}
}

bool UTWRig::Fits(const ATWItem* Item, ETWSlot Slot) const
{
	return Item != nullptr && Cast<ATWAmmo>(Item) == nullptr && Allows(Item->ItemId, Slot);
}

FName UTWRig::IssuedIn(ETWSlot Slot) const
{
	return Kit.IsValidIndex(static_cast<int32>(Slot)) ? Kit[static_cast<int32>(Slot)] : FName();
}

FText UTWRig::IssuedName(ETWSlot Slot) const
{
	const FTWWeaponDef* const Def = TWFindWeapon(IssuedIn(Slot));
	if (Def == nullptr)
	{
		return INVTEXT("武器");
	}
	// 表示名は「H5 ハミングバード」の形。声に出す文では後ろの呼び名だけにする
	const FString Full(Def->Model.DisplayJa);
	int32 Space = INDEX_NONE;
	return FText::FromString(Full.FindChar(TEXT(' '), Space) ? Full.RightChop(Space + 1) : Full);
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
	if (const ATWGrenade* const Bomb = Cast<ATWGrenade>(Item); Bomb != nullptr && !Bomb->HasPin())
	{
		return false;                           // ピンを抜いた物は袋へ戻せない。飛んでいく
	}
	if (Slot == ETWSlot::Grenade && Item->ItemId != IssuedIn(Slot))
	{
		const FName Kind = Item->ItemId;         // 組み替えの前に取り出してあった方。数だけ覚えておく
		Item->Vanish();
		AddReserve(Kind, 1);
		return true;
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
		const FName Kind = Item->ItemId;
		Item->Vanish();
		AddReserve(Kind, 1);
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
	if (WeaponId == IssuedIn(ETWSlot::Grenade))
	{
		RefillGrenade();
	}
}

void UTWRig::ResetReserves()
{
	Reserves.Reset();                           // 今は外してある銃も、次に着けたときに満タンから始まる
	for (const FName& Id : Kit)
	{
		const FTWWeaponDef* Def = Id.IsNone() ? nullptr : TWFindWeapon(Id);
		if (Def != nullptr && Def->Kind == ETWItemKind::Gun)
		{
			Reserves.Add(Id, Def->SpareRounds);
		}
	}
	// 袋に入っている 1 個も数に含める
	Reserves.Add(IssuedIn(ETWSlot::Grenade), TWRig_Grenades - (ItemIn(ETWSlot::Grenade) != nullptr ? 1 : 0));
	RefillGrenade();
}

bool UTWRig::NeedsSupply() const
{
	for (const FName& Id : Kit)
	{
		const FTWWeaponDef* Def = Id.IsNone() ? nullptr : TWFindWeapon(Id);
		if (Def != nullptr && Def->Kind == ETWItemKind::Gun && Reserve(Id) < Def->SpareRounds)
		{
			return true;
		}
	}
	return ItemIn(ETWSlot::Grenade) == nullptr;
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
		Grenade->Setup(Id);
	}
	return Grenade;
}

void UTWRig::RefillGrenade()
{
	const FName Id = IssuedIn(ETWSlot::Grenade);
	if (Id.IsNone() || ItemIn(ETWSlot::Grenade) != nullptr || Reserve(Id) <= 0)
	{
		return;
	}
	if (ATWItem* Next = SpawnItem(Id))
	{
		--Reserves.FindOrAdd(Id);
		Next->ItemId = Id;
		Holster(Next, ETWSlot::Grenade);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 支給

void UTWRig::ReadKit(const UTWSave* Save)
{
	TArray<FName> List;
	if (Save != nullptr)
	{
		List = Save->Loadout;
	}
	TWLoadout::Fix(List);
	for (int32 Place = 0; Place < TWLoadout::Num; ++Place)
	{
		if (TWFindWeapon(List[Place]) == nullptr)
		{
			TWLoadout::Put(List, Place, TWLoadout::Choice(Place, List[Place] == TWLoadout::Choice(Place, 0) ? 1 : 0));
		}
	}
	for (int32 Place = 0; Place < TWLoadout::Num; ++Place)
	{
		Kit[static_cast<int32>(TWRig_Places[Place])] = List[Place];
	}
	Kit[static_cast<int32>(ETWSlot::Chest)] = FName(TEXT("K1"));
	Kit[static_cast<int32>(ETWSlot::Belt)] = FName(TEXT("K2"));
	if (!LastGun.IsNone() && !Kit.Contains(LastGun))
	{
		LastGun = FName();
	}
}

void UTWRig::Retire()
{
	const auto Clear = [this](ATWItem* Item)
	{
		// 両手で持っていれば 2 度離す。離した弾みで腰へ入ることもあるので、差し込み口は最後に空ける
		for (int32 N = 0; N < 2 && Item->MainHand() != nullptr; ++N)
		{
			Item->MainHand()->Release();
		}
		for (TObjectPtr<ATWItem>& One : Slots)
		{
			if (One == Item)
			{
				One = nullptr;
			}
		}
		Item->Vanish();
	};
	for (const TObjectPtr<ATWItem>& Entry : Issued)
	{
		ATWItem* const Old = Entry.Get();
		if (!IsValid(Old) || Old->ItemState() == ETWItemState::Gone || Kit.Contains(Old->ItemId))
		{
			continue;
		}
		if (const ATWWeapon* const Gun = Cast<ATWWeapon>(Old))
		{
			AddReserve(Gun->ItemId, Gun->Gun().TotalRounds());      // 込めてあった弾は弾帯へ
		}
		Clear(Old);
	}
	Issued.RemoveAll([](const TObjectPtr<ATWItem>& Old) { return !IsValid(Old) || Old->ItemState() == ETWItemState::Gone; });

	// 手に残った、外した銃の弾倉と、替える前の手榴弾。中身は数に戻す。ピンを抜いた物はもう戻せない
	const ATWPawn* const Body = Pawn();
	for (int32 Side = 0; Body != nullptr && Side < 2; ++Side)
	{
		ATWItem* const Item = Body->Hand(Side) != nullptr ? Body->Hand(Side)->HeldItem() : nullptr;
		if (Item == nullptr || Kit.Contains(Item->ItemId))
		{
			continue;
		}
		const FName Kind = Item->ItemId;
		const ATWAmmo* const Ammo = Cast<ATWAmmo>(Item);
		const ATWGrenade* const Bomb = Cast<ATWGrenade>(Item);
		if (Ammo != nullptr || (Bomb != nullptr && Bomb->HasPin()))
		{
			const int32 Back = Ammo != nullptr ? Ammo->Rounds() : 1;
			Item->Vanish();
			AddReserve(Kind, Back);
		}
	}

	ATWItem* const Pouch = ItemIn(ETWSlot::Grenade);
	if (Pouch != nullptr && Pouch->ItemId != IssuedIn(ETWSlot::Grenade))
	{
		const FName Kind = Pouch->ItemId;
		Clear(Pouch);
		AddReserve(Kind, 1);
	}
}

void UTWRig::Issue()
{
	// 組み替えで場所の変わった物(P9 の右腰と左腰)や、対の場所へ差してある物は、一度抜いて自分の場所へ
	for (int32 I = 0; I < TWRig_SlotCount; ++I)
	{
		const ATWItem* const There = ItemIn(static_cast<ETWSlot>(I));
		if (There != nullptr && There->ItemId != Kit[I])
		{
			Slots[I] = nullptr;
		}
	}
	for (int32 Place = 0; Place < TWRig_SlotCount; ++Place)
	{
		const ETWSlot Slot = static_cast<ETWSlot>(Place);
		const FName Id = Kit[Place];
		if (Id.IsNone() || Slot == ETWSlot::Grenade)
		{
			continue;
		}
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
				const ATWWeapon* const Gun = Cast<ATWWeapon>(Item);
				if (Gun != nullptr && Reserves.Contains(Id))
				{
					AddReserve(Id, -Gun->Gun().TotalRounds());      // 替え直しで弾を増やさない
				}
			}
		}
		if (Item == nullptr || Item->ItemState() == ETWItemState::Held || ItemIn(Slot) == Item)
		{
			continue;
		}
		if (!Holster(Item, Slot))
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
}

void UTWRig::GiveLoadout()
{
	const ATWPawn* const Body = Pawn();
	ReadKit(Body != nullptr ? Body->Settings() : nullptr);
	Retire();
	Issue();
	ResetReserves();
}

void UTWRig::ApplyLoadout(const UTWSave& Save)
{
	ReadKit(&Save);
	Retire();
	Issue();
	for (const FName& Id : Kit)
	{
		const FTWWeaponDef* Def = Id.IsNone() ? nullptr : TWFindWeapon(Id);
		if (Def != nullptr && Def->Kind != ETWItemKind::Knife && !Reserves.Contains(Id))
		{
			Reserves.Add(Id, Def->Kind == ETWItemKind::Gun ? Def->SpareRounds : TWRig_Grenades);
		}
	}
	RefillGrenade();
	for (int32 I = 0; I < TWRig_SlotCount; ++I)
	{
		// 停止中は武器の Tick が来ない。ここで差し込み口へ合わせる
		if (ATWItem* const Item = ItemIn(static_cast<ETWSlot>(I)))
		{
			Item->SetActorTransform(SlotWorld(static_cast<ETWSlot>(I)), false, nullptr, ETeleportType::None);
		}
	}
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
		const FTransform Seat = SlotWorld(Slot);
		FVector At = Seat.GetLocation();
		const ATWItem* const There = Slot == ETWSlot::Ammo ? nullptr : ItemIn(Slot);
		if (There != nullptr && There->ItemId == TWRig_Sword)
		{
			// 柄に沿った線分で測る。鞘から遠い方、つまり柄頭の側へ伸ばす
			FVector Blade = FVector::UpVector;
			TWFindWeapon(TWRig_Sword)->Model.FindPoint(TEXT("blade_dir"), Blade);
			const FVector Up = -Seat.TransformVectorNoScale(Blade.GetSafeNormal(1.0e-8, FVector::UpVector));
			At += Up * FMath::Clamp(FVector::DotProduct(Palm - At, Up), 0.0, TWRig_SwordGrip);
		}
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
