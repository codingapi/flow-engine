package com.codingapi.flow.repository;

import com.codingapi.flow.workflow.WorkflowVersion;

import java.util.List;

/**
 * 工作流版本仓库
 */
public interface WorkflowVersionRepository {

    WorkflowVersion get(long id);

    void delete(String workId);

    List<WorkflowVersion> findVersion(String workId);

    /**
     * 全部流程版本。
     * <p>
     * 用于脚本归属校验：删除流程/清理孤儿脚本前，必须确认脚本 key 没有被其他流程版本引用。
     *
     * @return 全部流程版本
     */
    List<WorkflowVersion> findAll();

    void saveAll(List<WorkflowVersion> versionList);

    void save(WorkflowVersion workflowVersion);

    void delete(long id);

}
