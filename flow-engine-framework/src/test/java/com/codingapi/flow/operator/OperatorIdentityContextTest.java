package com.codingapi.flow.operator;

import com.codingapi.flow.user.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 身份匹配上下文测试（issue #297 / #311 P3）。
 *
 * <p>上下文只负责「持有模式 + 把模式传给 OperatorKey」，因此这里断言的是
 * 「模式生效范围」与「判定唯一真源」，而不是比较细节（那属于 {@link OperatorKeyTest}）。
 */
class OperatorIdentityContextTest {

    private final OperatorIdentityContext context = OperatorIdentityContext.getInstance();

    @AfterEach
    void tearDown() {
        context.use(OperatorIdentityMatchMode.STRICT);
    }

    @Test
    void should_default_to_strict_mode_for_framework_only_usage() {
        assertEquals(OperatorIdentityMatchMode.STRICT, context.matchMode());
        assertFalse(context.matches(
                OperatorKey.of(1, "department1"), OperatorKey.of(1, "department2")));
    }

    @Test
    void should_compare_only_user_id_in_user_only_mode() {
        context.use(OperatorIdentityMatchMode.USER_ONLY);

        assertTrue(context.matches(OperatorKey.of(1, "department1"), OperatorKey.of(1, "department2")));
        assertTrue(context.matches(OperatorKey.of(1, ""), OperatorKey.of(1, "department2")));
        assertFalse(context.matches(OperatorKey.of(2, "boss"), OperatorKey.of(1, "department1")));
        assertFalse(context.matches(null, OperatorKey.of(1, "department1")));
    }

    @Test
    void should_delegate_matching_to_operator_key_instead_of_reimplementing() {
        for (OperatorIdentityMatchMode mode : OperatorIdentityMatchMode.values()) {
            context.use(mode);
            for (String leftIdentity : new String[]{"", "department1", "department2"}) {
                for (String rightIdentity : new String[]{"", "department1", "department2"}) {
                    OperatorKey left = OperatorKey.of(1, leftIdentity);
                    OperatorKey right = OperatorKey.of(1, rightIdentity);
                    assertEquals(left.matches(right, mode), context.matches(left, right),
                            "上下文的判定必须与 OperatorKey 的策略判定完全一致：" + mode);
                }
            }
        }
    }

    @Test
    void should_treat_same_user_as_same_operator_only_when_mode_allows() {
        User a = User.withIdentity(1, "user1", "department1");
        User b = User.withIdentity(1, "user1", "department2");

        assertFalse(context.sameOperator(a, b));

        context.use(OperatorIdentityMatchMode.USER_ONLY);
        assertTrue(context.sameOperator(a, b));
        assertFalse(context.sameOperator(a, new User(2, "boss")));
        assertFalse(context.sameOperator(a, null));
    }

    @Test
    void should_fall_back_to_strict_when_configured_with_null() {
        context.use(OperatorIdentityMatchMode.USER_ONLY);

        context.use(null);

        assertEquals(OperatorIdentityMatchMode.STRICT, context.matchMode());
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
