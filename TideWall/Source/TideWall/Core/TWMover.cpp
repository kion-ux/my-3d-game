// パルクール移動の本体: 掃引だけで動くカプセルに、走り・跳び・滑り・壁走り・乗り越え・フックを載せる
#include "Core/TWMover.h"

// 1 つにまとめてコンパイルされても他の .cpp と衝突しないよう、内部の名前はすべて TWMv で始める
static constexpr double TWMvSkin = 0.5;
static constexpr double TWMvMaxStep = 1.0 / 120.0;
static constexpr double TWMvMaxTick = 0.1;
static constexpr double TWMvStickDead = 0.15;
static constexpr double TWMvMinHalf = 45.0;
static constexpr double TWMvMaxHalf = 95.0;
static constexpr double TWMvCrouchHalf = 47.0;
static constexpr double TWMvWallSlope = 0.28;            // |n.z| がこれ未満なら「壁」
static constexpr double TWMvWallGap = 6.0;
static constexpr double TWMvClimbCos = 0.788;            // cos 38°
static constexpr double TWMvZipDrop = 195.0;
static constexpr double TWMvZipPostGap = 200.0;     // 柱の手前で放す距離。降り立ってから柱に着くくらい
static constexpr double TWMvZipBrake = 2500.0;      // 終点前の減速 (cm/s^2)
static constexpr double TWMvZipArrive = 300.0;      // 放すときの速さ

static FVector TWMvUnit(const FVector& V, const FVector& Fallback)
{
	const double L = V.Size();
	return (L > 1e-6 && FMath::IsFinite(L)) ? V / L : Fallback;
}

/** 水平成分だけの単位ベクトル */
static FVector TWMvFlat(const FVector& V, const FVector& Fallback)
{
	return TWMvUnit(TWHorizontal(V), Fallback);
}

/** V が Planes のどれにも食い込まないようにする。3 面に囲まれたら 0 */
static FVector TWMvClip(const FVector& V, const FVector* Planes, int32 Num)
{
	const auto Allowed = [Planes, Num](const FVector& C)
	{
		for (int32 I = 0; I < Num; ++I)
		{
			if (FVector::DotProduct(C, Planes[I]) < -1e-4)
			{
				return false;
			}
		}
		return true;
	};
	if (Allowed(V))
	{
		return V;
	}
	for (int32 I = 0; I < Num; ++I)
	{
		const FVector C = V - Planes[I] * FMath::Min(0.0, FVector::DotProduct(V, Planes[I]));
		if (Allowed(C))
		{
			return C;
		}
	}
	for (int32 I = 0; I < Num; ++I)
	{
		for (int32 J = I + 1; J < Num; ++J)
		{
			const FVector Crease = TWMvUnit(FVector::CrossProduct(Planes[I], Planes[J]), FVector::ZeroVector);
			const FVector C = Crease * FVector::DotProduct(V, Crease);
			if (Allowed(C))
			{
				return C;
			}
		}
	}
	return FVector::ZeroVector;
}

/** 水平の進み方を変えずに、面に沿った向きへ起こす */
static FVector TWMvAlongPlane(const FVector& Horizontal, const FVector& Normal)
{
	if (Normal.Z < 0.2)
	{
		return Horizontal;
	}
	return FVector(Horizontal.X, Horizontal.Y, -(Horizontal.X * Normal.X + Horizontal.Y * Normal.Y) / Normal.Z);
}

/** 速さを保って面に沿わせる(登りでも下りでも勢いが変わらない) */
static FVector TWMvRedirect(const FVector& V, const FVector& Normal)
{
	const FVector Along = TWMvAlongPlane(TWHorizontal(V), Normal);
	return TWMvUnit(Along, FVector::ZeroVector) * V.Size();
}

static double TWMvNumber(double V, double Fallback)
{
	return FMath::IsFinite(V) ? V : Fallback;
}

static FVector TWMvVector(const FVector& V, const FVector& Fallback)
{
	return V.ContainsNaN() ? Fallback : V;
}

// ---------------------------------------------------------------------------------------------------------------------
// 外からの操作
// ---------------------------------------------------------------------------------------------------------------------

void FTWMover::Teleport(const FVector& InFeet)
{
	// 設定と的の一覧だけを残して作り直す。配列の確保は保つ
	const FTWMoveConfig KeepCfg = Cfg;
	const double KeepHalf = CapHalf;
	const double KeepEye = Eye;
	const double KeepFocus = FocusGravity;
	TArray<FVector> KeepPoints = MoveTemp(HookPoints);
	TArray<FVector> KeepZip = MoveTemp(ZipPoints);
	*this = FTWMover();
	Cfg = KeepCfg;
	CapHalf = KeepHalf;
	Eye = KeepEye;
	FocusGravity = KeepFocus;
	RefillDash(true);
	HookPoints = MoveTemp(KeepPoints);
	ZipPoints = MoveTemp(KeepZip);
	ZipPoints.Reset();
	Feet = TWMvVector(InFeet, FVector::ZeroVector);
	SafeFeet = Feet;
	TickFeet = Feet;
}

void FTWMover::Launch(const FVector& V, bool bReplaceZ)
{
	if (V.ContainsNaN())
	{
		return;
	}
	if (Mode == ETWMove::Zip)
	{
		StopZip(true);
	}
	if (Mode == ETWMove::Climb)
	{
		Velocity = ClimbVelocity;
		ReleaseHolds(0.35);
	}
	Velocity.X += V.X;
	Velocity.Y += V.Y;
	Velocity.Z = bReplaceZ ? V.Z : Velocity.Z + V.Z;
	Velocity = Velocity.GetClampedToMaxSize(Cfg.MaxSpeed);
	DashTimeLeft = 0.0;
	bJumpRising = false;
	bClimbUsed = false;
	bWallTop = false;
	if (!IsGrounded() || FVector::DotProduct(Velocity - GroundVel, GroundNormal) > 20.0)
	{
		if (Mode == ETWMove::WallRun || Mode == ETWMove::WallClimb)
		{
			LastWallNormal = WallNormal;
			WallCooldown = 0.35;
		}
		Mode = ETWMove::Air;
		CoyoteLeft = 0.0;
		WallCoyote = 0.0;
		MantleLock = 0.2;
	}
}

void FTWMover::StartZip(const TArray<FVector>& Points, double StartDistance, int32 Hand, bool bPostAtEnd)
{
	ZipPoints.Reset();
	for (const FVector& P : Points)
	{
		// 重なった点は向きが決まらないので捨てる
		if (!P.ContainsNaN() && (ZipPoints.Num() == 0 || FVector::DistSquared(ZipPoints.Last(), P) > 1.0))
		{
			ZipPoints.Add(P);
		}
	}
	if (ZipPoints.Num() < 2)
	{
		ZipPoints.Reset();
		return;
	}
	double Total = 0.0;
	for (int32 I = 1; I < ZipPoints.Num(); ++I)
	{
		Total += FVector::Dist(ZipPoints[I - 1], ZipPoints[I]);
	}
	ZipDist = FMath::Clamp(TWMvNumber(StartDistance, 0.0), 0.0, Total);
	ZipStop = bPostAtEnd ? FMath::Max(Total - TWMvZipPostGap, 1.0) : 0.0;
	double Left = ZipDist;
	FVector Dir = TWMvUnit(ZipPoints[1] - ZipPoints[0], FVector::ForwardVector);
	for (int32 I = 1; I < ZipPoints.Num(); ++I)
	{
		const double L = FVector::Dist(ZipPoints[I - 1], ZipPoints[I]);
		Dir = (ZipPoints[I] - ZipPoints[I - 1]) / L;
		if (Left <= L)
		{
			break;
		}
		Left -= L;
	}
	ZipSpeed = FMath::Clamp(FVector::DotProduct(Velocity, Dir), 500.0, Cfg.ZipMaxSpeed);
	ZipHand = Hand;
	JumpLeft = 0.0;
	ReleaseHolds(0.3);
	for (int32 H = 0; H < 2; ++H)
	{
		if (Hooks[H].State == ETWHookState::Attached || Hooks[H].State == ETWHookState::Flying)
		{
			DropHook(H, false);
		}
	}
	Mode = ETWMove::Zip;
	DashTimeLeft = 0.0;
	RefillDash(true);
	bJumpRising = false;
	bClimbUsed = false;
	bWallTop = false;
	bRopeTaut = false;
	GroundBody = INDEX_NONE;
	RideBody = INDEX_NONE;
}

void FTWMover::StopZip(bool bKeepVelocity)
{
	if (Mode != ETWMove::Zip)
	{
		return;
	}
	if (!bKeepVelocity)
	{
		Velocity = FVector::ZeroVector;
	}
	Mode = ETWMove::Air;
	ZipSpeed = 0.0;
	MantleLock = FMath::Max(MantleLock, 0.1);
	bZipEnded = true;
	Events.bZipEnd = true;
}

void FTWMover::ReleaseHook(int32 Hand)
{
	if (Hand < 0 || Hand > 1)
	{
		return;
	}
	const ETWHookState State = Hooks[Hand].State;
	if (State == ETWHookState::Attached)
	{
		// 勢いよく振れているときに離すと、少し浮いて次の動作へ繋がる
		if (Mode == ETWMove::Air && Velocity.Size() > 700.0)
		{
			Velocity.Z += Cfg.HookReleaseUp;
			Velocity = Velocity.GetClampedToMaxSize(Cfg.MaxSpeed);
		}
		DropHook(Hand, false);
	}
	else if (State == ETWHookState::Flying)
	{
		DropHook(Hand, false);
	}
}

void FTWMover::RefundDash()
{
	const int32 Full = FMath::Max(Cfg.AirDashes, 0);
	Events.bDashRefill |= DashLeft < Full;
	DashLeft = FMath::Min(DashLeft + 1, Full);
	AirJumpsFull = FMath::Min(AirJumpsFull + 1, Full);
}

void FTWMover::KickOff(double Up, double Keep)
{
	if (!FMath::IsFinite(Up) || !FMath::IsFinite(Keep))
	{
		return;
	}
	for (int32 H = 0; H < 2; ++H)
	{
		DropHook(H, false);
	}
	Velocity.X *= Keep;
	Velocity.Y *= Keep;
	Launch(FVector(0.0, 0.0, Up), true);
	RefundDash();
}

// ---------------------------------------------------------------------------------------------------------------------
// 1 フレーム
// ---------------------------------------------------------------------------------------------------------------------

void FTWMover::Tick(double Dt, const FTWMoveInput& InRaw, const ITWWorldQuery& World)
{
	Events = FTWMoveEvents();
	Events.bZipEnd = bZipEnded;
	Events.bDashRefill = DashLeft > DashSeen;    // Tick の外で戻ったぶん
	bZipEnded = false;
	if (!FMath::IsFinite(Dt) || Dt <= 0.0)
	{
		return;
	}
	const double Total = FMath::Min(Dt, TWMvMaxTick);

	// 追跡が乱れたフレームの壊れた数値をここで止める
	FTWMoveInput In = InRaw;
	In.Stick = In.Stick.ContainsNaN() ? FVector2D::ZeroVector : In.Stick;
	In.ViewYaw = TWMvNumber(In.ViewYaw, 0.0);
	In.EyeHeight = TWMvNumber(In.EyeHeight, Eye);
	In.RoomDelta = TWHorizontal(TWMvVector(In.RoomDelta, FVector::ZeroVector)).GetClampedToMaxSize(120.0);
	for (FTWHandInput& Hand : In.Hands)
	{
		if (Hand.Pos.ContainsNaN() || Hand.AimOrigin.ContainsNaN() || Hand.AimDir.ContainsNaN())
		{
			Hand.bTracked = false;
			Hand.Pos = Feet;
			Hand.AimOrigin = Feet;
			Hand.AimDir = FVector::ForwardVector;
			Hand.bHookPressed = false;
		}
		Hand.Reel = FMath::Clamp(TWMvNumber(Hand.Reel, 0.0), 0.0, 1.0);
	}
	if (Feet.ContainsNaN())
	{
		Feet = SafeFeet;
	}
	Velocity = TWMvVector(Velocity, FVector::ZeroVector);
	Eye = FMath::Clamp(In.EyeHeight, 60.0, 230.0);

	TickDt = Total;
	TickFeet = Feet;
	RoomMoved = FVector::ZeroVector;
	UpdateHands(Total, In);
	CarryByBody(World);
	if (In.bJumpPressed)
	{
		// 刻みの頭で減るぶんを足しておく
		JumpLeft = Cfg.JumpBuffer + TWMvMaxStep;
	}
	Depenetrate(World);
	MoveRoom(In.RoomDelta, World);

	const int32 Steps = FMath::Clamp(FMath::CeilToInt32(Total / TWMvMaxStep - 1e-6), 1, 64);
	for (int32 I = 0; I < Steps; ++I)
	{
		bFirstStep = I == 0;
		Step(Total / Steps, In, World);
	}
	Depenetrate(World);

	if (Mode == ETWMove::Climb)
	{
		// 手の震えをそのまま投げ出しの速度にしないよう、少しならす
		const FVector Raw = (Feet - TickFeet - RoomMoved) / Total;
		ClimbVelocity += (Raw.GetClampedToMaxSize(Cfg.MaxSpeed) - ClimbVelocity) * TWExpAlpha(20.0, Total);
		Velocity = ClimbVelocity;
	}
	for (int32 H = 0; H < 2; ++H)
	{
		bPrevGrip[H] = In.Hands[H].bTracked && In.Hands[H].bGrip;
	}

	RideBody = INDEX_NONE;
	if (IsGrounded())
	{
		RideBody = GroundBody;
	}
	else if (Mode == ETWMove::WallRun || Mode == ETWMove::WallClimb)
	{
		RideBody = WallBody;
	}
	else if (Mode == ETWMove::Mantle)
	{
		RideBody = MantleBody;
	}
	if (RideBody != INDEX_NONE)
	{
		RideLocal = World.WorldToBody(RideBody, Feet);
	}

	if (Feet.ContainsNaN() || Velocity.ContainsNaN())
	{
		Feet = SafeFeet;
		Velocity = FVector::ZeroVector;
		Mode = ETWMove::Air;
	}
	SafeFeet = Feet;
	DashSeen = DashLeft;
	Velocity = Velocity.GetClampedToMaxSize(Cfg.MaxSpeed);
}

void FTWMover::Step(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World)
{
	Countdown(Dt);
	bWallDone = false;
	UpdateCapsule(Dt, In, World);
	TickHooks(Dt, In, World);

	if (Mode != ETWMove::Zip && Mode != ETWMove::Mantle)
	{
		for (int32 H = 0; H < 2; ++H)
		{
			if (!bHandHold[H] && TryGrab(H, In, World))
			{
				if (Mode != ETWMove::Climb)
				{
					ClimbVelocity = Velocity * 0.3;
				}
				Mode = ETWMove::Climb;
				DashTimeLeft = 0.0;
				RefillDash(true);
				bClimbUsed = false;
				bWallTop = false;
				bJumpRising = false;
			}
		}
	}

	switch (Mode)
	{
	case ETWMove::Ground:
	case ETWMove::Slide: TickGround(Dt, In, World); break;
	case ETWMove::Air: TickAir(Dt, In, World); break;
	case ETWMove::WallRun: TickWallRun(Dt, In, World); break;
	case ETWMove::WallClimb: TickWallClimb(Dt, In, World); break;
	case ETWMove::Climb: TickClimb(Dt, In, World); break;
	case ETWMove::Mantle: TickMantle(Dt, World); break;
	case ETWMove::Zip: TickZip(Dt, In, World); break;
	default: break;
	}

	if (IsGrounded())
	{
		AirTime = 0.0;
		StallTime = 0.0;
	}
	else
	{
		AirTime += Dt;
	}
	if (Mode != ETWMove::Air)
	{
		DashTimeLeft = 0.0;                      // 壁・縁・滑車に移った。速さはそれぞれの移り先が引き継ぐ
	}
	Velocity = TWMvVector(Velocity, FVector::ZeroVector).GetClampedToMaxSize(Cfg.MaxSpeed);
}

