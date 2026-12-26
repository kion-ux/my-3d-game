// 這い番: 六本脚で床も壁も這い、間合いに入ると飛びかかる。着地の後だけ背中の蓋を開けて熱を逃がす
#include "Enemies/TWEnemyKinds.h"

#include "Components/AudioComponent.h"
#include "Engine/World.h"
#include "Player/TWPawn.h"
#include "Systems/TWModel.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWVfx.h"
#include "TideWall.h"

namespace
{
	constexpr uint32 TWCrawler_Kinds = (1u << static_cast<uint32>(ETWNavKind::Street)) | (1u << static_cast<uint32>(ETWNavKind::Roof))
		| (1u << static_cast<uint32>(ETWNavKind::Gallery)) | (1u << static_cast<uint32>(ETWNavKind::Perch));
	constexpr uint32 TWCrawler_Links = 0xFu;
	constexpr double TWCrawler_Gravity = FTWBrain::LungeGravity;
	constexpr double TWCrawler_BiteDamage = 18.0;
	constexpr double TWCrawler_Radius = 24.0;
	constexpr double TWCrawler_Belly = 30.0;             // 接地点から当たり判定の球の中心まで
	constexpr double TWCrawler_Drop = 70.0;
}

ATWCrawler::ATWCrawler()
{
	EnemyKind = ETWEnemy::Crawler;
	Reach = 55.0;
	Push = 0.3;
}

void ATWCrawler::Setup()
{
	bInit = true;
	SegMid = Model->FindPart(TEXT("SegMid"));
	SegFront = Model->FindPart(TEXT("SegFront"));
	SegRear = Model->FindPart(TEXT("SegRear"));
	Lid = Model->FindPart(TEXT("Lid"));
	Brush = Model->FindPart(TEXT("Brush"));
	JawPart[0] = Model->FindPart(TEXT("JawL"));
	JawPart[1] = Model->FindPart(TEXT("JawR"));
	Facing = FRotator(0.0, Yaw, 0.0).Vector();
	Pose = GetActorQuat();
	Legs.Init(*Model, Def != nullptr ? Def->Scale : 1.0, Gait);
	Gait.StepDistance = 40.0;
	Gait.StepTime = 0.14;
	Gait.StepHeight = 13.0;
	Gait.Lead = 0.05;
	Gait.Reset(GetActorLocation(), Pose);
}

void ATWCrawler::BeginLeap(const FVector& V, bool bInAttack)
{
	Velocity = V.GetClampedToMaxSize(2600.0);
	bLeaping = true;
	bAttack = bInAttack;
	bBit = false;
	LeapTime = 0.0;
	ClimbAt.Reset();
	ClimbUp.Reset();
	ResetPath();
	if (bInAttack)
	{
		Sound(TEXT("S_Crawler_Leap"), GetActorLocation(), 1.0f, 1.0f, 6000.0f);
	}
}

void ATWCrawler::Bite(const FVector& From, const FVector& To)
{
	ATWPawn* const Target = Player();
	if (bBit || !bAttack || Target == nullptr || Target->IsDead())
	{
		return;
	}
	const FVector Drift = (Target->Mover().Velocity * RealStep()).GetClampedToMaxSize(60.0);
	if (Target->IsKicking() || !Target->SegmentHitsBody(From + Drift, To, 30.0))
	{
		CheckDodge(From, To, 95.0);
		return;
	}
	bBit = true;
	const FVector Dir = TWHorizontal(Velocity).GetSafeNormal(1e-3, TWHorizontal(Facing).GetSafeNormal(1e-3, FVector::ForwardVector));
	Target->Hurt(TWCrawler_BiteDamage * DamageScale(), GetActorLocation());
	Target->Mover().Launch(Dir * 260.0 + FVector(0.0, 0.0, 90.0), false);
	Sound(TEXT("S_Knife_Hit"), To, 1.0f, 0.6f, 4000.0f);
	Velocity = Dir * -180.0 + FVector(0.0, 0.0, 200.0);      // 噛んだら弾かれて離れる
	Jaw = 0.0;
}

