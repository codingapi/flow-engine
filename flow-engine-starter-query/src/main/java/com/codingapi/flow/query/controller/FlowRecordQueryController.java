package com.codingapi.flow.query.controller;

import com.codingapi.flow.exception.FlowValidationException;
import com.codingapi.flow.mock.MockInstance;
import com.codingapi.flow.mock.MockInstanceFactory;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.operator.OperatorIdentity;
import com.codingapi.flow.pojo.response.FlowRecordContent;
import com.codingapi.flow.query.FlowRecordQueryService;
import com.codingapi.flow.query.pojo.FlowInstanceQueryRequest;
import com.codingapi.springboot.framework.dto.request.SearchRequest;
import com.codingapi.springboot.framework.dto.response.MultiResponse;
import com.codingapi.springboot.framework.user.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@RestController
@RequestMapping("/api/query/record")
@AllArgsConstructor
public class FlowRecordQueryController {

    private final FlowRecordQueryService flowRecordQueryService;

    private FlowRecordQueryService loadFlowService(){
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        HttpServletRequest request = attributes.getRequest();
        String key = request.getParameter("mockKey");
        if(StringUtils.hasText(key)) {
            MockInstance mockInstance = MockInstanceFactory.getInstance().getMockInstance(key);
            if(mockInstance!=null){
                return mockInstance.getFlowRecordQueryService();
            }
        }
        return this.flowRecordQueryService;
    }

    private long loadCurrentOperatorId(){
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        HttpServletRequest request = attributes.getRequest();
        String key = request.getParameter("operatorId");
        if(StringUtils.hasText(key)) {
            return Long.parseLong(key);
        }else {
            IFlowOperator current = (IFlowOperator) UserContext.getInstance().current();
            return current.getUserId();
        }
    }

    /**
     * 当前操作人身份标识（issue #288 / #297）。
     *
     * <p>优先取请求参数 {@code operatorIdentity}（宿主声明「我以哪个身份操作/查看」），
     * 其次取当前登录操作者自身的身份，都为空时表示默认身份。
     *
     * <p>该值只作为身份上下文使用：它不会隐式改变查询范围——查询是否按身份过滤由
     * {@code identityScope} 显式控制，因此宿主始终携带它也不会导致待办「消失」。
     */
    private String loadCurrentOperatorIdentity(){
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        HttpServletRequest request = attributes.getRequest();
        if(request.getParameterMap().containsKey("operatorIdentity")) {
            // 入口即校验，与命令侧口径一致（issue #288 评审修复）
            return OperatorIdentity.validate(request.getParameter("operatorIdentity"));
        }
        // 覆盖了 operatorId（联调、无登录态场景）时不再继承登录用户的身份，避免人员与身份错配
        if(StringUtils.hasText(request.getParameter("operatorId"))) {
            return OperatorIdentity.DEFAULT;
        }
        IFlowOperator current = (IFlowOperator) UserContext.getInstance().current();
        return current == null ? OperatorIdentity.DEFAULT : OperatorIdentity.of(current);
    }


    /**
     * 查询身份范围参数（issue #297）。
     *
     * <p>查询默认不按身份过滤：身份只用于脚本与留痕，同一个人在不同身份下的待办都属于他自己。
     * 需要「锁定当前身份查看」时显式传 {@code identityScope=LOCKED}（或 {@code lockIdentity=true}）。
     */
    private static final String IDENTITY_SCOPE_PARAM = "identityScope";
    private static final String IDENTITY_SCOPE_ALL = "ALL";
    private static final String IDENTITY_SCOPE_LOCKED = "LOCKED";
    private static final String LOCK_IDENTITY_PARAM = "lockIdentity";

