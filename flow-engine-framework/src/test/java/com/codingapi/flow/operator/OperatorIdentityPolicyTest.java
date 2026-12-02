package com.codingapi.flow.operator;

import com.codingapi.flow.user.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 身份匹配策略测试（issue #297）。
 */
class OperatorIdentityPolicyTest {

    @AfterEach
    void tearDown() {
        OperatorIdentityPolicy.reset();
    }

    @Test
    void should_default_to_strict_mode_for_framework_only_usage() {
        assertEquals(OperatorIdentityMatchMode.STRICT, OperatorIdentityPolicy.matchMode());
        assertFalse(OperatorIdentityPolicy.matches(
                User.withIdentity(1, "user1", "department1"), 1, "department2"));
    }

    @Test
    void should_compare_only_user_id_in_user_only_mode() {
        OperatorIdentityPolicy.setMatchMode(OperatorIdentityMatchMode.USER_ONLY);

        assertTrue(OperatorIdentityPolicy.matches(
                User.withIdentity(1, "user1", "department1"), 1, "department2"));
        assertTrue(OperatorIdentityPolicy.matches(
                User.withIdentity(1, "user1", ""), 1, "department2"));
        assertFalse(OperatorIdentityPolicy.matches(
                User.withIdentity(2, "boss", "department1"), 1, "department1"));
        assertFalse(OperatorIdentityPolicy.matches((IFlowOperator) null, 1, "department1"));
    }

    @Test
    void should_treat_same_user_as_same_operator_only_when_mode_allows() {
        User a = User.withIdentity(1, "user1", "department1");
        User b = User.withIdentity(1, "user1", "department2");

        assertFalse(OperatorIdentityPolicy.sameOperator(a, b));

        OperatorIdentityPolicy.setMatchMode(OperatorIdentityMatchMode.USER_ONLY);
        assertTrue(OperatorIdentityPolicy.sameOperator(a, b));
        assertFalse(OperatorIdentityPolicy.sameOperator(a, new User(2, "boss")));
    }

    @Test
    void should_parse_mode_leniently() {
        assertEquals(OperatorIdentityMatchMode.USER_ONLY, OperatorIdentityMatchMode.parse("user-only"));
        assertEquals(OperatorIdentityMatchMode.USER_ONLY, OperatorIdentityMatchMode.parse(" USER_ONLY "));
        assertEquals(OperatorIdentityMatchMode.STRICT, OperatorIdentityMatchMode.parse("strict"));
        assertNull(OperatorIdentityMatchMode.parse(null));
        assertNull(OperatorIdentityMatchMode.parse(" "));
        assertNull(OperatorIdentityMatchMode.parse("unknown"));
    }
}
