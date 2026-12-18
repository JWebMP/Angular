package com.jwebmp.core.base.angular.services;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;

/** Declares classpath-relative compiler inputs for scan-free applications.
 * Implement open in the owning module so encapsulated resources are accessible. */
public interface AngularResourceProvider {
    Collection<String> paths();
    InputStream open(String path) throws IOException;
}
