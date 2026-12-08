package com.codingapi.flow.api.controller;

import com.alibaba.fastjson.JSONObject;
import com.codingapi.flow.action.actions.CustomAction;
import com.codingapi.flow.api.pojo.NodeCreateRequest;
import com.codingapi.flow.api.pojo.WorkflowMeta;
import com.codingapi.flow.api.pojo.WorkflowImportRequest;
import com.codingapi.flow.api.pojo.WorkflowUpdateVersionNameRequest;
import com.codingapi.flow.exception.FlowNotFoundException;
import com.codingapi.flow.exception.FlowPermissionException;
import com.codingapi.flow.gateway.FlowOperatorGateway;
import com.codingapi.flow.mock.MockInstance;
import com.codingapi.flow.mock.MockInstanceFactory;
import com.codingapi.flow.node.IBlockNode;
import com.codingapi.flow.node.IFlowNode;
import com.codingapi.flow.node.NodeType;
import com.codingapi.flow.node.factory.NodeFactory;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.repository.WorkflowRepository;
import com.codingapi.flow.script.ref.FlowScriptJsonContext;
import com.codingapi.flow.script.ref.FlowScriptRefs;
import com.codingapi.flow.service.WorkflowService;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.WorkflowBuilder;
import com.codingapi.flow.workflow.WorkflowVersion;
import com.codingapi.springboot.framework.dto.request.IdRequest;
import com.codingapi.springboot.framework.dto.response.Response;
import com.codingapi.springboot.framework.dto.response.SingleResponse;
import com.codingapi.springboot.framework.exception.LocaleMessageException;
import com.codingapi.springboot.framework.user.UserContext;
import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;


@RestController
@RequestMapping("/api/cmd/workflow")
@AllArgsConstructor
public class WorkflowController {

    private final WorkflowService workflowService;
    private final WorkflowRepository workflowRepository;
    private final FlowOperatorGateway flowOperatorGateway;

    @PostMapping("/remove")
    public Response remove(@RequestBody IdRequest request) {
        workflowService.delete(request.getStringId());
        return Response.buildSuccess();
    }

    @PostMapping("/updateVersionName")
    public Response updateVersionName(@RequestBody WorkflowUpdateVersionNameRequest request) {
        workflowService.updateVersionName(request.getId(), request.getVersionName());
        return Response.buildSuccess();
    }

    @GetMapping("/meta")
    public SingleResponse<WorkflowMeta> getMeta(IdRequest request){
        // 子流程配置下拉的 value 为流程编码(workCode)，因此 meta 接口按 workCode 查询
        Workflow workflow = workflowService.getWorkflowByCode(request.getStringId());
        if(workflow!=null){
            return SingleResponse.of(new WorkflowMeta(workflow));
        }
        throw FlowNotFoundException.workflow(request.getStringId());
    }


    @PostMapping("/changeVersion")
    public Response changeVersion(@RequestBody IdRequest request) {
        workflowService.changeVersion(request.getLongId());
        return Response.buildSuccess();
    }


    @PostMapping("/deleteVersion")
    public Response deleteVersion(@RequestBody IdRequest request) {
        workflowService.deleteVersion(request.getLongId());
        return Response.buildSuccess();
    }


    @PostMapping("/changeState")
    public Response changeState(@RequestBody IdRequest request) {
        Workflow workflow = workflowService.getWorkflowById(request.getStringId());
        if (workflow.isDisable()) {
            workflow.enable();
        } else {
            workflow.disable();
        }
        workflowService.saveWorkflow(workflow,false);
        return Response.buildSuccess();
    }

    @PostMapping("/mock")
    public SingleResponse<String> mock() {
        IFlowOperator current = (IFlowOperator) UserContext.getInstance().current();
        if (current != null) {
            if (!current.isFlowManager()) {
                throw FlowPermissionException.accessDenied(current.getName());
            }
        }
        MockInstance mockInstance = MockInstanceFactory.getInstance().create(flowOperatorGateway, workflowRepository);
        return SingleResponse.of(mockInstance.getMockKey());
    }

    @PostMapping("/cleanMock")
    public Response mock(@RequestBody IdRequest request) {
        MockInstanceFactory.getInstance().clear(request.getStringId());
        return Response.buildSuccess();
    }

    @PostMapping("/create")
    public SingleResponse<JSONObject> create(
            @RequestParam(defaultValue = "KEY") String scriptView) {
        Workflow workflow = WorkflowBuilder.builder()
                .build(false);
        workflow.addDefaultNodesAndEdges();
        return SingleResponse.of(workflowView(workflow, scriptView));
    }

