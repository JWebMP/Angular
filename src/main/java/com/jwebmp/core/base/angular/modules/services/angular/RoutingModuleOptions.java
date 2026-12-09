package com.jwebmp.core.base.angular.modules.services.angular;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * The options passed as the second argument of Angular's {@code RouterModule.forRoot(routes, options)}.
 * <p>
 * Only the options that were set are rendered. See the Angular
 * <a href="https://angular.dev/api/router/ExtraOptions">ExtraOptions</a> documentation.
 *
 * @param <J> the self type, for fluent chaining
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RoutingModuleOptions<J extends RoutingModuleOptions<J>> {
    private SameUrlNavigationType onSameUrlNavigation;
    private Boolean useHash;

    /**
     * Returns what the router does when navigating to the current URL.
     *
     * @return the same URL navigation strategy, or null when the Angular default applies
     */
    public SameUrlNavigationType getOnSameUrlNavigation() {
        return onSameUrlNavigation;
    }

    /**
     * Sets what the router does when navigating to the current URL (rendered as {@code onSameUrlNavigation}).
     *
     * @param onSameUrlNavigation the strategy, or null to use the Angular default
     * @return this options object
     */
    @SuppressWarnings("unchecked")
    public J setOnSameUrlNavigation(SameUrlNavigationType onSameUrlNavigation) {
        this.onSameUrlNavigation = onSameUrlNavigation;
        return (J) this;
    }

    /**
     * Returns whether hash location routing is requested.
     *
     * @return true to use {@code /#/path} URLs, or null when the Angular default (path location) applies
     */
    public Boolean getUseHash() {
        return useHash;
    }

    /**
     * Sets whether the router uses hash based location URLs (rendered as {@code useHash}).
     *
     * @param useHash true to use {@code /#/path} URLs, or null to use the Angular default
     * @return this options object
     */
    @SuppressWarnings("unchecked")
    public J setUseHash(Boolean useHash) {
        this.useHash = useHash;
        return (J) this;
    }
}
