package com.codingapi.flow.operator;

import com.codingapi.flow.user.User;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 操作人选择集合测试（#311 P4）。
 *
 * <p>锁住「携带身份的分配优先」这条业务规则：它只能有一个定义点，
 * 否则调用方各自 if/else，一旦不一致就会出现「带身份的设定被静默忽略」。
 */
class OperatorSelectionsTest {

    @Test
    void should_prefer_identity_carrying_selections_over_ids() {
        Map<String, List<OperatorKey>> byOperators = Map.of("node1", List.of(OperatorKey.of(1, "department1")));
        Map<String, List<Long>> byIds = Map.of("node2", List.of(2L));

        OperatorSelections selections = OperatorSelections.of(byOperators, byIds);

        assertTrue(selections.hasSelection("node1"));
        assertFalse(selections.hasSelection("node2"), "携带身份的分配非空时，仅 id 的分配整体忽略");
        assertEquals(1, selections.nodeIds().size());
    }

    @Test
    void should_convert_ids_to_default_identity_when_identity_absent() {
        Map<String, List<Long>> byIds = new LinkedHashMap<>();
        byIds.put("node1", List.of(2L, 3L));

        OperatorSelections selections = OperatorSelections.of(null, byIds);

        assertEquals(List.of(OperatorKey.ofDefault(2), OperatorKey.ofDefault(3)), selections.of("node1"));
        assertTrue(selections.of("node1").stream().allMatch(key -> key.identity().isEmpty()));
    }

    @Test
    void should_be_empty_when_both_forms_absent() {
        assertTrue(OperatorSelections.of(null, null).isEmpty());
        assertTrue(OperatorSelections.of(Map.of(), Map.of()).isEmpty());
        assertTrue(OperatorSelections.empty().isEmpty());
        assertFalse(OperatorSelections.empty().hasSelection("node1"));
        assertTrue(OperatorSelections.empty().of("node1").isEmpty());
    }

    @Test
    void should_skip_empty_node_selections() {
        Map<String, List<Long>> byIds = new LinkedHashMap<>();
        byIds.put("node1", List.of());
        byIds.put("node2", List.of(5L));

        OperatorSelections selections = OperatorSelections.of(null, byIds);

        assertFalse(selections.hasSelection("node1"));
        assertEquals(List.of("node2"), List.copyOf(selections.nodeIds()));
    }

    @Test
    void should_not_merge_two_identities_of_same_user() {
        OperatorSelections selections = OperatorSelections.of(
                Map.of("node1", List.of(OperatorKey.of(1, "department1"), OperatorKey.of(1, "department2"))),
                null);

        assertEquals(2, selections.of("node1").size(), "同一人的两个身份是两项参与人，不做合并");
    }

    @Test
    void should_keep_selected_operators_untouched() {
        IFlowOperator department1 = User.withIdentity(1, "user1", "department1");

        OperatorSelections selections = OperatorSelections.of(
                Map.of("node1", List.of(OperatorKey.of(department1))), null);

        assertEquals(OperatorKey.of(1, "department1"), selections.of("node1").get(0));
    }
}
