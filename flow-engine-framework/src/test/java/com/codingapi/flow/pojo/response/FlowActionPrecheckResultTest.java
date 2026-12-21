package com.codingapi.flow.pojo.response;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FlowActionPrecheckResult} 静态工厂与只读集合语义。
 */
class FlowActionPrecheckResultTest {

    private NodeOption option(String id) {
        return new NodeOption(id, "节点" + id, "APPROVAL", true, List.of(), 1);
    }

    @Test
    void should_create_operator_select_result_via_of() {
        List<NodeOption> source = new ArrayList<>();
        source.add(option("c1"));

        FlowActionPrecheckResult result = FlowActionPrecheckResult.of(10L, source);
        source.clear();

        assertEquals(10L, result.getRecordId());
        assertFalse(result.isManualNodeSelectRequired());
        assertFalse(result.isConfirmationUndetermined());
        assertEquals(1, result.getOptions().size());
        assertEquals("c1", result.getOptions().get(0).getId());
        assertTrue(result.getManualNodeOptions().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> result.getOptions().add(option("c2")));
    }

    @Test
    void should_create_manual_select_result_via_manual_node_select() {
        FlowActionPrecheckResult result = FlowActionPrecheckResult.manualNodeSelect(11L, List.of(option("c1")));

        assertEquals(11L, result.getRecordId());
        assertTrue(result.isManualNodeSelectRequired());
        assertFalse(result.isConfirmationUndetermined());
        assertEquals(1, result.getManualNodeOptions().size());
        assertTrue(result.getOptions().isEmpty());
        assertThrows(UnsupportedOperationException.class,
                () -> result.getManualNodeOptions().add(option("c2")));
    }

    @Test
    void should_create_undetermined_result_via_factory() {
        FlowActionPrecheckResult result = FlowActionPrecheckResult.undetermined(12L);

        assertEquals(12L, result.getRecordId());
        assertFalse(result.isManualNodeSelectRequired());
        assertTrue(result.isConfirmationUndetermined());
        assertTrue(result.getManualNodeOptions().isEmpty());
        assertTrue(result.getOptions().isEmpty());
    }
}