void ATWCrawler::Leap(double Dt)
{
	LeapTime += Dt;
	Velocity.Z = FMath::Max(Velocity.Z - TWCrawler_Gravity * Dt, -2600.0);
	const FVector Lift(0.0, 0.0, TWCrawler_Belly);
	FVector At = GetActorLocation() + Lift;
	const FVector Before = At;
	FVector Left = Velocity * Dt;
	bool bDown = false;
	FVector Ground = FVector::ZeroVector;
	FVector N = FVector::UpVector;
	for (int32 Try = 0; Try < 3 && !bDown && Left.SizeSquared() > 1e-4; ++Try)
	{
		FTWHit Hit;
		if (!Query.SweepSphere(At, At + Left, TWCrawler_Radius, Hit))
		{
			At += Left;
			break;
		}
		N = Hit.Normal.GetSafeNormal(1e-4, FVector::UpVector);
		if (Hit.bStartPenetrating)
		{
			At += N * (FMath::Min(Hit.Depth, 60.0) + 0.5);
		}
		else
		{
			At = Hit.Location + N * 0.3;
			Left *= 1.0 - Hit.Time;
		}
		if (N.Z > 0.45 && Velocity.Z <= 60.0)
		{
			bDown = true;
			Ground = Hit.bStartPenetrating ? At - Lift : Hit.Point;
		}
		Left -= N * FMath::Min(FVector::DotProduct(Left, N), 0.0);
		Velocity -= N * (FMath::Min(FVector::DotProduct(Velocity, N), 0.0) * 1.15);
	}
	Bite(Before + Facing * 30.0, At + Facing * 66.0);
	Up = (Up + (FVector::UpVector - Up) * TWExpAlpha(6.0, Dt)).GetSafeNormal(1e-4, FVector::UpVector);
	const FVector Flat = TWHorizontal(Velocity);
	if (!bBit && Flat.SizeSquared() > 400.0)
	{
		Facing = (Flat.GetSafeNormal() + FVector(0.0, 0.0, FMath::Clamp(Velocity.Z / 1400.0, -0.7, 0.7))).GetSafeNormal();
	}
	if (bDown)
	{
		bLeaping = false;
		bAttack = false;
		Up = N;
		Facing = TWPlanar(Facing, Up, FRotator(0.0, Yaw, 0.0).Vector());
		Velocity = TWHorizontal(Velocity) * 0.35;
		SetActorLocation(Ground, false, nullptr, ETeleportType::None);
		Sound(TEXT("S_Land_Soft"), Ground, 0.8f, 0.8f, 3000.0f);
		return;
	}
	if (LeapTime > 5.0 && At.Z - Before.Z > -1.0)
	{
		// 隙間に挟まって落ちも進みもしない。上へ抜けさせる
		Velocity = FVector(Rng.Range(-250.0, 250.0), Rng.Range(-250.0, 250.0), 480.0);
		LeapTime = 3.5;
	}
	SetActorLocation(At - Lift, false, nullptr, ETeleportType::None);
}

bool ATWCrawler::BeginClimb(const FVector& A, const FVector& B)
{
	const bool bRise = B.Z > A.Z;
	const FVector Low = bRise ? A : B;
	const FVector High = bRise ? B : A;
	const FVector Span = TWHorizontal(High - Low);
	if (High.Z - Low.Z < 60.0)
	{
		return false;
	}
	const FVector In = Span.GetSafeNormal(1.0, TWHorizontal(bRise ? Facing : -Facing).GetSafeNormal(1e-3, FVector::ForwardVector));

	// 登る壁を探す。見つからなければ、上の点の手前に壁があるものとして進む
	FVector Out = -In;
	FVector Foot = Low + In * FMath::Max(Span.Size() - 70.0, 0.0);
	FTWHit Hit;
	const FVector Chest(0.0, 0.0, 80.0);
	if (Query.LineTrace(Low + Chest, Low + Chest + In * (Span.Size() + 160.0), Hit) && !Hit.bStartPenetrating && FMath::Abs(Hit.Normal.Z) < 0.5)
	{
		Out = TWHorizontal(Hit.Normal).GetSafeNormal(1e-3, -In);
		Foot = FVector(Hit.Point.X, Hit.Point.Y, Low.Z);
	}
	// 庇や張り出した階に頭をぶつけない間隔まで、壁から離れて登る
	double Gap = 6.0;
	for (; Gap < 150.0; Gap += 24.0)
	{
		const FVector From = Foot + Out * (Gap + 14.0) + FVector(0.0, 0.0, 60.0);
		if (!Query.LineTrace(From, FVector(From.X, From.Y, High.Z + 40.0), Hit))
		{
			break;
		}
	}
	const FVector Bottom = Foot + Out * Gap;
	const FVector Top(Bottom.X, Bottom.Y, High.Z + 6.0);
	const FVector Slant = (Out + FVector::UpVector).GetSafeNormal();
	ClimbAt.Reset();
	ClimbUp.Reset();
	ClimbAt.Add(Low);
	ClimbUp.Add(FVector::UpVector);
	ClimbAt.Add(Bottom + FVector(0.0, 0.0, 30.0));
	ClimbUp.Add(Slant);
	ClimbAt.Add(Bottom + FVector(0.0, 0.0, 75.0));
	ClimbUp.Add(Out);
	if (Top.Z - Bottom.Z > 200.0)
	{
		ClimbAt.Add(Top - FVector(0.0, 0.0, 70.0));
		ClimbUp.Add(Out);
	}
	ClimbAt.Add(Top);
	ClimbUp.Add(Slant);
	ClimbAt.Add(High);
	ClimbUp.Add(FVector::UpVector);
	if (!bRise)
	{
		for (int32 I = 0, J = ClimbAt.Num() - 1; I < J; ++I, --J)
		{
			ClimbAt.Swap(I, J);
			ClimbUp.Swap(I, J);
		}
	}
	ClimbAt[0] = GetActorLocation();            // 今いる所から滑らかに始める
	ClimbUp[0] = Up;
	ClimbLeg = 0;
	ClimbS = 0.0;
	return true;
}

