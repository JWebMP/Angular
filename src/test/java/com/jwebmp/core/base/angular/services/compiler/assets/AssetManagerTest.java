package com.jwebmp.core.base.angular.services.compiler.assets;

import com.jwebmp.core.base.angular.AngularApp;
import com.jwebmp.core.base.angular.client.AppUtils;
import com.jwebmp.core.base.angular.client.annotations.angularconfig.NgScript;
import com.jwebmp.core.base.angular.client.annotations.angularconfig.NgStyleSheet;
import com.jwebmp.core.base.angular.client.services.interfaces.IComponent;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Drives the real {@link AssetManager} against {@link NgScript} and {@link NgStyleSheet} annotations that are
 * discovered on the classpath, and checks the ordering, naming and replacement rules plus the generated angular.json.
 */
class AssetManagerTest {
    private static final String PREFIX = "node_modules/assetfix/";

    // ---- script fixtures, sort orders chosen so that they cannot clash with a real plugin
    @NgScript(value = PREFIX + "late.js", sortOrder = 9100)
    static class LateScript {}

    @NgScript(value = PREFIX + "early.js", sortOrder = 9000)
    static class EarlyScript {}

    /** Two named entries for the same library: the later one wins but keeps the first one's position. */
    @NgScript(value = PREFIX + "lib-1.0.js", name = "assetfix-lib", sortOrder = 9010)
    @NgScript(value = PREFIX + "lib-2.0.js", name = "assetfix-lib", sortOrder = 9020)
    static class VersionedScripts {}

    /** Replaces the early script by key; the replacement also appears under its own key. */
    @NgScript(value = PREFIX + "replacement.js", sortOrder = 9030, replaces = PREFIX + "early.js")
    static class ReplacingScript {}

    // ---- stylesheet fixtures
    @NgStyleSheet(value = PREFIX + "b.css", sortOrder = 9100)
    static class StyleB {}

    @NgStyleSheet(value = PREFIX + "a.css", sortOrder = 9000)
    static class StyleA {}

    @NgStyleSheet(value = PREFIX + "theme-light.css", name = "assetfix-theme", sortOrder = 9050)
    @NgStyleSheet(value = PREFIX + "theme-dark.css", name = "assetfix-theme", sortOrder = 9060)
    static class ThemedStyles {}

    @NgStyleSheet(value = PREFIX + "override-b.css", sortOrder = 9070, replaces = PREFIX + "b.css")
    static class ReplacingStyle {}

    private static List<String> fixtures(Iterable<String> all) {
        List<String> result = new ArrayList<>();
        for (String entry : all) {
            if (entry.startsWith(PREFIX)) {
                result.add(entry.substring(PREFIX.length()));
            }
        }
        return result;
    }

    private static AssetManager manager() {
        IComponent.getCurrentAppFile().set(AppUtils.getAppPath(AngularApp.class));
        return new AssetManager(new AngularApp());
    }

    @Test
    void scriptsAreOrderedBySortOrderAndDuplicateNamesKeepTheLastValueAtTheFirstPosition() {
        AssetManager manager = manager();
        manager.processScripts();

        // early(9000) is replaced by replacement.js, the versioned library keeps one entry with the later file,
        // and the replacement script contributes its own value once
        assertEquals(
                List.of("replacement.js", "lib-2.0.js", "late.js"),
                fixtures(manager.getScripts()));
    }

    @Test
    void aReplacedScriptIsNoLongerLoadedAndNoOlderVersionLeaks() {
        AssetManager manager = manager();
        manager.processScripts();

        assertFalse(manager.getScripts().contains(PREFIX + "early.js"));
        assertFalse(manager.getScripts().contains(PREFIX + "lib-1.0.js"));
    }

