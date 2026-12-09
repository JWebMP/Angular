package com.jwebmp.core.base.angular.implementations.configurations;

import com.jwebmp.core.base.angular.client.annotations.angular.NgApp;
import com.jwebmp.core.base.angular.client.annotations.angular.NgComponent;
import com.jwebmp.core.base.angular.client.annotations.boot.NgBootConstructorBody;
import com.jwebmp.core.base.angular.client.annotations.boot.NgBootGlobalField;
import com.jwebmp.core.base.angular.client.annotations.boot.NgBootImportReference;
import com.jwebmp.core.base.angular.client.services.interfaces.INgComponent;
import com.jwebmp.core.base.angular.services.NGApplication;
import com.jwebmp.core.base.html.DivSimple;
import io.github.classgraph.ClassGraph;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * app.config.ts only carries the boot imports and providers, so plugin level constructor bodies and global fields
 * (AG Grid module registration, storage requests, ...) have to land on the boot component itself.
 */
class BootAnnotationsOnBootComponentTest {
    @NgApp(value = "boot-annotations-test", bootComponent = Boot.class)
    static class App extends NGApplication<App> {}

    @NgComponent("boot-annotations-boot")
    static class Boot extends DivSimple<Boot> implements INgComponent<Boot> {}

    @NgComponent("boot-annotations-other")
    static class Other extends DivSimple<Other> implements INgComponent<Other> {}

    @NgBootImportReference(value = "ModuleRegistry as FixtureModuleRegistry", reference = "fixture-grid")
    @NgBootImportReference(value = "Unrelated", reference = "fixture-unrelated")
    @NgBootConstructorBody("FixtureModuleRegistry.registerModules([]);")
    @NgBootGlobalField("fixtureReady: boolean = false;")
    static class Plugin {}

    private ConfigureImportReferences configure(Class<?> component) throws Exception {
        var configure = new ConfigureImportReferences();
        var testClasses = java.nio.file.Path.of(
                getClass().getProtectionDomain().getCodeSource().getLocation().toURI());
        try (var scan = new ClassGraph()
                .enableClasspathEntries(testClasses)
                .enableClassInfo()
                .enableAnnotationInfo()
                .enableExternalClasses()
                .ignoreClassVisibility()
                .acceptPackages(getClass().getPackageName())
                .scan()) {
            configure.addBootAnnotations(component, scan);
        }
        return configure;
    }

    @Test
    void bootComponentReceivesTheConstructorBodyGlobalFieldAndTheImportsTheBodyUses() throws Exception {
        var config = configure(Boot.class).configuration();
        assertTrue(config.getConstructorBodies().stream()
                .anyMatch(b -> b.value().equals("FixtureModuleRegistry.registerModules([]);")));
        assertTrue(config.getGlobalFields().stream()
                .anyMatch(f -> f.value().equals("fixtureReady: boolean = false;")));
        assertTrue(
                config.getImportReferences().stream()
                        .anyMatch(i -> i.value().equals("ModuleRegistry as FixtureModuleRegistry")
                                && i.reference().equals("fixture-grid")),
                config.getImportReferences().toString());
        assertTrue(
                config.getImportReferences().stream().noneMatch(i -> i.value().equals("Unrelated")),
                "imports the body does not use stay in app.config.ts only");
    }

    @Test
    void otherComponentsAreLeftAlone() throws Exception {
        var config = configure(Other.class).configuration();
        assertTrue(config.getConstructorBodies().isEmpty());
        assertTrue(config.getGlobalFields().isEmpty());
        assertTrue(config.getImportReferences().isEmpty());
    }
}
