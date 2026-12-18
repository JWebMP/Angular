package com.jwebmp.core.base.angular.modules.services.angular;

import com.guicedee.client.utils.ClassLoading;
import com.guicedee.client.utils.Discovery;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import java.io.StringWriter;
import tools.jackson.databind.ObjectMapper;
import com.google.common.base.Strings;
import com.google.inject.Singleton;
import com.guicedee.client.IGuiceContext;
import com.jwebmp.core.base.angular.client.annotations.angular.NgApp;
import com.jwebmp.core.base.angular.client.annotations.angular.NgModule;
import com.jwebmp.core.base.angular.client.annotations.boot.NgBootModuleImport;
import com.jwebmp.core.base.angular.client.annotations.references.NgComponentReference;
import com.jwebmp.core.base.angular.client.annotations.references.NgImportReference;
import com.jwebmp.core.base.angular.client.annotations.routing.NgRoutable;
import com.jwebmp.core.base.angular.client.annotations.typescript.TsDependency;
import com.jwebmp.core.base.angular.client.services.interfaces.*;
import com.jwebmp.core.base.angular.services.DefinedRoute;
import com.jwebmp.core.base.interfaces.IComponentHTMLAttributeBase;
import com.jwebmp.core.base.interfaces.IComponentHierarchyBase;
import lombok.extern.log4j.Log4j2;

import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static com.guicedee.modules.services.jsonrepresentation.ObjectBinderKeys.DefaultObjectMapper;
import static com.jwebmp.core.base.angular.client.services.interfaces.AnnotationUtils.getNgComponentReference;
import static com.jwebmp.core.base.angular.client.services.interfaces.AnnotationUtils.getTsFilename;

@NgImportReference(value = "RouterModule, ParamMap,Router", reference = "@angular/router")
@NgImportReference(value = "Routes", reference = "@angular/router")
@NgBootModuleImport("RoutingModule")
@TsDependency(value = "@angular/router", version = "^22.0.0")
@NgModule
// So the initial load sets the app
@Singleton
@Log4j2
public class AngularRoutingModule implements INgModule<AngularRoutingModule> {
    private Class<INgApp<?>> app;
    private List<DefinedRoute<?>> definedRoutesList;
    private static final List<DefinedRoute<?>> routes = Collections.synchronizedList(new ArrayList<>());

    private static RoutingModuleOptions<?> options;

    public static RoutingModuleOptions<?> getOptions() {
        if (options == null) {
            options = new RoutingModuleOptions<>();
        }
        return options;
    }

    public static List<DefinedRoute<?>> getRoutes(Class<INgApp<?>> app) {
        if (routes.isEmpty()) {
            try {
                new AngularRoutingModule().setApp(app).buildRoutes();
            } catch (Throwable T) {
                log.error("Failed to build Angular routing module routes", T);
            }
        }

        // Return a snapshot to avoid ConcurrentModificationException during iteration
        synchronized (routes) {
            return new ArrayList<>(routes);
        }
    }

    @Override
    public Set<String> moduleImports() {
        if (options == null) {
            return Set.of("RouterModule.forRoot(routes)");
        } else {
            try {
                return Set.of("RouterModule.forRoot(routes,"
                        + tools.jackson.databind.json.JsonMapper.builder()
                                .configure(tools.jackson.core.json.JsonWriteFeature.QUOTE_PROPERTY_NAMES, false)
                                .configure(tools.jackson.databind.cfg.EnumFeature.READ_ENUMS_USING_TO_STRING, true)
                                .configure(tools.jackson.databind.cfg.EnumFeature.WRITE_ENUMS_USING_TO_STRING, true)
                                .build()
                                .writeValueAsString(options)
                        + ")");
            } catch (JacksonException e) {
                throw new RuntimeException(e);
            }
        }
    }

    @Override
    public AngularRoutingModule setApp(INgApp<?> app) {
        if (app != null) {
            this.app = (Class<INgApp<?>>) app.getClass();
        }
        return this;
    }

    public AngularRoutingModule setApp(Class<INgApp<?>> app) {
        this.app = app;
        return this;
    }

    @Override
    public List<String> exports() {
        return List.of("RouterModule");
    }

