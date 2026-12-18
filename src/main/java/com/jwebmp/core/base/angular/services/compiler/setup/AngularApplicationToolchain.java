package com.jwebmp.core.base.angular.services.compiler.setup;

import com.jwebmp.core.base.angular.client.annotations.angular.NgApp;
import com.jwebmp.core.base.angular.client.annotations.angular.AngularToolchainVersions;
import java.io.IOException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Framework-owned application build contract. Versions verified against npm package metadata. */
public final class AngularApplicationToolchain {
    public static final String ANGULAR = AngularToolchainVersions.ANGULAR;
    public static final String BUILD = AngularToolchainVersions.BUILD;
    public static final String ARCHITECT = AngularToolchainVersions.ARCHITECT;
    public static final String TYPESCRIPT = AngularToolchainVersions.TYPESCRIPT;
    public static final String NODE = AngularToolchainVersions.NODE;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Set<String> SCAFFOLD = Set.of(
            "@angular/cli",
            "@eslint/js",
            "angular-eslint",
            "eslint",
            "typescript-eslint",
            "@types/jasmine",
            "jasmine-core",
            "karma",
            "karma-chrome-launcher",
            "karma-coverage",
            "karma-jasmine",
            "karma-jasmine-html-reporter",
            "ng-packagr",
            "istanbul-lib-instrument");

    private AngularApplicationToolchain() {}

    public static void preflight(Class<?> type, Path directory) throws IOException {
        if (enabled(type)) preflight(type, directory.toFile());
    }

    public static void record(Class<?> type, Path directory) throws IOException {
        if (enabled(type)) record(type, directory.toFile());
    }

    public static boolean enabled(Class<?> type) {
        NgApp config = type.getAnnotation(NgApp.class);
        return config != null && config.applicationOnly();
    }

    public static boolean omitScaffold(Class<?> app, String declaringType, String dependency) {
        return enabled(app)
                && declaringType.equals("com.jwebmp.core.base.angular.client.services.interfaces.INgModule")
                && SCAFFOLD.contains(dependency);
    }

    public static void dependencies(Class<?> type, Map<String, String> runtime, Map<String, String> development) {
        if (!enabled(type)) return;
        runtime.replaceAll((name, version) -> name.startsWith("@angular/") ? ANGULAR : version);
        development.put("@angular/build", BUILD);
        development.put("@angular/compiler-cli", ANGULAR);
        development.put("typescript", TYPESCRIPT);
        development.put("@angular-devkit/architect", ARCHITECT);
    }

    public static String manifest(String template, Class<?> type) {
        if (!enabled(type)) return template;
        ObjectNode root = (ObjectNode) JSON.readTree(template);
        ObjectNode scripts = root.putObject("scripts");
        scripts.put("start", "architect JWebMP:serve:development");
        scripts.put("build", "architect JWebMP:build");
        scripts.put("build-prod", "architect JWebMP:build:production");
        scripts.put("watch", "architect JWebMP:build:development --watch");
        root.putObject("engines").put("node", NODE);
        return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(root);
    }

    public static String workspace(String template, Class<?> type) {
        if (!enabled(type)) return template;
        ObjectNode root = (ObjectNode) JSON.readTree(template);
        root.remove("$schema");
        ((ObjectNode) root.at("/projects/JWebMP/architect")).remove("test");
        return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(root);
    }

    private static final String OWNERSHIP = ".jwebmp-application-toolchain.json";
    private static final Set<String> MANIFESTS =
            Set.of("package.json", "angular.json", "tsconfig.json", "tsconfig.app.json");
    private static String read(File file) throws IOException {
        try (var in = new FileInputStream(file)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** Records precisely the generator-owned configuration, after successful generation. */
    public static void record(Class<?> type, File directory) throws IOException {
        if (!enabled(type)) return;
        ObjectNode record = JSON.createObjectNode();
        for (String name : MANIFESTS) {
            File file = new File(directory, name);
            if (file.isFile()) record.put(name, read(file));
        }
        try (var out = new FileOutputStream(new File(directory, OWNERSHIP))) {
            out.write(JSON.writeValueAsString(record).getBytes(StandardCharsets.UTF_8));
        }
    }
    /** Refuse unowned or edited configuration before any generator writes. */
    public static void preflight(Class<?> type, File directory) throws IOException {
        if (!enabled(type) || !directory.exists()) return;
        File ownership = new File(directory, OWNERSHIP);
        var record =
                ownership.isFile() ? JSON.readTree(read(ownership)) : JSON.createObjectNode();
        for (String name : MANIFESTS) {
            File file = new File(directory, name);
            if (file.exists()
                    && file.length() > 0
                    && (!record.has(name)
                            || !read(file).equals(record.get(name).asString())))
                throw new IllegalStateException(
                        "Preserve and review existing configuration before application-only generation: " + file);
        }
        checkScaffold(directory.getCanonicalFile());
    }

    private static final Set<String> SKIP = Set.of("node_modules", ".git", ".angular", "dist");

    private static void checkScaffold(File directory) throws IOException {
        File[] children = directory.listFiles();
        if (children == null) throw new IOException("Cannot inspect " + directory);
        for (File path : children) {
            String name = path.getName();
            if (path.isDirectory()) {
                if (!SKIP.contains(name) && path.equals(path.getCanonicalFile())) checkScaffold(path);
            } else if (name.endsWith(".spec.ts")
                    || name.endsWith(".test.ts")
                    || name.startsWith("eslint.config.")
                    || name.startsWith(".eslintrc")
                    || name.startsWith("karma.conf.")
                    || name.equals("tsconfig.spec.json"))
                throw new IllegalStateException(
                        "Existing test/lint configuration requires a full toolchain: " + path);
        }
    }
}
