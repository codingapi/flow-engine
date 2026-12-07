package com.codingapi.flow.service;

import com.codingapi.flow.cache.WorkflowRuntimeCache;
import com.codingapi.flow.exception.FlowExecutionException;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.repository.WorkflowRepository;
import com.codingapi.flow.repository.WorkflowRuntimeRepository;
import com.codingapi.flow.repository.WorkflowVersionRepository;
import com.codingapi.flow.script.ref.FlowScriptBatchPersister;
import com.codingapi.flow.transfer.WorkflowGroovyScriptTransferService;
import com.codingapi.flow.transfer.WorkflowImportMode;
import com.codingapi.flow.transfer.WorkflowTransferService;
import com.codingapi.flow.utils.Base64Utils;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.WorkflowVersion;
import com.codingapi.flow.workflow.runtime.WorkflowRuntime;
import lombok.AllArgsConstructor;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * 流程设计器服务
 */
@AllArgsConstructor
public class WorkflowService {

    private final WorkflowVersionRepository workflowVersionRepository;
    private final WorkflowRepository workflowRepository;
    private final WorkflowRuntimeRepository workflowRuntimeRepository;


    /**
     * 保存流程版本
     *
     * @param currentVersion 当前版本
     * @param creatable      是否创建新的版本
     */
    public void saveWorkflowVersion(WorkflowVersion currentVersion, boolean creatable, boolean enable) {
        List<WorkflowVersion> updateList = new ArrayList<>();

        Workflow workflow = currentVersion.toWorkflow();
        workflow.filterPermissions();

        currentVersion.enableVersion();
        if (currentVersion.getId() == 0) {
            // 兼容历史设计数据：旧版设计器可能把脚本正文直接写入脚本字段，
            // 保存前先归一化为脚本key，避免悬空的脚本内容在运行时才以空指针暴露（issue #235）
            new WorkflowGroovyScriptTransferService().normalizeInlineScripts(currentVersion);
            // 新创建的版本，替换脚本
            WorkflowGroovyScriptUtils.resetScripts(currentVersion);
            // 脚本引用槽位（ScriptKeyRef）：同样换新 key，保证版本之间互不影响
            FlowScriptBatchPersister.getInstance().copyForNewVersion(currentVersion);
        }
        // 脚本引用槽位（ScriptKeyRef）：版本与流程定义都会在下面立刻序列化，
        // 必须先把手上有正文、还没 key 的脚本写库并回填 key，
        // 否则定义 JSON 里写出来的 script 是空值，脚本在下次加载时消失
        FlowScriptBatchPersister.getInstance().persist(workflow);
        updateList.add(currentVersion);

        List<WorkflowVersion> historyVersions = workflowVersionRepository.findVersion(currentVersion.getWorkId());
        if (historyVersions != null) {

            if (!creatable) {
                historyVersions.stream().filter(WorkflowVersion::isCurrent).findFirst().ifPresent(current -> {
                    currentVersion.setId(current.getId());
                    currentVersion.setVersionName(current.getVersionName());
                });
            }

            for (WorkflowVersion version : historyVersions) {
                if (version.getId() != currentVersion.getId()) {
                    version.disableVersion();
                    updateList.add(version);
                }
            }
        }

        workflowVersionRepository.saveAll(updateList);
        if (enable) {
            try {
                workflow.enable();
            } catch (Exception ignore) {
                workflow.disable();
            }
        }
        workflowRepository.save(workflow);

        WorkflowGroovyScriptUtils.saveScripts(workflow);
    }




    /**
     * 获取流程运行时的流程配置
     *
     * @param runtimeId 运行时id
     * @return 运行时流程配置
     */
    public WorkflowRuntime getWorkflowRuntime(long runtimeId) {
        return WorkflowRuntimeCache.getInstance().get(runtimeId, () -> workflowRuntimeRepository.get(runtimeId));
    }

    /**
     * 获取流程对象
     *
     * @param workCode 流程编码
     * @return 流程对象
     */
    public Workflow getWorkflowByCode(String workCode) {
        return workflowRepository.getByCode(workCode);
    }

    /**
     * 获取流程对象
     *
     * @param workId 流程编码
     * @return 流程对象
     */
    public Workflow getWorkflowById(String workId) {
        return workflowRepository.getById(workId);
    }

    /**
     * 删除流程版本
     *
     * @param versionId 版本id
     */
    public void deleteVersion(long versionId) {
        WorkflowVersion version = workflowVersionRepository.get(versionId);
        if (version != null && version.isCurrent()) {
            throw FlowExecutionException.removeWorkflowError();
        }
        WorkflowGroovyScriptUtils.deleteScripts(version);
        workflowVersionRepository.delete(versionId);
    }