    /**
     * 是否锁定身份查询。
     *
     * <p>注意：{@code operatorIdentity} 只表示「本次操作/查看的身份上下文」，
     * 不再隐式决定查询范围。宿主仍然可以一直携带它，不会影响返回结果。
     */
    private boolean isIdentityLocked() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        HttpServletRequest request = attributes.getRequest();
        String scope = request.getParameter(IDENTITY_SCOPE_PARAM);
        if (!StringUtils.hasText(scope)) {
            return "true".equalsIgnoreCase(request.getParameter(LOCK_IDENTITY_PARAM));
        }
        String normalized = scope.trim().toUpperCase();
        if (IDENTITY_SCOPE_ALL.equals(normalized)) {
            return false;
        }
        if (IDENTITY_SCOPE_LOCKED.equals(normalized)) {
            return true;
        }
        throw FlowValidationException.invalidParameter(IDENTITY_SCOPE_PARAM, scope,
                IDENTITY_SCOPE_ALL + " / " + IDENTITY_SCOPE_LOCKED);
    }

    /**
     * 全部流程记录接口
     */
    @GetMapping("/list")
    public MultiResponse<FlowRecordContent> list(SearchRequest request) {
        FlowRecordQueryService flowRecordQueryService = loadFlowService();
        PageRequest pageRequest = PageRequest.of(request.getCurrent(), request.getPageSize()).withSort(Sort.by("id").descending());
        return MultiResponse.of(flowRecordQueryService.findAll(pageRequest));
    }


    /**
     * 我的待办记录
     *
     * <p>默认返回当前用户全部身份的待办；{@code identityScope=LOCKED} 时只返回指定身份的待办。
     */
    @GetMapping("/todo")
    public MultiResponse<FlowRecordContent> todo(SearchRequest request) {
        long operatorId = loadCurrentOperatorId();
        boolean identityLocked = isIdentityLocked();
        String operatorIdentity = loadCurrentOperatorIdentity();
        FlowRecordQueryService flowRecordQueryService = loadFlowService();
        PageRequest pageRequest = PageRequest.of(request.getCurrent(), request.getPageSize()).withSort(Sort.by("id").descending());
        if (identityLocked) {
            return MultiResponse.of(flowRecordQueryService.findTodoRecordPage(operatorId, operatorIdentity, pageRequest));
        }
        return MultiResponse.of(flowRecordQueryService.findTodoRecordPage(operatorId, pageRequest));
    }

    /**
     * 我的抄送记录
     *
     * <p>默认返回当前用户全部身份的抄送；{@code identityScope=LOCKED} 时只返回指定身份的抄送。
     */
    @GetMapping("/notify")
    public MultiResponse<FlowRecordContent> notify(SearchRequest request) {
        long operatorId = loadCurrentOperatorId();
        boolean identityLocked = isIdentityLocked();
        String operatorIdentity = loadCurrentOperatorIdentity();
        FlowRecordQueryService flowRecordQueryService = loadFlowService();
        PageRequest pageRequest = PageRequest.of(request.getCurrent(), request.getPageSize()).withSort(Sort.by("id").descending());
        if (identityLocked) {
            return MultiResponse.of(flowRecordQueryService.findNotifyRecordPage(operatorId, operatorIdentity, pageRequest));
        }
        return MultiResponse.of(flowRecordQueryService.findNotifyRecordPage(operatorId, pageRequest));
    }


    /**
     * 我的已办记录
     *
     * <p>默认返回当前用户全部身份的已办；{@code identityScope=LOCKED} 时只返回指定身份的已办。
     */
    @GetMapping("/done")
    public MultiResponse<FlowRecordContent> done(SearchRequest request) {
        long operatorId = loadCurrentOperatorId();
        boolean identityLocked = isIdentityLocked();
        String operatorIdentity = loadCurrentOperatorIdentity();
        FlowRecordQueryService flowRecordQueryService = loadFlowService();
        PageRequest pageRequest = PageRequest.of(request.getCurrent(), request.getPageSize()).withSort(Sort.by("id").descending());
        if (identityLocked) {
            return MultiResponse.of(flowRecordQueryService.findDoneRecordPage(operatorId, operatorIdentity, pageRequest));
        }
        return MultiResponse.of(flowRecordQueryService.findDoneRecordPage(operatorId, pageRequest));
    }

    /**
     * 指定流程编码下运行中的流程实例（用于强制同步时选择范围，issue #281）
     */
    @GetMapping("/running")
    public MultiResponse<FlowRecordContent> running(FlowInstanceQueryRequest request) {
        if (!StringUtils.hasText(request.getWorkCode())) {
            throw FlowValidationException.required("workCode");
        }
        FlowRecordQueryService flowRecordQueryService = loadFlowService();
        PageRequest pageRequest = PageRequest.of(Math.max(request.getCurrent() - 1, 0), request.getPageSize());
        return MultiResponse.of(flowRecordQueryService.findRunningInstancePage(
                request.getWorkCode(), request.getTitle(), pageRequest));
    }
}
