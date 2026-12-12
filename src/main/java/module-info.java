/// CraftLauncher — a Material-3 flavoured Minecraft launcher template.
module com.craftlauncher {
    requires javafx.controls;
    requires javafx.graphics;
    requires java.net.http;
    requires java.desktop;
    requires java.management;
    requires jdk.management;
    requires com.google.gson;

    exports com.craftlauncher;
    opens com.craftlauncher to javafx.graphics;
    opens com.craftlauncher.core to com.google.gson;
}