    @Override
    public List<NgImportReference> getAllImportAnnotations() {
        List<NgImportReference> out = INgModule.super.getAllImportAnnotations();
        if (definedRoutesList == null) {
            buildRoutes();
        }
        if (definedRoutesList != null) {
            for (DefinedRoute<?> definedRoute : definedRoutesList) {
                if (definedRoute.getComponent() == null) {
                    continue;
                }
                if (!definedRoute.isLazy()) {
                    NgComponentReference ngComponentReference = getNgComponentReference(definedRoute.getComponent());
                    out.addAll(putRelativeLinkInMap(getClass(), ngComponentReference));
                }
                buildImportReferenceNest(out, definedRoute);
            }
        }
        return out;
    }

    private void buildImportReferenceNest(List<NgImportReference> out, DefinedRoute<?> definedRoute) {
        List<DefinedRoute<?>> dChildren = definedRoute.getChildren();
        for (DefinedRoute<?> dChild : dChildren) {
            out.addAll(addImportToMap(dChild));
            buildImportReferenceNest(out, dChild);
        }
    }

    public void buildRoutes() {
        if (this.app == null) {
            throw new UnsupportedOperationException("No app has been set in the AngularRoutingModule");
        }
        List<Class<?>> routableClasses = routableClasses();

        // Resolve the boot component class so we can detect it in the route table
        Class<?> bootComponentClass = null;
        NgApp ngApp = this.app.getAnnotation(NgApp.class);
        if (ngApp != null) {
            bootComponentClass = ngApp.bootComponent();
        }

        Map<Class<? extends IComponent<?>>, String> baseRoutes = new LinkedHashMap<>();
        definedRoutesList = new ArrayList<>();
        final Class<?> finalBootComponentClass = bootComponentClass;
        routableClasses.stream()
                .sorted(Comparator.comparingInt(
                        type -> type.getAnnotation(NgRoutable.class).sortOrder()))
                .forEach(a -> {
                    Class<? extends INgComponent<?>> aClass = (Class<? extends INgComponent<?>>) a;
                    var component = IGuiceContext.get(aClass);
                    var nApp = IGuiceContext.get(this.app);
                    nApp.getRoutes().add((IComponentHierarchyBase<?, ?>) component);
                    NgRoutable annotation = aClass.getAnnotation(NgRoutable.class);
                    if (annotation != null) {
                        if (annotation.parent().length == 0) {
                            baseRoutes.put(aClass, annotation.path());
                        }
                    }
                });
        baseRoutes.forEach((aClass, aName) -> {
            // Boot component with an empty path should NOT be a routed component —
            // it is the app shell. Convert it to a redirect-only route to avoid
            // Angular nesting the boot component inside its own <router-outlet>.
            if (finalBootComponentClass != null && finalBootComponentClass.equals(aClass)) {
                NgRoutable annotation = aClass.getAnnotation(NgRoutable.class);
                if (annotation != null && Strings.isNullOrEmpty(annotation.path())) {
                    DefinedRoute<?> redirect = new DefinedRoute<>();
                    redirect.setPath("");
                    redirect.setRenderComponent(false);
                    // Use explicit redirectTo if provided, otherwise find the first sibling route
                    if (!Strings.isNullOrEmpty(annotation.redirectTo())) {
                        redirect.setRedirectTo(annotation.redirectTo());
                    } else {
                        // Prefer a route explicitly marked as default
                        String defaultPath = baseRoutes.entrySet().stream()
                                .filter(e -> !e.getKey().equals(aClass))
                                .filter(e -> !Strings.isNullOrEmpty(e.getValue()))
                                .filter(e -> e.getKey().getAnnotation(NgRoutable.class) != null
                                        && e.getKey()
                                                .getAnnotation(NgRoutable.class)
                                                .isDefault())
                                .map(Map.Entry::getValue)
                                .findFirst()
                                .orElse(null);
                        if (defaultPath == null) {
                            // Fallback: auto-detect first non-boot base route
                            defaultPath = baseRoutes.entrySet().stream()
                                    .filter(e -> !e.getKey().equals(aClass))
                                    .filter(e -> !Strings.isNullOrEmpty(e.getValue()))
                                    .map(Map.Entry::getValue)
                                    .findFirst()
                                    .orElse(null);
                        }
                        if (defaultPath != null) {
                            redirect.setRedirectTo(defaultPath);
                        }
                    }
                    if (!Strings.isNullOrEmpty(annotation.pathMatch())) {
                        redirect.setPathMatch(annotation.pathMatch());
                    } else {
                        redirect.setPathMatch("full");
                    }
                    definedRoutesList.add(redirect);
                    routes.add(redirect);
                    log.debug(
                            "Boot component [{}] converted to redirect route: '' -> '{}'",
                            aClass.getSimpleName(),
                            redirect.getRedirectTo());
                    return;
                }
            }
            DefinedRoute<?> dr = getDefinedRoute(aClass);
            buildRoutePathway(dr, aClass, true, routableClasses);
            definedRoutesList.add(dr);
            routes.add(dr);
        });
        // HTTP route registration runs outside the compiler and needs no TypeScript imports.
        if (IComponent.getCurrentAppFile().get() == null) return;
        // Iterate over a snapshot to avoid ConcurrentModificationException in multi-threaded contexts
        for (DefinedRoute<?> definedRoute : new ArrayList<>(definedRoutesList)) {
            if (definedRoute.getComponent() != null) {
                List<NgImportReference> refs = new ArrayList<>();
                buildRoutePathwayImports(definedRoute, refs);
            }
        }
    }

