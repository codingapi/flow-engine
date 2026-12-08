package com.codingapi.flow.query.controller;

import com.codingapi.flow.exception.FlowValidationException;
import com.codingapi.flow.mock.MockInstance;
import com.codingapi.flow.mock.MockInstanceFactory;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.api.OperatorIdentityHeader;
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
            // 沙箱实例失效时显式失败，禁止静默回落真实数据（issue #338）
            MockInstance mockInstance = MockInstanceFactory.getInstance().getRequiredMockInstance(key);
            return mockInstance.getFlowRecordQueryService();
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
     * 当前操作人身份标识（issue #288 / #297 / #301）。
     *
     * <p>优先取请求头 {@code X-Operator-Identity}，其次取请求参数 {@code operatorIdentity}
     * （兼容旧前端与 curl 直连），最后取当前登录操作者自身的身份，都为空时表示默认身份。
     *
     * <p>以请求头优先的原因：本控制器的列表接口用 {@code SearchRequest} 接收请求，会把 query
     * 参数当作实体过滤字段解析，身份放在 query 会让待办/已办/抄送/列表接口直接 500（issue #301）。
     *
     * <p>该值只作为身份上下文使用：它不会隐式改变查询范围——查询是否按身份过滤由
     * {@code identityScope} 显式控制，因此宿主始终携带它也不会导致待办「消失」。
     */
    private String loadCurrentOperatorIdentity(){
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        HttpServletRequest request = attributes.getRequest();
        String raw = OperatorIdentityHeader.resolve(
                request.getHeader(OperatorIdentityHeader.OPERATOR_IDENTITY),
                request.getParameter("operatorIdentity"),
                request.getParameterMap().containsKey("operatorIdentity"));
        if(raw != null) {
            // 入口即校验，与命令侧口径一致（issue #288 评审修复）
            return OperatorIdentity.of(raw).validate().value();
        }
        // 覆盖了 operatorId（联调、无登录态场景）时不再继承登录用户的身份，避免人员与身份错配
        if(StringUtils.hasText(request.getParameter("operatorId"))) {
            return OperatorIdentity.DEFAULT.value();
        }
        IFlowOperator current = (IFlowOperator) UserContext.getInstance().current();
        return current == null ? OperatorIdentity.DEFAULT.value() : OperatorIdentity.of(current).value();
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
     *
     * <p>参数优先取请求头（{@code X-Identity-Scope} / {@code X-Lock-Identity}），
     * 避免被 {@code SearchRequest} 当成实体字段解析（issue #301）。
     */
    private boolean isIdentityLocked() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        HttpServletRequest request = attributes.getRequest();
        String scope = OperatorIdentityHeader.resolve(
                request.getHeader(OperatorIdentityHeader.IDENTITY_SCOPE),
                request.getParameter(IDENTITY_SCOPE_PARAM),
                request.getParameterMap().containsKey(IDENTITY_SCOPE_PARAM));
        if (!StringUtils.hasText(scope)) {
            String locked = OperatorIdentityHeader.resolve(
                    request.getHeader(OperatorIdentityHeader.LOCK_IDENTITY),
                    request.getParameter(LOCK_IDENTITY_PARAM),
                    request.getParameterMap().containsKey(LOCK_IDENTITY_PARAM));
            return "true".equalsIgnoreCase(locked);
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
