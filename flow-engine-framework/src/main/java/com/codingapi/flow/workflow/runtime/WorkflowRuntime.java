package com.codingapi.flow.workflow.runtime;

import com.codingapi.flow.script.ref.FlowScriptRefs;
import com.codingapi.flow.workflow.Workflow;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 运行时的流程配置
 */
@Getter
@AllArgsConstructor
public class WorkflowRuntime {

    @Setter
    private long id;
    /**
     * 工作id
     */
    private String workId;
    /**
     * 流程编码
     */
    private String workCode;

    /**
     * 工作版本
     */
    private long workVersion;
    /**
     * 流程名称
     */
    private String workTitle;
    /**
     * 创建时间
     */
    private long createTime;
    /**
     * 流程字节码
     */
    private String workflow;
    /**
     * 脚本快照(脚本key -&gt; 脚本内容)。
     * <p>
     * 运行时创建时固化流程引用的全部脚本内容，使流程设计阶段对脚本内容的修改
     * 不会影响已经在运行的流程。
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
        return Workflow.formJson(workflow, scripts);
    }

    /**
     * 从业务对象上的脚本引用固化运行时快照（key → content）。
     * <p>
     * REF 模式下正文已经在业务对象上，不再依赖全局脚本缓存；正文缺失时由
     * {@link FlowScriptRefs#snapshot(Object)} 回查脚本表并 fail-fast。
     *
     * @param workflow 流程对象
     * @return 脚本key到脚本内容的映射
     */
    private static Map<String, String> snapshotScripts(Workflow workflow) {
        return FlowScriptRefs.snapshot(workflow);
    }
}