    private DefinedRoute<?> getDefinedRoute(Class<? extends IComponent<?>> aClass) {
        DefinedRoute<?> dr = new DefinedRoute<>();
        NgRoutable annotation = aClass.getAnnotation(NgRoutable.class);
        dr.setPath(annotation.path());
        dr.setRenderComponent(!annotation.ignoreComponent());
        dr.setComponent(aClass);
        dr.setComponentName(getTsFilename(aClass));
        dr.setLazy(annotation.lazy());

        if (!Strings.isNullOrEmpty(annotation.redirectTo())) {
            dr.setRedirectTo(annotation.redirectTo());
        }
        if (!Strings.isNullOrEmpty(annotation.pathMatch())) {
            dr.setPathMatch(annotation.pathMatch());
        }
        if (!Strings.isNullOrEmpty(annotation.outlet())) {
            dr.setOutlet(annotation.outlet());
        }
        return dr;
    }

    private List<NgImportReference> addImportToMap(DefinedRoute<?> definedRoute) {
        if (definedRoute.getComponent() != null && !definedRoute.isLazy()) {
            NgComponentReference reference = getNgComponentReference(definedRoute.getComponent());
            return putRelativeLinkInMap(getClass(), reference);
        }
        return new ArrayList<>();
    }

    /**
     * Lazy routes are imported dynamically, so they need the same module-relative path a static import would use.
     */
    private void resolveLazyImports(List<DefinedRoute<?>> definedRoutes) {
        for (DefinedRoute<?> definedRoute : definedRoutes) {
            if (definedRoute.isLazy()
                    && definedRoute.getComponent() != null
                    && definedRoute.getLazyImportPath() == null) {
                putRelativeLinkInMap(getClass(), getNgComponentReference(definedRoute.getComponent())).stream()
                        .findFirst()
                        .ifPresent(reference -> definedRoute.setLazyImportPath(reference.reference()));
            }
            resolveLazyImports(definedRoute.getChildren());
        }
    }

    private List<NgImportReference> buildRoutePathwayImports(
            DefinedRoute<?> definedRoute, List<NgImportReference> out) {
        for (DefinedRoute<?> child : definedRoute.getChildren()) {
            if (child.getComponent() != null) {
                out.addAll(addImportToMap(child));
                out.addAll(buildRoutePathwayImports(child, out));
            }
        }

        return out;
    }

    private void buildRoutePathway(
            DefinedRoute parentRoute,
            Class<? extends IComponent<?>> aClass,
            boolean first,
            List<Class<?>> routableClasses) {
        DefinedRoute<?> innerDr = getDefinedRoute(aClass);
        if (!first) {
            parentRoute.addChild(innerDr);
        } else {
            innerDr = parentRoute;
        }

        first = false;
        for (Class<? extends IComponent<?>> componentsWithParentClass :
                componentsWithParentClass(aClass, routableClasses)) {
            buildRoutePathway(innerDr, componentsWithParentClass, first, routableClasses);
        }
    }

    private static List<Class<?>> routableClasses() {
        // In scan mode, keep the configured ClassGraph scope and its class ordering.
        var scan = Discovery.scanResult();
        if (scan != null) {
            return ClassLoading.loadClasses(scan.getClassesWithAnnotation(NgRoutable.class));
        }
        return Discovery.annotatedClasses(NgRoutable.class).stream()
                .sorted(Comparator.comparing(Class::getName))
                .toList();
    }

    private List<Class<? extends IComponent<?>>> componentsWithParentClass(
            Class<? extends IComponent<?>> clazz, List<Class<?>> routableClasses) {
        List<Class<? extends IComponent<?>>> out = new ArrayList<>();

        for (Class<?> type : routableClasses) {
            if (!Discovery.isConcrete(type)) {
                continue;
            }
            NgRoutable routable = type.getAnnotation(NgRoutable.class);
            for (Class<? extends IComponent<?>> aClass : routable.parent()) {
                if (aClass.equals(clazz)) {
                    out.add((Class<? extends IComponent<?>>) type);
                }
            }
        }
        return out;
    }

