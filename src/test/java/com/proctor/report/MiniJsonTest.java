package com.proctor.report;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MiniJsonTest {

    @Test
    @SuppressWarnings("unchecked")
    void parsesNestedObjectsAndArrays() {
        Map<String, Object> map = (Map<String, Object>) MiniJson.parse("{\"a\":[1,2,{\"b\":true}],\"c\":null,\"d\":\"x\"}");

        List<Object> a = (List<Object>) map.get("a");
        assertEquals(3, a.size());
        assertEquals(1.0, (Double) a.get(0), 1e-9);
        assertEquals(Boolean.TRUE, ((Map<String, Object>) a.get(2)).get("b"));
        assertTrue(map.containsKey("c"));
        assertEquals(null, map.get("c"));
        assertEquals("x", map.get("d"));
    }

    @Test
    void parsesStringEscapes() {
        Object s = MiniJson.parse("\"a\\\"b\\\\c\\nd\\u00e9\"");

        assertEquals("a\"b\\c\nd\u00e9", s);
    }

    @Test
    void parsesSurrogatePairs() {
        Object s = MiniJson.parse("\"\\ud83d\\ude00\"");

        assertEquals(0x1F600, ((String) s).codePointAt(0));
    }

    @Test
    @SuppressWarnings("unchecked")
    void parsesNumbers() {
        List<Object> numbers = (List<Object>) MiniJson.parse("[-1.5e2, 0, 3]");

        assertEquals(-150.0, (Double) numbers.get(0), 1e-9);
        assertEquals(0.0, (Double) numbers.get(1), 1e-9);
        assertEquals(3.0, (Double) numbers.get(2), 1e-9);
    }

    @Test
    void rejectsInvalidJson() {
        assertThrows(IllegalArgumentException.class, () -> MiniJson.parse("{\"a\":}"));
        assertThrows(IllegalArgumentException.class, () -> MiniJson.parse("[1,2"));
        assertThrows(IllegalArgumentException.class, () -> MiniJson.parse("{\"a\":1} x"));
        assertThrows(IllegalArgumentException.class, () -> MiniJson.parse("\"abc"));
        assertThrows(IllegalArgumentException.class, () -> MiniJson.parse(""));
    }

    @Test
    void quotedTextReadsBackUnchanged() {
        String original = "line1\nquote\" back\\ tab\t ctrl\u0001 \u00e9 \ud83d\ude00";

        String quoted = MiniJson.quote(original);

        assertTrue(quoted.contains("\\u0001"));
        assertEquals(original, MiniJson.parse(quoted));
    }
}
