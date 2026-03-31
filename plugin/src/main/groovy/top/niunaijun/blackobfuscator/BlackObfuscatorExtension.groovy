package top.niunaijun.blackobfuscator
import org.gradle.api.Project

class BlackObfuscatorExtension {
    boolean enabled = false
    int depth = 1
    String[] obfClass = []
    String[] blackClass = []
    long seed = 20260331L
    boolean failOnError = true
    int maxMethodInsns = 8000
    String reportFile

    BlackObfuscatorExtension(Project project) {

    }


    @Override
    public String toString() {
        return "BlackObfuscatorExtension{" +
                "enabled=" + enabled +
                ", depth=" + depth +
                ", obfClass=" + Arrays.toString(obfClass) +
                ", blackClass=" + Arrays.toString(blackClass) +
                ", seed=" + seed +
                ", failOnError=" + failOnError +
                ", maxMethodInsns=" + maxMethodInsns +
                ", reportFile='" + reportFile + '\'' +
                '}';
    }
}
