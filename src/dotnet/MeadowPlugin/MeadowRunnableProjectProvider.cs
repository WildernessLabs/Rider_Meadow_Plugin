using System;
using System.Collections.Generic;
using System.Linq;
using JetBrains.Application.Parts;
using JetBrains.ProjectModel;
using JetBrains.ReSharper.Features.Running;
using JetBrains.Rider.Model;
using JetBrains.Util;

namespace MeadowPlugin;

[SolutionComponent(Instantiation.DemandAnyThreadSafe)]
public class MeadowRunnableProjectProvider : IRunnableProjectProvider
{
    private const string MeadowOsSdkPrefix = "Meadow.Sdk";
    private static readonly RunnableProjectKind OurProjectKind = new("Meadow");
    
    public RunnableProject? CreateRunnableProject(IProject project, string name, string fullName, IconModel? icon)
    {
        var sdk = project.ProjectProperties.DotNetCorePlatform?.Sdk;
        if (sdk == null) return null;
        if (!sdk.StartsWith(MeadowOsSdkPrefix, StringComparison.OrdinalIgnoreCase)) return null;
        
        
        // Meadow OS 2.x apps target netstandard2.1, and 3.x apps target net10.0
        var projectOutputs = project.TargetFrameworkIds.Where(x => x.IsNetStandard || x.IsNetCoreApp).Select(tfm =>
            ProjectOutputBuilder.Create(
                tfm.ToRdTargetFrameworkInfo(),
                project.GetOutputFilePath(tfm),
                [],
                project.GetOutputFilePath(tfm).Directory)).ToList();
        
        return new RunnableProject(
            name,
            fullName,
            project.ProjectFileLocation.NormalizeSeparators(FileSystemPathEx.SeparatorStyle.Unix),
            OurProjectKind,
            projectOutputs,
            [],
            null,
            []);
    }

    public IEnumerable<RunnableProjectKind> HiddenRunnableProjectKinds { get; } =
        new[] {   
            CommonRunnableProjectKinds.StaticMethod
        };
}