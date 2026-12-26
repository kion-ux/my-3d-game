// 銃 1 丁。FTWGun の状態を部品の動きに映し、両手操作・手動リロード・発射を受け持つ
#pragma once

#include "Core/TWGun.h"
#include "Core/TWHandMath.h"
#include "Systems/TWModelDef.h"
#include "Weapons/TWItem.h"
#include "TWWeapon.generated.h"

class ATWAmmo;
class UAudioComponent;
class UMaterialInstanceDynamic;
class UPointLightComponent;
class USceneComponent;
class UTWModel;

/** 銃の握り点 */
namespace ETWGunPoint
{
	enum Type : int32
	{
		Grip = 0,
		Support = 1,      // 先台・ハンドガード
		Action = 2,       // スライド / チャージングハンドル。ポンプは Support と同じ手で動かす
		Mag = 3,          // 入っている弾倉をつかんで抜く
		Cylinder = 4,     // 開いた回転弾倉(押し出し棒・押し戻し)
		Hammer = 5
	};
}

UCLASS()
class TIDEWALL_API ATWWeapon : public ATWItem
{
	GENERATED_BODY()

public:
	ATWWeapon();
	virtual void Tick(float DeltaSeconds) override;
	virtual void FollowHand() override;

	virtual void EndPlay(const EEndPlayReason::Type EndPlayReason) override;

	/** 生成直後に 1 度だけ呼ぶ。Id は "H5" "P9" "R44" "L8" "C57" "S12" */
	void Setup(FName InId, bool bLoaded);
	const FTWWeaponDef* Definition() const { return Def; }
	FTWGun& Gun() { return Mech; }
	const FTWGun& Gun() const { return Mech; }

	/** 手元の操作: 下ボタン。短押し=弾倉を落とす/遊底を閉じる、長押し=切り替え */
	void PressLower(bool bLong);

	// --- 装填(手に持った弾倉・弾から呼ばれる)
	/** 挿入口。弾倉と弾の両方で使う */
	bool Mouth(FVector& OutAt, FVector& OutDir) const;
	bool SeatMagazine(ATWAmmo* Mag);
	bool SeatRound(ATWAmmo* Round);
	/** この弾種を今受け入れられるか */
	bool Accepts(const ATWAmmo& Ammo) const;

	/** 確認用モードの自動リロード */
	void AutoReload();
	void AddReserveToRig(int32 Rounds);

	FTransform MuzzleWorld() const;
	bool IsTwoHanded() const { return Off.IsValid(); }

	virtual bool QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const override;
	virtual bool BeginGrab(UTWHand& Hand, int32 Point) override;
	virtual void TickGrab(UTWHand& Hand, int32 Point, float Dt) override;
	virtual void EndGrab(UTWHand& Hand, int32 Point) override;

protected:
	virtual FTransform HeldTransform(const UTWHand& Hand) const override;

private:
	UPROPERTY() TObjectPtr<UTWModel> Model;
	UPROPERTY() TObjectPtr<UPointLightComponent> Flash;
	/** 装着中の弾倉の見た目 */
	UPROPERTY(Transient) TObjectPtr<UStaticMeshComponent> SeatedMag;
	UPROPERTY(Transient) TArray<TObjectPtr<UStaticMeshComponent>> SeatedRounds;
	UPROPERTY(Transient) TArray<TObjectPtr<UStaticMeshComponent>> CylinderRounds;
	UPROPERTY(Transient) TObjectPtr<UStaticMeshComponent> ChamberRound;

	const FTWWeaponDef* Def = nullptr;
	FTWGun Mech;
	FTWRecoil Recoil;
	FTWRandom Rng;
	TWeakObjectPtr<UTWHand> Off;                // 支え・操作している手
	int32 OffPoint = 0;
	FVector OffStart = FVector::ZeroVector;     // 掴んだ瞬間の手の位置(銃空間)
	double OffStartPos = 0.0;
	double FlashLeft = 0.0;
	double FlickClock = 0.0;
	double LowerHeld = 0.0;

	friend class ATWAmmo;                       // 装填の細かなやり取り

	/** 部品番号の控え。毎フレーム名前で探さない */
	struct FPartIds
	{
		int32 Slide = INDEX_NONE, Carrier = INDEX_NONE, Bolt = INDEX_NONE, Handle = INDEX_NONE, Pump = INDEX_NONE;
		int32 Barrel = INDEX_NONE, Trigger = INDEX_NONE, TriggerBlade = INDEX_NONE, Stop = INDEX_NONE, Release = INDEX_NONE;
		int32 Dust = INDEX_NONE, Selector = INDEX_NONE, Hammer = INDEX_NONE, Crane = INDEX_NONE, Cylinder = INDEX_NONE;
		int32 Ejector = INDEX_NONE, Latch = INDEX_NONE, Lifter = INDEX_NONE;
	};
	FPartIds Id;
	UPROPERTY(Transient) TObjectPtr<UStaticMeshComponent> Follower;

