package com.codingapi.flow.service;

import com.codingapi.flow.cache.WorkflowRuntimeCache;
import com.codingapi.flow.exception.FlowExecutionException;
import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.repository.WorkflowRepository;
import com.codingapi.flow.script.ref.FlowScriptRefs;
import com.codingapi.flow.repository.WorkflowRuntimeRepository;
import com.codingapi.flow.repository.WorkflowVersionRepository;
import com.codingapi.flow.transfer.WorkflowImportMode;
import com.codingapi.flow.transfer.WorkflowTransferService;
import com.codingapi.flow.utils.Base64Utils;
import com.codingapi.flow.workflow.Workflow;
import com.codingapi.flow.workflow.WorkflowVersion;
import com.codingapi.flow.workflow.runtime.WorkflowRuntime;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 流程设计器服务
 */
@Slf4j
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
    @Transactional
    public void saveWorkflowVersion(WorkflowVersion currentVersion, boolean creatable, boolean enable) {
        List<WorkflowVersion> updateList = new ArrayList<>();

        // 保存前先固化本流程已有的脚本 key：保存后只清理由本流程独占且不再被引用的行。
        List<WorkflowVersion> historyVersions = workflowVersionRepository.findVersion(currentVersion.getWorkId());
        Set<String> previousKeys = collectScriptKeys(historyVersions);
        Workflow storedWorkflow = loadWorkflowQuietly(currentVersion.getWorkId());
        if (storedWorkflow != null) {
            previousKeys.addAll(FlowScriptRefs.keys(storedWorkflow));
        }

        Workflow workflow = currentVersion.toWorkflow();
        workflow.filterPermissions();
        // 重复节点 id 会让运行期路由指向不确定的节点，保存前直接阻断（issue #336）
        workflow.verifyNodeIds();

        currentVersion.enableVersion();
        boolean rotatedScripts = false;
        if (currentVersion.getId() == 0) {
            if (creatable) {
                // 创建新版本：Groovy 脚本换新 key，旧版本继续引用旧 key
                WorkflowGroovyScriptUtils.resetGroovyScripts(currentVersion);
                rotatedScripts = true;
            }
            // JS 视图脚本仍按原生命周期处理
            WorkflowGroovyScriptUtils.resetJavaScripts(currentVersion);
        }
        updateList.add(currentVersion);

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

        // 先落脚本并回填 key，再写流程/版本 JSON：持久化视图只允许写 key。
        WorkflowGroovyScriptUtils.saveScripts(workflow);
        FlowScriptRefs.assertAllPersisted(workflow);

        workflowVersionRepository.saveAll(updateList);
        if (enable) {
            try {
                workflow.enable();
            } catch (Exception ignore) {
                workflow.disable();
            }
        }
        workflowRepository.save(workflow);

        // D-10：清理被删节点/动作留下的孤儿脚本。只删除「本流程曾引用、现在不再引用，
        // 且没有被其他流程/版本引用」的 key，避免历史共享数据被误删。
        // 新版本保存时脚本 key 已整体轮换，旧 key 仍被历史版本快照引用，不能清理。
        if (!rotatedScripts) {
            deleteUnreferencedScripts(currentVersion.getWorkId(), orphanScriptKeys(previousKeys, updateList, workflow));
        }
    }

    /**
     * 收集对象图中引用的脚本 key。
     */
    private Set<String> collectScriptKeys(Collection<?> roots) {
        Set<String> keys = new LinkedHashSet<>();
        if (roots == null) {
            return keys;
        }
        for (Object root : roots) {
            if (root != null) {
                keys.addAll(FlowScriptRefs.keys(root));
            }
        }
        return keys;
    }

    /**
     * 本流程保存后不再引用的脚本 key。
     */
    private Set<String> orphanScriptKeys(Set<String> previousKeys,
                                         Collection<? extends Object> versionRoots,
                                         Object workflowRoot) {
        if (previousKeys.isEmpty()) {
            return Set.of();
        }
        Set<String> activeKeys = collectScriptKeys(versionRoots);
        activeKeys.addAll(FlowScriptRefs.keys(workflowRoot));
        Set<String> orphans = new LinkedHashSet<>(previousKeys);
        orphans.removeAll(activeKeys);
        return orphans;
    }

    /**
     * 删除候选脚本 key 中没有被任何流程/版本引用的行（删除单个版本时使用）。
     * <p>
     * 解析失败时保留全部脚本行（宁可留存孤儿，不可误删他处仍在使用的脚本）。
     */
    private void deleteUnreferencedScripts(Set<String> candidateKeys) {
        if (candidateKeys.isEmpty()) {
            return;
        }
        Set<String> remaining = new LinkedHashSet<>(candidateKeys);
        try {
            remaining.removeAll(allReferencedScriptKeys());
        } catch (RuntimeException exception) {
            log.warn("Skip script cleanup because workflows cannot be resolved: {}", exception.getMessage());
            return;
        }
        WorkflowGroovyScriptUtils.deleteGroovyScripts(remaining);
    }

    /**
     * 全部流程定义与版本引用的脚本 key。
     */
    private Set<String> allReferencedScriptKeys() {
        Set<String> keys = new LinkedHashSet<>();
        for (Workflow workflow : workflowRepository.findAll()) {
            if (workflow != null) {
                keys.addAll(FlowScriptRefs.keys(workflow));
            }
        }
        for (WorkflowVersion version : workflowVersionRepository.findAll()) {
            if (version != null) {
                keys.addAll(FlowScriptRefs.keys(version));
            }
        }
        return keys;
    }

    /**
     * 删除候选脚本 key 中没有被任何其他流程/版本引用的行。
     * <p>
     * 解析其他流程失败时保留全部脚本行（宁可留存孤儿，不可误删他处仍在使用的脚本）。
     */
    private void deleteUnreferencedScripts(String workId, Set<String> candidateKeys) {
        if (candidateKeys.isEmpty()) {
            return;
        }
        Set<String> remaining = new LinkedHashSet<>(candidateKeys);
        try {
            remaining.removeAll(scriptKeysOfOtherWorkflows(workId));
        } catch (RuntimeException exception) {
            log.warn("Skip script cleanup for workflow {} because other workflows cannot be resolved: {}",
                    workId, exception.getMessage());
            return;
        }
        WorkflowGroovyScriptUtils.deleteGroovyScripts(remaining);
    }

    /**
     * 除指定流程外，其他流程定义/版本引用的全部脚本 key。
     */
    private Set<String> scriptKeysOfOtherWorkflows(String workId) {
        Set<String> keys = new LinkedHashSet<>();
        for (Workflow workflow : workflowRepository.findAll()) {
            if (workflow != null && !workId.equals(workflow.getId())) {
                keys.addAll(FlowScriptRefs.keys(workflow));
            }
        }
        for (WorkflowVersion version : workflowVersionRepository.findAll()) {
            if (version != null && !workId.equals(version.getWorkId())) {
                keys.addAll(FlowScriptRefs.keys(version));
            }
        }
        return keys;
    }

    /**
     * 尽力加载流程定义；脚本行缺失时返回 null，不让解析失败阻断保存/删除。
     */
    private Workflow loadWorkflowQuietly(String workId) {
        if (workId == null || workId.isBlank()) {
            return null;
        }
        try {
            return workflowRepository.getById(workId);
        } catch (RuntimeException exception) {
            log.warn("Workflow {} cannot be resolved for script cleanup: {}", workId, exception.getMessage());
            return null;
        }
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
    @Transactional
    public void deleteVersion(long versionId) {
        WorkflowVersion version = workflowVersionRepository.get(versionId);
        if (version != null && version.isCurrent()) {
            throw FlowExecutionException.removeWorkflowError();
        }
        if (version == null) {
            workflowVersionRepository.delete(versionId);
            return;
        }
        // 与删除流程一致：先删版本定义，再清理该版本独占且未被其他流程/版本引用的脚本行。
        Set<String> scriptKeys = new LinkedHashSet<>(FlowScriptRefs.keys(version));
        workflowVersionRepository.delete(versionId);
        WorkflowGroovyScriptUtils.deleteJavaScripts(version);
        deleteUnreferencedScripts(scriptKeys);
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
        // 删除流程定义不依赖脚本解析成功：脚本行可能已被外部删除（脏数据），
        // 此时仍应完成删除，避免流程进入「打不开也删不掉」的自锁死状态。
        Set<String> scriptKeys = new LinkedHashSet<>();
        Workflow workflow = null;
        try {
            workflow = workflowRepository.getById(workId);
        } catch (RuntimeException exception) {
            log.warn("Workflow {} cannot be parsed; skip collecting its scripts: {}",
                    workId, exception.getMessage());
        }
        List<WorkflowVersion> versions = null;
        try {
            versions = workflowVersionRepository.findVersion(workId);
        } catch (RuntimeException exception) {
            log.warn("Workflow {} versions cannot be parsed; skip collecting their scripts: {}",
                    workId, exception.getMessage());
        }

        if (workflow != null) {
            scriptKeys.addAll(FlowScriptRefs.keys(workflow));
            WorkflowGroovyScriptUtils.deleteJavaScripts(workflow);
        }
        if (versions != null) {
            for (WorkflowVersion version : versions) {
                scriptKeys.addAll(FlowScriptRefs.keys(version));
                WorkflowGroovyScriptUtils.deleteJavaScripts(version);
            }
        }

        // 先删流程/版本，再删脚本：脚本删不掉也不会让流程定义残留。
        workflowVersionRepository.delete(workId);
        workflowRepository.delete(workId);

        // 只删除没有被其他流程/版本引用的 key（历史共享数据的兜底保护）。
        deleteUnreferencedScripts(workId, scriptKeys);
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
    @Transactional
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
