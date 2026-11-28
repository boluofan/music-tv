package top.boluofan.musictv;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * 扫码网页样式一致性守卫。
 * 所有页面必须通过 ScanPageHtml.page()/resultPage() 生成，
 * 禁止在页面源码里内联 <style> 或完整 HTML 文档。
 */
public class ScanPageStyleTest {

    private static final String[] SCAN_PAGES = {
            "ui/config/ConfigWebServer.kt",
            "data/config/KaraokeOrderWebServer.kt",
            "ui/search/SearchWebServer.kt",
            "ui/settings/LogDownloadServer.kt"
    };

    @Test
    public void allScanPagesUseSharedHtmlSkeleton() throws Exception {
        File root = sourceRoot();
        for (String relative : SCAN_PAGES) {
            File file = new File(root, relative);
            assertTrue("缺少扫码页源码: " + relative, file.isFile());
            String source = read(file);
            assertFalse(relative + " 仍在页面里内联 <style>，请改用 ScanPageHtml.page()",
                    source.contains("<style"));
            assertFalse(relative + " 仍在页面里内联 HTML 文档，请改用 ScanPageHtml.page()",
                    source.toLowerCase(Locale.ROOT).contains("<!doctype html>"));
            assertTrue(relative + " 未调用 ScanPageHtml", source.contains("ScanPageHtml."));
        }
    }

    @Test
    public void noOtherKotlinSourceInlinesPageStyles() throws Exception {
        File root = sourceRoot();
        List<File> all = new ArrayList<>();
        collectKotlinFiles(root, all);
        for (File file : all) {
            if (file.getName().equals("ScanPageHtml.kt")) continue;
            String source = read(file);
            assertFalse(file.getName() + " 内联了 <style>，请把样式加到 ScanPageHtml.BASE_CSS",
                    source.contains("<style>"));
        }
    }

    @Test
    public void sharedSkeletonKeepsKeyStyleTokens() throws Exception {
        String source = read(new File(sourceRoot(), "ui/components/ScanPageHtml.kt"));
        assertTrue("共用样式丢失深浅色适配", source.contains("prefers-color-scheme"));
        assertTrue("共用样式丢失安全区适配", source.contains("safe-area-inset-bottom"));
        assertTrue("共用样式丢失底部标签栏", source.contains("--tabbar"));
        assertTrue("缺少页面生成入口", source.contains("fun page("));
        assertTrue("缺少结果页生成入口", source.contains("fun resultPage("));
    }

    private static void collectKotlinFiles(File dir, List<File> out) {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) collectKotlinFiles(child, out);
            else if (child.getName().endsWith(".kt")) out.add(child);
        }
    }

    private static String read(File file) throws Exception {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static File sourceRoot() {
        File dir = new File(System.getProperty("user.dir")).getAbsoluteFile();
        for (int i = 0; i < 5 && dir != null; i++) {
            File appModule = new File(dir, "app/src/main/java/top/boluofan/musictv");
            if (appModule.isDirectory()) return appModule;
            File rootModule = new File(dir, "src/main/java/top/boluofan/musictv");
            if (rootModule.isDirectory()) return rootModule;
            dir = dir.getParentFile();
        }
        throw new IllegalStateException("找不到源码目录，请从项目内运行单元测试");
    }
}
