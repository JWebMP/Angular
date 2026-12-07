package com.jwebmp.core.base.angular.services.compiler;

import com.jwebmp.core.base.angular.client.annotations.angular.NgComponent;
import com.jwebmp.core.base.angular.client.annotations.structures.NgField;
import com.jwebmp.core.base.angular.client.services.interfaces.INgComponent;
import com.jwebmp.core.base.html.Button;
import com.jwebmp.core.base.html.DivSimple;

@NgComponent("qualification-root")
@NgField("count = 0;")
public class QualificationFixtureComponent extends DivSimple<QualificationFixtureComponent>
        implements INgComponent<QualificationFixtureComponent> {
    public QualificationFixtureComponent() {
        var button = new Button<>();
        button.setID("qualification-button");
        button.addAttribute("(click)", "count = count + 1");
        button.setText("Increment");
        add(button);
        var output = new DivSimple<>();
        output.setID("qualification-output");
        output.addAttribute("[textContent]", "count");
        add(output);
    }
}
