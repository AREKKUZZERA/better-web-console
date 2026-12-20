package dev.webconsole.web;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApiServletTest {
    @Test
    void detectsSupportedServerLinesAndSeparatePatchBuilds() {
        assertEquals("1.21.X", ApiServlet.detectLine("1.21.11-R0.1-SNAPSHOT"));
        assertEquals("26.1.X", ApiServlet.detectLine("26.1.2"));
        assertEquals("26.2.X", ApiServlet.detectLine("26.2"));
        assertEquals("26.3.X", ApiServlet.detectLine("Paper (MC: 26.3)"));
        assertEquals("26.4", ApiServlet.detectLine("26.4"));
        assertEquals("26.4.1", ApiServlet.detectLine("26.4.1.build.79-alpha"));
        assertEquals("26.4.1", ApiServlet.detectLine("26.4.1-R0.1-SNAPSHOT"));
        assertEquals("26.4.1", ApiServlet.detectLine("Purpur Minecraft Version 26.4.1"));
        assertEquals("unknown", ApiServlet.detectLine("26.40"));
        assertEquals("unknown", ApiServlet.detectLine(null));
    }

    @Test
    void auditCsvEscapesQuotesAndTreatsFormulaPrefixesAsText() {
        JsonObject entry = new JsonObject();
        entry.addProperty("detail", "say \"hello\", world");
        assertEquals("\"say \"\"hello\"\", world\"", ApiServlet.csv(entry, "detail"));
        entry.addProperty("detail", "  =1+2");
        assertEquals("\"'  =1+2\"", ApiServlet.csv(entry, "detail"));
        assertEquals("  =1+2", entry.get("detail").getAsString());
    }
}
