// VR 空間に浮かぶ表示板。手首の計器と、レーザーで押すメニュー盤の 2 種類
#pragma once

#include "Components/WidgetComponent.h"
#include "UI/TWPages.h"
#include "TWPanel.generated.h"

class ATWGameMode;
class ATWPawn;
class UTWHand;
class UTWSave;

/** 表示板の土台。中身が変わったときだけ描き直す */
UCLASS(Abstract)
class TIDEWALL_API UTWPanel : public UWidgetComponent
{
	GENERATED_BODY()

public:
	UTWPanel();
	/** 画素数と実寸 (幅 cm) */
	void Open(FIntPoint Pixels, float WidthCm);

protected:
	TSharedPtr<FTWCanvasModel> Canvas;
	TSharedPtr<STWCanvas> View;                 // 描く部品。Slate が無い環境では空のまま
	FIntPoint Px = FIntPoint(512, 256);
	void Redraw();
};

/** 手首の計器: 体力、残弾、目標までの距離と方向、波、得点、スタイル */
UCLASS()
class TIDEWALL_API UTWWristPanel : public UTWPanel
{
	GENERATED_BODY()

public:
	void Refresh(double Dt, const ATWPawn& Pawn, const ATWGameMode* Mode);

private:
	double Clock = 0.0;
	uint32 LastHash = 0;
	FTWWristView Shown;                         // 使い回して毎回の確保を避ける
};

/** 視界の少し下に遅れて付いてくる字幕と加点表示 */
UCLASS()
class TIDEWALL_API UTWCaptionPanel : public UTWPanel
{
	GENERATED_BODY()

public:
	void Refresh(double Dt, const ATWPawn& Pawn, const ATWGameMode* Mode);

private:
	uint32 LastHash = 0;
	FVector Smooth = FVector::ZeroVector;       // 目から見た向き。位置で遅らせると走っただけで置いていかれる
	double Reach = 1.0;                         // 本来の距離に対する割合。壁の手前へ寄せる
	bool bPlaced = false;
};

/** 倒した敵の近くに短く出る技名と段位。視線の中央と、その下の字幕には重ねず、必ず少し上に置く */
UCLASS()
class TIDEWALL_API UTWTrickPanel : public UTWPanel
{
	GENERATED_BODY()

public:
	void Refresh(double Dt, const ATWPawn& Pawn, const ATWGameMode* Mode);

private:
	FVector Anchor = FVector::ZeroVector;       // 倒した敵の少し上
	double Depth = 0.0;                         // 目からの距離。壁があれば手前へ寄せる
	double Age = 1.0e9;
	int32 SeenKills = 0;
};

/** メニュー盤: 開始・設定・再挑戦・結果 */
UCLASS()
class TIDEWALL_API UTWMenuPanel : public UTWPanel
{
	GENERATED_BODY()

public:
	enum class EPage : uint8 { Title, Settings, Pause, Failed, Result, Help, Loadout };

	void Show(EPage InPage, const FVector& Eye, const FRotator& View);
	void Hide();
	bool IsShown() const { return bShown; }
	EPage Page() const { return Current; }
	/** 手から出したレーザーで選ぶ。bClick は引き金を引いた瞬間 */
	void Point(const FVector& From, const FVector& Dir, bool bClick, double Dt, ATWPawn& Pawn, ATWGameMode* Mode, FVector& OutHit);
	void Refresh(double Dt, ATWPawn& Pawn, ATWGameMode* Mode);

private:
	TArray<FTWMenuButton> Buttons;
	EPage Current = EPage::Title;
	EPage Back = EPage::Title;
	int32 HoverId = INDEX_NONE;
	bool bShown = false;
	bool bDirty = true;
	bool bUnsaved = false;                      // 設定を変えた。頁を離れるときに保存する
	double SaveIn = 0.0;                        // 変えた設定を書き込むまでの秒数
	int32 Armed = INDEX_NONE;                   // 進行を捨てるボタンは 2 度押し
	double ArmedLeft = 0.0;
	int32 Tab = 0;
	double Away = 0.0;                          // 盤から目を離している秒数
	double Age = 0.0;
	FTWMenuView Shown;

	void Place(const FVector& Eye, const FRotator& View);
	void Go(EPage InPage);
	void FillRows(const UTWSave& Save, bool bFlat);
	void FillGear(const UTWSave& Save);
	void ChangeGear(int32 Place, int32 Pick, ATWPawn& Pawn);
	void ChangeSetting(int32 Row, int32 Step, ATWPawn& Pawn);
	void SaveSettings();
	void Layout(const ATWPawn& Pawn, const ATWGameMode* Mode);
	void Press(int32 Id, ATWPawn& Pawn, ATWGameMode* Mode);
};
