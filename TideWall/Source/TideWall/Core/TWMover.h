// パルクール移動の本体: 走る / 跳ぶ / 滑る / 壁走り / 登る / 乗り越える / フックショット / ジップライン
#pragma once

#include "Core/TWCoreTypes.h"
#include "TWMover.generated.h"

UENUM(BlueprintType)
enum class ETWMove : uint8
{
	Ground,
	Air,
	Slide,
	WallRun,
	WallClimb,
	Climb,
	Mantle,
	Zip
};

/** 手触りの調整値。すべて cm / 秒 / 度 */
USTRUCT(BlueprintType)
struct FTWMoveConfig
{
	GENERATED_BODY()

	// --- 走る
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Ground") double JogSpeed = 480.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Ground") double SprintSpeed = 760.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Ground") double GroundAccel = 5200.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Ground") double GroundBrake = 3600.0;
	/** 最高速を超えて着地したときに失う勢い。小さいほど流れが続く */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Ground") double OverspeedBrake = 520.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Ground") double MaxWalkAngle = 46.0;
	/** 屋根材だけに許す急勾配 */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Ground") double MaxRoofAngle = 62.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Ground") double StepHeight = 45.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Ground") double CapsuleRadius = 26.0;

	// --- 跳ぶ
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Air") double Gravity = 1080.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Air") double JumpSpeed = 560.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Air") double CoyoteTime = 0.14;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Air") double JumpBuffer = 0.14;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Air") double AirAccel = 1500.0;
	/** 空中のスティックだけで到達できる速さ。これを超える勢いは保たれる */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Air") double AirSteerSpeed = 620.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Air") double MaxFallSpeed = 2600.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Air") double MaxSpeed = 3200.0;

	// --- 空中の一跳び。棒を倒していればダッシュ、中立なら二段跳び。回数は共通
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Dash") int32 AirDashes = 2;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Dash") double DashSpeed = 1500.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Dash") double DashTime = 0.16;
	/** ダッシュで足した速さのうち、終わった後も残る割合 */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Dash") double DashKeep = 0.78;
	/** これより深く倒していればダッシュ */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Dash") double DashStick = 0.35;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Dash") double AirJumpSpeed = 600.0;

	// --- 滑る
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Slide") double SlideMinSpeed = 420.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Slide") double SlideBoost = 170.0;
	/** 滑り出しの加速で届く速さの上限。これより速ければ足さない */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Slide") double SlideBoostMax = 1700.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Slide") double SlideFriction = 260.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Slide") double SlideSteer = 900.0;
	/** 滑走跳び: 滑り出しからこの時間のうちに跳ぶと、横の速さがこの倍率になる (SlideJumpMax まで) */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Slide") double SlideJumpTime = 0.35;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Slide") double SlideJumpMul = 1.12;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Slide") double SlideJumpMax = 1500.0;

	// --- 壁走り
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "WallRun") double WallReach = 48.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "WallRun") double WallMinSpeed = 280.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "WallRun") double WallRunSpeed = 880.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "WallRun") double WallRunTime = 2.1;
	/** 壁走り開始時/終了時の重力倍率 */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "WallRun") double WallGravityStart = 0.06;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "WallRun") double WallGravityEnd = 0.75;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "WallRun") double WallJumpOut = 470.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "WallRun") double WallJumpUp = 560.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "WallRun") double WallMinHeight = 55.0;
	/** 正面の壁を駆け上がる初速と時間 */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "WallRun") double WallClimbSpeed = 610.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "WallRun") double WallClimbTime = 0.62;

	// --- 乗り越え
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Mantle") double MantleMaxHeight = 215.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Mantle") double MantleReach = 60.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Mantle") double MantleSpeed = 620.0;

	// --- 手で登る
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Climb") double GrabRadius = 13.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Climb") double MaxFling = 760.0;

	// --- フックショット
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Hook") double HookRange = 5200.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Hook") double HookSpeed = 11000.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Hook") double ReelAccel = 4300.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Hook") double ReelMaxSpeed = 2500.0;
	/** 巻き取り中の重力倍率。軌道を平らにして狙いやすくする */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Hook") double ReelGravity = 0.45;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Hook") double SwingAccel = 1250.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Hook") double HookMinLength = 150.0;
	/** 腕を引く動作で加わる瞬間加速 */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Hook") double YankBoost = 520.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Hook") double YankHandSpeed = 170.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Hook") double HookReleaseUp = 160.0;
	/** 狙いの補助。輪金具に吸い付く角度と、縁をかすめたときの太さ */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Hook") double AssistAngle = 6.5;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Hook") double AssistRadius = 70.0;

	// --- ジップライン
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Zip") double ZipAccel = 1100.0;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "Zip") double ZipMaxSpeed = 1900.0;
};

