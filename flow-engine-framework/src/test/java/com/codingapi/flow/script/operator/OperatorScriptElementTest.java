package com.codingapi.flow.script.operator;

import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.user.User;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 脚本返回元素测试（#311 P4）。
 *
 * <p>元素只回答两个问题：我是否指向一个有效参与人、我从回查结果里对应谁。
 * 解析主流程因此不再需要 {@code instanceof} 分支。
 */
class OperatorScriptElementTest {

    @Test
    void should_treat_direct_operator_as_participant_only_when_user_id_positive() {
        assertTrue(new OperatorScriptElement.Direct(User.withIdentity(1, "user1", "department1")).hasParticipant());
        assertFalse(new OperatorScriptElement.Direct(new User(0, "nobody")).hasParticipant());
        assertFalse(new OperatorScriptElement.Direct(new User(-1, "none")).hasParticipant());
    }

    @Test
    void should_treat_pending_key_as_participant_only_when_user_id_positive() {
        assertTrue(new OperatorScriptElement.Pending(OperatorKey.of(1, "department1")).hasParticipant());
        assertFalse(new OperatorScriptElement.Pending(OperatorKey.ofDefault(0)).hasParticipant());
        assertFalse(new OperatorScriptElement.Pending(OperatorKey.ofDefault(-1)).hasParticipant());
    }

    @Test
    void should_return_direct_operator_without_lookup() {
        IFlowOperator operator = User.withIdentity(1, "user1", "department1");

        IFlowOperator resolved = new OperatorScriptElement.Direct(operator).resolveFrom(Map.of());

        assertSame(operator, resolved);
    }

    @Test
    void should_lookup_pending_key_by_participant_key() {
        IFlowOperator operator = User.withIdentity(1, "user1", "department1");
        OperatorScriptElement.Pending pending = new OperatorScriptElement.Pending(OperatorKey.of(1, "department1"));

        assertSame(operator, pending.resolveFrom(Map.of(OperatorKey.of(1, "department1").key(), operator)));
        assertNull(pending.resolveFrom(Map.of()), "回查不到时返回 null，由调用方跳过");
    }

    @Test
    void should_distinguish_two_identities_of_same_user_when_resolving() {
        IFlowOperator department1 = User.withIdentity(1, "user1", "department1");
        IFlowOperator department2 = User.withIdentity(1, "user1", "department2");
        Map<String, IFlowOperator> resolved = Map.of(
                OperatorKey.of(1, "department1").key(), department1,
                OperatorKey.of(1, "department2").key(), department2);

        assertSame(department1, new OperatorScriptElement.Pending(OperatorKey.of(1, "department1")).resolveFrom(resolved));
        assertSame(department2, new OperatorScriptElement.Pending(OperatorKey.of(1, "department2")).resolveFrom(resolved));
    }
}
