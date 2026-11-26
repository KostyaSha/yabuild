import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class ExampleTest {
    @Test
    void readsTestResources() {
        assertNotNull(getClass().getResource("/junit-task-fixture.txt"));
    }
}
