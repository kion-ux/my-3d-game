using UnrealBuildTool;

public class TideWall : ModuleRules
{
	public TideWall(ReadOnlyTargetRules Target) : base(Target)
	{
		PCHUsage = PCHUsageMode.UseExplicitOrSharedPCHs;

		// "Core/TWMover.h" のようにモジュール直下からの相対パスで読む
		PublicIncludePaths.Add(ModuleDirectory);

		PublicDependencyModuleNames.AddRange(new string[]
		{
			"Core",
			"CoreUObject",
			"Engine",
			"InputCore",
			"EnhancedInput",
			"HeadMountedDisplay",
			"XRBase",
			"UMG",
			"Slate",
			"SlateCore"
		});

		PrivateDependencyModuleNames.AddRange(new string[]
		{
			"DeveloperSettings",	// EnhancedInputDeveloperSettings.h の基底クラス
			"PhysicsCore",
			"RenderCore"
		});
	}
}