void ATWCrawler::Climb(double Dt)
{
	if (Brain.State == ETWBrain::Stagger)
	{
		BeginLeap(Up * 220.0 + FVector(0.0, 0.0, 60.0), false);      // 撃たれると壁から剥がれ落ちる
		return;
	}
	const double Speed = FMath::Max(Brain.Cfg.Speed, 100.0) * 0.75;
	ClimbS += Speed * Dt;
	while (ClimbLeg + 1 < ClimbAt.Num())
	{
		const double Length = FVector::Dist(ClimbAt[ClimbLeg], ClimbAt[ClimbLeg + 1]);
		if (ClimbS < Length)
		{
			break;
		}
		ClimbS -= Length;
		++ClimbLeg;
	}
	if (ClimbLeg + 1 >= ClimbAt.Num())
	{
		SetActorLocation(ClimbAt.Last(), false, nullptr, ETeleportType::None);
		Up = ClimbUp.Last();
		Facing = TWPlanar(Facing, Up, FRotator(0.0, Yaw, 0.0).Vector());
		Velocity = Velocity * 0.5;
		ClimbAt.Reset();
		ClimbUp.Reset();
		++PathAt;
		RepathT = 0.0;                          // 登る間に相手は動いている。すぐ引き直す
		return;
	}
	const FVector Step = ClimbAt[ClimbLeg + 1] - ClimbAt[ClimbLeg];
	const double T = ClimbS / FMath::Max(Step.Size(), 1.0);
	const FVector Along = Step.GetSafeNormal(1e-3, FVector::UpVector);
	Velocity = Along * Speed;
	Facing = Along;
	Up = TWPlanar(FMath::Lerp(ClimbUp[ClimbLeg], ClimbUp[ClimbLeg + 1], T), Along, Up);
	SetActorLocation(ClimbAt[ClimbLeg] + Step * T, false, nullptr, ETeleportType::None);
}

