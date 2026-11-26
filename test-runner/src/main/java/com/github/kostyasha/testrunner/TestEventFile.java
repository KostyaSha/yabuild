package com.github.kostyasha.testrunner;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** Length-prefixed UTF-8 transport shared by the parent and framework adapters. */
public final class TestEventFile {
    private static final int MAX_FRAME_SIZE = 64 * 1024 * 1024;

    private TestEventFile() {}

    public static void append(Path file, TestEvent event) throws IOException {
        byte[][] fields = Stream.of(event.kind().name(), event.id(), event.parentId(), event.name(),
                        Boolean.toString(event.suite()), event.value(), event.extra())
                .map(field -> field.getBytes(StandardCharsets.UTF_8)).toArray(byte[][]::new);
        int size = Arrays.stream(fields).mapToInt(field -> Integer.BYTES + field.length).sum();
        if (size > MAX_FRAME_SIZE) throw new IOException("Test event is too large: " + size);
        var record = ByteBuffer.allocate(Integer.BYTES + size).putInt(size);
        for (var field : fields) {
            record.putInt(field.length).put(field);
        }
        Files.write(file, record.array(), StandardOpenOption.APPEND);
    }

    static void drain(RandomAccessFile input, Consumer<TestEvent> receiver) throws IOException {
        while (input.length() - input.getFilePointer() >= Integer.BYTES) {
            long start = input.getFilePointer();
            int size = input.readInt();
            if (size < 7 * Integer.BYTES || size > MAX_FRAME_SIZE) {
                throw new IOException("Invalid test event size: " + size);
            }
            if (input.length() - input.getFilePointer() < size) {
                input.seek(start);
                return;
            }
            var bytes = new byte[size];
            input.readFully(bytes);
            var record = ByteBuffer.wrap(bytes);
            var event = new TestEvent(TestEvent.Kind.valueOf(field(record)), field(record), field(record),
                    field(record), Boolean.parseBoolean(field(record)), field(record), field(record));
            if (record.hasRemaining()) throw new IOException("Unexpected data in test event");
            receiver.accept(event);
        }
    }

    private static String field(ByteBuffer record) throws IOException {
        if (record.remaining() < Integer.BYTES) throw new IOException("Incomplete test event field");
        int size = record.getInt();
        if (size < 0 || size > record.remaining()) throw new IOException("Invalid test event field size: " + size);
        var bytes = new byte[size];
        record.get(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
