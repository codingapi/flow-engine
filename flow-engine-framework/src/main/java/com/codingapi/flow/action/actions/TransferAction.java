package com.codingapi.flow.action.actions;

import com.codingapi.flow.script.ref.FlowScriptJsonContext;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import com.codingapi.flow.script.ref.FlowScriptRef;

import com.codingapi.flow.action.ActionDisplay;
import com.codingapi.flow.action.ActionType;
import com.codingapi.flow.action.BaseAction;
import com.codingapi.flow.action.IFlowAction;
import com.codingapi.flow.event.FlowRecordDoneEvent;
import com.codingapi.flow.event.FlowRecordTodoEvent;
import com.codingapi.flow.event.IFlowEvent;
import com.codingapi.flow.exception.FlowExecutionException;
import com.codingapi.flow.generator.FlowIDGeneratorGatewayContext;
import com.codingapi.flow.manager.OperatorManager;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.record.FlowRecord;
import com.codingapi.flow.script.node.OperatorLoadScript;
import com.codingapi.flow.session.FlowSession;
import com.codingapi.flow.session.IRepositoryHolder;
import com.codingapi.flow.event.FlowEventPublisher;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 转办
 */
public class TransferAction extends BaseAction {

    public static final String DEFAULT_TITLE = "转办";

    /**
     * 可以转办的人员范围
     */
    private OperatorLoadScript script;

    /**
     * 最大可选人数，-1 表示不限制，正整数表示可选人员的最大数
     */
    private int maxOperatorCount = -1;


    public static TransferAction defaultAction() {
        TransferAction action = new TransferAction();
        action.setId(FlowIDGeneratorGatewayContext.getInstance().generateActionId());
        action.setTitle(DEFAULT_TITLE);
        action.setEnable(true);
        action.setType(ActionType.TRANSFER.name());
        action.setDisplay(ActionDisplay.defaultDisplay(DEFAULT_TITLE));
        action.script = null;
        return action;
    }

    public void setScriptRef(FlowScriptRef ref) {
        this.script = ref == null ? null : new OperatorLoadScript(ref);
    }

    public void setScript(String script) {
        if (StringUtils.hasText(script)) {
            this.script = new OperatorLoadScript(script);
        }
    }

    public int getMaxOperatorCount() {
        return maxOperatorCount;
    }

    public void setMaxOperatorCount(int maxOperatorCount) {
        this.maxOperatorCount = maxOperatorCount;
    }

    /**
     * 加签的人员范围
     */
    public List<IFlowOperator> operators(FlowSession flowSession) {
        return script.execute(flowSession);
    }


    @Override
    public void run(FlowSession flowSession) {
        IRepositoryHolder repositoryHolder = flowSession.getRepositoryHolder();
        List<IFlowEvent> flowEvents = new ArrayList<>();
        List<FlowRecord> recordList = new ArrayList<>();

        FlowRecord currentRecord = flowSession.getCurrentRecord();

        currentRecord.update(flowSession, true);
        currentRecord.markHandleOperator(flowSession.getCurrentOperator());
        recordList.add(currentRecord);
        flowEvents.add(new FlowRecordDoneEvent(currentRecord,flowSession.isMock()));

        List<IFlowOperator> operators = flowSession.getAdvice().getForwardOperators();
        if (maxOperatorCount >= 0 && operators.size() > maxOperatorCount) {
            throw FlowExecutionException.operatorCountExceeded("transfer", maxOperatorCount);
        }
        if (script != null) {
            OperatorManager operatorManager = new OperatorManager(script.execute(flowSession));
            for (IFlowOperator auditOperator : operators) {
                if (!operatorManager.match(auditOperator)) {
                    throw FlowExecutionException.operatorNotInScope("transfer");
                }
            }
        }

        for (IFlowOperator operator : operators) {
            FlowRecord flowRecord = currentRecord.create(flowSession.updateSession(operator));
            // 转办是在同一节点内替换办理人：新记录必须加入原记录的节点实例分组（issue #239）
            flowRecord.inheritNodeInstance(currentRecord);
            recordList.add(flowRecord);
            flowEvents.add(new FlowRecordTodoEvent(flowRecord,flowSession.isMock()));
        }

        repositoryHolder.saveRecords(recordList);
        flowEvents.forEach(FlowEventPublisher::push);
    }

    @Override
    public void copy(IFlowAction action) {
        super.copy(action);
        this.script = ((TransferAction) action).script;
        this.maxOperatorCount = ((TransferAction) action).maxOperatorCount;
    }


    public static TransferAction fromMap(Map<String, Object> data) {
        TransferAction action = BaseAction.fromMap(data, TransferAction.class);
        Object script = data.get("script");
        action.setScriptRef(FlowScriptJsonContext.getInstance()
                .fromJson(FlowScriptTypes.OPERATOR_LOAD, script, "TransferAction#script"));
        Object maxOperatorCount = data.get("maxOperatorCount");
        if (maxOperatorCount != null) {
            action.setMaxOperatorCount(((Number) maxOperatorCount).intValue());
        }
        return action;
    }

    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> data = super.toMap();
        if (script != null) {
            data.put("script", FlowScriptJsonContext.getInstance().toJsonValue(script.getScript(), "TransferAction#script"));
        }
        // 仅在非默认值（-1）时写出 maxOperatorCount，历史数据保持向后兼容
        if (maxOperatorCount != -1) {
            data.put("maxOperatorCount", maxOperatorCount);
        }
        return data;
    }
}
