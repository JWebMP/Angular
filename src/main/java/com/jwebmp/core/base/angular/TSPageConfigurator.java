/*
 * Copyright (C) 2017 GedMarc
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.jwebmp.core.base.angular;

import com.jwebmp.core.Page;
import com.jwebmp.core.base.angular.services.compiler.TypeScriptCompiler;
import com.jwebmp.core.plugins.PluginInformation;
import com.jwebmp.core.plugins.PluginStatus;
import com.jwebmp.core.services.IPage;
import com.jwebmp.core.services.IPageConfigurator;
import jakarta.validation.constraints.NotNull;
import lombok.extern.java.Log;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * @author GedMarc
 * @since 21 Feb 2017
 */
@SuppressWarnings({"WeakerAccess", "UnusedReturnValue", "unused"})
@PluginInformation(
        pluginName = "AngularTS",
        pluginDescription = "AngularTS renders TypeScript files and compiles them for Angular rendering",
        pluginUniqueName = "angular",
        pluginVersion = "1.8.2",
        pluginDependancyUniqueIDs = "jquery",
        pluginCategories = "jquery, angular, data-binding, ng, google",
        pluginGitUrl = "https://github.com/GedMarc/JWebMP-AngularJS",
        pluginSourceUrl = "https://angularjs.org",
        pluginWikiUrl = "https://github.com/GedMarc/JWebMP-AngularJS/wiki",
        pluginOriginalHomepage = "https://angularjs.org",
        pluginDownloadUrl = "https://angularjs.org/",
        pluginIconImageUrl = "https://angularjs.org/img/AngularJS-large.png",
        pluginIconUrl = "https://angularjs.org/img/AngularJS-large.png",
        pluginLastUpdatedDate = "2020/12/14",
        pluginStatus = PluginStatus.Released,
        pluginGroupId = "com.jwebmp.plugins.angular",
        pluginArtifactId = "jwebmp-plugins-angularts",
        pluginModuleName = "com.jwebmp.core.angularts",
        pluginSubtitle =
                "AngularTS lets you extend HTML vocabulary for your application. The resulting environment is extraordinarily expressive, readable, and quick to develop.")
@Log
public class TSPageConfigurator implements IPageConfigurator<TSPageConfigurator> {
    /**
     * If this configurator is enabled
     */
    private static boolean enabled = true;
    /**
     * If the angular functionality is requires or not
     */
    private static boolean required;

    private Map<Page<?>, TypeScriptCompiler> pageCompilers = new HashMap<>();
    private Set<String> assetLocations = new LinkedHashSet<>();

    /**
     * Configures the angular page
     */
    public TSPageConfigurator() {
        // No config required
    }

    /**
     * Method isEnabled returns the enabled of this AngularAnimatedChangePageConfigurator object.
     * <p>
     * If this configurator is enabled
     *
     * @return the enabled (type boolean) of this AngularAnimatedChangePageConfigurator object.
     */
    public static boolean isEnabled() {
        return TSPageConfigurator.enabled;
    }

    /**
     * Method setEnabled sets the enabled of this AngularAnimatedChangePageConfigurator object.
     * <p>
     * If this configurator is enabled
     *
     * @param mustEnable the enabled of this AngularAnimatedChangePageConfigurator object.
     */
    public static void setEnabled(boolean mustEnable) {
        TSPageConfigurator.enabled = mustEnable;
    }

    /**
     * If the configurator is required
     *
     * @return If it is required to render
     */
    public static boolean isRequired() {
        return TSPageConfigurator.required;
    }

    /**
     * Sets angular as a required component
     *
     * @param required If it is required to render
     */
    public static void setRequired(boolean required) {
        TSPageConfigurator.required = required;
    }

    @NotNull
    @Override
    public IPage<?> configure(IPage<?> page) {
        return page;
    }

    @Override
    public boolean enabled() {
        return TSPageConfigurator.enabled;
    }

    @Override
    public Integer sortOrder() {
        return Integer.MAX_VALUE - 100;
    }
}
