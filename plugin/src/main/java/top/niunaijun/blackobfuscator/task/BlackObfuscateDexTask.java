package top.niunaijun.blackobfuscator.task;

import org.gradle.api.DefaultTask;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.gradle.workers.WorkAction;
import org.gradle.workers.WorkParameters;
import org.gradle.workers.WorkerExecutor;
import top.niunaijun.blackobfuscator.core.ObfDex;
import top.niunaijun.obfuscator.ObfuscationReport;
import top.niunaijun.obfuscator.SeedRotation;

import javax.inject.Inject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@CacheableTask
public abstract class BlackObfuscateDexTask extends DefaultTask {

    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getDexInputDirs();

    @Input
    public abstract Property<Integer> getDepth();

    @Input
    public abstract Property<Long> getSeed();

    @Input
    public abstract Property<Boolean> getEnableKeyRotation();

    @Input
    public abstract Property<String> getRotationKey();

    @Input
    public abstract Property<String> getRotationScope();

    @Input
    public abstract Property<String> getVariantName();

    @Input
    public abstract Property<Integer> getMaxMethodInsns();

    @Input
    public abstract Property<Boolean> getFailOnError();

    @Input
    public abstract ListProperty<String> getObfClass();

    @Input
    public abstract ListProperty<String> getBlackClass();

    @Optional
    @InputFile
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract RegularFileProperty getMappingFile();

    @OutputFile
    public abstract RegularFileProperty getReportFile();

    @OutputFile
    public abstract RegularFileProperty getMarkerFile();

    private final WorkerExecutor workerExecutor;

    @Inject
    public BlackObfuscateDexTask(WorkerExecutor workerExecutor) {
        this.workerExecutor = workerExecutor;
    }

    @TaskAction
    public void runTask() {
        File report = getReportFile().get().getAsFile();
        File marker = getMarkerFile().get().getAsFile();
        File mapping = getMappingFile().isPresent() ? getMappingFile().get().getAsFile() : null;
        List<File> inputDirs = new ArrayList<>(getDexInputDirs().getFiles());

        workerExecutor.processIsolation().submit(ObfuscateWorkAction.class, params -> {
            params.getInputDirs().set(inputDirs);
            params.getDepth().set(getDepth());
            params.getSeed().set(getSeed());
            params.getEnableKeyRotation().set(getEnableKeyRotation());
            params.getRotationKey().set(getRotationKey());
            params.getRotationScope().set(getRotationScope());
            params.getVariantName().set(getVariantName());
            params.getMaxMethodInsns().set(getMaxMethodInsns());
            params.getFailOnError().set(getFailOnError());
            params.getObfClass().set(getObfClass());
            params.getBlackClass().set(getBlackClass());
            params.getReportFile().set(report);
            params.getMarkerFile().set(marker);
            if (mapping != null) {
                params.getMappingFile().set(mapping);
            }
        });
    }

    public interface Parameters extends WorkParameters {
        ListProperty<File> getInputDirs();

        Property<Integer> getDepth();

        Property<Long> getSeed();

        Property<Boolean> getEnableKeyRotation();

        Property<String> getRotationKey();

        Property<String> getRotationScope();

        Property<String> getVariantName();

        Property<Integer> getMaxMethodInsns();

        Property<Boolean> getFailOnError();

        ListProperty<String> getObfClass();

        ListProperty<String> getBlackClass();

        Property<File> getMappingFile();

        Property<File> getReportFile();

        Property<File> getMarkerFile();
    }

    public abstract static class ObfuscateWorkAction implements WorkAction<Parameters> {
        @Override
        public void execute() {
            Parameters p = getParameters();
            ObfuscationReport merged = new ObfuscationReport();
            long effectiveSeed = computeEffectiveSeed(p);

            for (File inputDir : p.getInputDirs().get()) {
                ObfDex.ObfRequest request = new ObfDex.ObfRequest(
                        inputDir,
                        p.getDepth().get(),
                        p.getObfClass().get().toArray(new String[0]),
                        p.getBlackClass().get().toArray(new String[0]),
                        p.getMappingFile().getOrNull(),
                        effectiveSeed,
                        p.getMaxMethodInsns().get(),
                        p.getFailOnError().get()
                );
                ObfuscationReport one = ObfDex.obf(request);
                mergeReport(merged, one);
            }

            merged.markFinished();
            writeReport(merged, p.getReportFile().get());
            writeMarker(p.getMarkerFile().get());
        }

        private long computeEffectiveSeed(Parameters p) {
            long baseSeed = p.getSeed().get();
            if (!p.getEnableKeyRotation().getOrElse(false)) {
                return baseSeed;
            }
            String rotationKey = p.getRotationKey().getOrElse("");
            String rotationScope = p.getRotationScope().getOrElse("variant");
            String variantName = p.getVariantName().getOrElse("");
            String normalizedScope = rotationScope + ":" + variantName;
            return SeedRotation.deriveSeed(baseSeed, rotationKey, normalizedScope);
        }

        private void mergeReport(ObfuscationReport target, ObfuscationReport source) {
            target.mergeFrom(source);
        }

        private void writeReport(ObfuscationReport report, File reportFile) {
            try {
                report.writeTo(reportFile);
            } catch (IOException e) {
                throw new RuntimeException("Failed to write report file: " + reportFile, e);
            }
        }

        private void writeMarker(File markerFile) {
            File parent = markerFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            try (FileOutputStream fos = new FileOutputStream(markerFile)) {
                fos.write("done".getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new RuntimeException("Failed to write marker: " + markerFile, e);
            }
        }
    }
}