struct FTWHandInput
{
	bool bTracked = false;
	FVector Pos = FVector::ZeroVector;          // 掌の中心(ワールド)
	FVector AimOrigin = FVector::ZeroVector;    // 射出口(ワールド)
	FVector AimDir = FVector::ForwardVector;
	bool bGrip = false;                         // 握っている
	bool bCanClimb = true;                      // 何も持っておらず、縁を掴める
	bool bHookPressed = false;                  // このフレームで射出操作
	bool bHookHeld = false;                     // 離すと外れる
	double Reel = 1.0;                          // 0=長さを保って振り子 1=全力で巻き取り
};

struct FTWMoveInput
{
	FVector2D Stick = FVector2D::ZeroVector;    // X=右 Y=前
	double ViewYaw = 0.0;                       // スティックの「前」の向き(度)
	bool bJumpPressed = false;
	bool bJumpHeld = false;
	bool bCrouch = false;
	bool bSprint = false;
	double EyeHeight = 165.0;                   // 床から HMD まで。カプセルの高さになる
	FVector RoomDelta = FVector::ZeroVector;    // 現実の歩行ぶん(ワールド, 水平)
	FTWHandInput Hands[2];                      // 0=左 1=右
};

enum class ETWHookState : uint8 { Idle, Flying, Attached, Returning };

struct FTWHook
{
	ETWHookState State = ETWHookState::Idle;
	FVector Tip = FVector::ZeroVector;          // 爪の先(ワールド)
	FVector Dir = FVector::ForwardVector;
	FVector Local = FVector::ZeroVector;        // 刺さった点(Body 座標)
	FVector Normal = FVector::UpVector;
	int32 Body = INDEX_NONE;
	ETWSurface Surface = ETWSurface::Stone;
	double Length = 0.0;                        // 許される最大の長さ
	double Travel = 0.0;
	double Tension = 0.0;                       // 0..1 触覚と効果音用
	double YankCooldown = 0.0;
};

/** このフレームに起きたこと。音・触覚・エフェクト側が読む */
struct FTWMoveEvents
{
	bool bJumped = false;
	bool bLanded = false;
	double LandSpeed = 0.0;
	bool bAirDash = false;                      // 空中ダッシュ。向きは DashDir
	bool bAirJump = false;                      // 二段跳び
	FVector DashDir = FVector::ForwardVector;   // 水平の単位ベクトル
	bool bSlideJump = false;                    // 滑走跳び (bJumped も立つ)
	bool bDashRefill = false;                   // 使ったぶんが戻った
	bool bWallRunStart = false;
	bool bWallJump = false;
	bool bSlideStart = false;
	bool bMantle = false;
	bool bZipEnd = false;
	int32 Footsteps = 0;                        // 地面・壁の足音
	bool bHookFired[2] = { false, false };
	bool bHookAttached[2] = { false, false };
	bool bHookMissed[2] = { false, false };
	bool bHookReleased[2] = { false, false };
	bool bYank[2] = { false, false };
	bool bGrabbed[2] = { false, false };        // 縁を掴んだ
};

class FTWMover
{
public:
	FTWMoveConfig Cfg;

	// --- 状態(読み取り用)
	ETWMove Mode = ETWMove::Air;
	FVector Feet = FVector::ZeroVector;         // カプセルの底
	FVector Velocity = FVector::ZeroVector;
	FVector GroundNormal = FVector::UpVector;
	ETWSurface GroundSurface = ETWSurface::Stone;
	int32 GroundBody = INDEX_NONE;
	FVector WallNormal = FVector::ZeroVector;
	double WallTime = 0.0;
	double AirTime = 0.0;
	int32 DashLeft = 2;                         // 残りの空中ダッシュ・二段跳び。0..Cfg.AirDashes
	double DashAge = 1e9;                       // 最後の空中ダッシュを始めてからの秒。ETWStyle::Dash はこれが 0.6 以下の間
	/** 空中にいる間の重力倍率。集中 (FTWFocus) が外から入れる。Teleport では変わらない */
	double FocusGravity = 1.0;
	FTWHook Hooks[2];
	bool bHandHold[2] = { false, false };       // 縁を掴んでいる手
	FVector HoldPoint[2] = { FVector::ZeroVector, FVector::ZeroVector };
	FTWMoveEvents Events;
	/** フックが吸い付く候補(輪金具など)。呼び出し側が毎フレーム近くのものを入れる */
	TArray<FVector> HookPoints;

