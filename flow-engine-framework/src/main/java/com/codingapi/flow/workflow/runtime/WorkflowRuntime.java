package com.codingapi.flow.workflow.runtime;

import com.codingapi.flow.gateway.FlowScriptGatewayContext;
import com.codingapi.flow.script.ref.ScriptRefFields;
import com.codingapi.flow.script.ref.ScriptRefScanner;
import com.codingapi.flow.workflow.Workflow;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

import java.util.HashMap;
import java.util.Map;

/**
 * 运行时的流程配置。
 */
@Getter
@AllArgsConstructor
public class WorkflowRuntime {

    @Setter
    private long id;
    private String workId;
    private String workCode;
    private long workVersion;
    private String workTitle;
    private long createTime;
    private String workflow;

    /**
     * 脚本快照（脚本引用 -> 脚本内容）。
     * <p>
     * 运行时创建时固化流程引用的全部脚本内容，使流程设计阶段对脚本内容的修改
     * 不影响已在运行的流程。内容由 {@code IScriptResolver} 提供；
     * 流程定义直接保存正文的实现可返回空 Map（定义本身已固化）。
     */
    private Map<String, String> scripts;

    public WorkflowRuntime(Workflow workflow) {
        this.workflow = workflow.toJson();
        this.workId = workflow.getId();
        this.workCode = workflow.getCode();
        this.workTitle = workflow.getTitle();
        this.createTime = System.currentTimeMillis();
        this.workVersion = workflow.getUpdatedTime();
        this.scripts = snapshotScripts(workflow);
    }

    public Workflow toWorkflow() {
        return Workflow.formJson(workflow);
    }

    private static Map<String, String> snapshotScripts(Workflow workflow) {
        ScriptRefFields fields = ScriptRefScanner.scan(workflow);
        if (fields.isEmpty()) {
            return new HashMap<>();
        }
        Map<String, String> snapshot = FlowScriptGatewayContext.getInstance()
                .resolver().snapshot(fields.values());
        return snapshot == null ? new HashMap<>() : new HashMap<>(snapshot);
    }
}
