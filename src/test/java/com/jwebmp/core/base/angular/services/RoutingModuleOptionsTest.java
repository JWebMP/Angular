package com.jwebmp.core.base.angular.services;

import com.jwebmp.core.base.angular.modules.services.angular.AngularRoutingModule;
import com.jwebmp.core.base.angular.modules.services.angular.RoutingModuleOptions;
import com.jwebmp.core.base.angular.modules.services.angular.SameUrlNavigationType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RoutingModuleOptionsTest {

    @AfterEach
    void resetSharedOptions() throws Exception {
        Field field = AngularRoutingModule.class.getDeclaredField("options");
        field.setAccessible(true);
        field.set(null, null);
    }

    @Test
    void withoutOptionsTheRouterIsConfiguredWithTheRoutesOnly() {
        assertEquals(Set.of("RouterModule.forRoot(routes)"), new AngularRoutingModule().moduleImports());
    }

    @Test
    void optionsAreRenderedAsAnUnquotedObjectLiteralAfterTheRoutes() {
        AngularRoutingModule.getOptions().setUseHash(true).setOnSameUrlNavigation(SameUrlNavigationType.Reload);

        Set<String> imports = new AngularRoutingModule().moduleImports();

        assertEquals(Set.of("RouterModule.forRoot(routes,{onSameUrlNavigation:\"reload\",useHash:true})"), imports);
    }

    @Test
    void unsetOptionsAreOmitted() {
        AngularRoutingModule.getOptions().setUseHash(false);

        String rendered = new AngularRoutingModule().moduleImports().iterator().next();

        assertEquals("RouterModule.forRoot(routes,{useHash:false})", rendered);
    }

    @Test
    void settersReturnTheSameInstanceAndTheOptionsAreShared() {
        RoutingModuleOptions<?> options = AngularRoutingModule.getOptions();

        assertSame(options, options.setUseHash(true));
        assertSame(options, options.setOnSameUrlNavigation(SameUrlNavigationType.Ignore));
        assertSame(options, AngularRoutingModule.getOptions());
        assertTrue(options.getUseHash());
        assertEquals(SameUrlNavigationType.Ignore, options.getOnSameUrlNavigation());
    }
}