	void Teleport(const FVector& InFeet);
	/** 1 フレーム進める。内部で最大 1/120 秒に刻む。Dt は 0.1 秒で頭打ち */
	void Tick(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World);

	/** ジップラインに掴まる。Points は始点→終点の折れ線 */
	/** bPostAtEnd: 終点の真下に柱がある。手前で緩めて、当たる前に放す */
	void StartZip(const TArray<FVector>& Points, double StartDistance, int32 Hand, bool bPostAtEnd = false);
	void StopZip(bool bKeepVelocity);
	/** 蒸気口・爆風など。速度を足す。bReplaceZ なら上下速度は置き換える */
	void Launch(const FVector& V, bool bReplaceZ);
	void ReleaseHook(int32 Hand);
	/** 撃破・蹴り・弾きの褒美。空中の一跳びを 1 回ぶん返す */
	void RefundDash();
	/** 敵を蹴った反動。Vz を Up にし、横の速さを Keep 倍にして、空中へ戻す。フックは外れ、一跳びが 1 回戻る */
	void KickOff(double Up = 620.0, double Keep = 0.55);

	double HalfHeight() const { return CapHalf; }
	FVector Center() const { return Feet + FVector(0.0, 0.0, CapHalf); }
	bool IsGrounded() const { return Mode == ETWMove::Ground || Mode == ETWMove::Slide; }
	bool IsHooked() const { return Hooks[0].State == ETWHookState::Attached || Hooks[1].State == ETWHookState::Attached; }
	/** 空中ダッシュで飛んでいる最中 (Cfg.DashTime の間) */
	bool IsDashing() const { return DashTimeLeft > 0.0; }
	/** 空中とみなす(スタイル得点・敵の命中率に使う) */
	bool IsAirborne() const { return !IsGrounded() && Mode != ETWMove::Climb && Mode != ETWMove::Mantle; }

	/**
	 * 射出先の選択。輪金具 → 真っ直ぐ → 太い掃引の順に試し、見つかった点を返す。
	 * 照準マーカーの表示にも同じ関数を使う。
	 */
	bool FindHookTarget(const FVector& Origin, const FVector& Dir, const ITWWorldQuery& World, FVector& OutPoint, bool& bOutAssisted) const;

private:
	// --- 体
	double CapHalf = 85.0;
	double Eye = 165.0;
	double CoyoteLeft = 0.0;
	double JumpLeft = 0.0;
	double SlideCooldown = 0.0;
	double StepAccum = 0.0;
	double StallTime = 0.0;                     // 空中なのに、何かに支えられて動けていない時間
	FVector StallFeet = FVector::ZeroVector;
	double SteepLeft = 0.0;                     // 立てない急斜面に触れてからの残り時間
	FVector SteepNormal = FVector::ZeroVector;
	FVector GroundVel = FVector::ZeroVector;    // 足場の速度
	FVector SafeFeet = FVector::ZeroVector;     // 最後に数値が正常だった位置
	FVector PinPoint[2] = { FVector::ZeroVector, FVector::ZeroVector };     // 物体と挟まれた相手の面
	FVector PinNormal[2] = { FVector::ZeroVector, FVector::ZeroVector };
	double PinLeft[2] = { 0.0, 0.0 };
	bool bJumpRising = false;                   // 自力のジャンプで上昇中(早離しで低く跳ぶため)

	// --- 空中の一跳び
	double DashTimeLeft = 0.0;
	int32 DashSeen = 2;                         // 前の Tick の終わりの DashLeft
	FVector DashAxis = FVector::ForwardVector;
	double DashBase = 0.0;                      // ダッシュ前の、その向きの速さ
	double DashRise = 0.0;                      // ダッシュ中に保つ上下速度
	int32 AirJumpsFull = 2;                     // 全力で上がれる残り。壁走りでは戻らないので、壁づたいに二段跳びで登り続けられない
	double AirTopZ = -1e9;                      // 全力の二段跳びで届いた最も高い足の高さ
	double SlideAge = 1e9;                      // 勢いのついた滑り出しからの時間

