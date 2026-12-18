package com.jwebmp.core.base.angular.services.compiler.setup;

import com.jwebmp.core.base.angular.client.AppUtils;
import com.jwebmp.core.base.angular.client.annotations.angular.*;
import com.jwebmp.core.base.angular.client.services.TranslationService;
import com.jwebmp.core.base.angular.client.services.interfaces.INgApp;
import com.jwebmp.core.base.angular.services.compiler.CompilerResource;
import io.github.classgraph.ScanResult;
import lombok.extern.log4j.Log4j2;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import com.jwebmp.core.base.angular.client.services.interfaces.ImportsStatementsComponent;
import java.nio.file.Path;
import java.util.*;

/** Discovers and merges app-selected library dictionaries using scan or SPI resources. */
@Log4j2
public final class AngularTranslationConfiguration {
    private static final String ROOT = "META-INF/jwebmp/i18n/";
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .build();

    private AngularTranslationConfiguration() {}

    public static NgTranslations configuration(Class<?> appClass) {
        NgTranslations result = appClass.getAnnotation(NgTranslations.class);
        NgApp app = appClass.getAnnotation(NgApp.class);
        return result != null || app == null ? result : app.bootComponent().getAnnotation(NgTranslations.class);
    }

    record Entry(String language, String namespace, int priority, String origin, Map<String, String> values) {}

    record Owner(int priority, String origin) {}

    record Generated(Map<String, Object> config, Map<String, Map<String, String>> bundles, boolean messageFormat) {}

    static Generated collect(Class<?> appClass, ScanResult scan) throws IOException {
        NgTranslations annotation = configuration(appClass);
        if (annotation == null) return null;
        Set<String> languages = new TreeSet<>();
        languages.add(language(annotation.defaultLanguage()));
        for (String value : annotation.supportedLanguages()) languages.add(language(value));
        if (annotation.timeoutMs() <= 0)
            throw new IllegalArgumentException("NgTranslations.timeoutMs must be positive");
        Set<String> selected = new TreeSet<>();
        for (String value : annotation.namespaces()) selected.add(namespace(value));
        Set<String> namespaces = new TreeSet<>(selected);
        List<Entry> entries = new ArrayList<>();
        for (CompilerResource resource : CompilerResource.find(scan, ROOT + "*/*.json")) {
            String relative = resource.path().substring(ROOT.length());
            String[] parts = relative.split("/");
            if (parts.length != 2) continue;
            String scope = namespace(parts[0]);
            if (!selected.isEmpty() && !selected.contains(scope)) continue;
            String lang = language(parts[1].substring(0, parts[1].length() - 5));
            if (!languages.contains(lang)) continue;
            namespaces.add(scope);
            entries.add(read(resource, lang, scope, 0));
        }
        List<NgTranslationSource> sources = new ArrayList<>();
        NgApp app = appClass.getAnnotation(NgApp.class);
        if (app != null)
            sources.addAll(Arrays.asList(app.bootComponent().getAnnotationsByType(NgTranslationSource.class)));
        sources.addAll(Arrays.asList(appClass.getAnnotationsByType(NgTranslationSource.class)));
        List<Map<String, Object>> urls = new ArrayList<>();
        for (NgTranslationSource source : sources) {
            String scope = namespace(source.namespace());
            namespaces.add(scope);
            if (source.resource().isBlank() == source.url().isBlank())
                throw new IllegalArgumentException(
                        "Translation source must specify exactly one resource or URL: " + scope);
            if (!source.url().isBlank()) {
                if (!source.url().contains("{language}"))
                    throw new IllegalArgumentException("Translation URL requires {language}: " + source.url());
                urls.add(Map.of(
                        "namespace",
                        scope,
                        "url",
                        source.url(),
                        "priority",
                        source.priority(),
                        "optional",
                        source.optional()));
                continue;
            }
            String directory = source.resource().replaceAll("/+$", "");
            if (!directory.matches("[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)*")
                    || Arrays.asList(directory.split("/")).contains(".."))
                throw new IllegalArgumentException("Invalid translation resource directory: " + directory);
            boolean found = false;
            for (String lang : languages) {
                for (CompilerResource resource : CompilerResource.find(scan, directory + "/" + lang + ".json")) {
                    found = true;
                    entries.add(read(resource, lang, scope, source.priority()));
                }
            }
            if (!found) throw new IllegalArgumentException("No supported translation resources found at " + directory);
        }
        entries.sort(Comparator.comparingInt(Entry::priority).thenComparing(Entry::origin));
        Map<String, Map<String, String>> bundles = new TreeMap<>();
        for (String lang : languages) {
            Map<String, String> values = new TreeMap<>();
            Map<String, Owner> owners = new HashMap<>();
            for (Entry entry : entries) {
                if (!entry.language().equals(lang)) continue;
                for (var item : entry.values().entrySet()) {
                    Owner owner = owners.get(item.getKey());
                    if (owner != null
                            && owner.priority() == entry.priority()
                            && !values.get(item.getKey()).equals(item.getValue()))
                        throw new IllegalArgumentException("Conflicting translation " + lang + ":" + item.getKey()
                                + " in " + owner.origin() + " and " + entry.origin());
                    values.put(item.getKey(), item.getValue());
                    owners.put(item.getKey(), new Owner(entry.priority(), entry.origin()));
                }
            }
            bundles.put(lang, values);
        }
        urls.sort(Comparator.<Map<String, Object>>comparingInt(item -> (Integer) item.get("priority"))
                .thenComparing(item -> item.get("namespace").toString())
                .thenComparing(item -> item.get("url").toString()));
        Map<String, Object> config = new TreeMap<>();
        config.put("defaultLanguage", annotation.defaultLanguage());
        config.put("languages", languages);
        config.put("namespaces", namespaces);
        config.put("sources", urls);
        config.put("timeoutMs", annotation.timeoutMs());
        config.put("bundleUrl", "i18n/jwebmp/{language}.json");
        return new Generated(config, bundles, annotation.messageFormat());
    }

