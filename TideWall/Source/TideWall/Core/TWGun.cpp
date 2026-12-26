// 銃の機構の実装。状態を部品ごとに持ち、間違った操作も実銃と同じ結果になるようにする。
#include "Core/TWGun.h"

namespace TWGunDetail
{
	constexpr double SubStep = 1.0 / 240.0;
	constexpr double MaxTick = 0.25;         // 読み込みなどで止まった直後に撃ち続けない

	constexpr double TriggerFire = 0.72;
	constexpr double TriggerReset = 0.42;
	constexpr double TriggerTouch = 0.1;     // 撃鉄が動き始める深さ
	constexpr double CockedFire = 0.35;      // 撃鉄を起こした回転式
	constexpr double CockedReset = 0.28;

	constexpr double BackAt = 0.88;          // 手で引いたとき排莢する割合
	constexpr double ClosedAt = 0.12;        // 給弾して閉じる割合
	constexpr double DetentAt = 0.15;        // 閉じた先台が動き出す割合
	constexpr double OpenAt = 0.25;
	constexpr double PortAt = 0.6;           // 排莢口へ指が入る割合
	constexpr double SpringSpeed = 450.0;

	constexpr double CycleBack = 0.36;       // 往復のうち後退に使う割合
	constexpr double CycleEject = 0.85;

	constexpr double HammerStepAt = 0.8;     // 回転弾倉が次の穴で止まる撃鉄の高さ
	constexpr double CylinderSpeed = 1800.0; // 度/s
	constexpr double ThumbHammerSpeed = 22.0;
	constexpr double RecoilJump = 0.5;       // 反動のうち瞬時に出す割合
	constexpr double RecoilPush = 1.655;     // 残りを速度で与え、頂点がちょうど 1 倍になる係数

	inline double Finite(double V, double Fallback)
	{
		return FMath::IsFinite(V) ? V : Fallback;
	}

	inline FVector ClampAxes(const FVector& V, const FVector& Limit)
	{
		return FVector(FMath::Clamp(V.X, -Limit.X, Limit.X), FMath::Clamp(V.Y, -Limit.Y, Limit.Y), FMath::Clamp(V.Z, -Limit.Z, Limit.Z));
	}
}

void FTWGun::Init(const FTWGunConfig& InCfg, bool bLoaded)
{
	const FTWGunConfig Copy = InCfg;         // Init(Gun.Config(), ...) でも壊れないように先に写す
	*this = FTWGun();
	Cfg = Copy;
	Cfg.Capacity = FMath::Max(Cfg.Capacity, 1);
	Cfg.Rpm = FMath::Max(Cfg.Rpm, 1.0);
	Cfg.ActionTravel = FMath::Max(Cfg.ActionTravel, 0.1);
	Cfg.LockPos = FMath::Clamp(Cfg.LockPos, Cfg.ActionTravel * 0.5, Cfg.ActionTravel);
	Cfg.CycleTime = FMath::Max(Cfg.CycleTime, 0.001);

	if (Cfg.Action == ETWAction::Revolver)
	{
		Cyl.Init(bLoaded ? ETWRound::Live : ETWRound::None, Cfg.Capacity);
		return;
	}
	if (bLoaded)
	{
		bMag = Cfg.Action != ETWAction::Pump;
		Rounds = Cfg.Capacity;
		ChamberRound = ETWRound::Live;
		bCocked = true;
	}
}

// --- 時間

void FTWGun::Tick(double Dt, double Trigger)
{
	const double Time = FMath::Clamp(TWGunDetail::Finite(Dt, 0.0), 0.0, TWGunDetail::MaxTick);
	const double Pull = FMath::Clamp(TWGunDetail::Finite(Trigger, 0.0), 0.0, 1.0);
	// 連射間隔より長いフレームでも発射数が合うよう、短く刻む
	const int32 Count = FMath::Max(FMath::CeilToInt32(Time / TWGunDetail::SubStep - 1e-6), 1);
	const double H = Time / Count;
	for (int32 Index = 0; Index < Count; ++Index)
	{
		Step(H, Pull);
	}
}