	// --- 動く足場・壁に乗る。体の位置を物体の座標で覚え、次のフレームの頭で追従する
	int32 RideBody = INDEX_NONE;
	FVector RideLocal = FVector::ZeroVector;

	// --- 入力の基準。手の位置は「フレーム開始時の体」に対する値なので、体が動いたぶんを足して使う
	FVector TickFeet = FVector::ZeroVector;
	FVector RoomMoved = FVector::ZeroVector;
	bool bFirstStep = false;
	double TickDt = 0.0;

	// --- 壁
	double WallCooldown = 0.0;
	double WallCoyote = 0.0;
	double WallLostTime = 0.0;
	double WallTurnBudget = 0.0;                // 外角を曲がれる残り角度(度)
	double WallStuckTime = 0.0;
	int32 WallBody = INDEX_NONE;
	FVector LastWallNormal = FVector::ZeroVector;
	FVector WallTravel = FVector::ForwardVector;
	double WallSpeed = 0.0;
	bool bClimbUsed = false;
	// 同じ壁で走る・蹴る・ダッシュを繰り返しても登り続けられないよう、最初の走りと最初の蹴りで届いた高さを上限にする
	bool bWallTop = false;                      // 記録があるか。地面・手・フック・滑車・蹴りで消える
	bool bWallFirst = false;                    // その壁での最初の走りの最中
	bool bWallKicked = false;
	double WallTopZ = 0.0;
	double WallTopPlane = 0.0;
	FVector WallTopNormal = FVector::ZeroVector;
	bool bWallDone = false;                     // この刻みで壁を離れた。入隅で壁から壁へ無限に渡らないため

	// --- 手
	int32 HoldBody[2] = { INDEX_NONE, INDEX_NONE };
	FVector HoldLocal[2] = { FVector::ZeroVector, FVector::ZeroVector };
	double HoldLock[2] = { 0.0, 0.0 };          // 放した直後に掴み直さないための時間
	double HoldHeight[2] = { 0.0, 0.0 };        // 掴んだときの、胸に対する手の高さ
	bool bPrevGrip[2] = { false, false };
	FVector PrevHand[2] = { FVector::ZeroVector, FVector::ZeroVector };
	bool bHavePrevHand[2] = { false, false };
	FVector HandVel[2] = { FVector::ZeroVector, FVector::ZeroVector };  // 頭に対する手の速度
	FVector ClimbVelocity = FVector::ZeroVector;

	// --- 乗り越え
	FVector MantleFrom = FVector::ZeroVector;
	FVector MantleMid = FVector::ZeroVector;
	FVector MantleTo = FVector::ZeroVector;
	FVector MantleExit = FVector::ZeroVector;
	int32 MantleBody = INDEX_NONE;
	double MantleT = 0.0;
	double MantleDuration = 0.3;
	double MantleLock = 0.0;

	// --- フック
	bool bHookQueued[2] = { false, false };
	double HookReturn[2] = { 0.0, 0.0 };
	double HookBlocked[2] = { 0.0, 0.0 };
	double HookAimDist[2] = { 0.0, 0.0 };       // 補助で選んだ的までの距離。0 なら的なし
	FVector HookAim[2] = { FVector::ZeroVector, FVector::ZeroVector };
	bool bRopeTaut = false;

	// --- ジップライン
	TArray<FVector> ZipPoints;
	double ZipDist = 0.0;
	double ZipSpeed = 0.0;
	double ZipStop = 0.0;                       // ここまで来たら放す。0 なら線の端まで
	int32 ZipHand = 0;
	bool bZipEnded = false;                     // Tick の外で終わったことを次の Events に載せる

	void Step(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World);
	void Countdown(double Dt);
	void CarryByBody(const ITWWorldQuery& World);
	void UpdateCapsule(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World);
	void UpdateHands(double Dt, const FTWMoveInput& In);
	void MoveRoom(const FVector& Delta, const ITWWorldQuery& World);

	void TickGround(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World);
	void TickAir(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World);
	void TickWallRun(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World);
	void TickWallClimb(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World);
	void TickClimb(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World);
	void TickMantle(double Dt, const ITWWorldQuery& World);
	void TickZip(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World);

