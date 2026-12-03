package com.codingapi.flow.infra.convert;

import com.codingapi.flow.infra.entity.FlowRecordEntity;
import com.codingapi.flow.infra.entity.convert.MapConvertor;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.record.FlowRecord;
import com.codingapi.flow.strategy.node.RecordMergeStrategy;

public class FlowRecordConvertor {

    private final static MapConvertor mapConvertor = new MapConvertor();

    public static FlowRecord convert(FlowRecordEntity entity) {
        if (entity == null) {
            return null;
        }
        return new FlowRecord(entity.getId(),
                entity.getWorkRuntimeId(),
                entity.getWorkTitle(),
                entity.getWorkCode(),
                entity.getNodeId(),
                entity.getNodeType(),
                entity.getNodeName(),
                entity.getFromId(),
                entity.getParentId(),
                mapConvertor.convertToEntityAttribute(entity.getFormData()),
                entity.getTitle(),
                entity.getReadTime(),
                entity.getProcessId(),
                entity.getActionId(),
                entity.getActionType(),
                entity.getActionName(),
                entity.getAdvice(),
                entity.getSignKey(),
                entity.getCurrentOperatorId(),
                entity.getCurrentOperatorName(),
                entity.getSubmitOperatorId(),
                entity.getSubmitOperatorName(),
                entity.getForwardOperatorId(),
                entity.getForwardOperatorName(),
                entity.getReturnNodeId(),
                entity.getNodeOrder(),
                entity.getHidden(),
                entity.getRevoked(),
                entity.getNotify(),
                entity.getRecordState(),
                entity.getFlowState(),
                entity.getUpdateTime(),
                entity.getCreateTime(),
                entity.getFinishTime(),
                entity.getReadable(),
                entity.getCreateOperatorId(),
                entity.getCreateOperatorName(),
                entity.getErrMessage(),
                entity.getTimeoutTime(),
                entity.getMergeable(),
                entity.getMergeType() != null
                        ? RecordMergeStrategy.MergeType.valueOf(entity.getMergeType())
                        : RecordMergeStrategy.MergeType.APPROVER,
                entity.getInterferedOperatorId(),
                entity.getInterferedOperatorName(),
                entity.getDelegateId(),
                entity.getParallelId(),
                entity.getParallelBranchNodeId(),
                entity.getParallelBranchTotal(),
                // issue #288：历史数据 identity 列为 null，读取时统一归一化为默认身份
                OperatorIdentity.of(entity.getCreateOperatorIdentity()).value(),
                OperatorIdentity.of(entity.getSubmitOperatorIdentity()).value(),
                OperatorIdentity.of(entity.getCurrentOperatorIdentity()).value(),
                OperatorIdentity.of(entity.getForwardOperatorIdentity()).value(),
                OperatorIdentity.of(entity.getInterferedOperatorIdentity()).value(),
                // issue #306：办理人（历史数据为空）
                entity.getHandleOperatorId() == null ? 0L : entity.getHandleOperatorId(),
                entity.getHandleOperatorName(),
                OperatorIdentity.of(entity.getHandleOperatorIdentity()).value());
    }

    public static FlowRecordEntity convert(FlowRecord record) {
        if (record == null) {
            return null;
        }
        FlowRecordEntity entity = new FlowRecordEntity();
        if(record.getId()>0) {
            entity.setId(record.getId());
        }
        entity.setWorkRuntimeId(record.getWorkRuntimeId());
        entity.setWorkTitle(record.getWorkTitle());
        entity.setWorkCode(record.getWorkCode());
        entity.setNodeId(record.getNodeId());
        entity.setNodeType(record.getNodeType());
        entity.setNodeName(record.getNodeName());
        entity.setFromId(record.getFromId());
        entity.setParentId(record.getParentId());
        entity.setFormData(mapConvertor.convertToDatabaseColumn(record.getFormData()));
        entity.setTitle(record.getTitle());
        entity.setReadTime(record.getReadTime());
        entity.setProcessId(record.getProcessId());
        entity.setActionId(record.getActionId());
        entity.setActionType(record.getActionType());
        entity.setActionName(record.getActionName());
        entity.setAdvice(record.getAdvice());
        entity.setSignKey(record.getSignKey());
        entity.setCurrentOperatorId(record.getCurrentOperatorId());
        entity.setCurrentOperatorName(record.getCurrentOperatorName());
        entity.setSubmitOperatorId(record.getSubmitOperatorId());
        entity.setSubmitOperatorName(record.getSubmitOperatorName());
        entity.setForwardOperatorId(record.getForwardOperatorId());
        entity.setForwardOperatorName(record.getForwardOperatorName());
        entity.setReturnNodeId(record.getReturnNodeId());
        entity.setNodeOrder(record.getNodeOrder());
        entity.setHidden(record.isHidden());
        entity.setRevoked(record.isRevoked());
        entity.setNotify(record.isNotify());
        entity.setRecordState(record.getRecordState());
        entity.setFlowState(record.getFlowState());
        entity.setUpdateTime(record.getUpdateTime());
        entity.setCreateTime(record.getCreateTime());
        entity.setFinishTime(record.getFinishTime());
        entity.setReadable(record.isReadable());
        entity.setCreateOperatorId(record.getCreateOperatorId());
        entity.setCreateOperatorName(record.getCreateOperatorName());
        entity.setErrMessage(record.getErrMessage());
        entity.setTimeoutTime(record.getTimeoutTime());
        entity.setMergeable(record.isMergeable());
        entity.setMergeType(record.getMergeType() == null
                ? RecordMergeStrategy.MergeType.APPROVER.name()
                : record.getMergeType().name());
        entity.setInterferedOperatorId(record.getInterferedOperatorId());
        entity.setInterferedOperatorName(record.getInterferedOperatorName());
        entity.setDelegateId(record.getDelegateId());
        entity.setParallelId(record.getParallelId());
        entity.setParallelBranchNodeId(record.getParallelBranchNodeId());
        entity.setParallelBranchTotal(record.getParallelBranchTotal());
        // 写入前统一校验：长度与 DDL 列宽一致、禁止合并键分隔符与控制字符（issue #288 衍生 / #294）
        entity.setCreateOperatorIdentity(OperatorIdentity.of(record.getCreateOperatorIdentity()).validate().value());
        entity.setSubmitOperatorIdentity(OperatorIdentity.of(record.getSubmitOperatorIdentity()).validate().value());
        entity.setCurrentOperatorIdentity(OperatorIdentity.of(record.getCurrentOperatorIdentity()).validate().value());
        entity.setForwardOperatorIdentity(OperatorIdentity.of(record.getForwardOperatorIdentity()).validate().value());
        entity.setInterferedOperatorIdentity(OperatorIdentity.of(record.getInterferedOperatorIdentity()).validate().value());
        entity.setHandleOperatorId(record.getHandleOperatorId());
        entity.setHandleOperatorName(record.getHandleOperatorName());
        entity.setHandleOperatorIdentity(OperatorIdentity.of(record.getHandleOperatorIdentity()).validate().value());
        return entity;
    }


}