void ATWCrawler::Walk(double Dt)
{
	UpdatePath(Dt, TWCrawler_Kinds, TWCrawler_Links);
	const FVector Before = GetActorLocation();
	const bool bGo = Intent.bMove && Path.IsValidIndex(PathAt);
	const bool bTrust = bGo && Path[PathAt].Node != INDEX_NONE;
	FVector Wish = FVector::ZeroVector;
	if (bGo)
	{
		ETWNavLink Via = ETWNavLink::Walk;
		const FVector To = Steer(Via);
		if (Via == ETWNavLink::Climb && BeginClimb(Before, To))
		{
			return;
		}
		if (Via == ETWNavLink::Jump || Via == ETWNavLink::Drop || Via == ETWNavLink::Climb)
		{
			const double Rise = FMath::Max(To.Z - Before.Z, 0.0);
			const double Time = FMath::Max(FMath::Clamp(FVector::Dist(Before, To) / 900.0, 0.45, 1.2), FMath::Sqrt(2.0 * Rise / TWCrawler_Gravity) * 1.2 + 0.15);
			BeginLeap(TWBallisticVelocity(Before, To, Time, TWCrawler_Gravity), false);
			return;
		}
		Wish = TWPlanar(To - Before, Up, FVector::ZeroVector) * Brain.Cfg.Speed;
	}
	if (Brain.State != ETWBrain::Stagger && Brain.State != ETWBrain::Recover)
	{
		const FVector Apart = Separation(150.0, 330.0);
		Wish += Apart - Up * FVector::DotProduct(Apart, Up);
	}
	Velocity += (Wish - Velocity) * TWExpAlpha(9.0, Dt);
	Velocity -= Up * FVector::DotProduct(Velocity, Up);

	// 経路の外では、崖と壁の手前で止まる
	EdgeT -= Dt;
	if (EdgeT <= 0.0 && !bTrust && Velocity.SizeSquared() > 900.0)
	{
		EdgeT = 0.06;
		const FVector Dir = Velocity.GetSafeNormal();
		FTWHit Hit;
		if (Query.LineTrace(Before + Up * 40.0, Before + Up * 40.0 + Dir * 95.0, Hit) || !Query.LineTrace(Before + Up * 40.0 + Dir * 80.0, Before - Up * 170.0 + Dir * 80.0, Hit))
		{
			Velocity = FVector::ZeroVector;
			ResetPath();
			RepathT = 0.6;
		}
	}

	FVector Now = Before + Velocity * Dt;
	FTWHit Floor;
	bool bFound = Query.LineTrace(Now + Up * 50.0, Now - Up * 95.0, Floor) && !Floor.bStartPenetrating && FVector::DotProduct(Floor.Normal, Up) > 0.2;
	if (!bFound)
	{
		bFound = FindFloor(Now, 60.0, 150.0, Floor);
	}
	if (!bFound)
	{
		BeginLeap(Velocity, false);             // 足場が切れた
		return;
	}
	Now = Now - Up * FVector::DotProduct(Now - Floor.Point, Up);
	Up = (Up + (Floor.Normal - Up) * TWExpAlpha(12.0, Dt)).GetSafeNormal(1e-4, FVector::UpVector);
	FVector Want = Facing;
	if (Velocity.SizeSquared() > 2500.0)
	{
		Want = Velocity;
	}
	else if (Brain.State != ETWBrain::Recover && Brain.State != ETWBrain::Dormant && Brain.State != ETWBrain::Stagger)
	{
		Want = Intent.LookAt - Now;
	}
	Want = TWPlanar(Want, Up, Facing);
	// 頭は先に、体は遅れて向く。その差を節の曲がりに使う
	const double Off = FMath::RadiansToDegrees(FMath::Atan2(FVector::DotProduct(FVector::CrossProduct(Facing, Want), Up), FVector::DotProduct(Facing, Want)));
	Facing = TWPlanar(Facing.RotateAngleAxis(FMath::Clamp(Off, -420.0 * Dt, 420.0 * Dt), Up), Up, Facing);
	Bend += (FMath::Clamp(Off, -22.0, 22.0) - Bend) * TWExpAlpha(9.0, Dt);
	SetActorLocation(Now, false, nullptr, ETeleportType::None);
}

void ATWCrawler::TickAlive(double Dt)
{
	if (!bInit)
	{
		Setup();
	}
	if (Intent.bLunge)
	{
		// 仰いで飛び出す。頭脳は Center() から相手へ届く初速をくれる
		SetActorLocation(GetActorLocation() + Up * 6.0, false, nullptr, ETeleportType::None);
		BeginLeap(Intent.LungeVelocity, true);
	}
	if (bLeaping)
	{
		Leap(Dt);
	}
	else if (ClimbAt.Num() > 0)
	{
		Climb(Dt);
	}
	else
	{
		Walk(Dt);
	}
	if (TWHorizontal(Facing).SizeSquared() > 0.04)
	{
		Yaw = TWEnemyMath::YawOf(Facing);
	}

	const FQuat Want = TWLookRotation(Facing, Up);
	Pose = FQuat::Slerp(Pose, Want, TWExpAlpha(16.0, Dt)).GetNormalized();
	SetActorRotation(Pose);
	Gait.Tick(Dt, GetActorLocation(), Pose, bLeaping ? FVector::ZeroVector : Velocity, bLeaping ? 30.0 : TWCrawler_Drop, Query);
	PoseBody(Dt);

	const bool bWind = Intent.bCharge;
	TickCharge(PartPoint(SegFront, TEXT("eye")), Dt, 20.0f);
	if (bNewAlert)
	{
		Sound(TEXT("S_Crawler_Leap"), GetActorLocation(), 0.7f, 1.5f, 5000.0f);
	}
	if (IsValid(Loop))
	{
		const double Pace = FMath::Clamp(Velocity.Size() / 650.0, 0.0, 1.3);
		Loop->SetVolumeMultiplier(static_cast<float>(0.2 + 0.7 * Pace));
		Loop->SetPitchMultiplier(static_cast<float>((bWind ? 1.35 : 0.8) + 0.35 * Pace) * Tempo());
	}
	const bool bCooling = Brain.State == ETWBrain::Recover || Brain.State == ETWBrain::Stagger;
	PuffT -= Dt;
	if (bCooling && PuffT <= 0.0)
	{
		PuffT = 0.14;
		UTWRegistry* const Book = Registry();
		if (ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr)
		{
			Fx->Smoke(PartPoint(SegMid, TEXT("core")), Up * 120.0, 11.0f, 0.6f, 0.35f, FLinearColor(0.75f, 0.75f, 0.75f, 1.0f));
		}
	}
	if (bCooling && !bRest)
	{
		Sound(TEXT("S_Steam"), Center(), 0.5f, 1.5f, 3000.0f);
	}
	bRest = bCooling;
}

