package com.codingapi.flow.diagnostic;

import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.operator.OperatorKey;
import lombok.extern.slf4j.Slf4j;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 身份透传效果告警（issue #288 衍生 / #294 / #311 P5）。
 *
 * <p>框架通过 {@code default} 方法为身份能力提供向后兼容的退化实现，当下游没有覆盖带身份的取人方法时，
 * 身份会被静默丢弃：请求里带的是「部门A」，落库却变成默认身份，前端按身份查待办会得到空列表，
 * 且没有任何异常或日志。这类问题在集成阶段极难定位，因此补一条运行期告警。
 *
 * <p>它是<b>可观测性</b>组件，不是领域类型，因此位于 {@code diagnostic} 包，不参与任何业务判定。
 *
 * <p>状态归属：告警去重记录是实例字段而不是静态集合——全局静态可变状态会让测试互相污染，
 * 并迫使代码暴露「清空缓存」这种只为测试服务的入口。需要隔离的场景直接 {@code new} 一个实例即可。
 */
@Slf4j
public final class OperatorIdentityWarnLog {

    /**
     * 告警去重记录的条目上限
     */
    private static final int MAX_WARN_KEYS = 256;

    private static final OperatorIdentityWarnLog INSTANCE = new OperatorIdentityWarnLog();

    private final Set<String> warnedKeys = ConcurrentHashMap.newKeySet();

    /**
     * 全局默认实例（生产使用）
     *
     * @return 告警器实例
     */
    public static OperatorIdentityWarnLog getInstance() {
        return INSTANCE;
    }

    /**
     * 检查身份透传是否生效：请求的是非默认身份、但回查到操作者的身份为空时输出告警。
     *
     * @param operatorId        人员 id
     * @param requestedIdentity 请求声明的身份
     * @param resolved          回查到的操作者，可能为 {@code null}
     * @return true 表示本次实际输出了告警（同一 {@code (人员, 身份)} 只会返回一次 true）
     */
    public boolean warnOnce(long operatorId, String requestedIdentity, IFlowOperator resolved) {
        if (!needWarn(requestedIdentity, resolved)) {
            return false;
        }
        if (warnedKeys.size() >= MAX_WARN_KEYS) {
            return false;
        }
        // 去重键就是参与人键，格式由 OperatorKey 唯一定义
        if (!warnedKeys.add(OperatorKey.of(operatorId, requestedIdentity).key())) {
            return false;
        }
        log.warn("流程操作者身份未生效：人员[{}] 请求身份[{}]，但回查到的操作者身份为空。"
                        + "请确认下游已覆盖 FlowOperatorGateway#get(id, identity) 与 IRepositoryHolder#getOperatorById(id, identity)，"
                        + "否则同一人员的多身份将全部退化为默认身份（issue #288）。",
                operatorId, OperatorIdentity.of(requestedIdentity).value());
        return true;
    }

    /**
     * 是否需要告警：请求身份非默认，且回查结果的身份为默认。
     *
     * @param requestedIdentity 请求声明的身份
     * @param resolved          回查到的操作者
     * @return true 表示需要告警
     */
    static boolean needWarn(String requestedIdentity, IFlowOperator resolved) {
        if (OperatorIdentity.of(requestedIdentity).isDefault()) {
            return false;
        }
        if (resolved == null) {
            return false;
        }
        return OperatorIdentity.of(resolved).isDefault();
    }
}
