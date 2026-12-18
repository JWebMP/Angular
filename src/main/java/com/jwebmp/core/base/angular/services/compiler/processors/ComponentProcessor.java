package com.jwebmp.core.base.angular.services.compiler.processors;

import com.guicedee.client.utils.Discovery;
import com.guicedee.client.utils.ClassLoading;

import com.guicedee.client.IGuiceContext;
import com.jwebmp.core.base.angular.client.services.interfaces.IComponent;
import com.jwebmp.core.base.angular.client.services.interfaces.INgApp;
import com.jwebmp.core.base.angular.services.compiler.files.TypeScriptFileManager;
import io.github.classgraph.ClassInfo;
import lombok.extern.log4j.Log4j2;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Responsible for batch processing of components
 */
@Log4j2
public class ComponentProcessor {
    private final INgApp<?> app;
    private final TypeScriptFileManager fileManager;
    private Predicate<Class<?>> packageFilter;
    private Predicate<ClassInfo> packageFilterClassInfo;

    /**
     * Constructor
     *
     * @param app The Angular application
     * @param fileManager The TypeScript file manager
     */
    public ComponentProcessor(INgApp<?> app, TypeScriptFileManager fileManager) {
        this.app = app;
        this.fileManager = fileManager;

        // Initialize the package filters after app is set
        this.packageFilter = a -> {
            String packageName = a.getPackageName();
            return packageName.startsWith("com.jwebmp")
                    || packageName.startsWith("com.guicedee")
                    || packageName.startsWith(app.getClass().getPackageName());
        };

        this.packageFilterClassInfo = a -> {
            String packageName = a.getPackageName();
            return packageName.startsWith("com.jwebmp")
                    || packageName.startsWith("com.guicedee")
                    || packageName.startsWith(app.getClass().getPackageName());
        };
    }

    /**
     * Processes multiple components at once, generating TypeScript and writing to files
     *
     * @param components The components to process
     * @param forceWrite Whether to force writing files even if content hasn't changed
     * @return Map of components to their written files
     */
    public Map<IComponent<?>, File> processComponents(Collection<IComponent<?>> components, boolean forceWrite) {
        return fileManager.processComponents(components, forceWrite);
    }

    /**
     * Processes all components of a specific type
     *
     * @param componentType The type of components to process
     * @param forceWrite    Whether to force writing files even if content hasn't changed
     * @return Map of components to their written files
     */
    public <T> Map<IComponent<?>, File> processComponentsOfType(Class<T> componentType, boolean forceWrite) {
        List<IComponent<?>> components = new ArrayList<>();

        // Find all components of the specified type
        var scan = Discovery.scanResult();
        if (scan == null) {
            for (Class<?> type : Discovery.registeredClasses()) {
                addComponent(componentType, components, type);
            }
        } else {
            for (ClassInfo info : scan.getAllClasses()) {
                try {
                    addComponent(componentType, components, ClassLoading.loadClass(info));
                } catch (LinkageError | RuntimeException ignored) {
                    // Optional classes may reference unavailable dependencies.
                }
            }
        }
        return processComponents(components, forceWrite);
    }

    private void addComponent(Class<?> componentType, List<IComponent<?>> components, Class<?> type) {
        if (componentType.isAssignableFrom(type) && Discovery.isConcrete(type)) {
            try {
                components.add((IComponent<?>) IGuiceContext.get(type));
            } catch (RuntimeException ignored) {
                // Preserve best-effort discovery for components that cannot be injected.
            }
        }
    }

    /**
     * Gets the package filter predicate
     *
     * @return The package filter predicate
     */
    public Predicate<Class<?>> getPackageFilter() {
        return packageFilter;
    }

    /**
     * Gets the package filter predicate for ClassInfo
     *
     * @return The package filter predicate for ClassInfo
     */
    public Predicate<ClassInfo> getPackageFilterClassInfo() {
        return packageFilterClassInfo;
    }
}
