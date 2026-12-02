package com.codingapi.flow.api.controller;

import com.codingapi.flow.mock.MockInstance;
import com.codingapi.flow.mock.MockInstanceFactory;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.pojo.request.*;
import com.codingapi.flow.pojo.response.ActionResponse;
import com.codingapi.flow.pojo.response.FlowContent;
import com.codingapi.flow.pojo.response.FlowForceSyncResult;
import com.codingapi.flow.pojo.response.PrecheckNode;
import com.codingapi.flow.pojo.response.ProcessNode;
import com.codingapi.flow.service.FlowService;
import com.codingapi.springboot.framework.dto.request.IdRequest;
import com.codingapi.springboot.framework.dto.response.MultiResponse;
import com.codingapi.springboot.framework.dto.response.Response;
import com.codingapi.springboot.framework.dto.response.SingleResponse;
import com.codingapi.springboot.framework.user.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import lombok.AllArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@RestController
@RequestMapping("/api/cmd/record")
@AllArgsConstructor
public class FlowRecordController {

    private final FlowService flowService;

    private FlowService loadFlowService() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        HttpServletRequest request = attributes.getRequest();
        String key = request.getParameter("mockKey");
        if (StringUtils.hasText(key)) {
            MockInstance mockInstance = MockInstanceFactory.getInstance().getMockInstance(key);
            if (mockInstance != null) {
                return mockInstance.getFlowService();
            }
        }
        return this.flowService;
    }

    private long loadCurrentOperatorId() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        HttpServletRequest request = attributes.getRequest();
        String key = request.getParameter("operatorId");
        if (StringUtils.hasText(key)) {
            return Long.parseLong(key);
        } else {
            IFlowOperator current = (IFlowOperator) UserContext.getInstance().current();
            return current.getUserId();
        }
    }

    /**
     * 当前操作人的身份标识（issue #288）。
     *
     * <p>与 {@link #loadCurrentOperatorId()} 对称：优先取请求参数 {@code operatorIdentity}，
     * 其次取当前登录操作者自身的身份。身份是会话级信息，因此统一在这里解析后注入各请求对象，
     * 避免每个接口各自解析导致行为不一致。
     */
    private String loadCurrentOperatorIdentity() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        HttpServletRequest request = attributes.getRequest();
        if (request.getParameterMap().containsKey("operatorIdentity")) {
            // 入口即校验：长度 / 分隔符 / 控制字符不合法时直接拒绝，避免拖到落库阶段才失败
            return OperatorIdentity.validate(request.getParameter("operatorIdentity"));
        }
        // 覆盖了 operatorId（联调、无登录态场景）时不再继承登录用户的身份，
        // 否则会得到「目标人员 + 当前登录人身份」的错配组合（issue #288 评审修复）
        if (StringUtils.hasText(request.getParameter("operatorId"))) {
            return OperatorIdentity.DEFAULT;
        }
        IFlowOperator current = (IFlowOperator) UserContext.getInstance().current();
        return current == null ? OperatorIdentity.DEFAULT : OperatorIdentity.of(current);
    }

    @GetMapping("/detail")
    public SingleResponse<FlowContent> detail(IdRequest idRequest) {
        FlowService flowService = this.loadFlowService();
        long operatorId = loadCurrentOperatorId();
        return SingleResponse.of(flowService.detail(
                new FlowDetailRequest(idRequest.getStringId(), operatorId, loadCurrentOperatorIdentity())));
    }


    @PostMapping("/processNodes")
    public MultiResponse<ProcessNode> processNodes(@RequestBody FlowProcessNodeRequest request) {
        FlowService flowService = this.loadFlowService();
        request.setOperatorId(loadCurrentOperatorId());
        request.setOperatorIdentity(loadCurrentOperatorIdentity());
        return MultiResponse.of(flowService.processNodes(request));
    }

    @PostMapping("/create")
    public SingleResponse<Long> create(@RequestBody FlowCreateRequest request) {
        FlowService flowService = this.loadFlowService();
        request.setOperatorId(loadCurrentOperatorId());
        request.setOperatorIdentity(loadCurrentOperatorIdentity());
        return SingleResponse.of(flowService.create(request));
    }


    @PostMapping("/urge")
    public Response urge(@RequestBody IdRequest request) {
        FlowService flowService = this.loadFlowService();
        long operatorId = loadCurrentOperatorId();
        flowService.urge(new FlowUrgeRequest(request.getLongId(), operatorId, loadCurrentOperatorIdentity()));
        return Response.buildSuccess();
    }

    @PostMapping("/revoke")
    public Response revoke(@RequestBody IdRequest request) {
        FlowService flowService = this.loadFlowService();
        long operatorId = loadCurrentOperatorId();
        flowService.revoke(new FlowRevokeRequest(request.getLongId(), operatorId, loadCurrentOperatorIdentity()));
        return Response.buildSuccess();
    }


    @PostMapping("/delete")
    public Response delete(@RequestBody IdRequest request) {
        FlowService flowService = this.loadFlowService();
        long operatorId = loadCurrentOperatorId();
        flowService.delete(new FlowDeleteRequest(request.getLongId(), operatorId, loadCurrentOperatorIdentity()));
        return Response.buildSuccess();
    }


    @PostMapping("/action")
    public SingleResponse<ActionResponse> action(@RequestBody FlowActionRequest request) {
        FlowService flowService = this.loadFlowService();
        request.updateOperatorId(loadCurrentOperatorId());
        request.updateOperatorIdentity(loadCurrentOperatorIdentity());
        ActionResponse response = flowService.action(request);
        return SingleResponse.of(response);
    }

    /**
     * 下一节点审批人预检（issue #296）。
     * <p>
     * 发起场景传 {@code workCode}，审批场景传 {@code recordId}；只预测直接下一节点，
     * 只读不写，人员为空也不抛业务异常，由调用方根据 {@code selectType} / {@code resolved}
     * / {@code candidates} / {@code message} 决定提示或补选。</p>
     */
    @PostMapping("/precheck")
    public MultiResponse<PrecheckNode> precheck(@RequestBody FlowPrecheckRequest request) {
        FlowService flowService = this.loadFlowService();
        request.setOperatorId(loadCurrentOperatorId());
        request.setOperatorIdentity(loadCurrentOperatorIdentity());
        return MultiResponse.of(flowService.precheck(request));
    }

    /**
     * 子流程数据重置（独立接口，不属于常规审批动作）。
     * <p>仅当子流程节点开启重置能力且当前记录位于其下游时可调用，
     * 详情数据中的 {@code resetSubProcess} 标识字段表明当前记录是否具备该能力。</p>
     */
    @PostMapping("/subProcess/reset")
    public Response resetSubProcess(@RequestBody FlowSubProcessResetRequest request) {
        FlowService flowService = this.loadFlowService();
        request.setOperatorId(loadCurrentOperatorId());
        request.setOperatorIdentity(loadCurrentOperatorIdentity());
        flowService.resetSubProcess(request);
        return Response.buildSuccess();
    }

    /**
     * 已完成流程二次发起（独立接口，不属于常规审批动作）。
     * <p>仅流程管理员可对已正常完成的流程记录执行，详情数据中的 {@code reissue} 标识字段
     * 表明当前记录是否具备该能力。新流程停在开始节点成为发起人的待办，源流程记录不做改写。</p>
     */
    @PostMapping("/reissue")
    public SingleResponse<Long> reissue(@RequestBody FlowReissueRequest request) {
        FlowService flowService = this.loadFlowService();
        request.setOperatorId(loadCurrentOperatorId());
        request.setOperatorIdentity(loadCurrentOperatorIdentity());
        return SingleResponse.of(flowService.reissue(request));
    }

    /**
     * 运行中流程实例强制同步最新流程设计（独立接口，不属于常规审批动作）。
     * <p>只对请求中选中的实例生效，未选中的实例继续使用原运行时快照；
     * 同步前会校验结构一致性（不允许新增/删除节点、改变节点类型/层级/顺序，旧按钮动作必须保留）。</p>
     */
    @PostMapping("/forceSync")
    public SingleResponse<FlowForceSyncResult> forceSync(@RequestBody FlowForceSyncRequest request) {
        FlowService flowService = this.loadFlowService();
        request.setOperatorId(loadCurrentOperatorId());
        request.setOperatorIdentity(loadCurrentOperatorIdentity());
        return SingleResponse.of(flowService.forceSync(request));
    }

}