    @PostMapping("/import")
    public SingleResponse<String> importWorkflow(@RequestBody WorkflowImportRequest request) {
        IFlowOperator current = (IFlowOperator) UserContext.getInstance().current();
        String workId = workflowService.importWorkflow(request.getFile(), current, request.getMode());
        return SingleResponse.of(workId);
    }

    @GetMapping("/exists")
    public SingleResponse<Boolean> exists(@RequestParam String code) {
        return SingleResponse.of(workflowService.getWorkflowByCode(code) != null);
    }

    @GetMapping("/export")
    public void export(IdRequest request, HttpServletResponse response) {
        String content = workflowService.exportWorkflow(request.getStringId());
        try {
            response.setContentType("application/json;charset=UTF-8");
            response.setCharacterEncoding("UTF-8");
            String fileName = URLEncoder.encode("workflow_" + request.getStringId() + ".json", StandardCharsets.UTF_8);
            response.setHeader("Content-Disposition", "attachment;filename=" + fileName);
            response.getWriter().write(content);
            response.getWriter().flush();
        } catch (Exception e) {
            throw new LocaleMessageException("export.error", e);
        }
    }

    @PostMapping("/create-custom-action")
    public SingleResponse<Map<String,Object>> createCustomAction(
            @RequestParam(defaultValue = "KEY") String scriptView) {
        CustomAction action = CustomAction.defaultAction();
        return SingleResponse.of(nodeView(action, scriptView));
    }


    @PostMapping("/create-node")
    public SingleResponse<Map<String, Object>> createNode(@RequestBody NodeCreateRequest request,
                                                          @RequestParam(defaultValue = "KEY") String scriptView) {
        NodeType type = NodeType.valueOf(request.getType());
        IFlowNode node = NodeFactory.getInstance().createNode(type);
        if (node instanceof IBlockNode blockNode) {
            blockNode.addDefaultBranch(2);
        }
        return SingleResponse.of(nodeView(node, scriptView));
    }

    @PostMapping("/save")
    public SingleResponse<JSONObject> save(@RequestBody JSONObject request,
                                           @RequestParam(defaultValue = "KEY") String scriptView) {
        IFlowOperator current = (IFlowOperator) UserContext.getInstance().current();
        if (current != null) {
            request.put("createdOperator", String.valueOf(current.getUserId()));
        }
        Workflow workflow = Workflow.formJson(request.toJSONString());
        workflow.updateTime();
        String versionName = request.getString("versionName");
        if (StringUtils.hasText(versionName)) {
            WorkflowVersion workflowVersion = new WorkflowVersion(workflow);
            workflowVersion.setVersionName(versionName);
            workflowService.saveWorkflowVersion(workflowVersion, true,true);
        } else {
            workflowService.saveWorkflow(workflow,true);
        }
        // 保存后 key 已回填（新脚本也拿到了 key）；按请求视图返回：
        // KEY（默认）兼容旧前端，REF 为新设计器返回 {key, content}。
        return SingleResponse.of(workflowView(workflow, scriptView));
    }

    @GetMapping("/load")
    public SingleResponse<JSONObject> load(String id,
                                           @RequestParam(defaultValue = "KEY") String scriptView) {
        Workflow workflow = workflowService.getWorkflowById(id);
        return SingleResponse.of(workflowView(workflow, scriptView));
    }

    private JSONObject workflowView(Workflow workflow, String scriptView) {
        if (isRef(scriptView)) {
            return JSONObject.parseObject(workflow.toDesignJson());
        }
        // 旧前端按 key 读取/保存脚本：先把无 key 的默认脚本物化为 draft，再输出 KEY 视图。
        FlowScriptRefs.materializeDrafts(workflow);
        return JSONObject.parseObject(workflow.toJson());
    }

    private Map<String, Object> nodeView(Object node, String scriptView) {
        if (isRef(scriptView)) {
            return FlowScriptJsonContext.getInstance().withRef(() -> {
                if (node instanceof IFlowNode flowNode) {
                    return flowNode.toMap();
                }
                return ((CustomAction) node).toMap();
            });
        }
        FlowScriptRefs.materializeDrafts(node);
        if (node instanceof IFlowNode flowNode) {
            return flowNode.toMap();
        }
        return ((CustomAction) node).toMap();
    }

    private boolean isRef(String scriptView) {
        return "REF".equalsIgnoreCase(scriptView);
    }

}