void FTWGun::Step(double H, double Trigger)
{
	// 0 を少し割った分は、この刻みで撃ったときだけ次へ繰り越す(平均の連射速度が正確になる)
	Cool = Cool > 0.0 ? Cool - H : 0.0;

	if (CycleT >= 0.0)
	{
		StepCycle(H);
	}
	else if (Pos > 0.0 && !bGrab && !bLock && Cfg.Action != ETWAction::Pump)
	{
		const double Prev = Pos;
		Pos = FMath::Max(Pos - TWGunDetail::SpringSpeed * H, 0.0);
		OnActionMoved(Prev);
	}

	// 軽い引きで撃ったあと、そのまま引き切る指の動きを次の引きと数えない
	const bool bLightPull = bLight || (Cfg.Action == ETWAction::Revolver && bCocked);
	if (bPulled && Trigger < (bLightPull ? TWGunDetail::CockedReset : TWGunDetail::TriggerReset))
	{
		bPulled = false;
		bLight = false;
		bSear = false;
		TrigMin = Trigger;
		Events.bTriggerReset = true;
	}
	TrigMin = FMath::Min(TrigMin, Trigger);
	TrigLast = Trigger;

	if (Cfg.Action == ETWAction::Revolver)
	{
		StepRevolver(H, Trigger);
	}
	else
	{
		StepTrigger(H, Trigger);
	}
}

void FTWGun::StepCycle(double H)
{
	CycleT += H;
	const double Back = Cfg.CycleTime * TWGunDetail::CycleBack;
	const bool bReturning = CycleT >= Back;
	if (!bReturning)
	{
		Pos = Cfg.ActionTravel * FMath::Sin(UE_DOUBLE_HALF_PI * CycleT / Back);
	}
	else
	{
		const double U = FMath::Clamp((CycleT - Back) / (Cfg.CycleTime - Back), 0.0, 1.0);
		Pos = Cfg.ActionTravel * (1.0 - U * U * (3.0 - 2.0 * U));
	}

	if (!bEjected && (bReturning || Pos >= Cfg.ActionTravel * TWGunDetail::CycleEject))
	{
		bEjected = true;
		bCocked = true;
		ChamberRound = ETWRound::None;
		Events.EjectSpent += Cfg.bCaseless ? 0 : 1;
		FeedFromMag();
	}
	// 止め金は戻り始めてから掛かる。往復の途中で弾倉を替えられていたら、そこから給弾する
	if (bReturning && !bStroke && Pos <= Cfg.LockPos)
	{
		bStroke = true;
		if (ChamberRound == ETWRound::None && bMag && !FeedFromMag())
		{
			CycleT = -1.0;
			Pos = Cfg.LockPos;
			bLock = true;
			bOpened = true;
			Events.bLockedBack = true;
			return;
		}
	}
	if (CycleT >= Cfg.CycleTime)
	{
		CycleT = -1.0;
		Pos = 0.0;
		bStroke = false;
	}
}

void FTWGun::StepTrigger(double H, double Trigger)
{
	const double Held = Charge;
	const int32 Shots = Events.Shots;
	Charge = 0.0;                                // 溜めが続くときだけ PullTrigger が書き戻す
	PullTrigger(H, Trigger, Held);
	Events.bChargeCancel |= Held > 0.0 && Charge <= 0.0 && Events.Shots == Shots;
}

