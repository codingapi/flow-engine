package com.codingapi.flow.script.ref;

import com.codingapi.flow.script.request.GroovyScriptBind;
import com.codingapi.flow.script.request.GroovyScriptRequest;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlowScriptMetadataTest {

    @Test
    void should_build_metadata() {
        FlowScriptMetadata metadata = FlowScriptMetadata.builder("flow.condition")
                .description("desc")
                .method("run")
                .returnType(Boolean.class)
                .binds(Map.of("$bind", GroovyScriptBind.class))
                .requests(Map.of("request", GroovyScriptRequest.class))
                .tag("flow")
                .remark("remark")
                .build();

        assertEquals("flow.condition", metadata.getType());
        assertEquals("desc", metadata.getDescription());
        assertEquals("run", metadata.getMethod());
        assertEquals(Boolean.class, metadata.getReturnType());
        assertEquals(GroovyScriptBind.class, metadata.getBinds().get("$bind"));
        assertEquals(GroovyScriptRequest.class, metadata.getRequests().get("request"));
        assertEquals("flow", metadata.getTag());
        assertEquals("remark", metadata.getRemark());
    }

    @Test
    void should_expose_all_12_types() {
        assertEquals(12, FlowScriptTypes.metadata().size());
        FlowScriptTypes.metadata().forEach(metadata -> {
            assertNotNull(metadata.getType());
            assertTrue(metadata.getType().startsWith("flow."));
            assertEquals("run", metadata.getMethod());
            assertNotNull(metadata.getReturnType());
            assertNotNull(metadata.getBinds());
            assertNotNull(metadata.getRequests());
        });
    }
}