	void DoJump();
	bool TryAirJump(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World);
	/** 押しが残っている間に着地する・壁を走り出すか。そのジャンプのために一跳びを使わずに待つ */
	bool SoonOnFoot(const FVector& Wish, const ITWWorldQuery& World) const;
	/** ダッシュを終え、足した速さの一部だけを残す */
	void EndDash();
	void RefillDash(bool bSolid);
	/** 空中での実際の重力 */
	double AirGravity() const;
	void DoWallJump(const FVector& Normal, const FVector& Wish);
	void LeaveWall(bool bCoyote);
	bool IsSameWall(const FVector& Normal) const;
	void RememberWall(const FVector& Normal);
	/** 同じ壁にいる間、足が越えられない高さ */
	double WallCeiling() const { return FMath::Max(WallTopZ + 15.0, AirTopZ); }
	void EnterGround(const FTWHit& Ground, double DownSpeed, bool bCrouch, const ITWWorldQuery& World);
	void LeaveGround(bool bCoyote);
	void StartSlide();
	void SteerAir(double Dt, const FVector& Wish);
	FVector WishDir(const FTWMoveInput& In) const;

	// --- フック
	void TickHooks(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World);
	void FireHook(int32 Hand, const FTWMoveInput& In, const ITWWorldQuery& World);
	void AttachHook(int32 Hand, const FTWHit& Hit, const FTWMoveInput& In, const ITWWorldQuery& World);
	void DropHook(int32 Hand, bool bMissed);
	void ApplyHooks(double Dt, const FTWMoveInput& In, const FVector& Wish, const ITWWorldQuery& World, double& InOutGravityScale);
	void ConstrainHooks(double Dt, const ITWWorldQuery& World);
	/** 巻き取りで引かれている向き(最も強いもの)と強さ 0..1 */
	double HookPull(const FTWMoveInput& In, FVector& OutDir) const;
	bool TryHookMantle(const FVector& Wish, const ITWWorldQuery& World);
	FVector Chest() const;
	FVector HandPos(int32 Hand, const FTWMoveInput& In) const;

	// --- 壁と縁
	bool ProbeWall(const FVector& Normal, double Reach, const ITWWorldQuery& World, FTWHit& Out, double& OutGap) const;
	bool TryStartWallRun(const FVector& Wish, const ITWWorldQuery& World);
	bool TryStartClimb(const FTWHit& Front, double Gap, const FVector& Dir, const FVector& Wish, const ITWWorldQuery& World);
	bool TryMantle(const FVector& Dir, double Reach, double MaxTop, const ITWWorldQuery& World);
	bool MantleOnto(const FVector& Dir, const FTWHit& Front, double Gap, double MinTop, double MaxTop, const ITWWorldQuery& World);
	bool MantleStand(const FVector& Dir, const FVector& FaceDir, const FVector& Edge, const FTWHit& Top, double Gap, const ITWWorldQuery& World);
	bool TryGrab(int32 Hand, const FTWMoveInput& In, const ITWWorldQuery& World);
	void ReleaseHolds(double Lock);

	// --- 衝突
	/** 掃引して滑る。実際に当たった最初の面を返す */
	bool MoveAndSlide(const FVector& Delta, const ITWWorldQuery& World, FTWHit* OutFirst, bool bClipVelocity);
	/** 地面に沿って動く。段差は上り、壁では水平に滑る。InOutRel は足場に対する速度 */
	bool GroundMove(const FVector& Delta, const ITWWorldQuery& World, FVector& InOutRel);
	/** 当たる手前まで進み、残りの長さを返す */
	double AdvanceTo(const FVector& Dir, double Length, const FTWHit& Hit, double& OutPush);
	bool FindGround(const ITWWorldQuery& World, double Reach, FTWHit& Out) const;
	void RefineSurface(FTWHit& Hit, const ITWWorldQuery& World) const;
	bool IsWalkable(const FTWHit& Hit) const;
	bool TryStepUp(const FVector& Delta, const ITWWorldQuery& World);
	bool Fits(const FVector& AtFeet, const ITWWorldQuery& World) const;
	bool PathClear(const FVector& FromFeet, const FVector& ToFeet, const ITWWorldQuery& World) const;
	bool PushOut(const FTWHit& Hit, const ITWWorldQuery& World);
	void Depenetrate(const ITWWorldQuery& World);
	bool EscapeSqueeze(const ITWWorldQuery& World);
	void RememberPin(const FVector& Point, const FVector& Normal);
	bool CrossesPin(const FVector& From, const FVector& To);
};
