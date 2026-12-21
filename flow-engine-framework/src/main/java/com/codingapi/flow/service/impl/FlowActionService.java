package com.codingapi.flow.service.impl;

import com.codingapi.flow.context.ActionResponseContext;
import com.codingapi.flow.operator.OperatorSelections;
import com.codingapi.flow.pojo.request.FlowActionRequest;
import com.codingapi.flow.pojo.response.ActionResponse;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.session.IRepositoryHolder;

/**
 * 节点动作服务
 */
public class FlowActionService {

    private final FlowActionRequest request;
    private final IRepositoryHolder repositoryHolder;
    private final FlowActionSessionLoader sessionLoader;

    public FlowActionService(FlowActionRequest request, IRepositoryHolder repositoryHolder) {
        this(request, repositoryHolder, false);
    }

    public FlowActionService(FlowActionRequest request, IRepositoryHolder repositoryHolder, boolean allowDisabledAction) {
        this.request = request;
        this.repositoryHolder = repositoryHolder;
        this.sessionLoader = new FlowActionSessionLoader(repositoryHolder, allowDisabledAction);
    }

    public ActionResponse action() {
        ActionResponseContext.getInstance().clear();
        request.verify();

        FlowActionSessionContext context = sessionLoader.load(
                request.getRecordId(), request.getFormData(), request.getAdvice());
        FlowSession session = context.getFlowSession();

        // 校验并持久化 APPROVER_SELECT 节点的操作人分配（含可选人员范围校验）
        // 「携带身份的分配优先」这条规则由 OperatorSelections 统一判断（issue #288 衍生 / #292）
        new OperatorAssignmentService(session).assign(context.getFlowRecord().getProcessId(),
                OperatorSelections.of(
                        context.getFlowAdvice().getOperatorSelectOperators(),
                        context.getFlowAdvice().getOperatorSelectMap()));

        // 验证会话
        context.verifySession();
        // 执行动作
        context.getFlowAction().run(session);

        return ActionResponseContext.getInstance().get();
    }
}