/** Held はここまでに溜めた秒 */
void FTWGun::PullTrigger(double H, double Trigger, double Held)
{
	// 溜めている間は、指の震えで切れないよう浅い所まで許す
	if (Trigger < (Held > 0.0 ? TWGunDetail::TriggerReset : TWGunDetail::TriggerFire))
	{
		return;
	}
	bPulled = true;
	if (bSear)
	{
		return;
	}
	const bool bAuto = Sel == ETWSelector::Auto;
	if (Sel == ETWSelector::Safe)
	{
		bSear = true;
		return;
	}
	const bool bHeldOpen = Cfg.Action == ETWAction::Pump ? !IsClosed() : (bGrab || bLock);
	if (bHeldOpen)
	{
		// 開いたまま引いた分は無効。閉じた拍子に暴発させない。全自動だけは実銃どおり、閉じれば撃ち続ける
		bSear = !bAuto;
		return;
	}
	if (Cool > 0.0 || !IsClosed())
	{
		return;                                  // 自力で閉じる途中。引いたままなら閉じしだい落ちる
	}
	if (!bCocked)
	{
		bSear = true;
		return;
	}
	if (Cfg.ChargeTime > 0.0 && ChamberRound == ETWRound::Live)
	{
		Events.bChargeStart |= Held <= 0.0;
		if (Held + H < Cfg.ChargeTime - 1e-9)
		{
			Charge = Held + H;
			return;
		}
	}
	bSear = !TryFire() || !bAuto;
}

void FTWGun::StepRevolver(double H, double Trigger)
{
	const bool bBlocked = bCylOpen || Sel == ETWSelector::Safe;
	if (!bCocked)
	{
		const double Low = FMath::Clamp(TrigMin, TWGunDetail::TriggerTouch, TWGunDetail::TriggerReset);
		HammerPos = (bBlocked || bSear) ? 0.0 : FMath::Clamp((Trigger - Low) / (TWGunDetail::TriggerFire - Low), 0.0, 1.0);
		if (HammerPos <= 0.0)
		{
			bStepped = false;
		}
		else if (HammerPos >= TWGunDetail::HammerStepAt && !bStepped)
		{
			TurnCylinder(1);
			bStepped = true;
		}
	}
	else
	{
		HammerPos = FMath::Min(HammerPos + TWGunDetail::ThumbHammerSpeed * H, 1.0);
	}

	// 送り終えるまでは引き金に連れて回り、途中で戻せば元の穴へ戻る
	const double Lead = (bCocked || bStepped) ? 0.0 : FMath::Min(HammerPos / TWGunDetail::HammerStepAt, 1.0);
	const double Want = CylTarget + Lead * 360.0 / Cfg.Capacity;
	const double Turn = TWGunDetail::CylinderSpeed * H;
	CylAngle += FMath::Clamp(Want - CylAngle, -Turn, Turn);

	if (Trigger >= (bCocked ? TWGunDetail::CockedFire : TWGunDetail::TriggerFire))
	{
		bPulled = true;
		if (bBlocked)
		{
			bSear = true;
		}
		else if (!bSear && Cool <= 0.0)
		{
			bSear = true;
			bLight = bCocked;
			TryFire();
			HammerPos = 0.0;
			bStepped = false;
		}
	}
}

/** 撃鉄 / 撃針を落とす。撃発したら true */
bool FTWGun::TryFire()
{
	ETWRound& Round = Cfg.Action == ETWAction::Revolver ? Cyl[CylIndex] : ChamberRound;
	bCocked = false;
	if (Round != ETWRound::Live)
	{
		Events.bDry = true;
		return false;
	}
	Round = Cfg.bCaseless ? ETWRound::None : ETWRound::Spent;
	++Events.Shots;
	Cool += 60.0 / Cfg.Rpm;
	if (Cfg.Action == ETWAction::Striker || Cfg.Action == ETWAction::Gas)
	{
		CycleT = 0.0;
		bEjected = false;
		bStroke = false;
		bOpened = false;
	}
	return true;
}

// --- 弾倉

bool FTWGun::CanInsertMag() const
{
	return !bMag && (Cfg.Action == ETWAction::Striker || Cfg.Action == ETWAction::Gas);
}

