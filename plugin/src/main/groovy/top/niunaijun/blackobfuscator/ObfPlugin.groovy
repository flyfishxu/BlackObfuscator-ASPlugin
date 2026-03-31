package top.niunaijun.blackobfuscator

import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import com.android.build.api.variant.CanMinifyCode
import com.android.build.api.variant.ApplicationVariant
import com.android.build.gradle.internal.scope.InternalMultipleArtifactType
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.tasks.TaskProvider
import top.niunaijun.blackobfuscator.task.BlackObfuscateDexTask

import java.util.Arrays

class ObfPlugin implements Plugin<Project> {
    static final String PLUGIN_NAME = "BlackObfuscator"
    static BlackObfuscatorExtension sObfuscatorExtension

    @Override
    void apply(Project project) {
        sObfuscatorExtension = project.extensions.create(PLUGIN_NAME, BlackObfuscatorExtension, project)

        ApplicationAndroidComponentsExtension androidComponents =
                project.extensions.findByType(ApplicationAndroidComponentsExtension)
        if (androidComponents == null) {
            project.logger.warn("[BlackObfuscator] Android application plugin not found, skip configuration.")
            return
        }

        androidComponents.onVariants(androidComponents.selector().all()) { ApplicationVariant variant ->
            if (!sObfuscatorExtension.enabled) {
                return
            }
            String variantName = variant.name
            String variantCap = upperCaseFirst(variantName)
            TaskProvider<BlackObfuscateDexTask> obfTask = project.tasks.register(
                    "blackObfuscate${variantCap}Dex",
                    BlackObfuscateDexTask
            ) { task ->
                task.group = "blackobfuscator"
                task.description = "Run BlackObfuscator on dex artifacts for ${variantName}"
                task.depth.set(sObfuscatorExtension.depth)
                task.seed.set(sObfuscatorExtension.seed)
                task.enableKeyRotation.set(sObfuscatorExtension.enableKeyRotation)
                task.rotationKey.set(sObfuscatorExtension.rotationKey ?: "")
                task.rotationScope.set(sObfuscatorExtension.rotationScope ?: "variant")
                task.variantName.set(variantName)
                task.maxMethodInsns.set(sObfuscatorExtension.maxMethodInsns)
                task.failOnError.set(sObfuscatorExtension.failOnError)
                task.obfClass.set(Arrays.asList(sObfuscatorExtension.obfClass ?: new String[0]))
                task.blackClass.set(Arrays.asList(sObfuscatorExtension.blackClass ?: new String[0]))
                task.dexInputDirs.from(resolveDexArtifacts(variant))
                if (variant instanceof CanMinifyCode && ((CanMinifyCode) variant).isMinifyEnabled()) {
                    task.mappingFile.set(variant.artifacts.get(SingleArtifact.OBFUSCATION_MAPPING_FILE.INSTANCE))
                }

                if (sObfuscatorExtension.reportFile != null && sObfuscatorExtension.reportFile.trim().length() > 0) {
                    task.reportFile.set(project.layout.projectDirectory.file(sObfuscatorExtension.reportFile))
                } else {
                    task.reportFile.set(project.layout.buildDirectory.file("reports/blackobfuscator/${variantName}.json"))
                }
                task.markerFile.set(project.layout.buildDirectory.file("intermediates/blackobfuscator/${variantName}/done.marker"))
            }
            wireTaskGraph(project, variantCap, obfTask)
        }

        project.afterEvaluate {
            project.logger.lifecycle("=====BlackObfuscator=====")
            project.logger.lifecycle(sObfuscatorExtension.toString())
            project.logger.lifecycle("=========================")
        }
    }

    private Object resolveDexArtifacts(ApplicationVariant variant) {
        Object artifacts = variant.artifacts
        try {
            return artifacts.getAll(InternalMultipleArtifactType.DEX.INSTANCE)
        } catch (MissingMethodException ignored) {
            // AGP analytics wrapper exposes only public MultipleArtifact API.
            // Fallback to underlying ArtifactsImpl to reach internal DEX artifact.
            Object delegate = artifacts.metaClass.hasProperty(artifacts, "delegate") ? artifacts.delegate : null
            if (delegate != null) {
                return delegate.getAll(InternalMultipleArtifactType.DEX.INSTANCE)
            }
            throw ignored
        }
    }

    private void wireTaskGraph(Project project, String variantCap, TaskProvider<BlackObfuscateDexTask> taskProvider) {
        bindTaskDependency(project, "assemble${variantCap}", taskProvider)
        bindTaskDependency(project, "bundle${variantCap}", taskProvider)
        bindTaskDependency(project, "package${variantCap}", taskProvider)
        bindTaskDependency(project, "package${variantCap}Bundle", taskProvider)
        bindTaskDependency(project, "package${variantCap}UniversalApk", taskProvider)
    }

    private void bindTaskDependency(Project project, String taskName, TaskProvider<BlackObfuscateDexTask> taskProvider) {
        project.tasks.matching { Task task -> task.name == taskName }.configureEach { Task task ->
            task.dependsOn(taskProvider)
        }
    }

    private String upperCaseFirst(String val) {
        if (val == null || val.isEmpty()) {
            return ""
        }
        char[] arr = val.toCharArray()
        arr[0] = Character.toUpperCase(arr[0])
        return new String(arr)
    }
}
