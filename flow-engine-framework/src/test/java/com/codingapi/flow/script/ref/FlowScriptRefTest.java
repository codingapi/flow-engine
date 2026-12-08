package com.codingapi.flow.script.ref;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlowScriptRefTest {

    @Test
    void should_create_new_and_persisted_refs() {
        FlowScriptRef newRef = FlowScriptRef.of("content");
        assertTrue(newRef.isNew());
        assertEquals("content", newRef.content());
        assertEquals(null, newRef.key());

        FlowScriptRef persisted = FlowScriptRef.of("key1", "content");
        assertFalse(persisted.isNew());
        assertEquals("key1", persisted.key());
    }

    @Test
    void should_change_content_without_changing_key() {
        FlowScriptRef persisted = FlowScriptRef.of("key1", "v1");

        FlowScriptRef changed = persisted.change("v2");

        assertEquals("key1", changed.key());
        assertEquals("v2", changed.content());
        assertEquals("v1", persisted.content(), "content 不可变");
    }

    @Test
    void should_bind_key_idempotently_and_reject_conflict() {
        FlowScriptRef ref = FlowScriptRef.of("content");
        ref.bindKey("key1");
        ref.bindKey("key1");
        assertEquals("key1", ref.key());

        assertThrows(IllegalStateException.class, () -> ref.bindKey("key2"));
        assertThrows(IllegalArgumentException.class, () -> FlowScriptRef.of("x").bindKey(" "));
    }

    @Test
    void should_implement_value_equality() {
        assertEquals(FlowScriptRef.of("key1", "v1"), FlowScriptRef.of("key1", "v1"));
        assertEquals(FlowScriptRef.of("key1", "v1").hashCode(), FlowScriptRef.of("key1", "v1").hashCode());
        assertNotEquals(FlowScriptRef.of("key1", "v1"), FlowScriptRef.of("key1", "v2"));
        assertTrue(FlowScriptRef.of("key1", "v1").toString().contains("key1"));
    }
}