bool FTWGun::InsertMag(int32 InRounds)
{
	if (!CanInsertMag())
	{
		return false;
	}
	bMag = true;
	Rounds = FMath::Clamp(InRounds, 0, Cfg.Capacity);
	Events.bMagIn = true;
	return true;
}

bool FTWGun::RemoveMag(int32& OutRounds)
{
	OutRounds = 0;
	if (!bMag)
	{
		return false;
	}
	OutRounds = Rounds;
	Rounds = 0;
	bMag = false;
	Events.bMagOut = true;
	return true;
}

bool FTWGun::FeedFromMag()
{
	if (Rounds <= 0 || ChamberRound != ETWRound::None)
	{
		return false;
	}
	--Rounds;
	ChamberRound = ETWRound::Live;
	return true;
}

// --- 遊底

bool FTWGun::IsClosed() const
{
	return CycleT < 0.0 && !bLock && Pos <= 0.0;
}

void FTWGun::GrabAction(bool bGrabbed)
{
	bGrab = bGrabbed && Cfg.Action != ETWAction::Revolver;
}

void FTWGun::PullAction(double Cm)
{
	if (!bGrab || CycleT >= 0.0 || !FMath::IsFinite(Cm))
	{
		return;
	}
	double Want = FMath::Clamp(Cm, 0.0, Cfg.ActionTravel);
	if (bLock)
	{
		const double Slack = FMath::Clamp((Cfg.ActionTravel - Cfg.LockPos) * 0.5, 0.0, 0.25);
		if (Want <= Cfg.LockPos + Slack && Want < Cfg.ActionTravel)
		{
			Want = FMath::Max(Want, Cfg.LockPos);
		}
		else
		{
			bLock = false;                       // 止め金が外れた。手を離せば閉じる
		}
	}
	else if (Cfg.Action == ETWAction::Pump && Want < Cfg.ActionTravel * (Pos <= 0.0 ? TWGunDetail::DetentAt : TWGunDetail::ClosedAt))
	{
		Want = 0.0;                              // 閉じた先台は軽く噛み合う。両手で構えた手の震えで開かない
	}
	const double Prev = Pos;
	Pos = Want;
	OnActionMoved(Prev);
}

bool FTWGun::ReleaseLock()
{
	if (!bLock)
	{
		return false;
	}
	bLock = false;
	return true;
}

/** 手かばねで Pos が変わるたびに呼ぶ。Prev は動く前の位置 */
void FTWGun::OnActionMoved(double Prev)
{
	// 空の弾倉が挿さっていれば、手で引いた遊底も戻り際に止め金へ掛かる
	if (bStroke && !bLock && bMag && Rounds == 0 && Prev > Cfg.LockPos && Pos <= Cfg.LockPos)
	{
		Pos = Cfg.LockPos;
		bLock = true;
		Events.bLockedBack = true;
	}
	const double Alpha = Pos / Cfg.ActionTravel;
	bOpened |= Alpha >= TWGunDetail::OpenAt;
	if (Alpha >= TWGunDetail::BackAt && !bStroke)
	{
		bStroke = true;
		bCocked = true;
		Events.EjectLive += ChamberRound == ETWRound::Live ? 1 : 0;
		Events.EjectSpent += ChamberRound == ETWRound::Spent ? 1 : 0;
		ChamberRound = ETWRound::None;
		Events.bActionBack = true;
	}
	else if (Alpha < TWGunDetail::ClosedAt && bOpened)
	{
		if (bStroke && FeedFromMag())
		{
			Events.bChambered = true;
		}
		bStroke = false;
		bOpened = false;
		Events.bActionClosed = true;
	}
}

// --- 1 発ずつ

bool FTWGun::LoadTube()
{
	if (Cfg.Action != ETWAction::Pump || Rounds >= Cfg.Capacity)
	{
		return false;
	}
	++Rounds;
	Events.bShellIn = true;
	return true;
}

