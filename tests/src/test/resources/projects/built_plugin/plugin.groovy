import static com.github.kostyasha.yabuild.api.isolation.IsolationMode.CLASSLOADER

plugins.init(module: "producer", task: "jar", bindAs: "example",
             pluginId: "fixture.producer.ExamplePlugin", isolation: CLASSLOADER)