void FTWMover::Countdown(double Dt)
{
	const auto Down = [Dt](double& T)
	{
		T = FMath::Max(0.0, T - Dt);
	};
	Down(CoyoteLeft);
	Down(JumpLeft);
	Down(SlideCooldown);
	Down(WallCooldown);
	Down(WallCoyote);
	Down(SteepLeft);
	Down(MantleLock);
	SlideAge += Dt;
	DashAge += Dt;
	for (int32 H = 0; H < 2; ++H)
	{
		Down(HoldLock[H]);
		Down(Hooks[H].YankCooldown);
		Down(PinLeft[H]);
	}
}

FVector FTWMover::WishDir(const FTWMoveInput& In) const
{
	const double Size = In.Stick.Size();
	if (Size < TWMvStickDead)
	{
		return FVector::ZeroVector;
	}
	const double Amount = FMath::Clamp((Size - TWMvStickDead) / (0.95 - TWMvStickDead), 0.0, 1.0);
	const double Yaw = FMath::DegreesToRadians(In.ViewYaw);
	const FVector Forward(FMath::Cos(Yaw), FMath::Sin(Yaw), 0.0);
	const FVector Right(-Forward.Y, Forward.X, 0.0);
	return (Forward * In.Stick.Y + Right * In.Stick.X) * (Amount / Size);
}

FVector FTWMover::Chest() const
{
	// しゃがみや低い天井ではカプセルの中に収める
	return Feet + FVector(0.0, 0.0, FMath::Min(0.72 * Eye, 2.0 * CapHalf - 12.0));
}

FVector FTWMover::HandPos(int32 Hand, const FTWMoveInput& In) const
{
	return In.Hands[Hand].Pos + (Feet - TickFeet - RoomMoved);
}

void FTWMover::UpdateHands(double Dt, const FTWMoveInput& In)
{
	const FVector Head = Feet + In.RoomDelta + FVector(0.0, 0.0, Eye);
	for (int32 H = 0; H < 2; ++H)
	{
		const FTWHandInput& Hand = In.Hands[H];
		const FVector Rel = Hand.Pos - Head;
		HandVel[H] = FVector::ZeroVector;
		if (Hand.bTracked && bHavePrevHand[H])
		{
			const FVector V = (Rel - PrevHand[H]) / Dt;
			// 追跡が飛んだフレームは腕を引いたことにしない
			HandVel[H] = V.SizeSquared() < 1500.0 * 1500.0 ? V : FVector::ZeroVector;
		}
		PrevHand[H] = Rel;
		bHavePrevHand[H] = Hand.bTracked;
	}
}

void FTWMover::UpdateCapsule(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World)
{
	double Target = FMath::Clamp((Eye + 12.0) * 0.5, TWMvMinHalf, TWMvMaxHalf);
	if (Mode == ETWMove::Slide || (Mode == ETWMove::Ground && In.bCrouch))
	{
		Target = FMath::Min(Target, TWMvCrouchHalf);
	}
	if (Target <= CapHalf)
	{
		CapHalf = Target;
		return;
	}
	const double Grow = FMath::Min(Target - CapHalf, 260.0 * Dt);
	if (Grow < 1e-6)
	{
		return;
	}
	FTWHit Hit;
	const FVector C = Center();
	if (!World.SweepCapsule(C, C + FVector(0.0, 0.0, 2.0 * Grow + TWMvSkin), Cfg.CapsuleRadius, CapHalf, Hit))
	{
		CapHalf += Grow;
	}
	else if (!Hit.bStartPenetrating)
	{
		CapHalf += FMath::Clamp((Hit.Time * (2.0 * Grow + TWMvSkin) - TWMvSkin) * 0.5, 0.0, Grow);
	}
}

void FTWMover::CarryByBody(const ITWWorldQuery& World)
{
	if (RideBody == INDEX_NONE)
	{
		return;
	}
	if (!World.IsBodyValid(RideBody))
	{
		RideBody = INDEX_NONE;
		GroundVel = FVector::ZeroVector;
		return;
	}
	if (IsGrounded())
	{
		// 足場が曲がったり加減速したりしても、足場に対する速度を保つ
		const FVector NewVel = World.BodyVelocityAt(RideBody, Feet);
		Velocity += NewVel - GroundVel;
		GroundVel = NewVel;
	}
	const FVector Target = World.BodyToWorld(RideBody, RideLocal);
	const FVector Delta = Target - Feet;
	const double Size = Delta.Size();
	if (Size < 1e-6 || Target.ContainsNaN() || Size > 400.0)
	{
		return;
	}
	if (Mode == ETWMove::Mantle)
	{
		MantleFrom += Delta;
		MantleMid += Delta;
		MantleTo += Delta;
	}
	// 足場は既に動き終えている。行き先が空いていて、間に別の物が無ければそのまま乗って動く
	FTWHit Hit;
	const FVector From = Center();
	bool bCrossed = World.SweepSphere(From, From + Delta, 8.0, Hit);
	if (bCrossed && Hit.Body == RideBody)
	{
		// 乗っている物自身に隠れて見えないので、行き先の側からも確かめる
		Hit = FTWHit();
		bCrossed = World.SweepSphere(From + Delta, From, 8.0, Hit) && Hit.Body != RideBody;
	}
	if (!bCrossed && Fits(Target, World))
	{
		Feet = Target;
		return;
	}
	Depenetrate(World);
	MoveAndSlide(Target - Feet, World, nullptr, false);
}

void FTWMover::MoveRoom(const FVector& Delta, const ITWWorldQuery& World)
{
	if (Delta.SizeSquared() < 1e-8 || Mode == ETWMove::Mantle || Mode == ETWMove::Zip)
	{
		return;
	}
	const FVector Before = Feet;
	if (IsGrounded())
	{
		FVector Unused = FVector::ZeroVector;
		GroundMove(TWMvAlongPlane(Delta, GroundNormal), World, Unused);
		FTWHit Ground;
		if (FindGround(World, Cfg.StepHeight, Ground) && IsWalkable(Ground))
		{
			Feet.Z = Ground.Location.Z - CapHalf + TWMvSkin;
		}
	}
	else
	{
		MoveAndSlide(Delta, World, nullptr, false);
	}
	// 手は現実の位置のままなので、歩いたぶんは手の移動に数えない。高さの変化は体と一緒に動く
	RoomMoved = TWHorizontal(Feet - Before);
}

// ---------------------------------------------------------------------------------------------------------------------
// 地上
// ---------------------------------------------------------------------------------------------------------------------

void FTWMover::DoJump()
{
	if (SlideAge <= Cfg.SlideJumpTime)
	{
		// 滑走跳び。滑り出しの勢いに乗せて跳ぶ。何度つないでも上限は超えない
		const FVector Rel = TWHorizontal(Velocity - GroundVel);
		const double Speed = Rel.Size();
		const double Fast = FMath::Max(Speed, FMath::Min(Speed * Cfg.SlideJumpMul, Cfg.SlideJumpMax));
		Velocity += TWMvUnit(Rel, FVector::ZeroVector) * (Fast - Speed);
		SlideAge = 1e9;
		Events.bSlideJump = true;
	}
	const double Up = FMath::Max(Velocity.Z - GroundVel.Z, 0.0);
	Velocity.Z = GroundVel.Z + Up * 0.35 + Cfg.JumpSpeed;
	Mode = ETWMove::Air;
	JumpLeft = 0.0;
	CoyoteLeft = 0.0;
	WallCoyote = 0.0;
	bJumpRising = true;
	GroundBody = INDEX_NONE;
	GroundVel = FVector::ZeroVector;
	Events.bJumped = true;
}

double FTWMover::AirGravity() const
{
	return Cfg.Gravity * FMath::Clamp(TWMvNumber(FocusGravity, 1.0), 0.1, 3.0);
}

void FTWMover::RefillDash(bool bSolid)
{
	const int32 Full = FMath::Max(Cfg.AirDashes, 0);
	Events.bDashRefill |= DashLeft < Full;
	DashLeft = Full;
	if (bSolid)
	{
		AirJumpsFull = Full;
		AirTopZ = -1e9;
	}
}

void FTWMover::EndDash()
{
	if (DashTimeLeft <= 0.0)
	{
		return;
	}
	DashTimeLeft = 0.0;
	const double Along = FVector::DotProduct(Velocity, DashAxis);
	if (Along > DashBase)
	{
		Velocity -= DashAxis * ((Along - DashBase) * (1.0 - FMath::Clamp(Cfg.DashKeep, 0.0, 1.0)));
	}
}

bool FTWMover::SoonOnFoot(const FVector& Wish, const ITWWorldQuery& World) const
{
	FTWHit Hit;
	if (Velocity.Z < 0.0)
	{
		const FVector Fall = Velocity * JumpLeft - FVector(0.0, 0.0, 0.5 * AirGravity() * JumpLeft * JumpLeft + 2.0 * TWMvSkin);
		if (World.SweepCapsule(Center(), Center() + Fall, Cfg.CapsuleRadius, CapHalf, Hit) && !Hit.bStartPenetrating && IsWalkable(Hit))
		{
			return true;
		}
	}
	const FVector Flat = TWHorizontal(Velocity);
	const double Speed = Flat.Size();
	if (Speed < Cfg.WallMinSpeed)
	{
		return false;
	}
	for (const double Sign : { 1.0, -1.0 })
	{
		// 斜めに寄っていく壁。走り出せる近さになるまでの時間を見積もる
		const FVector Side = FVector(-Flat.Y, Flat.X, 0.0) * (Sign / Speed);
		constexpr double Probe = 14.0;
		if (!World.SweepSphere(Center(), Center() + Side * (Cfg.CapsuleRadius + 2.0 * Cfg.WallReach), Probe, Hit) || Hit.bStartPenetrating
			|| FMath::Abs(Hit.Normal.Z) >= TWMvWallSlope || (Hit.Flags & (ETWSurfaceFlags::NoWallRun | ETWSurfaceFlags::Enemy)) != 0)
		{
			continue;
		}
		const FVector Normal = TWMvFlat(Hit.Normal, -Side);
		const double Into = -FVector::DotProduct(Flat, Normal);
		const double Gap = -FVector::DotProduct(Hit.Point - Center(), Normal) - Cfg.CapsuleRadius;
		const bool bSame = WallCooldown > 0.0 && FVector::DotProduct(Normal, LastWallNormal) > FMath::Cos(FMath::DegreesToRadians(25.0));
		if (!bSame && Into > Speed * 0.06 && Into < Speed * TWMvClimbCos && Gap - Cfg.WallReach < Into * JumpLeft && FVector::DotProduct(Wish, Normal) < 0.2)
		{
			return true;
		}
	}
	return false;
}

/** 空中の一跳び。押したぶんが切れる直前まで待っても着地しなければ、そこで使う */
bool FTWMover::TryAirJump(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World)
{
	if (DashLeft <= 0 || DashTimeLeft > 0.0 || (JumpLeft > 1.5 * Dt && SoonOnFoot(WishDir(In), World)))
	{
		return false;
	}
	--DashLeft;
	JumpLeft = 0.0;
	SteepLeft = 0.0;
	StallTime = 0.0;
	if (In.Stick.Size() > Cfg.DashStick)
	{
		DashAxis = TWMvFlat(WishDir(In), FVector::ForwardVector);
		DashBase = FMath::Max(FVector::DotProduct(Velocity, DashAxis), 0.0);
		DashRise = FMath::Max(Velocity.Z, 0.0) * 0.3;
		DashTimeLeft = FMath::Max(Cfg.DashTime, 1e-3);
		DashAge = 0.0;
		Velocity = DashAxis * FMath::Max(DashBase, Cfg.DashSpeed);
		Velocity.Z = DashRise;
		bJumpRising = false;
		Events.bAirDash = true;
		Events.DashDir = DashAxis;
		return true;
	}
	// 壁走りで回数だけが戻っているときは、前に全力で届いた高さより上へは行かせない
	const double G = AirGravity();
	double Up = Cfg.AirJumpSpeed;
	if (AirJumpsFull > 0)
	{
		--AirJumpsFull;
		AirTopZ = FMath::Max(AirTopZ, Feet.Z + Up * Up / (2.0 * G));
	}
	else
	{
		Up = FMath::Min(Up, FMath::Sqrt(2.0 * G * FMath::Max(AirTopZ - Feet.Z, 0.0)));
	}
	Velocity.Z = FMath::Max(Velocity.Z, Up);
	bJumpRising = true;
	Events.bAirJump = true;
	return true;
}

void FTWMover::LeaveGround(bool bCoyote)
{
	Mode = ETWMove::Air;
	CoyoteLeft = bCoyote ? Cfg.CoyoteTime : 0.0;
	bJumpRising = false;
	GroundBody = INDEX_NONE;
}

void FTWMover::StartSlide()
{
	// 小さな段差で跳ねるたびに滑り出しの音が鳴らないようにする
	Events.bSlideStart |= Mode == ETWMove::Ground && (AirTime <= 0.0 || AirTime > 0.2);
	Mode = ETWMove::Slide;
	if (SlideCooldown <= 0.0)
	{
		const FVector Rel = Velocity - GroundVel;
		Velocity += TWMvUnit(Rel, FVector::ZeroVector) * FMath::Clamp(Cfg.SlideBoostMax - Rel.Size(), 0.0, Cfg.SlideBoost);
		SlideCooldown = 1.0;
		SlideAge = 0.0;
		Events.bSlideStart = true;
	}
}

void FTWMover::EnterGround(const FTWHit& Ground, double DownSpeed, bool bCrouch, const ITWWorldQuery& World)
{
	EndDash();
	RefillDash(true);
	const FVector FullVelocity = Velocity;
	GroundNormal = Ground.Normal;
	GroundSurface = Ground.Surface;
	GroundBody = Ground.Body;
	GroundVel = GroundBody != INDEX_NONE ? World.BodyVelocityAt(GroundBody, Feet) : FVector::ZeroVector;

	// 着地で勢いを殺さない。よほど高くから落ちたときだけ 3 割失う
	FVector Rel = TWHorizontal(FullVelocity - GroundVel);
	if (DownSpeed > 1100.0)
	{
		Rel *= 0.7;
	}
	double Speed = Rel.Size();
	if (bCrouch)
	{
		// 斜面へ滑り込むと落下の勢いも前へ変わる
		FVector Fall = FullVelocity - GroundVel;
		Fall.Z = FMath::Min(Fall.Z, -DownSpeed);
		const FVector Along = TWMvUnit(TWMvAlongPlane(Rel, GroundNormal), FVector::ZeroVector);
		Speed = FMath::Max(Speed, FVector::DotProduct(Fall, Along) * 0.9);
	}
	Velocity = GroundVel + TWMvUnit(TWMvAlongPlane(Rel, GroundNormal), FVector::ZeroVector) * Speed;

	Mode = ETWMove::Ground;
	if (DownSpeed > 60.0)
	{
		Events.bLanded = true;
		Events.LandSpeed = FMath::Max(Events.LandSpeed, DownSpeed);
	}
	CoyoteLeft = 0.0;
	WallCoyote = 0.0;
	WallCooldown = 0.0;
	bClimbUsed = false;
	bWallTop = false;
	bJumpRising = false;
	StallTime = 0.0;
	if (bCrouch && Speed > Cfg.SlideMinSpeed)
	{
		StartSlide();
	}
}