    private static Entry read(CompilerResource resource, String language, String namespace, int priority) throws IOException {
        String origin = resource.origin();
        try (var stream = resource.open();
                var parser = JSON.createParser(stream)) {
            if (parser.nextToken() == null) {
                log.warn("Empty translation dictionary {}; treating it as an empty object", origin);
                return new Entry(language, namespace, priority, origin, Map.of());
            }
            Map<?, ?> dictionary = JSON.readValue(parser, Map.class);
            Map<String, String> values = new TreeMap<>();
            flatten(dictionary, namespace, values);
            return new Entry(language, namespace, priority, origin, values);
        } catch (RuntimeException error) {
            throw new IllegalArgumentException(
                    "Invalid translation dictionary " + origin + ": " + error.getMessage(), error);
        }
    }

    private static void flatten(Object value, String path, Map<String, String> result) {
        if (value instanceof String text) {
            if (result.putIfAbsent(path, text) != null)
                throw new IllegalArgumentException("Duplicate translation key: " + path);
        } else if (value instanceof Map<?, ?> map) {
            for (var item : map.entrySet()) {
                String key = item.getKey().toString();
                for (String part : key.split("\\.", -1))
                    if (part.isEmpty()
                            || Set.of("__proto__", "constructor", "prototype").contains(part))
                        throw new IllegalArgumentException("Invalid translation key: " + key);
                flatten(item.getValue(), path + "." + key, result);
            }
        } else throw new IllegalArgumentException("Expected translation object or string at " + path);
    }

    private static String language(String value) {
        if (!value.matches("[A-Za-z]{2,8}(?:-[A-Za-z0-9]{1,8})*"))
            throw new IllegalArgumentException("Invalid translation language: " + value);
        return value;
    }

    private static String namespace(String value) {
        if (!value.matches("[A-Za-z][A-Za-z0-9_-]*")
                || Set.of("constructor", "prototype").contains(value))
            throw new IllegalArgumentException("Invalid translation namespace: " + value);
        return value;
    }

    static void write(Generated generated, Path publicDirectory) throws IOException {
        write(generated, publicDirectory.toFile());
    }

    private static void writeJson(File directory, String name, Object value) throws IOException {
        try (var out = new FileOutputStream(new File(directory, name))) {
            out.write(JSON.writeValueAsString(value).getBytes(StandardCharsets.UTF_8));
        }
    }