bool FTWGun::CanLoadChamber() const
{
	return Cfg.Action != ETWAction::Revolver && CycleT < 0.0 && bStroke && ChamberRound == ETWRound::None
		&& Pos >= Cfg.ActionTravel * TWGunDetail::PortAt;
}

bool FTWGun::LoadChamber()
{
	if (!CanLoadChamber())
	{
		return false;
	}
	ChamberRound = ETWRound::Live;
	Events.bShellIn = true;
	Events.bChambered = true;
	return true;
}

// --- 回転弾倉

void FTWGun::TurnCylinder(int32 Steps)
{
	CylSteps += Steps;
	CylIndex = CylSteps % Cfg.Capacity;
	CylTarget = CylSteps * 360.0 / Cfg.Capacity;
}

bool FTWGun::OpenCylinder()
{
	if (Cfg.Action != ETWAction::Revolver || bCylOpen)
	{
		return false;
	}
	bCylOpen = true;
	// 起きた撃鉄は親指で戻してから開く。その一連の動作をまとめて行う
	bCocked = false;
	bStepped = false;
	HammerPos = 0.0;
	bSear = TrigLast > TWGunDetail::TriggerTouch;    // 引きかけのまま開閉しても落ちない
	bPulled |= bSear;
	Events.bCylinderOpen = true;
	return true;
}

bool FTWGun::CloseCylinder()
{
	if (Cfg.Action != ETWAction::Revolver || !bCylOpen)
	{
		return false;
	}
	bCylOpen = false;
	// 開いている間は手で自由に回せる。次の引きで実包が来る位置に合わせて閉じる
	for (int32 Skip = 0; Skip < Cfg.Capacity; ++Skip)
	{
		if (Cyl[(CylIndex + 1 + Skip) % Cfg.Capacity] == ETWRound::Live)
		{
			TurnCylinder(Skip);
			break;
		}
	}
	Events.bCylinderClose = true;
	return true;
}

bool FTWGun::LoadCylinder(int32 Slot)
{
	if (!bCylOpen)
	{
		return false;
	}
	int32 At = Slot;
	if (Slot == INDEX_NONE)
	{
		At = 0;
		while (At < Cyl.Num() && Cyl[At] != ETWRound::None)
		{
			++At;
		}
	}
	if (!Cyl.IsValidIndex(At) || Cyl[At] != ETWRound::None)
	{
		return false;
	}
	Cyl[At] = ETWRound::Live;
	Events.bShellIn = true;
	return true;
}

int32 FTWGun::EjectCylinder(int32& OutLive)
{
	OutLive = 0;
	if (!bCylOpen)
	{
		return 0;
	}
	int32 Spent = 0;
	for (ETWRound& Round : Cyl)
	{
		OutLive += Round == ETWRound::Live ? 1 : 0;
		Spent += Round == ETWRound::Spent ? 1 : 0;
		Round = ETWRound::None;
	}
	Events.EjectLive += OutLive;
	Events.EjectSpent += Spent;
	return OutLive + Spent;
}

bool FTWGun::CockHammer()
{
	if (Cfg.Action != ETWAction::Revolver || bCylOpen || bCocked)
	{
		return false;
	}
	if (!bStepped)
	{
		TurnCylinder(1);
	}
	bStepped = false;
	bCocked = true;
	// 引き金に指が掛かったまま起こしても落とさない。いったん戻してから
	bSear = TrigLast >= TWGunDetail::CockedReset;
	bPulled |= bSear;
	Events.bHammer = true;
	return true;
}

// --- セレクター・残弾

void FTWGun::CycleSelector()
{
	const ETWSelector Before = Sel;
	switch (Before)
	{
	case ETWSelector::Safe:
		Sel = ETWSelector::Semi;
		break;
	case ETWSelector::Semi:
		Sel = Cfg.bHasAuto ? ETWSelector::Auto : (Cfg.bHasSafe ? ETWSelector::Safe : ETWSelector::Semi);
		break;
	case ETWSelector::Auto:
		Sel = Cfg.bHasSafe ? ETWSelector::Safe : ETWSelector::Semi;
		break;
	}
	if (Sel == Before)
	{
		return;
	}
	if (TrigLast >= TWGunDetail::TriggerReset)
	{
		bSear = true;                            // 引いたまま切り替えても撃たない
		bPulled = true;
	}
	Events.bSelector = true;
}

