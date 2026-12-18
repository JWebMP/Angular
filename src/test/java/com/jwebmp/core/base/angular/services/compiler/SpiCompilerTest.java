package com.jwebmp.core.base.angular.services.compiler;

import com.guicedee.client.IGuiceContext;
import com.guicedee.client.utils.Discovery;
import com.jwebmp.core.base.angular.client.AppUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

public class SpiCompilerTest {
    @Test
    void compilesWithRegisteredModulesWithoutClassGraph(@TempDir Path output) throws Exception {
        String mode = System.setProperty("GUICEDEE_DISCOVERY_MODE", "spi");
        String directory = System.setProperty("jwebmp.outputDirectory", output.toString());
        var previous = AppUtils.baseUserDirectory;
        try {
            AppUtils.baseUserDirectory = output.toFile();
            IGuiceContext.instance().inject();
            assertNull(Discovery.scanResult());
            new TypeScriptCompiler(IGuiceContext.get(TypeScriptCompilerTest.TestApp.class)).compileApp();
            Path app = AppUtils.getAppPath(TypeScriptCompilerTest.TestApp.class).toPath();
            assertTrue(Files.readString(app.resolve("package.json")).contains("@angular/core"));
            assertTrue(Files.readString(app.resolve("src/main.ts")).contains("ProductDetail"));
            assertTrue(Files.exists(app.resolve("src/app/com/jwebmp/core/base/angular/modules/services/angular/AngularRoutingModule/AngularRoutingModule.ts")));
        } finally {
            AppUtils.baseUserDirectory = previous;
            if (directory == null) System.clearProperty("jwebmp.outputDirectory");
            else System.setProperty("jwebmp.outputDirectory", directory);
            if (mode == null) System.clearProperty("GUICEDEE_DISCOVERY_MODE");
            else System.setProperty("GUICEDEE_DISCOVERY_MODE", mode);
        }
    }
}
