package com.codingapi.flow.manager;

import com.codingapi.flow.operator.OperatorIdentityMatchMode;
import com.codingapi.flow.operator.OperatorIdentityContext;
import com.codingapi.flow.user.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 参与人集合测试（#311 P1）。
 *
 * <p>锁住一条容易被误改的语义：<b>配置匹配不随运行时匹配模式放宽</b>。
 * 节点配置的是「某个人以某个身份参与」，如果把 USER_ONLY 也套到配置匹配上，
 * 「配置了部门A的张三」会被部门B的张三命中，属于越权。
 */
class OperatorManagerTest {

    @AfterEach
    void tearDown() {
        OperatorIdentityContext.getInstance().use(OperatorIdentityMatchMode.STRICT);
    }

    @Test
    void should_match_by_user_and_identity() {
        OperatorManager manager = new OperatorManager(List.of(User.withIdentity(1, "user1", "department1")));

        assertTrue(manager.match(User.withIdentity(1, "user1", "department1")));
        assertFalse(manager.match(User.withIdentity(1, "user1", "department2")));
        assertFalse(manager.match(User.withIdentity(2, "boss", "department1")));
    }

    @Test
    void should_match_default_identity_equivalently_for_null_and_blank() {
        OperatorManager manager = new OperatorManager(List.of(new User(1, "user1")));

        assertTrue(manager.match(User.withIdentity(1, "user1", null)));
        assertTrue(manager.match(User.withIdentity(1, "user1", "")));
        assertFalse(manager.match(User.withIdentity(1, "user1", "department1")));
    }

    @Test
    void should_not_widen_config_matching_in_user_only_mode() {
        OperatorIdentityContext.getInstance().use(OperatorIdentityMatchMode.USER_ONLY);
        OperatorManager manager = new OperatorManager(List.of(User.withIdentity(1, "user1", "department1")));

        assertTrue(manager.match(User.withIdentity(1, "user1", "department1")));
        assertFalse(manager.match(User.withIdentity(1, "user1", "department2")),
                "配置匹配按严格口径，运行时模式不得放宽");
    }

    @Test
    void should_ignore_null_operator_and_null_list() {
        assertFalse(new OperatorManager(null).match(User.withIdentity(1, "user1", "department1")));
        assertFalse(new OperatorManager(List.of()).match(User.withIdentity(1, "user1", "department1")));
        assertTrue(new OperatorManager(null).isEmpty());
    }

    @Test
    void should_filter_null_operators_from_source_list() {
        List<com.codingapi.flow.operator.IFlowOperator> source = new ArrayList<>();
        source.add(null);
        source.add(User.withIdentity(1, "user1", "department1"));
        source.add(null);

        OperatorManager manager = new OperatorManager(source);

        assertTrue(manager.isEmpty() == false);
        assertTrue(manager.match(User.withIdentity(1, "user1", "department1")));
    }
}
