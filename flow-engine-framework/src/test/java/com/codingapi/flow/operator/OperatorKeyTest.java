package com.codingapi.flow.operator;

import com.codingapi.flow.user.User;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 参与人标识测试：锁住「同一参与人判定」与「参与人键」的唯一真源
 * （issue #297 / #311 P1、P2）。
 *
 * <p>断言的是契约而非实现：无论判定逻辑将来挪到哪，这些行为都必须成立。
 */
class OperatorKeyTest {

    @Test
    void should_judge_same_identity_as_same_participant_in_strict_mode() {
        OperatorKey department1 = OperatorKey.of(1, "department1");

        assertTrue(department1.matches(OperatorKey.of(1, "department1"), OperatorIdentityMatchMode.STRICT));
        assertFalse(department1.matches(OperatorKey.of(1, "department2"), OperatorIdentityMatchMode.STRICT),
                "严格口径下同一人员的不同身份是两个参与人");
        assertFalse(department1.matches(OperatorKey.of(2, "department1"), OperatorIdentityMatchMode.STRICT),
                "身份相同但人员不同，不是同一参与人");
    }

    @Test
    void should_judge_same_user_as_same_participant_in_user_only_mode() {
        OperatorKey department1 = OperatorKey.of(1, "department1");

        assertTrue(department1.matches(OperatorKey.of(1, "department2"), OperatorIdentityMatchMode.USER_ONLY));
        assertFalse(department1.matches(OperatorKey.of(2, "department1"), OperatorIdentityMatchMode.USER_ONLY));
    }

    @Test
    void should_treat_null_and_blank_identity_as_default() {
        OperatorKey expected = OperatorKey.ofDefault(1);

        assertEquals(expected, OperatorKey.of(1, null));
        assertEquals(expected, OperatorKey.of(1, ""));
        assertTrue(expected.matches(OperatorKey.of(1, null), OperatorIdentityMatchMode.STRICT));
    }

    @Test
    void should_return_false_when_matching_null_participant() {
        assertFalse(OperatorKey.ofDefault(1).matches(null, OperatorIdentityMatchMode.STRICT));
        assertFalse(OperatorKey.ofDefault(1).matches(null, OperatorIdentityMatchMode.USER_ONLY));
    }

    @Test
    void should_build_participant_from_operator() {
        User user = User.withIdentity(7, "user7", "department3");

        OperatorKey key = OperatorKey.of(user);

        assertEquals(7, key.operatorId());
        assertEquals("department3", key.identity());
    }

    @Test
    void should_compare_identity_independently_of_user_id() {
        OperatorKey key = OperatorKey.of(1, "department1");

        assertTrue(key.identityEquals("department1"));
        assertFalse(key.identityEquals(null), "非默认身份不应等于默认身份");
        assertTrue(OperatorKey.ofDefault(2).identityEquals(null));
        assertTrue(OperatorKey.ofDefault(2).identityEquals(""));
    }

    @Test
    void should_generate_distinct_keys_per_participant_in_strict_mode() {
        String department1 = OperatorKey.of(1, "department1").key();
        String department2 = OperatorKey.of(1, "department2").key();

        assertNotEquals(department1, department2, "严格口径下两个身份必须是两个键");
        assertEquals(department1, OperatorKey.of(1, "department1").key());
    }

    @Test
    void should_collapse_identity_in_join_key_when_mode_ignores_identity() {
        assertEquals(OperatorKey.of(1, "department1").key(OperatorIdentityMatchMode.USER_ONLY),
                OperatorKey.of(1, "department2").key(OperatorIdentityMatchMode.USER_ONLY),
                "仅人员模式下同一个人只应有一个键");
        assertEquals("1", OperatorKey.of(1, "department1").key(OperatorIdentityMatchMode.USER_ONLY));
    }

    @Test
    void should_not_collide_when_identity_contains_key_like_characters() {
        // 键分隔符必须是「业务身份不可能包含」的字符。身份若含普通分隔符（- 或 #），
        // 拼出来的键不能与另一个参与人的键相同，否则缓存与去重会互相污染。
        assertNotEquals(OperatorKey.of(1, "a#b").key(), OperatorKey.of(1, "a").key());
        assertNotEquals(OperatorKey.of(1, "a-b").key(), OperatorKey.of(1, "a").key());
        assertNotEquals(OperatorKey.of(1, "").key(), OperatorKey.of(1, "a").key());
    }
}
