package top.niunaijun.blackobfuscator.core;

import com.googlecode.dex2jar.tools.Dex2jarCmd;
import com.googlecode.dex2jar.tools.Jar2Dex;
import org.jf.DexLib2Utils;
import org.jf.util.TrieTree;
import top.niunaijun.obfuscator.ObfuscationException;
import top.niunaijun.obfuscator.ObfuscationOptions;
import top.niunaijun.obfuscator.ObfuscationReport;
import top.niunaijun.obfuscator.ObfuscatorConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class ObfDex {

    public static final class ObfRequest {
        public final File inputPath;
        public final int depth;
        public final String[] obfClass;
        public final String[] blackClass;
        public final File mappingFile;
        public final long seed;
        public final int maxMethodInsns;
        public final boolean failOnError;

        public ObfRequest(
                File inputPath,
                int depth,
                String[] obfClass,
                String[] blackClass,
                File mappingFile,
                long seed,
                int maxMethodInsns,
                boolean failOnError
        ) {
            this.inputPath = inputPath;
            this.depth = depth;
            this.obfClass = obfClass == null ? new String[0] : obfClass;
            this.blackClass = blackClass == null ? new String[0] : blackClass;
            this.mappingFile = mappingFile;
            this.seed = seed;
            this.maxMethodInsns = maxMethodInsns;
            this.failOnError = failOnError;
        }
    }

    public static ObfuscationReport obf(ObfRequest request) {
        ObfuscationReport report = new ObfuscationReport();
        Mapping mapping = new Mapping(request.mappingFile == null ? null : request.mappingFile.getAbsolutePath());
        try {
            traverseAndHandle(request.inputPath, request, mapping, report);
        } finally {
            report.markFinished();
        }
        return report;
    }

    private static void traverseAndHandle(File file, ObfRequest request, Mapping mapping, ObfuscationReport report) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) {
                return;
            }
            Arrays.sort(children, Comparator.comparing(File::getName));
            for (File child : children) {
                traverseAndHandle(child, request, mapping, report);
            }
            return;
        }
        handleDex(file, request, mapping, report);
    }

    private static void handleDex(File input, ObfRequest request, Mapping mapping, ObfuscationReport report) {
        if (!input.getAbsolutePath().endsWith(".dex")) {
            return;
        }
        File tempJar = null;
        File splitDex = null;
        File obfDex = null;
        try {
            tempJar = createTempSibling(input, "_obf_", ".jar");
            splitDex = createTempSibling(input, "_split_", ".dex");
            obfDex = createTempSibling(input, "_obf_", ".dex");

            List<String> obfClassList = resolveWithMappingOptimized(request.obfClass, mapping);
            List<String> blackClassList = resolveWithMappingOptimized(request.blackClass, mapping);

            long classCount = DexLib2Utils.splitDex(input, splitDex, obfClassList, blackClassList);
            if (classCount <= 0) {
                return;
            }

            final ObfuscationOptions options = new ObfuscationOptions(
                    request.depth,
                    request.seed,
                    request.maxMethodInsns,
                    request.failOnError
            );
            new Dex2jarCmd(new ObfuscatorConfiguration() {
                @Override
                public ObfuscationOptions getOptions() {
                    return options;
                }

                @Override
                public ObfuscationReport getReport() {
                    return report;
                }
            }).doMain("-f", splitDex.getAbsolutePath(), "-o", tempJar.getAbsolutePath());

            new Jar2Dex().doMain("-f", "-o", obfDex.getAbsolutePath(), tempJar.getAbsolutePath());
            DexLib2Utils.mergerAndCoverDexFile(input, obfDex, input);
        } catch (Throwable throwable) {
            ObfuscationException exception = new ObfuscationException(
                    input.getName(),
                    "*",
                    "dex_file",
                    throwable
            );
            report.onFailure(exception);
            if (request.failOnError) {
                throw exception;
            }
        } finally {
            deleteIfExists(tempJar);
            deleteIfExists(splitDex);
            deleteIfExists(obfDex);
        }
    }

    private static List<String> resolveWithMapping(String[] rules, Mapping mapping) {
        List<String> resolved = new ArrayList<>(Arrays.asList(rules == null ? new String[0] : rules));
        if (resolved.isEmpty()) {
            return resolved;
        }
        TrieTree tree = new TrieTree();
        tree.addAll(resolved);
        Set<String> result = new LinkedHashSet<>(resolved);
        for (String obfuscatedClass : mapping.getMapping().keySet()) {
            if (tree.search(obfuscatedClass)) {
                String original = mapping.get(obfuscatedClass);
                if (original != null) {
                    result.add(original);
                }
            }
        }
        return new ArrayList<>(result);
    }

    private static void deleteIfExists(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] files = file.listFiles();
            if (files != null) {
                for (File child : files) {
                    deleteIfExists(child);
                }
            }
        }
        file.delete();
    }

    private static File createTempSibling(File input, String infix, String suffix) throws IOException {
        File dir = input.getParentFile();
        String name = input.getName().replace(".dex", "");
        return Files.createTempFile(
                dir.toPath(),
                "blackobf_" + name + infix,
                suffix
        ).toFile();
    }

    private static boolean hasMapping(Mapping mapping) {
        return mapping != null && mapping.getMapping() != null && !mapping.getMapping().isEmpty();
    }

    private static List<String> resolveWithMappingOptimized(String[] rules, Mapping mapping) {
        List<String> resolved = new ArrayList<>(Arrays.asList(rules == null ? new String[0] : rules));
        if (resolved.isEmpty() || !hasMapping(mapping)) {
            return resolved;
        }
        return resolveWithMapping(rules, mapping);
    }
}