void FTWMover::TickGround(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World)
{
	const FVector Up = FVector::UpVector;
	const FVector Wish = WishDir(In);
	const double WishSize = Wish.Size();
	if (GroundBody != INDEX_NONE && !World.IsBodyValid(GroundBody))
	{
		// 足場が壊れた。受け継いだ速度のまま落ちる
		LeaveGround(true);
		TickAir(Dt, In, World);
		return;
	}
	GroundVel = GroundBody != INDEX_NONE ? World.BodyVelocityAt(GroundBody, Feet) : FVector::ZeroVector;
	if (JumpLeft > 0.0)
	{
		DoJump();
		TickAir(Dt, In, World);
		return;
	}

	FVector Rel = Velocity - GroundVel;
	Rel = TWMvUnit(TWMvAlongPlane(TWHorizontal(Rel), GroundNormal), FVector::ZeroVector) * Rel.Size();

	// --- 巻き取りで引かれている
	bool bPulled = false;
	FVector PullDir = FVector::ZeroVector;
	const double Pull = HookPull(In, PullDir);
	if (Pull > 0.05)
	{
		const double Scale = FMath::Lerp(1.0, Cfg.ReelGravity, Pull);
		const bool bLifts = PullDir.Z * Cfg.ReelAccel * Pull > Cfg.Gravity * Scale * 1.1;
		if (bLifts || (Rel.Size() > 500.0 && PullDir.Z > -0.1))
		{
			Velocity = GroundVel + Rel;
			Velocity.Z = FMath::Max(Velocity.Z, GroundVel.Z + 70.0);
			LeaveGround(false);
			TickAir(Dt, In, World);
			return;
		}
		const FVector Flat = TWMvFlat(PullDir, FVector::ZeroVector);
		if (FVector::DotProduct(Rel, Flat) < Cfg.ReelMaxSpeed)
		{
			Rel += TWMvAlongPlane(TWHorizontal(PullDir) * (Cfg.ReelAccel * Pull * Dt), GroundNormal);
		}
		bPulled = true;
	}

	// --- 滑り始めと終わり
	const bool bSteepRoof = GroundNormal.Z < FMath::Cos(FMath::DegreesToRadians(Cfg.MaxWalkAngle)) - 1e-3;
	double Speed = Rel.Size();
	if (Mode == ETWMove::Ground && In.bCrouch && Speed > Cfg.SlideMinSpeed)
	{
		Velocity = GroundVel + Rel;
		StartSlide();
		Rel = Velocity - GroundVel;
		Speed = Rel.Size();
	}
	else if (Mode == ETWMove::Slide)
	{
		if (Speed < 200.0)
		{
			Mode = ETWMove::Ground;
		}
		else if (!In.bCrouch)
		{
			// 頭上が空いていなければ滑り続ける
			const double Stand = FMath::Clamp((Eye + 12.0) * 0.5, TWMvMinHalf, TWMvMaxHalf);
			const double Rise = 2.0 * FMath::Max(0.0, Stand - CapHalf);
			FTWHit Head;
			if (Rise < 0.01 || !World.SweepCapsule(Center(), Center() + Up * Rise, Cfg.CapsuleRadius, CapHalf, Head))
			{
				Mode = ETWMove::Ground;
			}
		}
	}

	if (Mode == ETWMove::Slide)
	{
		// 坂に沿った重力と摩擦。舵は速さを変えずに向きだけ変える
		Rel += (GroundNormal * GroundNormal.Z - Up) * (Cfg.Gravity * Dt);
		Speed = FMath::Max(0.0, Rel.Size() - Cfg.SlideFriction * Dt);
		FVector Dir = TWMvUnit(Rel, FVector::ZeroVector);
		if (WishSize > 0.0)
		{
			const FVector Side = Wish - Dir * FVector::DotProduct(Wish, Dir);
			Dir = TWMvUnit(TWMvAlongPlane(TWHorizontal(Dir * Speed + Side * (Cfg.SlideSteer * Dt)), GroundNormal), Dir);
		}
		Rel = Dir * Speed;
	}
	else
	{
		double Top = In.bSprint ? Cfg.SprintSpeed : Cfg.JogSpeed;
		if (bSteepRoof)
		{
			Top *= 0.88;
		}
		if (In.bCrouch)
		{
			Top = FMath::Min(Top, Cfg.JogSpeed * 0.6);
		}
		const FVector Along = TWMvUnit(TWMvAlongPlane(Wish, GroundNormal), FVector::ZeroVector);
		const double Goal = Top * WishSize;
		if (WishSize > 0.0)
		{
			// 目標より速いあいだは向きだけ素早く変え、勢いはゆっくり抜く
			const double Keep = FMath::Max(Goal, Speed - Cfg.OverspeedBrake * Dt);
			const FVector Aim = Along * FMath::Max(Goal, Speed);
			Rel += (Aim - Rel).GetClampedToMaxSize(Cfg.GroundAccel * Dt);
			Rel = Rel.GetClampedToMaxSize(Keep);
		}
		else if (!bPulled)
		{
			FVector Rest = FVector::ZeroVector;
			if (bSteepRoof)
			{
				// 急な屋根では、立ち止まるとじわじわ滑り落ちる
				Rest = TWMvUnit(GroundNormal * GroundNormal.Z - Up, FVector::ZeroVector) * 70.0;
			}
			Rel += (Rest - Rel).GetClampedToMaxSize(Cfg.GroundBrake * Dt);
		}
	}
	Rel = Rel.GetClampedToMaxSize(Cfg.MaxSpeed);

	// --- 乗り越え。しゃがみ中は下をくぐりたいので登らない
	Speed = Rel.Size();
	if (!In.bCrouch && Mode == ETWMove::Ground && MantleLock <= 0.0 && (WishSize > 0.3 || Speed > 250.0))
	{
		const FVector Dir = WishSize > 0.3 ? TWMvFlat(Wish, FVector::ForwardVector) : TWMvFlat(Rel, FVector::ForwardVector);
		const double Toward = FMath::Max(0.0, FVector::DotProduct(Rel, Dir));
		Velocity = GroundVel + Rel;
		if (TryMantle(Dir, FMath::Clamp(Toward * 0.08, 5.0, Cfg.MantleReach), Cfg.MantleMaxHeight, World))
		{
			TickMantle(Dt, World);
			return;
		}
	}

	// --- 動く
	const FVector Before = Feet;
	GroundMove(Rel * Dt, World, Rel);
	FTWHit Ground;
	if (FindGround(World, Cfg.StepHeight + 2.0, Ground) && IsWalkable(Ground))
	{
		Feet.Z = Ground.Location.Z - CapHalf + TWMvSkin;
		GroundNormal = Ground.Normal;
		GroundSurface = Ground.Surface;
		if (Ground.Body != GroundBody)
		{
			// 別の足場へ移った。世界に対する速度は変わらない
			const FVector World0 = GroundVel + Rel;
			GroundBody = Ground.Body;
			GroundVel = GroundBody != INDEX_NONE ? World.BodyVelocityAt(GroundBody, Feet) : FVector::ZeroVector;
			Rel = TWHorizontal(World0 - GroundVel);
		}
		Velocity = GroundVel + TWMvRedirect(Rel, GroundNormal);
		StallTime = 0.0;
	}
	else
	{
		Velocity = GroundVel + Rel;
		LeaveGround(true);
	}

	if (Mode == ETWMove::Ground)
	{
		StepAccum += FVector::DistXY(Feet, Before);
		if (StepAccum >= 135.0)
		{
			StepAccum -= 135.0;
			++Events.Footsteps;
		}
	}
	if (IsHooked())
	{
		ConstrainHooks(Dt, World);
		if (bRopeTaut && IsGrounded() && FVector::DotProduct(Velocity - GroundVel, GroundNormal) > 40.0)
		{
			// 上がっていく物に吊り上げられた
			LeaveGround(false);
		}
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 空中
// ---------------------------------------------------------------------------------------------------------------------

void FTWMover::SteerAir(double Dt, const FVector& Wish)
{
	const double Amount = Wish.Size();
	if (Amount <= 0.0)
	{
		return;
	}
	const FVector Flat = TWHorizontal(Velocity);
	const double Speed = Flat.Size();
	const FVector Travel = TWMvUnit(Flat, FVector::ZeroVector);
	FVector Add = Wish * (Cfg.AirAccel * Dt);
	const double Along = FVector::DotProduct(Add, Travel);
	if (Along < 0.0)
	{
		// AirSteerSpeed を超える勢いは、後ろへ倒しても失わない
		Add += Travel * (-Along - FMath::Min(-Along, FMath::Max(0.0, Cfg.AirSteerSpeed - Speed)));
	}
	const FVector Next = (Flat + Add).GetClampedToMaxSize(FMath::Max(Speed, Cfg.AirSteerSpeed * Amount));
	Velocity.X = Next.X;
	Velocity.Y = Next.Y;
}

void FTWMover::TickAir(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World)
{
	const FVector Up = FVector::UpVector;
	const FVector Wish = WishDir(In);
	const double WishSize = Wish.Size();
	const double R = Cfg.CapsuleRadius;

	// --- 跳ぶ
	if (JumpLeft > 0.0)
	{
		if (CoyoteLeft > 0.0)
		{
			DoJump();
		}
		else if (WallCoyote > 0.0)
		{
			DoWallJump(LastWallNormal, Wish);
		}
		else
		{
			// フックの根元でぶら下がっているなら、手を放して視線の方へ跳び出す
			const FVector C = Chest();
			const bool bWasHooked = IsHooked();
			for (int32 H = 0; H < 2; ++H)
			{
				if (Hooks[H].State == ETWHookState::Attached && FVector::Dist(C, Hooks[H].Tip) < Cfg.HookMinLength * 1.35)
				{
					const double Yaw = FMath::DegreesToRadians(In.ViewYaw);
					const FVector Look(FMath::Cos(Yaw), FMath::Sin(Yaw), 0.0);
					Velocity = TWHorizontal(Velocity) * 0.5 + (WishSize > 0.3 ? Wish : Look) * 480.0 + Up * Cfg.JumpSpeed;
					DropHook(0, false);
					DropHook(1, false);
					JumpLeft = 0.0;
					bJumpRising = true;
					Events.bJumped = true;
					break;
				}
			}
			if (JumpLeft > 0.0 && bWasHooked)
			{
				// 綱の途中では、まず放すだけ。もう一度押すと一跳び
				ReleaseHook(0);
				ReleaseHook(1);
				JumpLeft = 0.0;
			}
			else if (JumpLeft > 0.0)
			{
				TryAirJump(Dt, In, World);
			}
		}
	}

	const FVector StartFeet = Feet;
	const FVector StartVelocity = Velocity;
	double GravityScale = 1.0;
	const bool bDash = DashTimeLeft > 0.0;
	const double Gravity = AirGravity();
	const bool bHooked = IsHooked();
	FVector PullDir = FVector::ZeroVector;
	const double Pull = HookPull(In, PullDir);
	if (bHooked)
	{
		ApplyHooks(Dt, In, Wish, World, GravityScale);
	}
	else if (bDash)
	{
		bRopeTaut = false;
	}
	else
	{
		bRopeTaut = false;
		FVector Steer = Wish;
		if (SteepLeft > 0.0 && StallTime < 0.1)
		{
			// 立てない急斜面を空中操作で登れないようにする
			Steer -= SteepNormal * FMath::Min(0.0, FVector::DotProduct(Steer, SteepNormal));
		}
		SteerAir(StallTime < 0.1 ? Dt : Dt * 2.0, Steer);
	}
	if (bJumpRising)
	{
		if (Velocity.Z <= 0.0)
		{
			bJumpRising = false;
		}
		else if (!In.bJumpHeld)
		{
			GravityScale *= 1.6;
		}
	}
	if (!bDash)
	{
		Velocity.Z -= Gravity * GravityScale * Dt;
	}
	if (Velocity.Z < -Cfg.MaxFallSpeed)
	{
		Velocity.Z = FMath::Max(Velocity.Z, FMath::Min(StartVelocity.Z, -Cfg.MaxFallSpeed));
	}
	Velocity = Velocity.GetClampedToMaxSize(Cfg.MaxSpeed);

	// --- 前方の壁: 縁があれば乗り、無ければ駆け上がる
	const FVector Flat = TWHorizontal(Velocity);
	const double FlatSpeed = Flat.Size();
	if (bHooked && TryHookMantle(Wish, World))
	{
		TickMantle(Dt, World);
		return;
	}
	if (WishSize > 0.3 || FlatSpeed > 200.0)
	{
		const FVector Dir = WishSize > 0.3 ? Wish / WishSize : Flat / FlatSpeed;
		const double Toward = FMath::Max(0.0, FVector::DotProduct(Flat, Dir));
		const double Look = FMath::Clamp(Toward * 0.05, 6.0, Cfg.MantleReach);
		FTWHit Front;
		if (World.SweepCapsule(Center(), Center() + Dir * Look, R, CapHalf, Front) && !Front.bStartPenetrating)
		{
			const double Gap = Front.Time * Look;
			if (MantleLock <= 0.0 && Velocity.Z > -1600.0 && MantleOnto(Dir, Front, Gap, 3.0, Cfg.MantleMaxHeight, World))
			{
				TickMantle(Dt, World);
				return;
			}
			if (Pull < 0.05 && !bWallDone && TryStartClimb(Front, Gap, Dir, Wish, World))
			{
				TickWallClimb(Dt, In, World);
				return;
			}
		}
	}
	if (!bWallDone && TryStartWallRun(Wish, World))
	{
		TickWallRun(Dt, In, World);
		return;
	}

	// --- 動く
	const double DownSpeed = -Velocity.Z;
	bool bSupported = false;
	FTWHit First;
	const bool bHit = MoveAndSlide((StartVelocity + Velocity) * (0.5 * Dt), World, &First, true);
	if (bHit)
	{
		// 面が重力を受け止めているか。壁をこすりながら頂点に達しただけの状態と区別する
		bSupported = !bDash && Velocity.Z > -DownSpeed + 0.3 * Gravity * GravityScale * Dt;
	}
	if (bHit && First.Normal.Z > 0.05 && First.Normal.Z < 0.72 && !IsWalkable(First))
	{
		SteepNormal = TWMvFlat(First.Normal, FVector::ZeroVector);
		SteepLeft = 0.1;
		if (bDash)
		{
			// 立てない斜面へ突っ込んでも、勢いを上向きに変えて駆け上がらせない
			Velocity -= SteepNormal * FMath::Min(0.0, FVector::DotProduct(Velocity, SteepNormal));
		}
	}
	if (bDash)
	{
		Velocity.Z = FMath::Min(Velocity.Z, DashRise);
		DashTimeLeft -= Dt;
		if (DashTimeLeft <= 1e-6)
		{
			DashTimeLeft = 1e-6;
			EndDash();
		}
	}

	if (bHooked)
	{
		const bool bWasTaut = bRopeTaut;
		ConstrainHooks(Dt, World);
		// 振り子の誤差で高さや速さが勝手に増減しないよう、力学的エネルギーを合わせる
		bool bFree = !bHit && bRopeTaut && WishSize <= 0.0 && Pull <= 0.0;
		for (int32 H = 0; H < 2; ++H)
		{
			bFree = bFree && (Hooks[H].State != ETWHookState::Attached || Hooks[H].Body == INDEX_NONE) && !Events.bYank[H];
		}
		if (bFree)
		{
			const double Before = 0.5 * StartVelocity.SizeSquared() + Gravity * StartFeet.Z;
			const double Kinetic = 0.5 * Velocity.SizeSquared();
			const double Wanted = FMath::Max(0.0, Before - Gravity * Feet.Z) * (1.0 - 0.03 * Dt);
			if (Kinetic > 1.0 && (Kinetic > Wanted || (bWasTaut && Kinetic > Wanted * 0.985)))
			{
				Velocity *= FMath::Sqrt(Wanted / Kinetic);
			}
		}
	}

	// --- 着地。巻き取りで地面すれすれを引かれている間は、走りに戻さず滑空を続ける
	const bool bSkim = Pull > 0.05 && PullDir.Z > -0.1 && FlatSpeed > 450.0;
	FTWHit Ground;
	if (!bSkim && FindGround(World, 1.2 + TWMvSkin, Ground) && IsWalkable(Ground))
	{
		const FVector BodyVel = Ground.Body != INDEX_NONE ? World.BodyVelocityAt(Ground.Body, Feet) : FVector::ZeroVector;
		if (FVector::DotProduct(Velocity - BodyVel, Ground.Normal) < 5.0)
		{
			EnterGround(Ground, DownSpeed + BodyVel.Z, In.bCrouch, World);
			return;
		}
	}

	// --- 狭い溝などで宙に浮いたまま止まったら、もう一度跳べるようにして必ず抜け出させる
	if (bHooked || FVector::DistSquared(Feet, StallFeet) > 6.0 * 6.0)
	{
		StallFeet = Feet;
		StallTime = 0.0;
	}
	else if (bSupported)
	{
		StallTime += Dt;
	}
	if (StallTime > 0.1)
	{
		CoyoteLeft = FMath::Max(CoyoteLeft, 0.05);
		bClimbUsed = false;
		bWallTop = false;
		GroundVel = FVector::ZeroVector;
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 壁
// ---------------------------------------------------------------------------------------------------------------------

bool FTWMover::ProbeWall(const FVector& Normal, double Reach, const ITWWorldQuery& World, FTWHit& Out, double& OutGap) const
{
	// 線で面の向きを正確に読む。高さを変えて 3 本出し、窓や梁があっても最も手前の壁を拾う
	const double Length = Cfg.CapsuleRadius + Reach;
	bool bFound = false;
	for (const double Height : { 0.0, 40.0, -40.0 })
	{
		const FVector From = Center() + FVector(0.0, 0.0, FMath::Clamp(Height, 10.0 - CapHalf, CapHalf - 10.0));
		FTWHit Hit;
		if (!World.LineTrace(From, From - Normal * Length, Hit) || Hit.bStartPenetrating || FMath::Abs(Hit.Normal.Z) >= TWMvWallSlope
			|| (Hit.Flags & (ETWSurfaceFlags::NoWallRun | ETWSurfaceFlags::Enemy)) != 0)
		{
			continue;
		}
		const double Gap = Hit.Time * Length - Cfg.CapsuleRadius;
		if (!bFound || Gap < OutGap - 0.01)
		{
			bFound = true;
			Out = Hit;
			OutGap = Gap;
		}
	}
	return bFound;
}

bool FTWMover::TryStartWallRun(const FVector& Wish, const ITWWorldQuery& World)
{
	const FVector Flat = TWHorizontal(Velocity);
	const double Speed = Flat.Size();
	// 強い上昇中は、上向きの勢いを切り捨てることになるので始めない
	if (Speed < 180.0 || Velocity.Z > 750.0)
	{
		return false;
	}
	const FVector Travel = Flat / Speed;
	const double WishSize = Wish.Size();
	bool bHeightChecked = false;
	double BestGap = 1e9;
	FTWHit Best;
	FVector BestNormal = FVector::ZeroVector;
	for (const double Sign : { 1.0, -1.0 })
	{
		const FVector Side = FVector(-Travel.Y, Travel.X, 0.0) * Sign;
		constexpr double Probe = 14.0;
		FTWHit Hit;
		if (!World.SweepSphere(Center(), Center() + Side * (Cfg.CapsuleRadius + Cfg.WallReach + 12.0 - Probe), Probe, Hit) || Hit.bStartPenetrating
			|| FMath::Abs(Hit.Normal.Z) >= TWMvWallSlope || (Hit.Flags & (ETWSurfaceFlags::NoWallRun | ETWSurfaceFlags::Enemy)) != 0)
		{
			continue;
		}
		const FVector Rough = TWMvFlat(Hit.Normal, -Side);
		FTWHit Wall;
		double Gap = 0.0;
		if (!ProbeWall(Rough, Cfg.WallReach, World, Wall, Gap))
		{
			continue;
		}
		const FVector Normal = TWMvFlat(Wall.Normal, Rough);
		const double Into = -FVector::DotProduct(Flat, Normal);
		const double WishInto = -FVector::DotProduct(Wish, Normal);
		// 寄っていく意志があるときだけ遠くの壁に吸い付く
		const bool bLeaning = Into > Speed * 0.06 || WishInto > 0.2;
		if (Gap > (bLeaning ? Cfg.WallReach : Cfg.WallReach - Cfg.CapsuleRadius) || Gap >= BestGap)
		{
			continue;
		}
		// 真正面は駆け上がりの担当。離れていく最中や、同じ壁への即時の戻りも受け付けない
		const FVector Tangent = Flat + Normal * Into;
		const double TangentSpeed = Tangent.Size();
		const FVector Along = TWMvUnit(Tangent, Travel);
		if (Into > Speed * TWMvClimbCos || Into < -150.0 || WishInto < -0.5 || FVector::DotProduct(Wish, Along) < -0.4)
		{
			continue;
		}
		const bool bPushed = WishSize > 0.3 && FVector::DotProduct(Wish, Along) > 0.3 && TangentSpeed > 110.0;
		if (TangentSpeed < Cfg.WallMinSpeed && !bPushed)
		{
			continue;
		}
		if (WallCooldown > 0.0 && FVector::DotProduct(Normal, LastWallNormal) > FMath::Cos(FMath::DegreesToRadians(25.0)))
		{
			continue;
		}
		if (!bHeightChecked)
		{
			FTWHit Below;
			if (World.LineTrace(Center(), Feet - FVector(0.0, 0.0, Cfg.WallMinHeight), Below))
			{
				return false;
			}
			bHeightChecked = true;
		}
		BestGap = Gap;
		Best = Wall;
		BestNormal = Normal;
	}
	if (BestGap > 1e8)
	{
		return false;
	}

	EndDash();
	RefillDash(false);
	if (!IsSameWall(BestNormal))
	{
		RememberWall(BestNormal);
		bWallFirst = true;
	}
	Mode = ETWMove::WallRun;
	WallNormal = BestNormal;
	WallBody = Best.Body;
	WallTravel = TWMvUnit(TWPlanar(Travel, WallNormal, Travel), Travel);
	WallSpeed = FMath::Max(FVector::DotProduct(Velocity, WallTravel), 0.8 * Cfg.WallRunSpeed);
	WallTime = 0.0;
	WallLostTime = 0.0;
	WallStuckTime = 0.0;
	WallTurnBudget = 35.0;
	WallCoyote = 0.0;
	CoyoteLeft = 0.0;
	StallTime = 0.0;
	Velocity = WallTravel * WallSpeed + FVector(0.0, 0.0, FMath::Clamp(Velocity.Z, -120.0, 380.0));
	bJumpRising = false;
	Events.bWallRunStart = true;
	return true;
}

bool FTWMover::IsSameWall(const FVector& Normal) const
{
	return bWallTop && FVector::DotProduct(Normal, WallTopNormal) > FMath::Cos(FMath::DegreesToRadians(25.0))
		&& FMath::Abs(FVector::DotProduct(Feet, Normal) - WallTopPlane) < 120.0;
}

void FTWMover::RememberWall(const FVector& Normal)
{
	bWallTop = true;
	bWallFirst = false;
	bWallKicked = false;
	WallTopZ = Feet.Z;
	WallTopNormal = Normal;
	WallTopPlane = FVector::DotProduct(Feet, Normal);
}

void FTWMover::LeaveWall(bool bCoyote)
{
	bWallFirst = false;
	Mode = ETWMove::Air;
	LastWallNormal = WallNormal;
	WallCooldown = 0.35;
	WallCoyote = bCoyote ? Cfg.CoyoteTime : 0.0;
	CoyoteLeft = 0.0;
	WallBody = INDEX_NONE;
	bJumpRising = false;
	bWallDone = true;
}

void FTWMover::DoWallJump(const FVector& Normal, const FVector& Wish)
{
	FVector V = WallTravel * WallSpeed + Normal * Cfg.WallJumpOut;
	if (FVector::DotProduct(Wish, Normal) > 0.2)
	{
		// 壁と反対へ倒していれば、その向きへ軌道を寄せる
		const double Base = V.Size();
		V = (V + Wish * (0.25 * FMath::Max(WallSpeed, Cfg.WallJumpOut))).GetClampedToMaxSize(FMath::Max(Base, FMath::Min(Base + 60.0, 1300.0)));
	}
	// 同じ壁を蹴り続けて登れないよう、2 回目からは最初の蹴りで届いた高さまでしか上がらない。横へは走り続けられる
	if (!IsSameWall(Normal))
	{
		RememberWall(Normal);
	}
	V.Z = Cfg.WallJumpUp;
	if (bWallKicked)
	{
		V.Z = FMath::Min(FMath::Sqrt(2.0 * AirGravity() * FMath::Max(WallTopZ + 15.0 - Feet.Z, 0.0)), Cfg.WallJumpUp);
	}
	else
	{
		WallTopZ = FMath::Max(WallTopZ, Feet.Z + Cfg.WallJumpUp * Cfg.WallJumpUp / (2.0 * AirGravity()));
	}
	bWallKicked = true;
	WallTopNormal = Normal;
	WallTopPlane = FVector::DotProduct(Feet, Normal);
	const FVector Kept = WallNormal;
	WallNormal = Normal;
	LeaveWall(false);
	WallNormal = Kept;
	Velocity = V.GetClampedToMaxSize(Cfg.MaxSpeed);
	JumpLeft = 0.0;
	bJumpRising = true;
	Events.bWallJump = true;
}

void FTWMover::TickWallRun(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World)
{
	const FVector Wish = WishDir(In);
	WallTime += Dt;
	// 触れた瞬間に溜まっていたジャンプで、走り出す前に離れてしまわないようにする
	if (JumpLeft > 0.0 && WallTime >= 0.08)
	{
		DoWallJump(WallNormal, Wish);
		TickAir(Dt, In, World);
		return;
	}
	if (WallTime < 0.08 && JumpLeft > 0.0)
	{
		JumpLeft = FMath::Max(JumpLeft, 0.09);
	}

	FTWHit Wall;
	double Gap = TWMvWallGap;
	bool bWall = ProbeWall(WallNormal, Cfg.WallReach, World, Wall, Gap);
	if (bWall)
	{
		const FVector Normal = TWMvFlat(Wall.Normal, WallNormal);
		const double Angle = FMath::RadiansToDegrees(FMath::Acos(FMath::Clamp(FVector::DotProduct(Normal, WallNormal), -1.0, 1.0)));
		const bool bConvex = FVector::DotProduct(Normal, WallTravel) > 0.0;
		if (Angle > (bConvex ? WallTurnBudget : 50.0))
		{
			bWall = false;
		}
		else
		{
			WallTurnBudget -= bConvex ? Angle : 0.0;
			WallNormal = Normal;
			WallBody = Wall.Body;
			WallTravel = TWMvFlat(TWPlanar(WallTravel, WallNormal, WallTravel), WallTravel);
		}
	}
	WallLostTime = bWall ? 0.0 : WallLostTime + Dt;
	if (WallLostTime > 0.12 || WallTime > Cfg.WallRunTime || WallSpeed < 200.0 || FVector::DotProduct(Wish, WallTravel) < -0.4)
	{
		LeaveWall(true);
		TickAir(Dt, In, World);
		return;
	}
	if (MantleLock <= 0.0 && FVector::DotProduct(Wish, WallNormal) < -0.75 && TryMantle(-WallNormal, FMath::Max(Gap, 0.0) + 8.0, Cfg.MantleMaxHeight, World))
	{
		TickMantle(Dt, World);
		return;
	}

	// --- 速さと重力。引いているフックは壁に沿った向きにだけ効く
	const FVector BodyVel = WallBody != INDEX_NONE ? World.BodyVelocityAt(WallBody, Wall.Point) : FVector::ZeroVector;
	WallSpeed += FMath::Clamp(Cfg.WallRunSpeed - WallSpeed, -260.0 * Dt, 900.0 * Dt);
	double Rise = Velocity.Z - BodyVel.Z;
	if (WallTime <= Dt * 1.5)
	{
		// 走り始めの一蹴り。TryStartWallRun が上下の速さを丸めた直後に一度だけ足す
		Rise += 150.0;
	}
	double RiseBefore = Rise;
	Rise -= AirGravity() * FMath::Lerp(Cfg.WallGravityStart, Cfg.WallGravityEnd, FMath::Clamp(WallTime / Cfg.WallRunTime, 0.0, 1.0)) * Dt;
	FVector PullDir = FVector::ZeroVector;
	const double Pull = HookPull(In, PullDir);
	if (Pull > 0.05)
	{
		const double Along = FVector::DotProduct(PullDir, WallTravel) * Cfg.ReelAccel * Pull * Dt;
		if (WallSpeed < Cfg.ReelMaxSpeed || Along < 0.0)
		{
			WallSpeed += Along;
		}
		Rise = FMath::Min(Rise + PullDir.Z * Cfg.ReelAccel * Pull * Dt, FMath::Max(Rise, 900.0));
	}
	else if (!bWallFirst && IsSameWall(WallNormal))
	{
		const double Limit = FMath::Sqrt(2.0 * AirGravity() * FMath::Max(WallCeiling() - Feet.Z, 0.0));
		Rise = FMath::Min(Rise, Limit);
		RiseBefore = FMath::Min(RiseBefore, Limit);
	}

	// --- 壁との隙間を 6 cm に保ちながら進む
	const double Push = bWall ? FMath::Clamp((TWMvWallGap - Gap) * 14.0, -280.0, 220.0) : 0.0;
	const FVector Before = Feet;
	FTWHit First;
	const bool bHit = MoveAndSlide((WallTravel * WallSpeed + WallNormal * Push + FVector(0.0, 0.0, (Rise + RiseBefore) * 0.5)) * Dt, World, &First, false);
	WallTopZ = bWallFirst ? FMath::Max(WallTopZ, Feet.Z) : WallTopZ;
	const double Progress = FVector::DotProduct(Feet - Before, WallTravel);
	Velocity = BodyVel + WallTravel * WallSpeed + FVector(0.0, 0.0, Rise);
	if (bHit)
	{
		if (First.Normal.Z < -0.4)
		{
			Velocity.Z = FMath::Min(Velocity.Z, BodyVel.Z);
		}
		const bool bAhead = FVector::DotProduct(TWMvFlat(First.Normal, FVector::ZeroVector), WallTravel) < -0.64 && FMath::Abs(First.Normal.Z) < 0.7;
		if (bAhead && MantleLock <= 0.0 && TryMantle(WallTravel, 20.0, Cfg.MantleMaxHeight, World))
		{
			return;
		}
		WallStuckTime = Progress < WallSpeed * Dt * 0.4 ? WallStuckTime + Dt : 0.0;
		if (WallStuckTime > 0.04)
		{
			// 入隅に突き当たった。勢いを残したまま離し、正面の壁は駆け上がりに任せる
			LeaveWall(true);
			return;
		}
	}
	WallTurnBudget = FMath::Min(35.0, WallTurnBudget + FMath::Max(Progress, 0.0) * 0.7);
	StepAccum += FMath::Max(Progress, 0.0);
	if (StepAccum >= 115.0)
	{
		StepAccum -= 115.0;
		++Events.Footsteps;
	}

	FTWHit Ground;
	if (Rise <= 0.0 && FindGround(World, 3.0, Ground) && IsWalkable(Ground))
	{
		LeaveWall(false);
		EnterGround(Ground, -Rise, In.bCrouch, World);
	}
}

bool FTWMover::TryStartClimb(const FTWHit& Front, double Gap, const FVector& Dir, const FVector& Wish, const ITWWorldQuery& World)
{
	if (bClimbUsed || FMath::Abs(Front.Normal.Z) >= TWMvWallSlope || (Front.Flags & (ETWSurfaceFlags::NoWallRun | ETWSurfaceFlags::Enemy)) != 0)
	{
		return false;
	}
	const FVector Rough = TWMvFlat(Front.Normal, -Dir);
	const double Into = -FVector::DotProduct(Velocity, Rough);
	if (Gap > FMath::Max(7.0, Into * 0.02) || Velocity.Z > Cfg.WallClimbSpeed + 40.0 || Velocity.Z < -1300.0)
	{
		return false;
	}
	FTWHit Wall;
	double WallGap = 0.0;
	if (!ProbeWall(Rough, Gap + 14.0, World, Wall, WallGap))
	{
		return false;
	}
	const FVector Normal = TWMvFlat(Wall.Normal, Rough);
	if (-FVector::DotProduct(Dir, Normal) < TWMvClimbCos || (-FVector::DotProduct(Wish, Normal) < 0.3 && Into < 200.0)
		|| (WallCooldown > 0.0 && FVector::DotProduct(Normal, LastWallNormal) > FMath::Cos(FMath::DegreesToRadians(25.0))))
	{
		return false;
	}
	Mode = ETWMove::WallClimb;
	WallNormal = Normal;
	WallBody = Wall.Body;
	WallTravel = FVector(-Normal.Y, Normal.X, 0.0);
	WallSpeed = 0.0;
	WallTime = 0.0;
	WallLostTime = 0.0;
	WallCoyote = 0.0;
	CoyoteLeft = 0.0;
	StallTime = 0.0;
	bClimbUsed = true;
	bJumpRising = false;
	return true;
}

void FTWMover::TickWallClimb(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World)
{
	const FVector Wish = WishDir(In);
	const double Early = WallTime / Cfg.WallClimbTime;
	WallTime += Dt;
	if (JumpLeft > 0.0 && WallTime >= 0.08)
	{
		DoWallJump(WallNormal, Wish);
		TickAir(Dt, In, World);
		return;
	}
	if (JumpLeft > 0.0)
	{
		JumpLeft = FMath::Max(JumpLeft, 0.09);
	}
	if (MantleLock <= 0.0 && TryMantle(-WallNormal, 14.0, Cfg.MantleMaxHeight, World))
	{
		TickMantle(Dt, World);
		return;
	}
	FTWHit Wall;
	double Gap = 1.0;
	const bool bWall = ProbeWall(WallNormal, 30.0, World, Wall, Gap);
	WallLostTime = bWall ? 0.0 : WallLostTime + Dt;
	const double Late = WallTime / Cfg.WallClimbTime;
	const double Rise = Cfg.WallClimbSpeed * (1.0 - (Early + FMath::Min(Late, 1.0)) * 0.5);
	if (Late >= 1.0 || WallLostTime > 0.08 || FVector::DotProduct(Wish, WallNormal) > 0.4)
	{
		Velocity = FVector(0.0, 0.0, FMath::Clamp(Rise, 0.0, Cfg.WallClimbSpeed));
		LeaveWall(true);
		TickAir(Dt, In, World);
		return;
	}
	const FVector BodyVel = WallBody != INDEX_NONE ? World.BodyVelocityAt(WallBody, Feet) : FVector::ZeroVector;
	const FVector Side = TWPlanar(Wish, WallNormal, FVector::ZeroVector) * (FMath::Abs(FVector::DotProduct(Wish, WallTravel)) * 140.0);
	const FVector Climb = FVector(0.0, 0.0, Rise) + TWHorizontal(Side);
	const FVector Before = Feet;
	FTWHit First;
	const bool bHit = MoveAndSlide((Climb + WallNormal * FMath::Clamp((2.0 - Gap) * 10.0, -200.0, 100.0)) * Dt, World, &First, false);
	Velocity = BodyVel + Climb;
	if (bHit && First.Normal.Z < -0.4)
	{
		Velocity.Z = FMath::Min(0.0, BodyVel.Z);
		LeaveWall(true);
	}
	StepAccum += FMath::Max(0.0, Feet.Z - Before.Z);
	if (StepAccum >= 115.0)
	{
		StepAccum -= 115.0;
		++Events.Footsteps;
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 乗り越え
// ---------------------------------------------------------------------------------------------------------------------

bool FTWMover::TryMantle(const FVector& Dir, double Reach, double MaxTop, const ITWWorldQuery& World)
{
	// 地上では、歩いて上れる高さの物を無視できるよう裾を持ち上げて探す
	const bool bOnFoot = IsGrounded();
	const double Lift = bOnFoot ? Cfg.StepHeight - 3.0 : 0.0;
	const double Half = FMath::Max(Cfg.CapsuleRadius, CapHalf - Lift * 0.5);
	const FVector From = Feet + FVector(0.0, 0.0, Lift + Half);
	FTWHit Front;
	if (!World.SweepCapsule(From, From + Dir * Reach, Cfg.CapsuleRadius, Half, Front) || Front.bStartPenetrating)
	{
		return false;
	}
	return MantleOnto(Dir, Front, Front.Time * Reach, bOnFoot ? Cfg.StepHeight : 3.0, MaxTop, World);
}

bool FTWMover::MantleOnto(const FVector& Dir, const FTWHit& Front, double Gap, double MinTop, double MaxTop, const ITWWorldQuery& World)
{
	if ((Front.Flags & ETWSurfaceFlags::Enemy) != 0)
	{
		return false;
	}
	FVector Face = Front.Normal;
	if (Face.Z > 0.5)
	{
		// 角に触れただけなのか、坂なのかを見分ける。坂なら乗り越えではなく歩く
		const FVector P = Front.Point - FVector(0.0, 0.0, 3.0);
		FTWHit Side;
		if (!World.LineTrace(P - Dir * 12.0, P + Dir * 12.0, Side) || Side.bStartPenetrating || Side.Normal.Z > 0.5)
		{
			return false;
		}
		Face = Side.Normal;
	}
	const FVector FaceDir = TWMvFlat(Face, -Dir);
	if (-FVector::DotProduct(FaceDir, Dir) < 0.62)
	{
		return false;
	}
	const FVector Rel = IsGrounded() ? Velocity - GroundVel : Velocity;
	const double Toward = FVector::DotProduct(Rel, Dir);
	const FVector Edge(Front.Point.X, Front.Point.Y, Feet.Z);
	bool bAnyTop = false;
	for (const double Inset : { 6.0, 24.0 })
	{
		// 上から順に、上向きの面を探す。壁の中から始まった線は無効なので、窓のような低い開口も見つかる
		for (double Start = MaxTop + 2.0; Start > MinTop; Start -= 40.0)
		{
			const FVector P = Edge - FaceDir * Inset;
			FTWHit Top;
			if (!World.LineTrace(P + FVector(0.0, 0.0, Start), P + FVector(0.0, 0.0, MinTop - 0.5), Top))
			{
				break;
			}
			if (Top.bStartPenetrating)
			{
				continue;
			}
			const double Height = Top.Point.Z - Feet.Z;
			if (Top.Normal.Z < 0.6 || Height > MaxTop || Height < MinTop || (Top.Flags & ETWSurfaceFlags::Enemy) != 0)
			{
				continue;
			}
			bAnyTop = true;
			FTWHit Tread;
			if (IsGrounded() && Height < 2.0 * Cfg.StepHeight && World.LineTrace(Edge + FaceDir * 4.0 + FVector(0.0, 0.0, Height), Edge + FaceDir * 4.0, Tread)
				&& !Tread.bStartPenetrating && Top.Point.Z - Tread.Point.Z <= Cfg.StepHeight)
			{
				// 手前に踏み面がある。階段は足で上る
				return false;
			}
			if (!IsGrounded() && Rel.Z > 0.0 && Toward > 60.0)
			{
				// 跳んだ勢いだけで越えられるなら手を出さない
				const double T = Gap / Toward;
				if (Rel.Z * T - 0.5 * AirGravity() * T * T > Height + 4.0)
				{
					return false;
				}
			}
			if (MantleStand(Dir, FaceDir, Edge, Top, Gap, World))
			{
				return true;
			}
		}
		if (bAnyTop)
		{
			break;
		}
	}
	return false;
}

bool FTWMover::MantleStand(const FVector& Dir, const FVector& FaceDir, const FVector& Edge, const FTWHit& Top, double Gap, const ITWWorldQuery& World)
{
	const FVector Up = FVector::UpVector;
	const FVector Half(0.0, 0.0, CapHalf);
	const double R = Cfg.CapsuleRadius;
	for (const double Inset : { R + 4.0, R * 0.55, 3.0 })
	{
		// 立つ位置を上から降ろして決める
		FVector Over = Edge - FaceDir * Inset;
		Over.Z = Top.Point.Z;
		FTWHit Stand;
		bool bStand = false;
		for (const double Lift : { 28.0, 5.0 })
		{
			Stand = FTWHit();
			if (World.SweepCapsule(Over + Up * Lift + Half, Over - Up * 14.0 + Half, R, CapHalf, Stand) && !Stand.bStartPenetrating)
			{
				bStand = true;
				break;
			}
		}
		if (!bStand)
		{
			continue;
		}
		const FVector Goal = Stand.Location - Half + Up * TWMvSkin;
		RefineSurface(Stand, World);
		if (!IsWalkable(Stand) || !Fits(Goal, World))
		{
			continue;
		}
		// 壁に触れる手前まで寄りながら上がり、それから前へ。どちらの区間も体が通ることを確かめる
		const double Level = FMath::Max(Feet.Z, Goal.Z) + 1.5;
		FVector Mid = Feet + Dir * FMath::Max(0.0, Gap - 1.5);
		Mid.Z = Level;
		if (!PathClear(Feet, Mid, World))
		{
			Mid = Feet + FaceDir * 1.5;
			Mid.Z = Level;
			if (!PathClear(Feet, Mid, World))
			{
				continue;
			}
		}
		if (!PathClear(Mid, FVector(Goal.X, Goal.Y, Level), World))
		{
			continue;
		}

		EndDash();
		const FVector Rel = IsGrounded() ? Velocity - GroundVel : (Mode == ETWMove::Climb ? ClimbVelocity : Velocity);
		const FVector Flat = TWHorizontal(Rel);
		const double Entry = FMath::Max(0.0, FVector::DotProduct(Flat, Dir));
		const double Height = Goal.Z - Feet.Z;
		// 全力疾走で越えられる高さなら勢いを失わない
		const bool bVault = Height <= 45.0 || (Height <= 110.0 && Flat.Size() > Cfg.SprintSpeed * 0.8);
		const FVector Out = FVector::DotProduct(TWMvFlat(Flat, Dir), Dir) > 0.75 ? TWMvFlat(Flat, Dir) : Dir;
		MantleExit = Out * (bVault ? FMath::Max(Flat.Size(), 320.0) : FMath::Max(320.0, 0.85 * Entry));
		MantleFrom = Feet;
		MantleMid = Mid;
		MantleTo = Goal;
		MantleBody = Top.Body;
		MantleT = 0.0;
		const double Length = FVector::Dist(Feet, Mid) + FVector::Dist(Mid, Goal);
		MantleDuration = FMath::Clamp(Length / FMath::Max(Cfg.MantleSpeed, Entry), 0.18, 0.42);
		if (Mode == ETWMove::WallRun || Mode == ETWMove::WallClimb)
		{
			LeaveWall(false);
		}
		ReleaseHolds(0.4);
		for (int32 H = 0; H < 2; ++H)
		{
			// 登り切る縁に刺さっているフックは役目を終えている
			if (Hooks[H].State == ETWHookState::Attached && FVector::Dist(Hooks[H].Tip, Goal + Half) < Cfg.HookMinLength + 170.0)
			{
				DropHook(H, false);
			}
		}
		Mode = ETWMove::Mantle;
		GroundBody = INDEX_NONE;
		CoyoteLeft = 0.0;
		WallCoyote = 0.0;
		JumpLeft = 0.0;
		StallTime = 0.0;
		bJumpRising = false;
		Events.bMantle = true;
		return true;
	}
	return false;
}

void FTWMover::TickMantle(double Dt, const ITWWorldQuery& World)
{
	MantleT = FMath::Min(1.0, MantleT + Dt / MantleDuration);
	const double S = FMath::Lerp(MantleT, MantleT * MantleT * (3.0 - 2.0 * MantleT), 0.6);
	const double First = FVector::Dist(MantleFrom, MantleMid);
	const double Second = FVector::Dist(MantleMid, MantleTo);
	const double D = S * (First + Second);
	const FVector Target = D < First ? MantleFrom + (MantleMid - MantleFrom) * (D / First) : MantleMid + (MantleTo - MantleMid) * (Second > 1e-6 ? FMath::Min(1.0, (D - First) / Second) : 1.0);
	const FVector Before = Feet;
	MoveAndSlide(Target - Feet, World, nullptr, false);
	Velocity = ((Feet - Before) / Dt).GetClampedToMaxSize(Cfg.MaxSpeed);

	if (FVector::DistSquared(Target, Feet) > 15.0 * 15.0)
	{
		// 途中で何かが塞いだ
		Mode = ETWMove::Air;
		MantleLock = 0.3;
		Velocity = MantleExit * 0.3;
		return;
	}
	if (MantleT < 1.0)
	{
		return;
	}
	Velocity = MantleExit;
	if (MantleBody != INDEX_NONE && World.IsBodyValid(MantleBody))
	{
		Velocity += World.BodyVelocityAt(MantleBody, Feet);
	}
	Mode = ETWMove::Air;
	bClimbUsed = false;
	bWallTop = false;
	MantleLock = 0.04;
	GroundVel = FVector::ZeroVector;
	FTWHit Ground;
	if (FindGround(World, 14.0, Ground) && IsWalkable(Ground))
	{
		EnterGround(Ground, 0.0, false, World);
	}
	else
	{
		CoyoteLeft = Cfg.CoyoteTime;
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 手で登る
// ---------------------------------------------------------------------------------------------------------------------

bool FTWMover::TryGrab(int32 Hand, const FTWMoveInput& In, const ITWWorldQuery& World)
{
	const FTWHandInput& Input = In.Hands[Hand];
	if (!Input.bTracked || !Input.bGrip || !Input.bCanClimb || HoldLock[Hand] > 0.0)
	{
		return false;
	}
	// 走っている最中に拳が縁をかすめただけで止まらないよう、地上では握り直しを求める
	if (IsGrounded() && (bPrevGrip[Hand] || !bFirstStep))
	{
		return false;
	}
	const FVector P = HandPos(Hand, In);
	if (FVector::DistSquared(P, Center()) > FMath::Square(CapHalf + 130.0))
	{
		return false;
	}
	FTWHit Hit;
	if (!World.SweepSphere(P, P, Cfg.GrabRadius, Hit) || !Hit.bStartPenetrating || (Hit.Flags & ETWSurfaceFlags::Enemy) != 0)
	{
		return false;
	}
	int32 Body = Hit.Body;
	bool bHold = (Hit.Flags & ETWSurfaceFlags::Climb) != 0;
	if (!bHold && Hit.Normal.Z > 0.7)
	{
		// 上面に手を置いた。体の側で床が途切れていれば縁
		const FVector Back = TWMvFlat(Center() - Hit.Point, FVector::ZeroVector);
		const FVector Q = Hit.Point + Back * 25.0;
		FTWHit Down;
		bHold = !Back.IsZero() && (!World.LineTrace(Q + FVector(0.0, 0.0, 6.0), Q - FVector(0.0, 0.0, 30.0), Down) || Down.Normal.Z < 0.5)
			&& Hit.Point.Z > Feet.Z + 25.0;
	}
	else if (!bHold && Hit.Normal.Z > -0.6)
	{
		// 側面に触れた。すぐ上・すぐ奥に上向きの面があれば縁
		const FVector Behind = -TWMvFlat(Hit.Normal, TWMvFlat(P - Center(), FVector::ForwardVector));
		for (const double Inset : { 4.0, 14.0, 24.0 })
		{
			const FVector Q = Hit.Point + Behind * Inset;
			FTWHit Top;
			if (World.LineTrace(Q + FVector(0.0, 0.0, 22.5), Q - FVector(0.0, 0.0, 3.0), Top) && !Top.bStartPenetrating && Top.Normal.Z > 0.7)
			{
				bHold = true;
				Body = Top.Body;
				break;
			}
		}
	}
	if (!bHold)
	{
		return false;
	}
	bHandHold[Hand] = true;
	HoldPoint[Hand] = P;
	HoldBody[Hand] = Body;
	HoldLocal[Hand] = Body != INDEX_NONE ? World.WorldToBody(Body, P) : P;
	HoldHeight[Hand] = P.Z - Chest().Z;
	Events.bGrabbed[Hand] = true;
	return true;
}

void FTWMover::ReleaseHolds(double Lock)
{
	for (int32 H = 0; H < 2; ++H)
	{
		if (bHandHold[H])
		{
			bHandHold[H] = false;
			HoldLock[H] = Lock;
		}
		HoldBody[H] = INDEX_NONE;
	}
}

void FTWMover::TickClimb(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World)
{
	const FVector Wish = WishDir(In);
	FVector BodyVel = FVector::ZeroVector;
	FVector Want = FVector::ZeroVector;
	FVector HoldDir = FVector::ZeroVector;
	int32 Num = 0;
	bool bPulledDown = false;
	for (int32 H = 0; H < 2; ++H)
	{
		if (!bHandHold[H])
		{
			continue;
		}
		const FTWHandInput& Hand = In.Hands[H];
		if (HoldBody[H] != INDEX_NONE)
		{
			if (World.IsBodyValid(HoldBody[H]))
			{
				HoldPoint[H] = World.BodyToWorld(HoldBody[H], HoldLocal[H]);
				BodyVel = World.BodyVelocityAt(HoldBody[H], HoldPoint[H]);
			}
			else
			{
				bHandHold[H] = false;
				HoldBody[H] = INDEX_NONE;
				continue;
			}
		}
		const FVector P = HandPos(H, In);
		if (!Hand.bTracked || !Hand.bGrip || !Hand.bCanClimb || FVector::DistSquared(P, HoldPoint[H]) > 70.0 * 70.0)
		{
			bHandHold[H] = false;
			HoldBody[H] = INDEX_NONE;
			HoldLock[H] = 0.12;
			continue;
		}
		const double Height = P.Z - Chest().Z;
		bPulledDown |= Height < 0.0 && Height < HoldHeight[H] - 8.0;
		Want += HoldPoint[H] - P;
		HoldDir += TWHorizontal(HoldPoint[H] - Center());
		++Num;
	}

	const bool bJump = JumpLeft > 0.0 && Num > 0;
	if (Num == 0 || bJump)
	{
		// 体を振った勢いで飛び出す
		Velocity = BodyVel + (ClimbVelocity - BodyVel).GetClampedToMaxSize(Cfg.MaxFling);
		if (bJump)
		{
			Velocity.Z = FMath::Max(Velocity.Z, BodyVel.Z) * 0.35 + Cfg.JumpSpeed;
			Velocity += Wish * 300.0;
			ReleaseHolds(0.35);
			JumpLeft = 0.0;
			bJumpRising = true;
			Events.bJumped = true;
		}
		Mode = ETWMove::Air;
		CoyoteLeft = 0.0;
		StallTime = 0.0;
		TickAir(Dt, In, World);
		return;
	}

	Want /= static_cast<double>(Num);
	MoveAndSlide(Want, World, nullptr, false);
	Velocity = ClimbVelocity;
	if (MantleLock <= 0.0 && (bPulledDown || Wish.Size() > 0.6))
	{
		const FVector Dir = HoldDir.SizeSquared() > 25.0 ? TWMvFlat(HoldDir, FVector::ForwardVector)
			: TWMvFlat(FVector(FMath::Cos(FMath::DegreesToRadians(In.ViewYaw)), FMath::Sin(FMath::DegreesToRadians(In.ViewYaw)), 0.0), FVector::ForwardVector);
		if (bPulledDown || FVector::DotProduct(Wish, Dir) > 0.5)
		{
			TryMantle(Dir, 45.0, Cfg.MantleMaxHeight, World);
		}
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// フックショット
// ---------------------------------------------------------------------------------------------------------------------

bool FTWMover::FindHookTarget(const FVector& Origin, const FVector& Dir, const ITWWorldQuery& World, FVector& OutPoint, bool& bOutAssisted) const
{
	OutPoint = Origin;
	bOutAssisted = false;
	const FVector Aim = TWMvUnit(Dir, FVector::ZeroVector);
	if (Aim.IsZero() || Origin.ContainsNaN())
	{
		return false;
	}

	// 1) 輪金具。角度の近い順に、見えているものを選ぶ
	double Tried = -1.0;
	for (int32 Attempt = 0; Attempt < 4; ++Attempt)
	{
		double Best = 1.0;
		FVector BestPoint = FVector::ZeroVector;
		bool bFound = false;
		for (const FVector& P : HookPoints)
		{
			const FVector To = P - Origin;
			const double D = To.Size();
			if (!(D > 60.0 && D < Cfg.HookRange))
			{
				continue;
			}
			const double Allowed = Cfg.AssistAngle * (D < 1200.0 ? FMath::Lerp(1.5, 1.0, D / 1200.0) : 1.0);
			const double Score = FMath::RadiansToDegrees(FMath::Acos(FMath::Clamp(FVector::DotProduct(To, Aim) / D, -1.0, 1.0))) / Allowed;
			if (Score < Best && Score > Tried)
			{
				Best = Score;
				BestPoint = P;
				bFound = true;
			}
		}
		if (!bFound)
		{
			break;
		}
		Tried = Best;
		FTWHit Hit;
		const bool bHit = World.LineTrace(Origin, BestPoint, Hit);
		if (!bHit || (!Hit.bStartPenetrating && (Hit.Flags & ETWSurfaceFlags::NoHook) == 0 && FVector::Dist(Hit.Point, BestPoint) < 40.0))
		{
			OutPoint = BestPoint;
			bOutAssisted = true;
			return true;
		}
	}

	// 2) 真っ直ぐ
	FTWHit Direct;
	if (World.LineTrace(Origin, Origin + Aim * Cfg.HookRange, Direct))
	{
		if (Direct.bStartPenetrating)
		{
			return false;
		}
		if ((Direct.Flags & ETWSurfaceFlags::NoHook) == 0)
		{
			OutPoint = Direct.Point;
			return true;
		}
	}

	// 3) 縁をかすめたときの救済。手元の近くでは角度が開きすぎるので離れた所から始める
	const FVector From = Origin + Aim * 150.0;
	for (const double Radius : { FMath::Min(25.0, Cfg.AssistRadius), Cfg.AssistRadius })
	{
		FTWHit Hit;
		if (Radius <= 0.0 || !World.SweepSphere(From, Origin + Aim * Cfg.HookRange, Radius, Hit) || Hit.bStartPenetrating || (Hit.Flags & ETWSurfaceFlags::NoHook) != 0)
		{
			continue;
		}
		const FVector To = Hit.Point - Origin;
		const double D = To.Size();
		FTWHit See;
		if (D > 60.0 && D <= Cfg.HookRange && FVector::DotProduct(To, Aim) > D * 0.978
			&& (!World.LineTrace(Origin, Hit.Point, See) || (!See.bStartPenetrating && (See.Flags & ETWSurfaceFlags::NoHook) == 0 && FVector::Dist(See.Point, Hit.Point) < 40.0)))
		{
			OutPoint = Hit.Point;
			bOutAssisted = true;
			return true;
		}
	}
	return false;
}

void FTWMover::FireHook(int32 Hand, const FTWMoveInput& In, const ITWWorldQuery& World)
{
	FTWHook& Hook = Hooks[Hand];
	const FVector Origin = In.Hands[Hand].AimOrigin + (Feet - TickFeet - RoomMoved);
	Hook = FTWHook();
	Hook.State = ETWHookState::Flying;
	Hook.Tip = Origin;
	Hook.Dir = TWMvUnit(In.Hands[Hand].AimDir, FVector::ForwardVector);
	HookAimDist[Hand] = 0.0;
	HookBlocked[Hand] = 0.0;
	Events.bHookFired[Hand] = true;

	// 手だけが薄い壁の向こうへ出ているときに、壁越しに撃てないようにする
	FTWHit Block;
	const FVector Head = Feet + FVector(0.0, 0.0, FMath::Min(Eye - 8.0, 2.0 * CapHalf - 8.0));
	if (World.LineTrace(Head, Origin, Block))
	{
		DropHook(Hand, true);
		return;
	}
	FVector Point = FVector::ZeroVector;
	bool bAssisted = false;
	if (FindHookTarget(Origin, Hook.Dir, World, Point, bAssisted))
	{
		const double D = FVector::Dist(Origin, Point);
		if (D > 1.0)
		{
			Hook.Dir = (Point - Origin) / D;
			HookAim[Hand] = Point;
			HookAimDist[Hand] = D;
		}
	}
}

void FTWMover::AttachHook(int32 Hand, const FTWHit& Hit, const FTWMoveInput& In, const ITWWorldQuery& World)
{
	FTWHook& Hook = Hooks[Hand];
	Hook.State = ETWHookState::Attached;
	Hook.Tip = Hit.Point;
	Hook.Normal = Hit.Normal;
	Hook.Body = Hit.Body;
	Hook.Surface = Hit.Surface;
	Hook.Local = Hit.Body != INDEX_NONE ? World.WorldToBody(Hit.Body, Hit.Point) : Hit.Point;
	// 力は胸に掛かるので、手より胸が遠いときに急に引き戻されないよう長いほうを取る
	const double FromHand = FVector::Dist(Hit.Point, In.Hands[Hand].AimOrigin + (Feet - TickFeet - RoomMoved));
	EndDash();
	RefillDash(true);
	Hook.Length = FMath::Max3(FromHand, FVector::Dist(Hit.Point, Chest()), Cfg.HookMinLength);
	HookBlocked[Hand] = 0.0;
	bClimbUsed = false;
	bWallTop = false;
	Events.bHookAttached[Hand] = true;
}

void FTWMover::DropHook(int32 Hand, bool bMissed)
{
	FTWHook& Hook = Hooks[Hand];
	if (Hook.State != ETWHookState::Attached && Hook.State != ETWHookState::Flying)
	{
		return;
	}
	Hook.State = ETWHookState::Returning;
	Hook.Body = INDEX_NONE;
	Hook.Length = 0.0;
	Hook.Tension = 0.0;
	HookReturn[Hand] = 0.18;
	HookAimDist[Hand] = 0.0;
	if (bMissed)
	{
		Events.bHookMissed[Hand] = true;
	}
	else
	{
		Events.bHookReleased[Hand] = true;
	}
}

void FTWMover::TickHooks(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World)
{
	for (int32 H = 0; H < 2; ++H)
	{
		FTWHook& Hook = Hooks[H];
		const FTWHandInput& Hand = In.Hands[H];
		if (bFirstStep)
		{
			if (Hand.bHookPressed && Hand.bTracked && Mode != ETWMove::Zip)
			{
				bHookQueued[H] = true;
			}
			else if (!Hand.bHookHeld)
			{
				bHookQueued[H] = false;
				ReleaseHook(H);
			}
		}
		if (Hook.State == ETWHookState::Idle && bHookQueued[H])
		{
			bHookQueued[H] = false;
			FireHook(H, In, World);
		}

		if (Hook.State == ETWHookState::Returning)
		{
			const FVector Home = Hand.AimOrigin + (Feet - TickFeet - RoomMoved);
			Hook.Tip += (Home - Hook.Tip) * FMath::Clamp(Dt / FMath::Max(HookReturn[H], Dt), 0.0, 1.0);
			HookReturn[H] -= Dt;
			if (HookReturn[H] <= 1e-9)
			{
				Hook.State = ETWHookState::Idle;
			}
		}
		else if (Hook.State == ETWHookState::Flying)
		{
			const bool bAimed = HookAimDist[H] > 0.0;
			const double Left = (bAimed ? HookAimDist[H] : Cfg.HookRange) - Hook.Travel;
			const double Length = FMath::Min(Cfg.HookSpeed * Dt, Left);
			FTWHit Hit;
			// 的の面は、誤差でここでは当たらないことがある。その場合は下の処理が受け持つ
			if (World.LineTrace(Hook.Tip, Hook.Tip + Hook.Dir * Length, Hit))
			{
				if (Hit.bStartPenetrating || (Hit.Flags & ETWSurfaceFlags::NoHook) != 0)
				{
					DropHook(H, true);
				}
				else
				{
					AttachHook(H, Hit, In, World);
				}
			}
			else
			{
				Hook.Tip += Hook.Dir * Length;
				Hook.Travel += Length;
				if (Length >= Left - 1e-6)
				{
					FTWHit Near;
					if (!bAimed)
					{
						DropHook(H, true);
					}
					else if (World.LineTrace(Hook.Tip - Hook.Dir * 2.0, Hook.Tip + Hook.Dir * 45.0, Near) || World.SweepSphere(Hook.Tip, Hook.Tip, 14.0, Near))
					{
						Near.Point = HookAim[H];
						if ((Near.Flags & ETWSurfaceFlags::NoHook) != 0)
						{
							DropHook(H, true);
						}
						else
						{
							AttachHook(H, Near, In, World);
						}
					}
					else if (HookPoints.ContainsByPredicate([&](const FVector& P) { return FVector::DistSquared(P, HookAim[H]) < 1.0; }))
					{
						// 当たり判定の無い輪金具
						Near.Point = HookAim[H];
						Near.Normal = -Hook.Dir;
						Near.Surface = ETWSurface::Metal;
						AttachHook(H, Near, In, World);
					}
					else
					{
						// 飛んでいる間に的が動いて居なくなった
						DropHook(H, true);
					}
				}
			}
		}
		else if (Hook.State == ETWHookState::Attached && bFirstStep)
		{
			if (Hook.Body != INDEX_NONE)
			{
				if (!World.IsBodyValid(Hook.Body))
				{
					DropHook(H, false);
					continue;
				}
				Hook.Tip = World.BodyToWorld(Hook.Body, Hook.Local);
			}
			const FVector From = Hand.bTracked ? HandPos(H, In) : Chest();
			FTWHit Block;
			const bool bBlocked = World.LineTrace(From, Hook.Tip, Block) && FVector::Dist(Block.Point, Hook.Tip) > 200.0;
			HookBlocked[H] = bBlocked ? HookBlocked[H] + TickDt : 0.0;
			const double D = FVector::Dist(Chest(), Hook.Tip);
			if (HookBlocked[H] > 0.6 || Hook.Tip.ContainsNaN() || D > Cfg.HookRange * 1.3)
			{
				DropHook(H, false);
				continue;
			}
			if (Mode != ETWMove::Air && !IsGrounded())
			{
				// 手や足で体を支えている間は綱を繰り出しておく。離れた瞬間に引き戻されない
				Hook.Length = FMath::Max(Hook.Length, D);
			}

			// 腕を引く動作
			const FVector N = TWMvUnit(Hook.Tip - From, FVector::ZeroVector);
			if (Hook.YankCooldown <= 0.0 && Hand.bTracked && -FVector::DotProduct(HandVel[H], N) > Cfg.YankHandSpeed && (Mode == ETWMove::Air || IsGrounded()))
			{
				Velocity += TWMvUnit(Hook.Tip - Chest(), FVector::ZeroVector) * Cfg.YankBoost;
				Hook.YankCooldown = 0.7;
				Events.bYank[H] = true;
				if (IsGrounded() && FVector::DotProduct(Velocity - GroundVel, GroundNormal) > 40.0)
				{
					LeaveGround(false);
				}
			}
			const double Speed = Velocity.Size();
			const double Load = FMath::Max(Hand.Reel * 0.55 + Speed / Cfg.ReelMaxSpeed * 0.45 * Hand.Reel, bRopeTaut ? (Speed * Speed / FMath::Max(Hook.Length, 100.0) + Cfg.Gravity) / (4.0 * Cfg.Gravity) : 0.0);
			Hook.Tension += (FMath::Clamp(Load, 0.0, 1.0) - Hook.Tension) * TWExpAlpha(18.0, TickDt);
		}
	}
}

double FTWMover::HookPull(const FTWMoveInput& In, FVector& OutDir) const
{
	FVector Sum = FVector::ZeroVector;
	double Strongest = 0.0;
	const FVector C = Chest();
	for (int32 H = 0; H < 2; ++H)
	{
		const FVector To = Hooks[H].Tip - C;
		const double D = To.Size();
		if (Hooks[H].State == ETWHookState::Attached && D > Cfg.HookMinLength)
		{
			// 根元に近づくほど力を抜き、行き過ぎずにぶら下がる
			const double Amount = In.Hands[H].Reel * FMath::Min(1.0, (D - Cfg.HookMinLength) / 60.0);
			Sum += To * (Amount / D);
			Strongest = FMath::Max(Strongest, Amount);
		}
	}
	OutDir = TWMvUnit(Sum, FVector::ZeroVector);
	return OutDir.IsZero() ? 0.0 : Strongest;
}

void FTWMover::ApplyHooks(double Dt, const FTWMoveInput& In, const FVector& Wish, const ITWWorldQuery& World, double& InOutGravityScale)
{
	const FVector C = Chest();
	FVector Sum = FVector::ZeroVector;
	FVector Axis = FVector::ZeroVector;
	double MaxPull = 0.0;
	double MaxReel = 0.0;
	for (int32 H = 0; H < 2; ++H)
	{
		FTWHook& Hook = Hooks[H];
		if (Hook.State != ETWHookState::Attached)
		{
			continue;
		}
		const FVector To = Hook.Tip - C;
		const double D = To.Size();
		if (D < 1.0)
		{
			continue;
		}
		const FVector N = To / D;
		const FVector TipVel = Hook.Body != INDEX_NONE ? World.BodyVelocityAt(Hook.Body, Hook.Tip) : FVector::ZeroVector;
		const double Reel = In.Hands[H].Reel;
		Axis += N;
		MaxReel = FMath::Max(MaxReel, Reel);
		if (Reel <= 0.0)
		{
			continue;
		}
		Hook.Length = FMath::Min(Hook.Length, FMath::Max(D, Cfg.HookMinLength));
		const double Near = FMath::Clamp((D - Cfg.HookMinLength) / 60.0, 0.0, 1.0);
		const double Amount = Reel * Near;
		MaxPull = FMath::Max(MaxPull, Amount);

		// 引き寄せる速さの上限。最後の数 m は手前で緩め、壁に叩きつけられないようにする
		const double Limit = FMath::Min(Cfg.ReelMaxSpeed, 700.0 + FMath::Sqrt(2.0 * 7500.0 * FMath::Max(0.0, D - Cfg.HookMinLength)));
		const FVector Rel = Velocity - TipVel;
		const double Toward = FVector::DotProduct(Rel, N);
		if (Toward < Limit)
		{
			Sum += N * FMath::Min(Cfg.ReelAccel * Amount * Dt, Limit - Toward);
		}
		else if (Limit < Cfg.ReelMaxSpeed)
		{
			Velocity -= N * FMath::Min(Toward - Limit, 9000.0 * Reel * Dt);
		}
		// 横揺れを減らして狙った所へ届かせる。根元では揺れを止めてぶら下がる
		const FVector Lateral = Rel - N * Toward;
		const double Settle = FMath::Lerp(4.5, 0.4, FMath::Clamp((D - Cfg.HookMinLength) / 700.0, 0.0, 1.0)) * Reel;
		Velocity -= Lateral * TWExpAlpha(Settle, Dt);
		Velocity -= N * (FVector::DotProduct(Velocity - TipVel, N) * TWExpAlpha(6.0 * (1.0 - Near) * Reel, Dt));
	}
	if (!Sum.IsZero())
	{
		// 根元へ回り込みながら巻くと横の速さまで増え続けるので、全体の速さも同じ上限で抑える
		const double Before = Velocity.Size();
		Velocity = (Velocity + Sum.GetClampedToMaxSize(Cfg.ReelAccel * 1.5 * Dt)).GetClampedToMaxSize(FMath::Max(Before, Cfg.ReelMaxSpeed));
	}
	InOutGravityScale *= FMath::Lerp(1.0, Cfg.ReelGravity, MaxPull);

	// --- 体を振る。綱がたるんでいる間はただの空中操作
	if (Wish.IsZero())
	{
		return;
	}
	if (!bRopeTaut && MaxReel <= 0.05)
	{
		SteerAir(Dt, Wish);
		return;
	}
	const FVector N = TWMvUnit(Axis, FVector::UpVector);
	FVector Swing = (Wish - N * FVector::DotProduct(Wish, N)) * (Cfg.SwingAccel * Dt);
	const double Speed = Velocity.Size();
	if (Speed > FMath::Min(1700.0, Cfg.MaxSpeed))
	{
		// 振り続けるだけで際限なく速くならないように、進行方向への加速だけを止める
		const FVector Travel = Velocity / Speed;
		Swing -= Travel * FMath::Max(0.0, FVector::DotProduct(Swing, Travel));
	}
	Velocity += Swing;
}

void FTWMover::ConstrainHooks(double Dt, const ITWWorldQuery& World)
{
	bRopeTaut = false;
	// 1 刻みで引き戻せる量。ふつうの振り子では 2〜3 cm しか要らず、これを超えるのは綱同士が争っているとき
	double Budget = 2000.0 * Dt;
	const bool bBoth = Hooks[0].State == ETWHookState::Attached && Hooks[1].State == ETWHookState::Attached;
	for (int32 Pass = 0; Pass < (bBoth ? 3 : 1); ++Pass)
	{
		for (int32 H = 0; H < 2; ++H)
		{
			FTWHook& Hook = Hooks[H];
			const FVector To = Hook.Tip - Chest();
			const double D = To.Size();
			if (Hook.State != ETWHookState::Attached || D < 1.0 || D <= Hook.Length)
			{
				continue;
			}
			const FVector N = To / D;
			const FVector TipVel = Hook.Body != INDEX_NONE ? World.BodyVelocityAt(Hook.Body, Hook.Tip) : FVector::ZeroVector;
			Velocity -= N * FMath::Min(0.0, FVector::DotProduct(Velocity - TipVel, N));
			const double Fix = FMath::Min(D - Hook.Length, Budget);
			Budget -= Fix;
			MoveAndSlide(N * Fix, World, nullptr, true);
			bRopeTaut = true;
		}
	}
	for (int32 H = 0; H < 2; ++H)
	{
		FTWHook& Hook = Hooks[H];
		const double Excess = Hook.State == ETWHookState::Attached ? FVector::Dist(Hook.Tip, Chest()) - Hook.Length : 0.0;
		if (Excess > 160.0)
		{
			// 地形に挟まれて綱に追いつけない
			DropHook(H, false);
		}
		else if (Excess > 1.0)
		{
			// 溜めておくと、解けた瞬間に体が飛ばされる。少しずつ繰り出して逃がす
			Hook.Length += FMath::Min(Excess, 400.0 * Dt);
		}
	}
}

bool FTWMover::TryHookMantle(const FVector& Wish, const ITWWorldQuery& World)
{
	if (MantleLock > 0.0 || Wish.Size() < 0.5)
	{
		return false;
	}
	for (int32 H = 0; H < 2; ++H)
	{
		const FVector To = Hooks[H].Tip - Chest();
		if (Hooks[H].State != ETWHookState::Attached || Hooks[H].Tip.Z < Feet.Z + 60.0 || To.Size() > Cfg.HookMinLength + 100.0)
		{
			continue;
		}
		const double Out = To.Size2D();
		const FVector Dir = Out > 15.0 ? TWMvFlat(To, FVector::ForwardVector) : TWMvFlat(Wish, FVector::ForwardVector);
		if (FVector::DotProduct(Wish, Dir) > 0.3 && TryMantle(Dir, FMath::Clamp(Out + 10.0, 15.0, 160.0), FMath::Max(Cfg.MantleMaxHeight, Chest().Z - Feet.Z + Cfg.HookMinLength + 40.0), World))
		{
			return true;
		}
	}
	return false;
}

// ---------------------------------------------------------------------------------------------------------------------
// ジップライン
// ---------------------------------------------------------------------------------------------------------------------

void FTWMover::TickZip(double Dt, const FTWMoveInput& In, const ITWWorldQuery& World)
{
	const FVector Up = FVector::UpVector;
	if (ZipPoints.Num() < 2)
	{
		StopZip(true);
		return;
	}
	const auto At = [this](double Dist, FVector& OutDir, bool& bOutEnd)
	{
		double Left = Dist;
		for (int32 I = 1; I < ZipPoints.Num(); ++I)
		{
			const double L = FVector::Dist(ZipPoints[I - 1], ZipPoints[I]);
			OutDir = (ZipPoints[I] - ZipPoints[I - 1]) / L;
			if (Left <= L)
			{
				bOutEnd = false;
				return ZipPoints[I - 1] + OutDir * Left;
			}
			Left -= L;
		}
		bOutEnd = true;
		return ZipPoints.Last();
	};

	FVector Dir = FVector::ForwardVector;
	bool bEnd = false;
	At(ZipDist, Dir, bEnd);
	const bool bLetGo = (ZipHand == 0 || ZipHand == 1) && !In.Hands[ZipHand].bGrip;
	if (JumpLeft > 0.0 || bLetGo)
	{
		Velocity = Dir * ZipSpeed;
		if (JumpLeft > 0.0)
		{
			Velocity.Z += Cfg.JumpSpeed * 0.6;
			JumpLeft = 0.0;
			Events.bJumped = true;
		}
		StopZip(true);
		TickAir(Dt, In, World);
		return;
	}

	ZipSpeed = FMath::Clamp(ZipSpeed - Cfg.ZipAccel * Dir.Z * Dt, FMath::Min(500.0, Cfg.ZipMaxSpeed), Cfg.ZipMaxSpeed);
	if (ZipStop > 0.0)
	{
		const double Room = FMath::Max(ZipStop - ZipDist, 0.0);
		ZipSpeed = FMath::Min(ZipSpeed, FMath::Sqrt(TWMvZipArrive * TWMvZipArrive + 2.0 * TWMvZipBrake * Room));
	}
	ZipDist += ZipSpeed * Dt;
	const FVector Line = At(ZipDist, Dir, bEnd);
	bEnd = bEnd || (ZipStop > 0.0 && ZipDist >= ZipStop);
	// 掴まった直後は線の真下へ滑らかに寄せる
	const FVector Hang = Line - Up * TWMvZipDrop;
	const FVector Carry = Dir * (ZipSpeed * Dt);
	const FVector Offset = Hang - (Feet + Carry);
	const FVector Wanted = Carry + Offset * TWExpAlpha(14.0, Dt);
	const FVector Before = Feet;
	MoveAndSlide(Wanted, World, nullptr, false);
	Velocity = Dir * ZipSpeed;
	if (FVector::DotProduct(Feet - Before, Dir) < ZipSpeed * Dt * 0.35 && FVector::DotProduct(Wanted, Dir) > ZipSpeed * Dt * 0.5)
	{
		// 何かにぶつかって止まった
		Velocity = Dir * (ZipSpeed * 0.15);
		StopZip(true);
		return;
	}
	if (bEnd)
	{
		Velocity = Dir * (ZipStop > 0.0 ? ZipSpeed : ZipSpeed * 0.8);
		StopZip(true);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 衝突
// ---------------------------------------------------------------------------------------------------------------------

bool FTWMover::IsWalkable(const FTWHit& Hit) const
{
	const double Limit = Hit.Surface == ETWSurface::Roof ? FMath::Max(Cfg.MaxWalkAngle, Cfg.MaxRoofAngle) : Cfg.MaxWalkAngle;
	return Hit.Normal.Z >= FMath::Cos(FMath::DegreesToRadians(Limit)) - 1e-4;
}

bool FTWMover::Fits(const FVector& AtFeet, const ITWWorldQuery& World) const
{
	const FVector C = AtFeet + FVector(0.0, 0.0, CapHalf);
	FTWHit Hit;
	return !World.SweepCapsule(C, C, Cfg.CapsuleRadius, CapHalf, Hit) || Hit.Depth < 0.05;
}

bool FTWMover::PathClear(const FVector& FromFeet, const FVector& ToFeet, const ITWWorldQuery& World) const
{
	const FVector Half(0.0, 0.0, CapHalf);
	FTWHit Hit;
	return !World.SweepCapsule(FromFeet + Half, ToFeet + Half, Cfg.CapsuleRadius, CapHalf, Hit);
}

double FTWMover::AdvanceTo(const FVector& Dir, double Length, const FTWHit& Hit, double& OutPush)
{
	const double Into = FMath::Max(0.0, -FVector::DotProduct(Dir, Hit.Normal));
	const double Contact = FMath::Clamp(Hit.Time, 0.0, 1.0) * Length;
	const double Move = FMath::Max(0.0, Contact - TWMvSkin / FMath::Max(Into, 0.1));
	Feet += Dir * Move;
	OutPush = FMath::Clamp(TWMvSkin - (Contact - Move) * Into, 0.0, TWMvSkin);
	return Length - Move;
}

bool FTWMover::MoveAndSlide(const FVector& Delta, const ITWWorldQuery& World, FTWHit* OutFirst, bool bClipVelocity)
{
	constexpr int32 MaxPlanes = 6;
	FVector Planes[MaxPlanes];
	double PlaneSpeed[MaxPlanes] = {};
	int32 Num = 0;
	bool bMoving = false;
	bool bHitAny = false;
	FVector Remaining = Delta;
	int32 Pushes = 0;
	for (int32 I = 0; I < 7 && Num < MaxPlanes; ++I)
	{
		const double Length = Remaining.Size();
		if (!(Length > 1e-5))
		{
			break;
		}
		FTWHit Hit;
		if (!World.SweepCapsule(Center(), Center() + Remaining, Cfg.CapsuleRadius, CapHalf, Hit))
		{
			Feet += Remaining;
			break;
		}
		const FVector Dir = Remaining / Length;
		Hit.Normal = TWMvUnit(TWMvVector(Hit.Normal, -Dir), -Dir);
		if (!bHitAny && OutFirst != nullptr)
		{
			*OutFirst = Hit;
		}
		bHitAny = true;
		double Push = 0.0;
		if (Hit.bStartPenetrating)
		{
			if (++Pushes > 3 || !PushOut(Hit, World))
			{
				break;
			}
			if (FVector::DotProduct(Remaining, Hit.Normal) >= 0.0)
			{
				continue;
			}
		}
		else
		{
			Remaining = Dir * AdvanceTo(Dir, Length, Hit, Push);
		}
		Planes[Num] = Hit.Normal;
		PlaneSpeed[Num] = Hit.Body != INDEX_NONE ? FVector::DotProduct(World.BodyVelocityAt(Hit.Body, Hit.Point), Hit.Normal) : 0.0;
		bMoving |= PlaneSpeed[Num] != 0.0;
		++Num;
		Remaining = TWMvClip(Remaining, Planes, Num) + Hit.Normal * Push;
	}
	if (bClipVelocity && Num > 0)
	{
		if (!bMoving)
		{
			Velocity = TWMvClip(Velocity, Planes, Num);
		}
		else
		{
			// 動く壁には押される
			for (int32 Pass = 0; Pass < 3; ++Pass)
			{
				for (int32 I = 0; I < Num; ++I)
				{
					Velocity -= Planes[I] * FMath::Min(0.0, FVector::DotProduct(Velocity, Planes[I]) - PlaneSpeed[I]);
				}
			}
		}
	}
	return bHitAny;
}

bool FTWMover::GroundMove(const FVector& Delta, const ITWWorldQuery& World, FVector& InOutRel)
{
	constexpr int32 MaxPlanes = 4;
	FVector Planes[MaxPlanes];
	int32 Num = 0;
	int32 Pushes = 0;
	FVector Normal = GroundNormal;
	FVector Remaining = Delta;
	bool bBlocked = false;
	for (int32 I = 0; I < 7; ++I)
	{
		const double Length = Remaining.Size();
		if (!(Length > 1e-4))
		{
			break;
		}
		FTWHit Hit;
		if (!World.SweepCapsule(Center(), Center() + Remaining, Cfg.CapsuleRadius, CapHalf, Hit))
		{
			Feet += Remaining;
			break;
		}
		const FVector Dir = Remaining / Length;
		Hit.Normal = TWMvUnit(TWMvVector(Hit.Normal, -Dir), -Dir);
		double Push = 0.0;
		if (Hit.bStartPenetrating)
		{
			if (++Pushes > 2 || !PushOut(Hit, World))
			{
				break;
			}
			if (FVector::DotProduct(Remaining, Hit.Normal) >= 0.0)
			{
				continue;
			}
		}
		else
		{
			Remaining = Dir * AdvanceTo(Dir, Length, Hit, Push);
		}
		if (IsWalkable(Hit))
		{
			// 坂の変わり目。進む向きと残りの長さを保って面に沿わせる
			Normal = Hit.Normal;
			Remaining = TWMvRedirect(Remaining, Normal) + Hit.Normal * Push;
			continue;
		}
		if (Hit.Normal.Z > -0.05 && TryStepUp(TWHorizontal(Remaining), World))
		{
			break;
		}
		bBlocked = true;
		if (Num >= MaxPlanes)
		{
			break;
		}
		// 壁は水平に滑る。壁の傾きで持ち上げられたり押し下げられたりしない
		const FVector Wall = TWMvFlat(Hit.Normal, -TWMvFlat(Dir, FVector::ForwardVector));
		Planes[Num++] = Wall;
		const FVector Slide = TWMvClip(TWHorizontal(Remaining), Planes, Num);
		Remaining = TWMvAlongPlane(Slide, Normal) + Wall * Push;
	}
	if (Num > 0)
	{
		const FVector Flat = TWMvClip(TWHorizontal(InOutRel), Planes, Num);
		InOutRel = TWMvAlongPlane(Flat, Normal);
	}
	return bBlocked;
}

bool FTWMover::TryStepUp(const FVector& Delta, const ITWWorldQuery& World)
{
	const double Length = Delta.Size();
	if (Length < 1e-4)
	{
		return false;
	}
	const FVector Up = FVector::UpVector;
	const FVector Start = Feet;
	const FVector Dir = Delta / Length;
	const FVector C = Center();
	const double R = Cfg.CapsuleRadius;

	double Rise = Cfg.StepHeight + TWMvSkin;
	FTWHit Hit;
	if (World.SweepCapsule(C, C + Up * Rise, R, CapHalf, Hit))
	{
		if (Hit.bStartPenetrating)
		{
			return false;
		}
		Rise = Hit.Time * Rise - TWMvSkin;
		if (Rise < 1.0)
		{
			return false;
		}
	}
	// 段の角に浅く乗ると次の刻みで落ちるので、最低限は踏み込む
	double Forward = FMath::Max(Length, 1.5);
	const FVector Raised = C + Up * Rise;
	Hit = FTWHit();
	if (World.SweepCapsule(Raised, Raised + Dir * Forward, R, CapHalf, Hit))
	{
		if (Hit.bStartPenetrating)
		{
			return false;
		}
		const double Into = FMath::Max(0.1, -FVector::DotProduct(Dir, Hit.Normal));
		Forward = Hit.Time * Forward - TWMvSkin / Into;
		if (Forward < 0.25)
		{
			return false;
		}
	}
	const FVector Ahead = Raised + Dir * Forward;
	Hit = FTWHit();
	if (!World.SweepCapsule(Ahead, Ahead - Up * (Rise + 2.0), R, CapHalf, Hit) || Hit.bStartPenetrating)
	{
		return false;
	}
	const double Top = Hit.Point.Z;
	const FVector Landed = Hit.Location - Up * (CapHalf - TWMvSkin);
	RefineSurface(Hit, World);
	if (!IsWalkable(Hit) || Top > Start.Z + Cfg.StepHeight + 0.5)
	{
		return false;
	}
	Feet = Landed;
	return true;
}

void FTWMover::RefineSurface(FTWHit& Hit, const ITWWorldQuery& World) const
{
	// 丸い底が角に触れると法線は斜めになる。乗っている面そのものの向きを、少し内側へ降ろした線で読み直す
	if (Hit.Normal.Z > 0.9995)
	{
		return;
	}
	const FVector Out = TWHorizontal(Hit.Point - Hit.Location);
	const FVector P = Hit.Point + TWMvUnit(Out, FVector::ZeroVector) * 0.7;
	FTWHit Face;
	if (World.LineTrace(P + FVector(0.0, 0.0, 4.0), P - FVector(0.0, 0.0, 4.0), Face) && !Face.bStartPenetrating && Face.Normal.Z > Hit.Normal.Z)
	{
		Hit.Normal = Face.Normal;
		Hit.Surface = Face.Surface;
		Hit.Flags = Face.Flags;
		Hit.Body = Face.Body;
	}
}

bool FTWMover::FindGround(const ITWWorldQuery& World, double Reach, FTWHit& Out) const
{
	const FVector Up = FVector::UpVector;
	const FVector C = Center();
	Out = FTWHit();
	if (!World.SweepCapsule(C, C - Up * Reach, Cfg.CapsuleRadius, CapHalf, Out))
	{
		return false;
	}
	if (Out.bStartPenetrating)
	{
		// 横の壁へのわずかなめり込みで足元を見失わないよう、離してから測り直す
		if (Out.Depth > 3.0)
		{
			return false;
		}
		const FVector C2 = C + Out.Normal * (Out.Depth + 0.02);
		Out = FTWHit();
		if (!World.SweepCapsule(C2, C2 - Up * (Reach + 1.0), Cfg.CapsuleRadius, CapHalf, Out) || Out.bStartPenetrating)
		{
			return false;
		}
	}
	const double Contact = Out.Normal.Z;
	const double Bottom = Out.Location.Z - CapHalf;
	RefineSurface(Out, World);
	FTWHit Below;
	if (IsWalkable(Out))
	{
		if (Contact > 0.6)
		{
			return true;
		}
		// 縁に浅く引っ掛かっているだけ。真下に続きの段があれば階段、無ければ崖なので落ちる
		const FVector Foot(Out.Location.X, Out.Location.Y, Bottom + Cfg.CapsuleRadius);
		return World.LineTrace(Foot, Foot - Up * (Cfg.CapsuleRadius + Cfg.StepHeight), Below) && !Below.bStartPenetrating && IsWalkable(Below);
	}
	// 急な面に挟まれていても、足のすぐ下に床があるなら立っている
	const FVector Foot(Out.Location.X, Out.Location.Y, Bottom + Cfg.CapsuleRadius);
	if (World.LineTrace(Foot, Foot - Up * (Cfg.CapsuleRadius + 14.0), Below) && !Below.bStartPenetrating && IsWalkable(Below))
	{
		Out.Normal = Below.Normal;
		Out.Surface = Below.Surface;
		Out.Flags = Below.Flags;
		Out.Body = Below.Body;
	}
	return true;
}

bool FTWMover::PushOut(const FTWHit& Hit, const ITWWorldQuery& World)
{
	const FVector Normal = TWMvUnit(TWMvVector(Hit.Normal, FVector::UpVector), FVector::UpVector);
	const double Depth = TWMvNumber(Hit.Depth, 0.0) + 0.05;
	if (Depth <= 0.0)
	{
		return false;
	}
	double Move = Depth;
	if (Depth > 1.0)
	{
		// 押された先にある薄い壁を、体の中心が飛び越えないようにする
		const double Look = Depth + 4.0;
		const FVector C = Center();
		FTWHit Behind;
		if (World.LineTrace(C, C + Normal * Look, Behind))
		{
			if (!Behind.bStartPenetrating)
			{
				Move = FMath::Min(Move, FMath::Max(0.0, Behind.Time * Look - 4.0));
				if (Move < Depth)
				{
					// 挟まれた相手の面を覚える。中心まで呑まれると、この面は物体に隠れて見えなくなる
					RememberPin(Behind.Point, Behind.Normal);
				}
			}
			else if (CrossesPin(C, C + Normal * (Move + 2.0)))
			{
				Move = 0.0;
			}
			else
			{
				// 中心まで物体に呑まれている。向こう側から見返して、間に別の物があれば動かさない
				FTWHit Back;
				if (World.LineTrace(C + Normal * Look, C, Back) && Back.Body != Hit.Body)
				{
					// 裏側から見た面なので、向きを人の側へ返して覚える
					RememberPin(Back.Point, Back.bStartPenetrating ? -Normal : -Back.Normal);
					Move = 0.0;
				}
			}
		}
	}
	Feet += Normal * Move;
	return Move > 0.0;
}

void FTWMover::RememberPin(const FVector& Point, const FVector& Normal)
{
	// 似た向きの面は上書きし、部屋の隅のように 2 面で挟まれた場合は両方を覚える
	int32 Slot = PinLeft[0] <= PinLeft[1] ? 0 : 1;
	for (int32 I = 0; I < 2; ++I)
	{
		if (PinLeft[I] > 0.0 && FVector::DotProduct(PinNormal[I], Normal) > 0.7)
		{
			Slot = I;
		}
	}
	PinPoint[Slot] = Point;
	PinNormal[Slot] = Normal;
	PinLeft[Slot] = 1.0;
}

bool FTWMover::CrossesPin(const FVector& From, const FVector& To)
{
	bool bCrosses = false;
	for (int32 I = 0; I < 2; ++I)
	{
		if (PinLeft[I] > 0.0 && FVector::DotProduct(From - PinPoint[I], PinNormal[I]) > 0.0)
		{
			// 呑まれている間は覚えたままにする
			PinLeft[I] = 1.0;
			bCrosses |= FVector::DotProduct(To - PinPoint[I], PinNormal[I]) < 0.0;
		}
	}
	return bCrosses;
}

void FTWMover::Depenetrate(const ITWWorldQuery& World)
{
	for (int32 I = 0; I < 8; ++I)
	{
		FTWHit Hit;
		if (!World.SweepCapsule(Center(), Center(), Cfg.CapsuleRadius, CapHalf, Hit))
		{
			return;
		}
		if (Hit.Normal.Z < -0.6 && CapHalf > TWMvMinHalf + 0.01)
		{
			// 天井が降りてきたら、床へ押し込まれる前に身を縮める
			CapHalf = FMath::Max(TWMvMinHalf, CapHalf - (Hit.Depth + 0.05) / FMath::Max(0.6, -Hit.Normal.Z) * 0.5);
			continue;
		}
		if (!PushOut(Hit, World))
		{
			break;
		}
		// 押してきた物体の速さは受け取る
		const FVector Push = Hit.Body != INDEX_NONE ? World.BodyVelocityAt(Hit.Body, Hit.Point) : FVector::ZeroVector;
		if (!IsGrounded() || Hit.Body != GroundBody)
		{
			Velocity -= Hit.Normal * FMath::Min(0.0, FVector::DotProduct(Velocity - Push, Hit.Normal));
		}
	}
	FTWHit Last;
	if (World.SweepCapsule(Center(), Center(), Cfg.CapsuleRadius, CapHalf, Last) && Last.Depth > 0.8)
	{
		if (!EscapeSqueeze(World) && Last.Depth > 5.0)
		{
			// 動けない間に落下の速さを溜め込まない
			Velocity = FVector::ZeroVector;
		}
	}
}

bool FTWMover::EscapeSqueeze(const ITWWorldQuery& World)
{
	// 挟まれて押し出しが収束しないときの最後の手段: 見通しのきく近くの空きへ逃がす
	const double Keep = CapHalf;
	const FVector From = Center();
	for (const double Half : { Keep, TWMvMinHalf })
	{
		for (const double Distance : { 8.0, 18.0, 32.0, 50.0, 75.0, 110.0 })
		{
			for (int32 I = 0; I < 14; ++I)
			{
				FVector Dir = I < 2 ? FVector(0.0, 0.0, I == 0 ? 1.0 : -1.0) : FVector::ZeroVector;
				if (I >= 2)
				{
					const double A = UE_DOUBLE_PI * 2.0 * (I - 2) / 12.0;
					Dir = FVector(FMath::Cos(A), FMath::Sin(A), 0.0);
				}
				CapHalf = Half;
				const FVector To = Feet + Dir * Distance;
				FTWHit Hit;
				if (Fits(To, World) && !World.LineTrace(From, To + FVector(0.0, 0.0, Half), Hit))
				{
					Feet = To;
					return true;
				}
			}
		}
	}
	CapHalf = Keep;
	return false;
}