    static void write(Generated generated, File publicDirectory) throws IOException {
        File directory = new File(publicDirectory, "i18n/jwebmp");
        if (!directory.mkdirs() && !directory.isDirectory())
            throw new IOException("Cannot create translation directory " + directory);
        for (var bundle : generated.bundles().entrySet())
            writeJson(directory, bundle.getKey() + ".json", bundle.getValue());
        Map<String, Object> manifest = new TreeMap<>();
        manifest.put("defaultLanguage", generated.config().get("defaultLanguage"));
        manifest.put("languages", generated.config().get("languages"));
        manifest.put("namespaces", generated.config().get("namespaces"));
        writeJson(directory, "manifest.json", manifest);
    }

    static void append(
            Generated generated, Class<? extends INgApp<?>> appClass, StringBuilder imports, StringBuilder providers) {
        if (generated == null) return;
        String relative = ImportsStatementsComponent.getRelativePath(
                        AppUtils.getAppSrcPath(appClass), AppUtils.getFile(appClass, TranslationService.class, ".ts"), null)
                .replace('\\', '/')
                .replaceAll("\\.ts$", "");
        imports.append("import {TranslationService} from './")
                .append(relative)
                .append("';\n")
                .append("import {inject as jwebmpInject, provideAppInitializer} from '@angular/core';\n")
                .append("import {provideHttpClient, withInterceptorsFromDi} from '@angular/common/http';\n")
                .append("import {provideTransloco} from '@jsverse/transloco';\n");
        Map<String, Object> engine = new TreeMap<>();
        engine.put("defaultLang", generated.config().get("defaultLanguage"));
        engine.put("availableLangs", generated.config().get("languages"));
        engine.put("reRenderOnLangChange", true);
        // JWebMP publishes already-merged fallback dictionaries; Transloco must not initiate a separate loader.
        String value = "{provide: 'JWEBMP_TRANSLATIONS', useValue: " + JSON.writeValueAsString(generated.config())
                + "},\n" + "provideHttpClient(withInterceptorsFromDi()),\nprovideTransloco({config: "
                + JSON.writeValueAsString(engine) + "}),\n";
        if (generated.messageFormat()) {
            imports.append(messageFormatTranspiler());
            value += "{provide: TRANSLOCO_TRANSPILER, useFactory: () => new JWebMPMessageFormatTranspiler()},\n";
        }
        value += "provideAppInitializer(() => jwebmpInject(TranslationService).initialize()),\n";
        // Consumer providers follow these defaults, preserving application HTTP overrides.
        providers.insert(0, value);
    }

    /** Interpret ICU messages as data; runtime JavaScript compilation is forbidden by strict CSP. */
    static String messageFormatTranspiler() {
        return """
                import {DefaultTranspiler, TRANSLOCO_TRANSPILER, TranspileParams} from '@jsverse/transloco';
                import {IntlMessageFormat} from 'intl-messageformat';

                export class JWebMPMessageFormatTranspiler extends DefaultTranspiler {
                    private language = this.config.defaultLang;
                    private readonly messages = new Map<string, IntlMessageFormat>();

                    onLangChanged(language: string): void {
                        this.language = language;
                        this.messages.clear();
                    }

                    override transpile(input: TranspileParams): unknown {
                        if (typeof input.value !== 'string' || !/(?<!\\{)\\{(?!\\{)/.test(input.value)) {
                            return super.transpile(input);
                        }
                        const params = {...input.params};
                        let index = 0;
                        // Keep interpolated values out of the ICU parser, including values containing braces.
                        const pattern = input.value.replace(this.interpolationMatcher, match => {
                            let name: string;
                            do { name = 'jwebmpInterpolation' + index++; }
                            while (Object.hasOwn(params, name) || input.value!.toString().includes(name));
                            params[name] = super.transpile({...input, value: match});
                            return '{' + name + '}';
                        });
                        let message = this.messages.get(pattern);
                        if (!message) {
                            message = new IntlMessageFormat(pattern, this.language, undefined, {ignoreTag: true});
                            // Bound the cache when dictionaries change with user/tenant context.
                            if (this.messages.size >= 256) this.messages.clear();
                            this.messages.set(pattern, message);
                        }
                        return message.format(params);
                    }
                }

                """;
    }
}
