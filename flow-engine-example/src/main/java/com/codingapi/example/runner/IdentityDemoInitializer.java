package com.codingapi.example.runner;

import com.codingapi.example.entity.User;
import com.codingapi.example.repository.UserRepository;
import com.codingapi.flow.builder.FormFieldPermissionsBuilder;
import com.codingapi.flow.builder.NodeStrategyBuilder;
import com.codingapi.flow.form.DataType;
import com.codingapi.flow.form.FlowForm;
import com.codingapi.flow.form.FlowFormBuilder;
import com.codingapi.flow.form.permission.PermissionType;
import com.codingapi.flow.node.nodes.ApprovalNode;
import com.codingapi.flow.node.nodes.EndNode;
import com.codingapi.flow.node.nodes.StartNode;
import com.codingapi.flow.operator.OperatorKey;
import com.codingapi.flow.pojo.request.FlowActionRequest;
import com.codingapi.flow.pojo.request.FlowCreateRequest;
import com.codingapi.flow.service.FlowService;
import com.codingapi.flow.service.WorkflowService;
import com.codingapi.flow.strategy.node.FormFieldPermissionStrategy;
import com.codingapi.flow.strategy.node.OperatorLoadStrategy;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.WorkflowBuilder;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 身份标识（issue #288）可视化验证数据初始化。
 *
 * <p>示例工程默认只有 admin 一个账号、没有任何流程数据，登录后待办页永远是空列表，
 * 无法直观看到「同一人员以不同身份参与流程」的效果。这里在首次启动时生成一套最小可验证数据：
 *
 * <ol>
 *     <li>创建演示账号 {@code user1}（张三）、{@code user2}（李四），密码统一 {@code 123456}；</li>
 *     <li>创建流程「身份标识验证流程」（编码 {@value #WORKFLOW_CODE}）：开始 → 审批（发起人设定审批人）→ 结束；</li>
 *     <li>以 admin 分别用三种身份组合发起并提交三条流程，把待办分别投给：
 *         <ul>
 *             <li>张三 · 默认身份</li>
 *             <li>张三 · department1</li>
 *             <li>李四 · department2</li>
 *         </ul>
 *     </li>
 * </ol>
 *
 * <p>验证方式（默认 {@code USER_ONLY} + 跨身份查询，issue #297）：用 user1 登录，「待办中心」应同时出现
 * 张三 · 默认身份与 张三 · department1 两条；切换「操作身份」只改变本次操作身份（脚本上下文与留痕），
 * 不改变列表范围——用 department1 的身份也能审批那条落在默认身份上的待办。
 * 想验证 #288 的隔离语义，配置 {@code codingapi.flow.identity.match-mode=STRICT} 并传
 * {@code identityScope=LOCKED}，此时列表才会只出现当前身份的那一条。
 *
 * <p>初始化是幂等的：流程编码已存在时直接跳过，不会重复造数据。
 * 不需要演示数据时可通过 {@code flow.example.identity-demo-enabled=false} 关闭。
 */
@Slf4j
@Service
@Order(20)
@AllArgsConstructor
@ConditionalOnProperty(prefix = "flow.example", name = "identity-demo-enabled", havingValue = "true", matchIfMissing = true)
public class IdentityDemoInitializer implements ApplicationRunner {

    /**
     * 演示流程编码，同时作为「是否已初始化」的幂等标记
     */
    public static final String WORKFLOW_CODE = "identity-demo";

    /**
     * 演示流程标题
     */
    public static final String WORKFLOW_TITLE = "身份标识验证流程";

    /**
     * 演示账号：张三
     */
    public static final String ACCOUNT_ZHANGSAN = "user1";

    /**
     * 演示账号：李四
     */
    public static final String ACCOUNT_LISI = "user2";

    /**
     * 演示账号统一密码
     */
    public static final String DEMO_PASSWORD = "123456";

    /**
     * 演示身份：部门一
     */
    public static final String IDENTITY_DEPARTMENT1 = "department1";

    /**
     * 演示身份：部门二
     */
    public static final String IDENTITY_DEPARTMENT2 = "department2";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final WorkflowService workflowService;
    private final FlowService flowService;

    @Override
    public void run(ApplicationArguments args) {
        try {
            if (workflowService.getWorkflowByCode(WORKFLOW_CODE) != null) {
                return;
            }
            User admin = userRepository.getUserByAccount(User.ADMIN_ACCOUNT);
            if (admin == null) {
                log.warn("[identity-demo] 未找到 admin 账号，跳过演示数据初始化");
                return;
            }
            User zhangsan = ensureUser(ACCOUNT_ZHANGSAN, "张三");
            User lisi = ensureUser(ACCOUNT_LISI, "李四");

            ApprovalNode approvalNode = buildWorkflow(admin);

            // 张三 · 默认身份：切到非默认身份后这条待办不再可见
            createAndSubmit(admin, null, approvalNode.getId(),
                    OperatorKey.ofDefault(zhangsan.getUserId()), "默认身份审批人");
            // 张三 · department1：只有切换到 department1 才可见
            createAndSubmit(admin, IDENTITY_DEPARTMENT1, approvalNode.getId(),
                    OperatorKey.of(zhangsan.getUserId(), IDENTITY_DEPARTMENT1), "部门一身份审批人");
            // 李四 · department2：用于验证「别人的身份看不到我的待办」
            createAndSubmit(admin, IDENTITY_DEPARTMENT2, approvalNode.getId(),
                    OperatorKey.of(lisi.getUserId(), IDENTITY_DEPARTMENT2), "部门二身份审批人");

            log.info("[identity-demo] 演示数据初始化完成：流程编码={}，账号={}/{}（密码 {}）",
                    WORKFLOW_CODE, ACCOUNT_ZHANGSAN, ACCOUNT_LISI, DEMO_PASSWORD);
        } catch (Exception e) {
            // 演示数据失败不能阻塞应用启动
            log.warn("[identity-demo] 演示数据初始化失败：{}", e.getMessage(), e);
        }
    }

    /**
     * 创建演示流程定义，返回审批节点（其 id 用于发起时指定审批人）
     */
    private ApprovalNode buildWorkflow(User admin) {
        FlowForm form = FlowFormBuilder.builder()
                .name(WORKFLOW_TITLE)
                .code(WORKFLOW_CODE)
                .addField("申请事项", "subject", DataType.STRING)
                .addField("备注", "remark", DataType.STRING)
                .build();

        FormFieldPermissionsBuilder permissions = FormFieldPermissionsBuilder.builder()
                .addPermission(WORKFLOW_CODE, "subject", PermissionType.WRITE)
                .addPermission(WORKFLOW_CODE, "remark", PermissionType.WRITE);

        StartNode startNode = StartNode.builder()
                .strategies(NodeStrategyBuilder.builder()
                        .addStrategy(new FormFieldPermissionStrategy(permissions.build()))
                        .build())
                .build();

        // 审批人由发起人在发起时指定（INITIATOR_SELECT），因此可以指定「某人 + 某个身份」
        ApprovalNode approvalNode = ApprovalNode.builder()
                .name("审批节点")
                .strategies(NodeStrategyBuilder.builder()
                        .addStrategy(new FormFieldPermissionStrategy(permissions.build()))
                        .addStrategy(OperatorLoadStrategy.initiatorSelectStrategy())
                        .build())
                .build();

        EndNode endNode = EndNode.builder().build();

        Workflow workflow = WorkflowBuilder.builder()
                .title(WORKFLOW_TITLE)
                .code(WORKFLOW_CODE)
                .createdOperator(admin)
                .form(form)
                .addNode(startNode)
                .addNode(approvalNode)
                .addNode(endNode)
                .build();

        workflowService.saveWorkflow(workflow, true);
        return approvalNode;
    }

    /**
     * 以指定身份发起流程，并提交开始节点把待办投给「审批人 + 审批身份」
     *
     * @param initiator    发起人
     * @param identity     发起人身份（null 表示默认身份）
     * @param approvalNodeId 审批节点 id
     * @param approver     审批人（人员 + 身份）
     * @param subject      申请事项
     */
    private void createAndSubmit(User initiator, String identity, String approvalNodeId,
                                 OperatorKey approver, String subject) {
        Workflow workflow = workflowService.getWorkflowByCode(WORKFLOW_CODE);
        StartNode startNode = (StartNode) workflow.getStartNode();
        String actionId = startNode.actionManager().getActions().get(0).id();
        Map<String, Object> formData = Map.of("subject", subject, "remark", "身份标识演示数据");

        FlowCreateRequest createRequest = new FlowCreateRequest();
        createRequest.setWorkCode(WORKFLOW_CODE);
        createRequest.setFormData(formData);
        createRequest.setActionId(actionId);
        createRequest.setOperatorId(initiator.getUserId());
        createRequest.setOperatorIdentity(identity);
        createRequest.setOperatorSelectOperators(Map.of(approvalNodeId, List.of(approver)));
        long recordId = flowService.create(createRequest);

        // 提交开始节点：这一步才真正把待办写入审批人的待办列表（带审批身份）
        FlowActionRequest actionRequest = createRequest.toActionRequest(recordId);
        flowService.action(actionRequest);
    }

    /**
     * 按账号取用户，不存在则创建（密码为 {@value #DEMO_PASSWORD}）
     */
    private User ensureUser(String account, String name) {
        User user = userRepository.getUserByAccount(account);
        if (user != null) {
            return user;
        }
        user = new User();
        user.setAccount(account);
        user.setName(name);
        user.setPassword(DEMO_PASSWORD);
        user.setFlowManager(false);
        user.encodePassword(passwordEncoder);
        return userRepository.save(user);
    }
}
