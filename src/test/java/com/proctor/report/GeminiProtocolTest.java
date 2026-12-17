package com.proctor.report;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeminiProtocolTest {

    @Test
    @SuppressWarnings("unchecked")
    void theRequestIsValidJsonWithBothPrompts() {
        String json = GeminiProtocol.buildRequest("sys \"quoted\"", "user\nline two");

        Map<String, Object> root = (Map<String, Object>) MiniJson.parse(json);
        Map<String, Object> system = (Map<String, Object>) root.get("system_instruction");
        Map<String, Object> systemPart = (Map<String, Object>) ((List<Object>) system.get("parts")).get(0);
        Map<String, Object> content = (Map<String, Object>) ((List<Object>) root.get("contents")).get(0);
        Map<String, Object> userPart = (Map<String, Object>) ((List<Object>) content.get("parts")).get(0);

        assertEquals("sys \"quoted\"", systemPart.get("text"));
        assertEquals("user", content.get("role"));
        assertEquals("user\nline two", userPart.get("text"));
    }

    @Test
    void readsTheTextOfTheFirstCandidate() throws ReportException {
        String json = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Hello\"},{\"text\":\" world\"}]},\"finishReason\":\"STOP\"}]}";

        assertEquals("Hello world", GeminiProtocol.parseResponse(json));
    }

    @Test
    void ignoresThoughtParts() throws ReportException {
        String json = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"thinking\",\"thought\":true},{\"text\":\"Answer\"}]}}]}";

        assertEquals("Answer", GeminiProtocol.parseResponse(json));
    }

    @Test
    void anErrorObjectBecomesAReadableException() {
        ReportException e = assertThrows(ReportException.class,
                () -> GeminiProtocol.parseResponse("{\"error\":{\"code\":400,\"message\":\"boom happened\"}}"));

        assertTrue(e.getMessage().contains("boom happened"));
    }

    @Test
    void aBlockedPromptNamesTheReason() {
        ReportException e = assertThrows(ReportException.class,
                () -> GeminiProtocol.parseResponse("{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}"));

        assertTrue(e.getMessage().contains("SAFETY"));
    }

    @Test
    void anEmptyAnswerIsAnError() {
        ReportException e = assertThrows(ReportException.class,
                () -> GeminiProtocol.parseResponse("{\"candidates\":[{\"content\":{\"parts\":[]},\"finishReason\":\"MAX_TOKENS\"}]}"));

        assertTrue(e.getMessage().contains("empty"));
        assertTrue(e.getMessage().contains("MAX_TOKENS"));
    }

    @Test
    void textThatIsNotJsonIsAnError() {
        assertThrows(ReportException.class, () -> GeminiProtocol.parseResponse("<html>Bad gateway</html>"));
    }
}