	bool bLong = false;                         // 両手で狙う長物
	bool bNeedRelease = false;                  // 抜いた瞬間に引き金が引かれていたら、一度戻すまで撃たない
	bool bLowerDone = false;                    // この押下の長押しは済んだ
	double TriggerNow = 0.0;
	double AimAlpha = 0.0;                      // 両手構えへの移り具合
	FQuat AimOffset = FQuat::Identity;
	double SeatDepth = 10.0;                    // 挿入口から奥まで
	double MagPull = 0.0;                       // 掴んだ弾倉を引き出した量
	double OffRawX = 0.0;                       // 掴んだ瞬間の手の前後位置(補正しない)
	double OffHoldX = 0.0;                      // 先台・ハンドガードのどこを持ったか
	double HandlePull = 0.0;                    // チャージングハンドルの引き量
	double CraneOpen = 0.0;                     // 0..1
	double EjectPush = 0.0;                     // 押し出し棒 0..1
	bool bEjectDone = false;
	double TipClock = 0.0;                      // 銃口を上げている時間
	double ReleaseClock = 0.0;                  // 弾倉止めを押した見た目の残り
	double RackT = -1.0;                        // 自動の一往復。負なら停止
	double AutoT = -1.0;                        // 自動リロードの進み
	int32 AutoStep = 0;
	double IdleT = 0.0;
	uint32 RoundKey = MAX_uint32;               // 弾の見た目が変わったときだけ部品を触る
	double ShownPull = 0.0;
	bool bCycled = false;                       // 一度でも遊底が動いた(防塵蓋)

	// --- 近未来の銃 (H5 / L8)
	UPROPERTY(Transient) TObjectPtr<UMaterialInstanceDynamic> Glow;      // 本体の光る線
	UPROPERTY(Transient) TObjectPtr<UMaterialInstanceDynamic> Gauge;     // 装着中の弾倉の残量
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> Whine;              // 溜めの唸り
	bool bArc = false;                          // 光る線と青緑の弾道を持つ
	bool bRackOver = false;                     // ハンドルが銃の上面にある。上からかぶせて掴む
	double GlowKick = 0.0;                      // 撃った直後の明るさの残り
	float GlowFill = -1.0f;                     // 今の材質の値。変わったときだけ送る
	float GlowPower = -1.0f;
	float GaugeFill = -1.0f;
	UPROPERTY(Transient) TObjectPtr<UStaticMesh> EmptyMag;                // 目盛りの消えた弾倉 (SM_<ID>_MagEmpty)。無い銃もある
	TArray<FTWSmartTarget> Marks;               // 使い回して毎回の確保を避ける
	int32 LockId = 0;
	double LockClock = 0.0;
	double LockQuiet = 0.0;                     // 捕捉音の間隔

	/** 曲がる弾の的を探す。OutDir は撃つ向き。戻り値は的の印、無ければ 0 */
	int32 PickSmart(const FVector& From, const FVector& Bore, FVector& OutDir);
	/** 撃てる状態。連射で遊底が往復している間も含む */
	bool IsHot() const;
	void TickLock(double Dt);
	void TickCharge(double Dt);
	void TickGlow(double Dt);
	/** 弾を 1 本通す。抜けた相手すべてに当てる */
	void Trace(const FVector& From, const FVector& Bore, const FVector& Dir, uint32 Style, bool bShow, bool bBent);

	/** 反動を含まない銃の姿勢 */
	FTransform AimFrame() const;
	FVector InGun(const FVector& World) const;
	FVector PartPoint(const TCHAR* Name, const FVector& Fallback) const;
	void UpdateAim(double Dt);
	void HandleLower(double Dt);
	/** bPocket: 残弾は床へ落とさず弾帯へ戻す(自動リロード) */
	void DropMagazine(bool bPocket);
	/** 弾倉が抜けた。蓄電器を抜いた銃は、溜めも一緒に失う */
	void MagLeft();
	ATWAmmo* SpawnMagazine(int32 InRounds, const FTransform& At);
	bool AssistOn() const;
	void StartRack();
	void TickRack(double Dt);
	void TickAuto(double Dt);
	void TickRevolver(double Dt);
	bool PullEjector();
	/** 開いた排莢口へ直接 1 発 */
	bool PortOpen() const;
	bool PortMouth(FVector& OutAt, FVector& OutDir) const;
	bool ChamberMouth(int32 Slot, FVector& OutAt, FVector& OutDir) const;
	/** 装着中の弾倉の姿勢。Out は引き出し量 (cm) */
	FTransform MagWorld(double Out) const;
	/** 弾倉を手に持ったときの、掌から見た弾倉の姿勢 */
	static FTransform MagInPalm(const FTWWeaponDef& InDef, bool bRight);
	FVector Magnetise(const FVector& From, const FVector& Dir) const;
	void EjectCase(bool bLive, int32 Index);
	void PinOff();
	void SetPart(int32 Part, double Value);
	double PartMax(int32 Part) const;
	UStaticMeshComponent* MakeShown(USceneComponent* Parent, const TCHAR* MeshName);
	void Buzz(float Amplitude, float Seconds, bool bBoth);

	void Fire(int32 Count);
	void PushEvents();
	void Animate(double Dt);
	void ShowRounds();
	int32 PartIndex(const TCHAR* Name) const;
};
