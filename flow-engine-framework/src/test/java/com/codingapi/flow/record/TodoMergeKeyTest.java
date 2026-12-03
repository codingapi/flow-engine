package com.codingapi.flow.record;

import com.codingapi.flow.operator.OperatorIdentityMatchMode;
import com.codingapi.flow.operator.OperatorKey;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * 待办合并键测试（#311 P2）。
 *
 * <p>锁住三件事：基础段格式不可变、严格模式追加身份、仅人员模式不追加。
 */
class TodoMergeKeyTest {

    @Test
    void should_keep_historical_format_for_default_identity() {
        String key = TodoMergeKey.of(OperatorKey.ofDefault(1), 100L, "node1", OperatorIdentityMatchMode.STRICT).value();

        assertEquals("1-100-node1", key);
    }

    @Test
    void should_append_identity_suffix_in_strict_mode() {
        String key = TodoMergeKey.of(OperatorKey.of(1, "department1"), 100L, "node1",
                OperatorIdentityMatchMode.STRICT).value();

        assertEquals("1-100-node1#department1", key);
    }

    @Test
    void should_not_append_identity_in_user_only_mode() {
        String key = TodoMergeKey.of(OperatorKey.of(1, "department1"), 100L, "node1",
                OperatorIdentityMatchMode.USER_ONLY).value();

        assertEquals("1-100-node1", key);
    }

    @Test
    void should_merge_two_identities_into_one_key_only_when_mode_ignores_identity() {
        TodoMergeKey department1 = TodoMergeKey.of(OperatorKey.of(1, "department1"), 100L, "node1",
                OperatorIdentityMatchMode.USER_ONLY);
        TodoMergeKey department2 = TodoMergeKey.of(OperatorKey.of(1, "department2"), 100L, "node1",
                OperatorIdentityMatchMode.USER_ONLY);

        assertEquals(department1.value(), department2.value());

        assertNotEquals(
                TodoMergeKey.of(OperatorKey.of(1, "department1"), 100L, "node1", OperatorIdentityMatchMode.STRICT).value(),
                TodoMergeKey.of(OperatorKey.of(1, "department2"), 100L, "node1", OperatorIdentityMatchMode.STRICT).value());
    }

    @Test
    void should_distinguish_node_and_runtime() {
        String base = TodoMergeKey.of(OperatorKey.ofDefault(1), 100L, "node1", OperatorIdentityMatchMode.STRICT).value();

        assertNotEquals(base,
                TodoMergeKey.of(OperatorKey.ofDefault(1), 101L, "node1", OperatorIdentityMatchMode.STRICT).value());
        assertNotEquals(base,
                TodoMergeKey.of(OperatorKey.ofDefault(1), 100L, "node2", OperatorIdentityMatchMode.STRICT).value());
    }
}
