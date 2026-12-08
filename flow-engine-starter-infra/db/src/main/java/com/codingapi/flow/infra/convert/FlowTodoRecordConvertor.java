package com.codingapi.flow.infra.convert;

import com.codingapi.flow.infra.entity.FlowTodoRecordEntity;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.record.FlowTodoRecord;

public class FlowTodoRecordConvertor {

    public static FlowTodoRecord convert(FlowTodoRecordEntity entity){
        if(entity==null){
            return null;
        }
        return new FlowTodoRecord(
                entity.getId(),
                entity.getProcessId(),
                entity.getWorkflowRuntimeId(),
                entity.getWorkTitle(),
                entity.getWorkCode(),
                entity.getNodeId(),
                entity.getNodeType(),
                entity.getNodeName(),
                entity.getTitle(),
                entity.getReadTime(),
                entity.getCurrentOperatorId(),
                entity.getCurrentOperatorName(),
                entity.getSubmitOperatorId(),
                entity.getSubmitOperatorName(),
                entity.getCreateTime(),
                entity.getCreateOperatorId(),
                entity.getCreateOperatorName(),
                entity.getTodoKey(),
                entity.getMargeCount(),
                entity.getMergeable(),
                entity.getRecordId(),
                entity.getTimeoutTime(),
                // issue #288：历史数据 identity 列为 null，读取时统一归一化为默认身份
                OperatorIdentity.of(entity.getCurrentOperatorIdentity()).value(),
                OperatorIdentity.of(entity.getSubmitOperatorIdentity()).value(),
                OperatorIdentity.of(entity.getCreateOperatorIdentity()).value()
        );
    }


    public static FlowTodoRecordEntity convert(FlowTodoRecord record){
        if(record==null){
            return null;
        }

        FlowTodoRecordEntity entity = new FlowTodoRecordEntity();
        if(record.getId()>0) {
            entity.setId(record.getId());
        }
        entity.setProcessId(record.getProcessId());
        entity.setWorkflowRuntimeId(record.getWorkflowRuntimeId());
        entity.setWorkTitle(record.getWorkTitle());
        entity.setWorkCode(record.getWorkCode());
        entity.setNodeId(record.getNodeId());
        entity.setNodeType(record.getNodeType());
        entity.setNodeName(record.getNodeName());
        entity.setTitle(record.getTitle());
        entity.setReadTime(record.getReadTime());
        entity.setCurrentOperatorId(record.getCurrentOperatorId());
        entity.setCurrentOperatorName(record.getCurrentOperatorName());
        entity.setSubmitOperatorId(record.getSubmitOperatorId());
        entity.setSubmitOperatorName(record.getSubmitOperatorName());
        entity.setCreateTime(record.getCreateTime());
        entity.setCreateOperatorId(record.getCreateOperatorId());
        entity.setCreateOperatorName(record.getCreateOperatorName());
        entity.setTodoKey(record.getTodoKey());
        entity.setMargeCount(record.getMargeCount());
        entity.setMergeable(record.isMergeable());
        entity.setRecordId(record.getRecordId());
        entity.setTimeoutTime(record.getTimeoutTime());
        // 写入前统一校验：长度与 DDL 列宽一致、禁止合并键分隔符与控制字符（issue #288 衍生 / #294）
        entity.setCurrentOperatorIdentity(OperatorIdentity.of(record.getCurrentOperatorIdentity()).validate().value());
        entity.setSubmitOperatorIdentity(OperatorIdentity.of(record.getSubmitOperatorIdentity()).validate().value());
        entity.setCreateOperatorIdentity(OperatorIdentity.of(record.getCreateOperatorIdentity()).validate().value());
        return entity;
    }
}
