package com.codingapi.flow.infra.convert;

import com.codingapi.flow.infra.entity.FlowRecordEntity;
import com.codingapi.flow.pojo.response.FlowRecordContent;
import com.codingapi.flow.record.FlowRecord;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 已办列表响应映射测试（issue #306）。
 *
 * <p>查询层（{@code FlowRecordQueryServiceImpl}）把 JPA 实体直接交给
 * {@link FlowRecordContentConvertor#convert(FlowRecordEntity)} 组装列表数据，
 * 不走领域对象链路。因此「办理人」三字段必须在该转换器里显式映射，
 * 否则已办列表拿到的永远是 null，前端只能回退到待办归属人。
 */
class FlowRecordContentConvertorTest {

    /**
     * 构造字段完整的流程记录实体，避免转换时的拆箱 NPE 干扰断言。
     */
    private FlowRecordEntity newRecordEntity() {
        FlowRecordEntity entity = new FlowRecordEntity();
        entity.setId(2L);
        entity.setWorkRuntimeId(1L);
        entity.setWorkTitle("身份标识验证流程");
        entity.setWorkCode("identity-demo");
        entity.setNodeId("approval");
        entity.setNodeType("APPROVAL");
        entity.setNodeName("审批节点");
        entity.setTitle("你有一条待办");
        entity.setFromId(0L);
        entity.setParentId(0L);
        entity.setReadTime(0L);
        entity.setCurrentOperatorId(2L);
        entity.setCurrentOperatorName("张三");
        entity.setSubmitOperatorId(1L);
        entity.setForwardOperatorId(0L);
        entity.setNodeOrder(0);
        entity.setHidden(false);
        entity.setRevoked(false);
        entity.setNotify(false);
        entity.setRecordState(FlowRecord.SATE_RECORD_DONE);
        entity.setFlowState(FlowRecord.SATE_FLOW_FINISH);
        entity.setUpdateTime(0L);
        entity.setCreateTime(0L);
        entity.setFinishTime(0L);
        entity.setReadable(false);
        entity.setCreateOperatorId(1L);
        entity.setTimeoutTime(0L);
        entity.setMergeable(false);
        entity.setInterferedOperatorId(0L);
        entity.setDelegateId(0L);
        entity.setParallelBranchTotal(0);
        return entity;
    }

    /**
     * 测试目标：已办记录的办理人（人 + 身份）必须出现在列表响应里。
     * 前置条件：实体带有本次办理人信息（张三以 department1 身份办理）。
     * 执行步骤：实体 → 列表响应对象。
     * 期望断言：办理人 id / 名称 / 身份与实体一致，且不与待办归属人混淆。
     */
    @Test
    void should_expose_handle_operator_for_done_record() {
        FlowRecordEntity entity = newRecordEntity();
        entity.setCurrentOperatorIdentity("");
        entity.setCreateOperatorIdentity("");
        entity.setHandleOperatorId(2L);
        entity.setHandleOperatorName("张三");
        entity.setHandleOperatorIdentity("department1");

        FlowRecordContent content = FlowRecordContentConvertor.convert(entity);

        assertAll(
                () -> assertEquals(2L, content.getHandleOperatorId()),
                () -> assertEquals("张三", content.getHandleOperatorName()),
                () -> assertEquals("department1", content.getHandleOperatorIdentity()),
                // 待办归属身份保持原样，办理身份不覆盖它
                () -> assertEquals("", content.getCurrentOperatorIdentity())
        );
    }

    /**
     * 测试目标：升级前的存量已办记录（办理人列为空）不报错、不伪造数据。
     * 前置条件：实体 handle 三字段均为 null。
     * 执行步骤：实体 → 列表响应对象。
     * 期望断言：id / 名称保持 null，身份归一化为空串，前端据此回退待办归属人。
     */
    @Test
    void should_keep_handle_operator_empty_for_legacy_done_record() {
        FlowRecordEntity entity = newRecordEntity();

        FlowRecordContent content = FlowRecordContentConvertor.convert(entity);

        assertAll(
                () -> assertNull(content.getHandleOperatorId()),
                () -> assertNull(content.getHandleOperatorName()),
                () -> assertEquals("", content.getHandleOperatorIdentity())
        );
    }
}
