package com.jwebmp.core.base.angular.services.compiler;

import com.guicedee.client.IGuiceContext;
import com.jwebmp.core.base.angular.client.AppUtils;
import com.jwebmp.core.base.angular.client.annotations.angular.NgApp;
import com.jwebmp.core.base.angular.services.NGApplication;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeneratedBrowserFixtureTest {
    @Test
    void generatesAppAndInstallsBrowserSpec() throws Exception {
        IGuiceContext.instance().inject();
        var app = IGuiceContext.get(QualificationApp.class);
        new TypeScriptCompiler(app).compileApp();

        var output = AppUtils.getAppPath(QualificationApp.class).toPath();
        assertTrue(Files.isRegularFile(output.resolve("src/main.ts")));
        assertTrue(Files.isRegularFile(output.resolve("tsconfig.spec.json")));
        Files.copy(Path.of("src/browser-test/qualification.spec.ts"), output.resolve("src/qualification.spec.ts"),
                REPLACE_EXISTING);
    }

    @NgApp(value = "qualification-app", bootComponent = QualificationFixtureComponent.class)
    public static class QualificationApp extends NGApplication<QualificationApp> {}
}
