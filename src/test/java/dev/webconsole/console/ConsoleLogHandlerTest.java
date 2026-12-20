package dev.webconsole.console;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConsoleLogHandlerTest {
    @Test
    void teeForwardsBytesAndDecodesUnicodeBeforeRedactingTheWebBuffer() {
        var handler = new ConsoleLogHandler(10);
        var bytes = new ByteArrayOutputStream();
        String text = "Сервер готов ✓\r\n[INFO] 玩家 /login secret\nПоследняя строка";
        try (var tee = handler.createTeePrintStream(new PrintStream(bytes, true, StandardCharsets.UTF_8))) {
            tee.print(text);
        }
        assertEquals(text, bytes.toString(StandardCharsets.UTF_8));
        assertEquals(List.of("Сервер готов ✓", "[INFO] 玩家 /login [redacted]", "Последняя строка"),
                handler.getBufferedLines());
    }
}