    static <K, V> Map<K, V> filterByValue(Map<K, V> map, Predicate<V> predicate) {
        return map.entrySet().stream()
                .filter(entry -> predicate.test(entry.getValue()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    @Override
    public String renderBeforeClass() {
        if (definedRoutesList == null) buildRoutes();
        resolveLazyImports(definedRoutesList);
        return renderRoutes(IGuiceContext.get(DefaultObjectMapper), definedRoutesList);
    }

    static String renderRoutes(ObjectMapper mapper, List<DefinedRoute<?>> routes) {
        var text = new StringWriter();
        try (var json = mapper.writerWithDefaultPrettyPrinter().createGenerator(text)) {
            writeRoutes(json, routes);
        }
        return "export const routes: Routes = " + text + ";\n";
    }

    // Route components are TypeScript expressions. Write only those expressions raw and
    // let Jackson escape the data without reflective discovery of DefinedRoute members.
    private static void writeRoutes(JsonGenerator json, List<DefinedRoute<?>> routes) {
        json.writeStartArray();
        for (var route : routes) {
            json.writeStartObject();
            if (route.getComponentName() != null) json.writeName("component").writeRawValue(route.getComponentName());
            if (route.getLoadComponent() != null) json.writeName("loadComponent").writeRawValue(route.getLoadComponent());
            if (route.getPath() != null) json.writeStringProperty("path", route.getPath());
            if (route.getRedirectTo() != null) json.writeStringProperty("redirectTo", route.getRedirectTo());
            if (route.getPathMatch() != null) json.writeStringProperty("pathMatch", route.getPathMatch());
            if (route.getOutlet() != null) json.writeStringProperty("outlet", route.getOutlet());
            if (!route.getChildren().isEmpty()) {
                json.writeName("children");
                writeRoutes(json, route.getChildren());
            }
            json.writeEndObject();
        }
        json.writeEndArray();
    }

    public static <T extends IComponentHTMLAttributeBase<?, ?>> T applyRoute(
            T component, String pathRoute, String variablePath) {
        if (pathRoute.startsWith("'")) {
            pathRoute = pathRoute.substring(1);
        }
        if (pathRoute.endsWith("'")) {
            pathRoute = pathRoute.substring(0, pathRoute.length() - 1);
        }

        component.addAttribute(
                "[routerLink]",
                "['" + pathRoute + "'" + (Strings.isNullOrEmpty(variablePath) ? "" : "," + variablePath) + "]");

        component
                .asHierarchyBase()
                .addConfiguration(AnnotationUtils.getNgImportReference("RouterModule", "@angular/router"));
        component.asHierarchyBase().addConfiguration(AnnotationUtils.getNgImportModule("RouterModule"));
        return component;
    }

    public static void applyRequired(IComponentHierarchyBase<?, ?> component) {

        component
                .asHierarchyBase()
                .addConfiguration(AnnotationUtils.getNgImportReference("RouterModule", "@angular/router"));
        component.asHierarchyBase().addConfiguration(AnnotationUtils.getNgImportModule("RouterModule"));
    }

    public static <T extends IComponentHTMLAttributeBase<?, ?>> T applyRoute(
            T component, Class<? extends INgComponent<?>> pathRoute) {
        applyRoute(component, pathRoute, "");

        component
                .asHierarchyBase()
                .addConfiguration(AnnotationUtils.getNgImportReference("RouterModule", "@angular/router"));
        component.asHierarchyBase().addConfiguration(AnnotationUtils.getNgImportModule("RouterModule"));
        return component;
    }

    public static <T extends IComponentHTMLAttributeBase<?, ?>> T applyRoute(
            T component, Class<? extends INgComponent<?>> pathRoute, String variablePath) {
        component.addAttribute(
                "[routerLink]",
                "['" + pathRoute.getAnnotation(NgRoutable.class).path() + "'"
                        + (Strings.isNullOrEmpty(variablePath) ? "" : "," + variablePath) + "]");

        component
                .asHierarchyBase()
                .addConfiguration(AnnotationUtils.getNgImportReference("RouterModule", "@angular/router"));
        component.asHierarchyBase().addConfiguration(AnnotationUtils.getNgImportModule("RouterModule"));
        return component;
    }
}
