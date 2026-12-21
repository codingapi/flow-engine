package com.codingapi.flow.action.actions.service;

import com.codingapi.flow.pojo.response.NodeOption;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ActionConfirmation} 值对象语义：防御性拷贝、只读集合与人工分支哨兵。
 */
class ActionConfirmationTest {

    private NodeOption option(String id) {
        return new NodeOption(id, "节点" + id, "APPROVAL", true, List.of(), 1);
    }

    @Test
    void should_defensively_copy_and_expose_read_only_manual_options() {
        List<NodeOption> source = new ArrayList<>();
        source.add(option("c1"));

        ActionConfirmation confirmation = ActionConfirmation.manualNodeSelect(source);
        source.add(option("c2"));

        assertTrue(confirmation.isManualNodeSelectRequired());
        assertEquals(1, confirmation.getManualNodeOptions().size());
        assertEquals("c1", confirmation.getManualNodeOptions().get(0).getId());
        assertThrows(UnsupportedOperationException.class,
                () -> confirmation.getManualNodeOptions().add(option("c3")));
        assertTrue(confirmation.hasOperatorSelectOptions() == false);
        assertTrue(confirmation.getOperatorSelectOptions().isEmpty());
        assertThrows(UnsupportedOperationException.class,
                () -> confirmation.getOperatorSelectOptions().add(option("c3")));
    }

    @Test
    void should_defensively_copy_and_expose_read_only_operator_options() {
        List<NodeOption> source = new ArrayList<>();
        source.add(option("c1"));

        ActionConfirmation confirmation = ActionConfirmation.operatorSelect(source);
        source.clear();

        assertFalse(confirmation.isManualNodeSelectRequired());
        assertNull(confirmation.getManualNodeOptions());
        assertEquals(1, confirmation.getOperatorSelectOptions().size());
        assertEquals("c1", confirmation.getOperatorSelectOptions().get(0).getId());
        assertThrows(UnsupportedOperationException.class,
                () -> confirmation.getOperatorSelectOptions().add(option("c3")));
        assertTrue(confirmation.requiresConfirmation());
    }

    @Test
    void should_normalize_null_lists() {
        ActionConfirmation manual = ActionConfirmation.manualNodeSelect(null);
        assertTrue(manual.isManualNodeSelectRequired());
        assertTrue(manual.getManualNodeOptions().isEmpty());
        assertThrows(UnsupportedOperationException.class,
                () -> manual.getManualNodeOptions().add(option("c1")));

        ActionConfirmation operator = ActionConfirmation.operatorSelect(null);
        assertFalse(operator.isManualNodeSelectRequired());
        assertNull(operator.getManualNodeOptions());
        assertTrue(operator.getOperatorSelectOptions().isEmpty());
        assertFalse(operator.hasOperatorSelectOptions());
        assertFalse(operator.requiresConfirmation());
    }
}
