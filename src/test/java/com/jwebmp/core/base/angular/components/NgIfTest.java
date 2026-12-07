package com.jwebmp.core.base.angular.components;

import com.jwebmp.core.base.html.DivSimple;
import org.junit.jupiter.api.Test;

import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

class NgIfTest {

    @Test
    void rendersIfAndElseBranches() {
        DivSimple<?> div = new DivSimple<>();
        NgIf<?> conditional = new NgIf<>("isTest");
        conditional.add(new DivSimple<>("Display when true"));
        div.add(conditional);
        div.add(new NgElse<>().add("Display when false"));

        String template = div.toString(0);

        assertTrue(Pattern.compile("@if \\(isTest\\) \\{[^{}]*Display when true[^{}]*\\}\\s*"
                        + "@else \\{[^{}]*Display when false[^{}]*\\}")
                .matcher(template).find(),
                () -> "Expected adjacent @if and @else blocks with their branch content:\n" + template);
    }

    @Test
    void rendersForCollectionAndTrackWithoutUnsetAliases() {
        DivSimple<?> div = new DivSimple<>();
        NgFor<?> loop = new NgFor<>("item", "items", "item.id");
        loop.setIndex(true);
        loop.setEven(true);
        loop.add(new DivSimple<>("Display for each true"));
        div.add(loop);

        String template = div.toString(0);

        assertTrue(Pattern.compile("@for \\(item of items; track item\\.id; let index = \\$index; let even = \\$even\\) "
                        + "\\{[^{}]*Display for each true[^{}]*\\}")
                .matcher(template).find(),
                () -> "Expected @for over items tracked by item.id, with index and even aliases and loop content:\n" + template);
    }
}
