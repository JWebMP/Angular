package com.jwebmp.core.base.angular.services.compiler;

import com.guicedee.client.utils.ClassLoading;
import com.guicedee.client.utils.Discovery;
import io.github.classgraph.ScanResult;
import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.List;

/** Use the caller's scan when supplied. SPI compilation uses only declared metadata. */
public final class CompilerDiscovery {
    private CompilerDiscovery() {}

    public static List<Class<?>> annotated(ScanResult scan, Class<? extends Annotation> annotation) {
        if (scan == null) return Discovery.registeredClasses().stream()
                .filter(type -> type.getAnnotationsByType(annotation).length != 0)
                .toList();
        List<Class<?>> types = new ArrayList<>();
        for (var info : scan.getClassesWithAnnotation(annotation)) types.add(ClassLoading.loadClass(info));
        return types;
    }

    public static List<Class<?>> concrete(ScanResult scan, Class<?> type) {
        if (Discovery.isConcrete(type)) return List.of(type);
        if (scan == null) return Discovery.registeredClasses().stream()
                .filter(type::isAssignableFrom).filter(Discovery::isConcrete).distinct().toList();
        List<Class<?>> types = new ArrayList<>();
        for (var info : type.isInterface() ? scan.getAllClassesImplementing(type) : scan.getAllSubclasses(type)) {
            if (!info.isAbstract() && !info.isInterface()) types.add(ClassLoading.loadClass(info));
        }
        return types;
    }
}
