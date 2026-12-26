// 集中: 敵と敵の弾だけが遅くなる時間。体・手・武器は元の速さのまま。実時間で動く
#pragma once

#include "Core/TWCoreTypes.h"

/** 前の Tick から今の Tick までに起きたこと。Tick の後に読む */
struct FTWFocusEvents
{
	bool bStarted = false;
	bool bEnded = false;
	bool bDenied = false;                   // ゲージが足りず入れない
	bool bDodge = false;                    // 間一髪で始まった
};

struct FTWFocus
{
	// --- 調整値
	double Drain = 22.0;                    // 使っている間の減り(毎秒)。易しい難度では 16
	double MinStart = 25.0;                 // これだけ溜まっていれば入れる
	double MinTime = 0.4;                   // 入ったら、最低この時間は続く
	double SlowScale = 0.28;
	double TimeIn = 0.12;
	double TimeOut = 0.25;
	double DodgeTime = 0.9;                 // 間一髪の無料ぶん
	double DodgeCooldown = 2.5;             // 間一髪から次の間一髪まで
	double AirGravity = 0.45;               // 集中中の空中の重力倍率

	// --- 状態(読み取り用)
	double Meter = 0.0;                     // 0..100
	bool bOn = false;
	double Scale = 1.0;                     // 敵の世界の速さ 1..SlowScale。UTWRegistry::SetWorldScale へ
	FTWFocusEvents Events;

	/** 難度を決めて初めから。ゲージは半分から */
	void Init(bool bEasy);
	/** 倒れた・やり直した。ゲージは残し、すぐ元の速さへ戻す */
	void Cancel();
	/** ゲージを足す。使っている間も溜まる */
	void Gain(double Amount);
	/** 入切の操作。切り替わったら true。間一髪の最中に押すと、ゲージを使う集中へ引き継ぐ */
	bool Toggle();
	/** 間一髪。無料で DodgeTime 秒。使えない間なら false */
	bool TriggerDodge();
	/** 実時間で進める。Dt は 0.1 秒で頭打ち */
	void Tick(double Dt);

	/** 撃破 1 回ぶんのゲージ。Styles は技のビット数 */
	static double KillGain(int32 Styles) { return 6.0 + 3.0 * Styles; }
	/** FTWMover::FocusGravity へ入れる値。速さの移り変わりに合わせて滑らかに変わる */
	double Gravity() const { return 1.0 + (AirGravity - 1.0) * Blend; }
	double Meter01() const { return FMath::Clamp(Meter / 100.0, 0.0, 1.0); }
	bool CanStart() const { return Meter >= MinStart; }
	/** 間一髪の無料ぶんの残り(秒) */
	double DodgeLeft() const { return FreeLeft; }
	/** 効き具合 0..1。覆いの色や音に使う */
	double Alpha() const { return Blend; }

private:
	bool bManual = false;                   // ゲージを使っている
	bool bStopAsked = false;                // 切る操作が MinTime より早かった
	double OnTime = 0.0;
	double FreeLeft = 0.0;
	double Cooldown = 0.0;
	double Phase = 0.0;                     // 0..1 直線の進み
	double Blend = 0.0;                     // Phase をならしたもの
	FTWFocusEvents Pending;
	void Begin();
	void End();
};

/**
 * 弾が体をかすめて通り過ぎたか。最も近づいた瞬間がこのフレームにあり、その距離が Radius 以内なら true。
 * 位置はどれも前と今。Low/High は胸と頭。回避とみなす条件(ダッシュ中か 700 cm/s 以上)は呼ぶ側が見る
 */
bool TWBoltGrazed(const FVector& BoltWas, const FVector& Bolt, const FVector& LowWas, const FVector& HighWas, const FVector& Low, const FVector& High, double Radius = 70.0);
