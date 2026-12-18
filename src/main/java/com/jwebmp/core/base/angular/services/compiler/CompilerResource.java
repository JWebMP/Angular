package com.jwebmp.core.base.angular.services.compiler;

import com.jwebmp.core.base.angular.services.AngularResourceProvider;
import io.github.classgraph.ScanResult;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;

/** Adapts the Angular compiler's resource queries to ClassGraph or explicit providers. */
public record CompilerResource(String path, String origin, Source source) {
    @FunctionalInterface
    public interface Source {
        InputStream open() throws IOException;
    }

    public InputStream open() throws IOException {
        var stream = source.open();
        if (stream == null) throw new IOException("Missing Angular resource " + origin);
        return stream;
    }

    public static List<CompilerResource> find(ScanResult scan, String query) {
        var result = new ArrayList<CompilerResource>();
        if (scan != null) {
            var resources = query.contains("*") ? scan.getResourcesMatchingWildcard(query)
                    : scan.getResourcesWithPath(query);
            for (var resource : resources) {
                result.add(new CompilerResource(resource.getPath(), resource.getURI().toString(), resource::open));
            }
        } else {
            for (var provider : ServiceLoader.load(AngularResourceProvider.class)) {
                for (String path : provider.paths()) {
                    if (path.contains("\\") || path.contains(":") || path.startsWith("/")
                            || List.of(path.split("/")).contains("..")) {
                        throw new IllegalArgumentException("Invalid Angular resource path " + path);
                    }
                    if (matches(query, path)) {
                        result.add(new CompilerResource(path, provider.getClass().getName() + "/" + path,
                                () -> provider.open(path)));
                    }
                }
            }
        }
        return result;
    }

    private static boolean matches(String query, String path) {
        if (query.endsWith("/**")) return path.startsWith(query.substring(0, query.length() - 2));
        if (query.endsWith("*/*.json")) {
            String prefix = query.substring(0, query.indexOf('*'));
            return path.startsWith(prefix) && path.substring(prefix.length()).matches("[^/]+/[^/]+\\.json");
        }
        return query.equals(path);
    }
}