void ATWCrawler::OnSetDown()
{
	// 壁を伝う途中で掴まれても、放されたら必ず落ちるところから始める
	BeginLeap(Velocity, false);
}

void ATWCrawler::PoseBody(double Dt)
{
	const bool bOpen = Brain.State == ETWBrain::Recover || Brain.State == ETWBrain::Stagger;
	LidOpen = TWEnemyMath::Approach(LidOpen, bOpen && !bLeaping ? 100.0 : 0.0, (bOpen ? 520.0 : 340.0) * Dt);
	Model->SetMotion(Lid, LidOpen);
	const bool bWide = Intent.bCharge || (bLeaping && bAttack && !bBit);
	const double Chatter = Velocity.SizeSquared() > 40000.0 ? 6.0 + 6.0 * FMath::Sin(BrushAngle * 0.11) : 4.0;
	Jaw += ((bWide ? 48.0 : Chatter) - Jaw) * TWExpAlpha(bWide ? 14.0 : 22.0, Dt);
	Model->SetMotion(JawPart[0], Jaw);
	Model->SetMotion(JawPart[1], Jaw);
	BrushAngle = FMath::Fmod(BrushAngle + Dt * (bWide ? 1900.0 : 260.0 + Velocity.Size()), 3600.0);
	Model->SetMotion(Brush, BrushAngle);

	if (bLeaping || ClimbAt.Num() > 0)
	{
		Bend *= FMath::Exp(-8.0 * Dt);
	}
	SetYaw(SegFront, Bend);
	SetYaw(SegRear, -Bend * 0.7);
	// 歩くたびに胴が小さく波打つ。飛びかかる前は身を沈める
	if (SegMid != INDEX_NONE && Def != nullptr)
	{
		const double Wave = FMath::Sin(BrushAngle * 0.05) * FMath::Clamp(Velocity.Size() / 650.0, 0.0, 1.0) * 1.8;
		const double Low = Intent.bCharge ? -13.0 * Intent.Charge01 : (bOpen ? -9.0 : 0.0);
		Model->SetPartRelative(SegMid, FTransform(FRotator(Intent.bCharge ? 7.0 * Intent.Charge01 : 0.0, 0.0, 0.0).Quaternion(), Def->Model.Parts[SegMid].Attach + FVector(0.0, 0.0, Wave + Low)));
	}
	Legs.Pose(*Model, Gait, Pose);
}

void ATWCrawler::TickDead(double Dt)
{
	// 脚の力が抜け、裏返って転がる
	if (!bFlip)
	{
		bFlip = true;
		ClimbAt.Reset();
		ClimbUp.Reset();
		bLeaping = true;
		Velocity = Velocity * 0.5 + Up * 230.0 + FVector(0.0, 0.0, 120.0);
		LeapTime = 0.0;
		Roll = 0.0;
	}
	bAttack = false;
	bBit = true;
	if (bLeaping)
	{
		Leap(Dt);
	}
	Roll = FMath::Min(Roll + Dt * 420.0, 180.0);
	Up = bLeaping ? Up : (Up + (FVector::UpVector - Up) * TWExpAlpha(4.0, Dt)).GetSafeNormal(1e-4, FVector::UpVector);
	const FQuat Base = TWLookRotation(TWPlanar(Facing, Up, FVector::ForwardVector), Up);
	Pose = Base * FQuat(FVector::ForwardVector, FMath::DegreesToRadians(Roll));
	SetActorRotation(Pose);
	const double Lift = 42.0 * (Roll / 180.0);
	Model->SetRelativeLocationAndRotation(Pose.UnrotateVector(Up * Lift), FQuat::Identity, false, nullptr, ETeleportType::None);
	PuffT -= Dt;
	if (PuffT <= 0.0)
	{
		PuffT = 0.2;
		UTWRegistry* const Book = Registry();
		if (ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr)
		{
			Fx->Smoke(Center(), FVector(0.0, 0.0, 70.0), 18.0f, 1.0f, 0.35f, FLinearColor(0.07f, 0.07f, 0.08f, 1.0f));
		}
	}
	Super::TickDead(Dt);
}
