package com.jwebmp.core.base.angular.modules.services.angular;

import com.jwebmp.core.base.angular.services.DefinedRoute;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class RouteWriterTest {
    @Test
    void writesNestedRoutesWithEscapedDataAndRawComponentExpressions() {
        DefinedRoute<?> lazy = new DefinedRoute<>().setPath("a\"b").setOutlet("side")
                .setComponentName("Details").setRenderComponent(true).setLazy(true).setLazyImportPath("./details");
        DefinedRoute<?> home = new DefinedRoute<>().setPath("home").setComponentName("Home")
                .setRenderComponent(true).setChildren(List.of(lazy));
        DefinedRoute<?> redirect = new DefinedRoute<>().setPath("").setRedirectTo("home").setPathMatch("full");

        String source = AngularRoutingModule.renderRoutes(JsonMapper.builder().build(), List.of(home, redirect));
        assertTrue(source.startsWith("export const routes: Routes = "));
        assertTrue(source.endsWith(";\n"));
        assertTrue(source.contains("\"component\" : Home"));
        assertTrue(source.contains("\"children\" : ["));
        assertTrue(source.contains("\"loadComponent\" : () => import('./details').then(m => m.Details)"));
        assertTrue(source.contains("\"path\" : \"a\\\"b\""));
        assertTrue(source.contains("\"outlet\" : \"side\""));
        assertTrue(source.contains("\"redirectTo\" : \"home\""));
        assertTrue(source.contains("\"pathMatch\" : \"full\""));
        assertFalse(source.contains("\"component\" : Details"));
        assertFalse(source.contains("componentName"));
        assertFalse(source.contains("null"));
    }
}