int32 FTWGun::TotalRounds() const
{
	int32 Total = Rounds + (ChamberRound == ETWRound::Live ? 1 : 0);
	for (const ETWRound Round : Cyl)
	{
		Total += Round == ETWRound::Live ? 1 : 0;
	}
	return Total;
}

bool FTWGun::ReadyToFire() const
{
	if (Sel == ETWSelector::Safe)
	{
		return false;
	}
	if (Cfg.Action == ETWAction::Revolver)
	{
		const int32 Next = (bCocked || bStepped) ? CylIndex : (CylIndex + 1) % Cfg.Capacity;
		return !bCylOpen && CylinderAt(Next) == ETWRound::Live;
	}
	return ChamberRound == ETWRound::Live && bCocked && IsClosed() && (Cfg.Action == ETWAction::Pump || !bGrab);
}

// --- 反動

void FTWRecoil::Kick(const FTWGunConfig& C, bool bTwoHanded, FTWRandom& Rng)
{
	const double Mul = bTwoHanded ? C.TwoHandMul : 1.0;
	const double Rate = FMath::Max(C.Recover, 1.0);
	const FVector Move(-C.KickBack * Mul, 0.0, 0.0);
	const double Roll = C.KickRoll * Mul * Rng.Range(-1.0, 1.0);
	const double Pitch = C.KickPitch * Mul * Rng.Range(0.9, 1.1);
	const double Yaw = C.KickYaw * Mul * Rng.Range(-1.0, 1.0);
	const FVector Turn(Roll, Pitch, Yaw);

	Pos += Move * TWGunDetail::RecoilJump;
	Vel += Move * (TWGunDetail::RecoilPush * Rate);
	Rot += Turn * TWGunDetail::RecoilJump;
	RotVel += Turn * (TWGunDetail::RecoilPush * Rate);

	// 連射で積み上がっても 1 発の 3 倍までに収める
	const FVector MoveMax(3.0 * FMath::Abs(C.KickBack), 0.0, 0.0);
	const FVector TurnMax(3.0 * FMath::Abs(C.KickRoll), 3.0 * FMath::Abs(C.KickPitch), 3.0 * FMath::Abs(C.KickYaw));
	Pos = TWGunDetail::ClampAxes(Pos, MoveMax);
	Rot = TWGunDetail::ClampAxes(Rot, TurnMax);
	Vel = TWGunDetail::ClampAxes(Vel, MoveMax * Rate);
	RotVel = TWGunDetail::ClampAxes(RotVel, TurnMax * Rate);
}

void FTWRecoil::Tick(double Dt, double Recover)
{
	if (!(Dt > 0.0))
	{
		return;
	}
	// 臨界減衰ばねの厳密解。どのフレームレートでも同じ軌跡になる
	const double Rate = FMath::Max(Recover, 1.0);
	const double Decay = FMath::Exp(-Rate * Dt);
	const FVector MoveSum = Vel + Pos * Rate;
	const FVector TurnSum = RotVel + Rot * Rate;
	Pos = (Pos + MoveSum * Dt) * Decay;
	Vel = (Vel - MoveSum * (Rate * Dt)) * Decay;
	Rot = (Rot + TurnSum * Dt) * Decay;
	RotVel = (RotVel - TurnSum * (Rate * Dt)) * Decay;
}

// --- 弾道

