package com.codingapi.flow.diagnostic;

import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.user.User;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 身份透传告警测试（#294 / #311 P5）。
 *
 * <p>每个用例用独立实例：去重状态归属实例，测试之间不需要「清空缓存」这种静态清理入口。
 */
class OperatorIdentityWarnLogTest {

    private final OperatorIdentityWarnLog warnLog = new OperatorIdentityWarnLog();

    @Test
    void should_warn_when_requested_identity_is_dropped() {
        User resolved = new User(1, "lorne");

        assertTrue(warnLog.warnOnce(1, "department1", resolved));
    }

    @Test
    void should_warn_once_per_participant() {
        User resolved = new User(1, "lorne");

        assertTrue(warnLog.warnOnce(1, "department1", resolved));
        assertFalse(warnLog.warnOnce(1, "department1", resolved), "同一参与人不应重复告警");
        assertTrue(warnLog.warnOnce(1, "department2", resolved), "不同身份应各自告警一次");
    }

    @Test
    void should_not_warn_for_default_identity_or_missing_operator() {
        User resolved = new User(1, "lorne");

        assertFalse(warnLog.warnOnce(1, OperatorIdentity.DEFAULT.value(), resolved));
        assertFalse(warnLog.warnOnce(1, null, resolved));
        assertFalse(warnLog.warnOnce(1, "department1", null));
    }

    @Test
    void should_not_warn_when_downstream_carries_identity() {
        User resolved = User.withIdentity(1, "lorne", "department1");

        assertFalse(warnLog.warnOnce(1, "department1", resolved));
    }

    @Test
    void should_cap_warn_keys_to_avoid_log_flood() {
        User resolved = new User(1, "lorne");

        int warned = 0;
        for (int i = 0; i < 300; i++) {
            if (warnLog.warnOnce(1, "department" + i, resolved)) {
                warned++;
            }
        }

        assertTrue(warned <= 256, "去重记录应有上限，实际告警次数：" + warned);
        assertTrue(warned > 0);
    }
}