    @Test
    void stylesheetsUseTheSameOrderingNamingAndReplacementRules() {
        AssetManager manager = manager();
        manager.processStylesheets();

        assertEquals(
                List.of("a.css", "theme-dark.css", "override-b.css"),
                fixtures(manager.getStylesGlobal()));
        assertFalse(manager.getStylesGlobal().contains(PREFIX + "b.css"));
        assertFalse(manager.getStylesGlobal().contains(PREFIX + "theme-light.css"));
    }

    @Test
    void applicationStylesheetsAreAppendedUnderPublicAssetsAfterTheLibraryStylesheets() {
        AssetManager manager = manager();
        manager.processStylesheets();

        List<String> styles = new ArrayList<>(manager.getStylesGlobal());
        assertEquals("public/assets/testasset.css", styles.get(styles.size() - 1));
        assertTrue(styles.indexOf(PREFIX + "a.css") < styles.indexOf("public/assets/testasset.css"));
    }

    @Test
    void theApplicationDeclaresNoScriptsOfItsOwnSoOnlyAnnotatedOnesAreEmitted() {
        AssetManager manager = manager();
        manager.processScripts();

        assertTrue(manager.getScripts().stream().noneMatch(s -> s.startsWith("public/assets/")));
    }

    @Test
    void processingTwiceDoesNotDuplicateEntries() {
        AssetManager manager = manager();
        manager.processScripts();
        manager.processScripts();
        manager.processStylesheets();
        manager.processStylesheets();

        assertEquals(3, fixtures(manager.getScripts()).size());
        assertEquals(3, fixtures(manager.getStylesGlobal()).size());
    }

    @Test
    void angularJsonListsTheScriptsAndStylesInBothBuildTargets() throws Exception {
        AssetManager manager = manager();
        Map<String, String> namedAssets = manager.processAssets();
        manager.processStylesheets();
        manager.processScripts();
        File appPath = AppUtils.getAppPath(AngularApp.class);

        manager.renderAngularApplicationFiles(
                appPath, AngularApp.class, namedAssets, new AngularApp(),
                com.guicedee.client.IGuiceContext.get(
                        com.guicedee.modules.services.jsonrepresentation.ObjectBinderKeys.DefaultObjectMapper));

        File angularJson = AppUtils.getAngularJsonPath(AngularApp.class, false);
        assertTrue(angularJson.exists());
        JsonNode root = JsonMapper.builder().build().readTree(Files.readString(angularJson.toPath()));
        JsonNode architect = root.at("/projects/JWebMP/architect");
        assertFalse(architect.isMissingNode(), "workspace project is generated");

        for (String target : List.of("build", "test")) {
            JsonNode options = architect.at("/" + target + "/options");
            if (options.isMissingNode()) {
                continue;
            }
            List<String> scripts = new ArrayList<>();
            options.at("/scripts").forEach(n -> scripts.add(n.asString()));
            List<String> styles = new ArrayList<>();
            options.at("/styles").forEach(n -> styles.add(n.asString()));
            assertEquals(List.of("replacement.js", "lib-2.0.js", "late.js"), fixtures(scripts), target + " scripts");
            assertEquals(List.of("a.css", "theme-dark.css", "override-b.css"), fixtures(styles), target + " styles");
            assertTrue(styles.contains("public/assets/testasset.css"), target + " application stylesheet");
        }
    }

    @Test
    void everyDeclaredScriptAndStylesheetPathUsesTheNodeModulesOrAppAssetsConvention() {
        // convention: scripts and styles are workspace relative node_modules paths (or app assets). @angular/build
        // also resolves bare module specifiers, but mixed spellings make replacement by name unreliable. Only the
        // fixtures and the plugins on this test classpath are checked.
        AssetManager manager = manager();
        manager.processScripts();
        manager.processStylesheets();

        for (String entry : manager.getScripts()) {
            assertTrue(entry.startsWith("node_modules/") || entry.startsWith("public/assets/"), entry);
        }
        for (String entry : manager.getStylesGlobal()) {
            assertTrue(entry.startsWith("node_modules/") || entry.startsWith("public/assets/"), entry);
        }
    }
}
