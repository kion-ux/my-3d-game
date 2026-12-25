// 試験用の CoreMinimal。コアが使ってよい UE の名前だけを、公開 API の知識から自作した小さな実装で提供する。
// 方針: 迷ったら本物より厳しくする(ここで通れば UE でも通る)。本物に無い便利関数は足さない。
#pragma once

#include "TWShim/Platform.h"
#include "TWShim/Format.h"
#include "TWShim/Assert.h"
#include "TWShim/Templates.h"
#include "TWShim/Array.h"
#include "TWShim/String.h"
#include "TWShim/Map.h"
#include "TWShim/Math.h"
#include "TWShim/Reflect.h"
