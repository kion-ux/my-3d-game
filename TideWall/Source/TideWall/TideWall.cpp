// TIDEWALL モジュール本体
#include "TideWall.h"

#include "Modules/ModuleManager.h"
#include "Player/TWInput.h"

DEFINE_LOG_CATEGORY(LogTideWall);

/** OpenXR はセッション開始時に登録済みの入力しか受け付けないので、入力アセットが無い場合の予備を起動時に登録する */
class FTideWallModule : public FDefaultGameModuleImpl
{
public:
	virtual void StartupModule() override
	{
		FDefaultGameModuleImpl::StartupModule();
		UTWInput::RegisterFallback();
	}
};

IMPLEMENT_PRIMARY_GAME_MODULE(FTideWallModule, TideWall, "TideWall");