double TWDamageAt(const FTWGunConfig& C, double Distance)
{
	const double Span = C.FalloffEnd - C.FalloffStart;
	double Alpha = Distance > C.FalloffStart ? 1.0 : 0.0;
	if (Span > 0.0)
	{
		Alpha = FMath::Clamp((Distance - C.FalloffStart) / Span, 0.0, 1.0);
	}
	return C.Damage * (1.0 + (C.FalloffMin - 1.0) * Alpha);
}

int32 TWSmartAim(const FVector& Origin, const FVector& Dir, const TArray<FTWSmartTarget>& Targets, double AngleDeg, double Range, int32 KeepId, TFunctionRef<bool(int32)> IsClear, FVector& OutDir)
{
	const FVector Axis = Dir.GetSafeNormal(1e-8, FVector::ForwardVector);
	OutDir = Axis;
	if (!(AngleDeg > 0.0) || !(Range > 0.0) || Origin.ContainsNaN())
	{
		return INDEX_NONE;
	}
	double LastScore = -1e9;
	int32 LastIndex = INDEX_NONE;
	for (int32 Try = 0; Try < Targets.Num(); ++Try)
	{
		// 前に断られた的の次に良いもの。並べ替えの配列を作らずに済む
		double BestScore = 1e9;
		int32 Best = INDEX_NONE;
		FVector BestDir = Axis;
		for (int32 I = 0; I < Targets.Num(); ++I)
		{
			const FVector To = Targets[I].Pos - Origin;
			const double D = To.Size();
			if (!(D > 1.0) || !(D <= Range))
			{
				continue;
			}
			const double Angle = FMath::RadiansToDegrees(FMath::Acos(FMath::Clamp(FVector::DotProduct(To, Axis) / D, -1.0, 1.0)));
			const double Body = FMath::RadiansToDegrees(FMath::Asin(FMath::Clamp(Targets[I].Radius / D, 0.0, 1.0)));
			const bool bOnBody = Angle <= Body;
			if (!bOnBody && Angle > AngleDeg)
			{
				continue;
			}
			double Score = FMath::Max(Angle - Body, 0.0) + 0.5 * D / Range;
			Score -= bOnBody ? 2.0 : 0.0;                    // 射手が狙い込んだ相手を最優先する
			Score -= Targets[I].Id == KeepId ? 1.0 : 0.0;
			if (Score > BestScore || Score < LastScore || (Score == LastScore && I <= LastIndex) || (Score == BestScore && Best != INDEX_NONE))
			{
				continue;
			}
			BestScore = Score;
			Best = I;
			BestDir = bOnBody ? Axis : To / D;
		}
		if (Best == INDEX_NONE)
		{
			break;
		}
		if (IsClear(Best))
		{
			OutDir = BestDir;
			return Best;
		}
		LastScore = BestScore;
		LastIndex = Best;
	}
	return INDEX_NONE;
}

FVector TWSpreadDir(const FVector& Dir, double HalfAngleDeg, FTWRandom& Rng)
{
	const FVector Axis = Dir.GetSafeNormal(1e-8, FVector::ForwardVector);
	const double A = Rng.Unit();
	const double B = Rng.Unit();
	// 立体角について一様: 1-cos を一様に選ぶ
	const double Half = FMath::DegreesToRadians(FMath::Clamp(HalfAngleDeg, 0.0, 180.0));
	const double Sagitta = A * 2.0 * FMath::Square(FMath::Sin(Half * 0.5));
	const double Side = FMath::Sqrt(FMath::Max(Sagitta * (2.0 - Sagitta), 0.0));
	const double Phi = B * 2.0 * UE_DOUBLE_PI;
	const FVector Helper = FMath::Abs(Axis.Z) < 0.9 ? FVector::UpVector : FVector::ForwardVector;
	const FVector U = FVector::CrossProduct(Helper, Axis).GetSafeNormal();
	const FVector V = FVector::CrossProduct(Axis, U);
	return (Axis * (1.0 - Sagitta) + (U * FMath::Cos(Phi) + V * FMath::Sin(Phi)) * Side).GetSafeNormal();
}
