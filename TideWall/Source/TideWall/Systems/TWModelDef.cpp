// 模型定義の名前引き(表の中身は Generated/TWDefs.cpp)
#include "Systems/TWModelDef.h"

int32 FTWModelDef::FindPart(const TCHAR* InName) const
{
	if (InName == nullptr || *InName == 0)
	{
		return INDEX_NONE;
	}
	for (int32 I = 0; I < Parts.Num(); ++I)
	{
		if (Parts[I].Name != nullptr && FCString::Stricmp(Parts[I].Name, InName) == 0)
		{
			return I;
		}
	}
	return INDEX_NONE;
}

bool FTWModelDef::FindPoint(const TCHAR* InName, FVector& Out) const
{
	if (InName == nullptr || *InName == 0)
	{
		return false;
	}
	for (const FTWPointDef& Point : Points)
	{
		if (Point.Name != nullptr && FCString::Stricmp(Point.Name, InName) == 0)
		{
			Out = Point.P;
			return true;
		}
	}
	return false;
}