    /**
     * 切换流程版本
     *
     * @param versionId 版本id
     */
    public void changeVersion(long versionId) {
        WorkflowVersion currentVersion = workflowVersionRepository.get(versionId);
        List<WorkflowVersion> versionList = workflowVersionRepository.findVersion(currentVersion.getWorkId());
        if (versionList != null) {
            for (WorkflowVersion version : versionList) {
                if (currentVersion.getId() == version.getId()) {
                    version.enableVersion();
                } else {
                    version.disableVersion();
                }
            }
        }
        workflowVersionRepository.saveAll(versionList);
        Workflow workflow = currentVersion.toWorkflow();
        workflow.filterPermissions();
        workflowRepository.save(workflow);

    }

    /**
     * 更新流程版本名称
     *
     * @param versionId   版本id
     * @param versionName 版本名称
     */
    public void updateVersionName(long versionId, String versionName) {
        WorkflowVersion workflowVersion = workflowVersionRepository.get(versionId);
        if (workflowVersion != null) {
            workflowVersion.setVersionName(versionName);
            workflowVersionRepository.save(workflowVersion);
        }
    }

    /**
     * 删除流程
     *
     * @param workId 流程编码
     */
    @Transactional
    public void delete(String workId) {
        Workflow workflow = workflowRepository.getById(workId);
        List<WorkflowVersion> versions = workflowVersionRepository.findVersion(workId);
        if (versions != null) {
            versions.forEach(WorkflowGroovyScriptUtils::deleteScripts);
        }
        // 主流程与当前版本通常引用同一组脚本；这里仍单独清理，用于兼容历史数据中
        // 主流程与版本脚本key不一致的情况。重复删除同一key是幂等的。
        WorkflowGroovyScriptUtils.deleteScripts(workflow);
        workflowVersionRepository.delete(workId);
        workflowRepository.delete(workId);
    }

    /**
     * 保存流程
     *
     * @param workflow 流程对象
     */
    public void saveWorkflow(Workflow workflow) {
        this.saveWorkflow(workflow, true);
    }

    /**
     * 保存流程
     *
     * @param workflow 流程对象
     */
    public void saveWorkflow(Workflow workflow, boolean enable) {
        WorkflowVersion workflowVersion = new WorkflowVersion(workflow);
        this.saveWorkflowVersion(workflowVersion, false, enable);
    }

    /**
     * 保存流程运行时
     *
     * @param workflowRuntime 流程运行时
     */
    public void saveWorkflowRuntime(WorkflowRuntime workflowRuntime) {
        this.workflowRuntimeRepository.save(workflowRuntime);
        WorkflowRuntimeCache.getInstance().sync(workflowRuntime);
    }

    /**
     * 获取或创建流程运行时。
     * <p>
     * 先锁定流程定义，再查询运行时快照，避免并发创建流程时产生重复快照。
     *
     * @param workflow 流程对象
     * @return 流程运行时
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public WorkflowRuntime getOrCreateWorkflowRuntime(Workflow workflow) {
        this.workflowRepository.lockById(workflow.getId());
        WorkflowRuntime workflowRuntime = this.getWorkflowRuntime(
                workflow.getId(),
                workflow.getUpdatedTime()
        );
        if (workflowRuntime == null) {
            workflowRuntime = new WorkflowRuntime(workflow);
            this.saveWorkflowRuntime(workflowRuntime);
        }
        return workflowRuntime;
    }


    /**
     * 根据运行时版本获取运行时配置
     *
     * @param workId      流程编码
     * @param workVersion 流程版本
     * @return 流程运行时
     */
    public WorkflowRuntime getWorkflowRuntime(String workId, long workVersion) {
        return this.workflowRuntimeRepository.getByWorkId(workId, workVersion);
    }

    /**
     * 导入流程
     *
     * @param body base64
     * @return 流程id
     */
    public String importWorkflow(String body, IFlowOperator createOperator) {
        return this.importWorkflow(body, createOperator, WorkflowImportMode.INCREMENTAL);
    }

    /**
     * 导入流程。
     *
     * @param body base64格式的流程文件
     * @param createOperator 导入操作人
     * @param mode 导入模式
     * @return 导入后的流程id
     */
    @Transactional
    public String importWorkflow(String body,
                                 IFlowOperator createOperator,
                                 WorkflowImportMode mode) {
        String json = Base64Utils.toJson(body);
        return new WorkflowTransferService(workflowVersionRepository, workflowRepository)
                .importWorkflow(json, createOperator, mode);
    }

    /**
     * 导出流程及其全部版本和Groovy脚本。
     */
    public String exportWorkflow(String workId) {
        return new WorkflowTransferService(workflowVersionRepository, workflowRepository)
                .exportWorkflow(workId);
    }



}
