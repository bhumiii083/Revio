package com.revio.common.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class MiniJsonTest {

    @Test
    void parsesNestedGitHubStylePayload() {
        String json = "{\"ref\":\"refs/heads/feature/x\",\"after\":\"abc123\",\"repository\":{\"full_name\":\"o/r\"},"
                + "\"commits\":[{\"id\":1},{\"id\":2}],\"forced\":false,\"n\":null,\"pi\":3.5}";
        Map<String, Object> m = MiniJson.parseObject(json);
        assertEquals("refs/heads/feature/x", MiniJson.getString(m, "ref"));
        assertEquals("o/r", MiniJson.getString(m, "repository", "full_name"));
        assertNull(MiniJson.get(m, "repository", "missing", "deeper"));
        assertEquals(Boolean.FALSE, m.get("forced"));
        assertEquals(3.5, (Double) m.get("pi"), 0.0001);
        assertEquals(2, ((List<?>) m.get("commits")).size());
    }

    @Test
    void parsesEscapesAndUnicode() {
        Object v = MiniJson.parse("\"a\\n\\\"b\\\"\\u0041\"");
        assertEquals("a\n\"b\"A", v);
    }

    @Test
    void canonicalSortsKeysAndIsStable() {
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("b", 1);
        a.put("a", List.of("x", 2L, true));
        Map<String, Object> inner = new LinkedHashMap<>();
        inner.put("z", null);
        inner.put("y", "q\"\n");
        a.put("c", inner);
        String out = MiniJson.canonical(a);
        assertEquals("{\"a\":[\"x\",2,true],\"b\":1,\"c\":{\"y\":\"q\\\"\\n\",\"z\":null}}", out);

        Map<String, Object> reordered = new LinkedHashMap<>();
        reordered.put("c", inner);
        reordered.put("b", 1);
        reordered.put("a", List.of("x", 2L, true));
        assertEquals(out, MiniJson.canonical(reordered));
    }

    @Test
    void canonicalRoundTripsThroughParse() {
        String text = "{\"k\":[1,2,{\"a\":\"b\"}],\"s\":\"t\"}";
        assertEquals(text, MiniJson.canonical(MiniJson.parse(text)));
    }

    @Test
    void doublesWithoutFractionPrintAsIntegers() {
        assertEquals("80", MiniJson.canonical(80.0));
        assertEquals("66.67", MiniJson.canonical(66.67));
    }

    @Test
    void rejectsGarbage() {
        assertThrows(IllegalArgumentException.class, () -> MiniJson.parse("{\"a\":"));
        assertThrows(IllegalArgumentException.class, () -> MiniJson.parse("{\"a\":1} trailing"));
        assertThrows(IllegalArgumentException.class, () -> MiniJson.parse("[1,2"));
        assertTrue(true);
    }
}
