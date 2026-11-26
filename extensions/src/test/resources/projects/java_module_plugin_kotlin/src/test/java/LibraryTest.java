import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LibraryTest {
    @Test
    void readsMainClassesAndBothResourceSets() throws IOException {
        assertEquals("sample", Library.name());
        assertEquals("main", resource("/main-data.txt"));
        assertEquals("test", resource("/test-data.txt"));
    }

    private String resource(String name) throws IOException {
        try (var input = LibraryTest.class.getResourceAsStream(name)) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).trim();
        }
    }
}
