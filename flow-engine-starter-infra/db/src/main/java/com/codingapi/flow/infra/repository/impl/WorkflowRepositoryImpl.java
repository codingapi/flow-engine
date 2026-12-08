package com.codingapi.flow.infra.repository.impl;

import com.codingapi.flow.infra.convert.WorkflowConvertor;
import com.codingapi.flow.infra.entity.WorkflowEntity;
import com.codingapi.flow.infra.jpa.WorkflowEntityRepository;
import com.codingapi.flow.repository.WorkflowRepository;
import com.codingapi.flow.workflow.Workflow;
import lombok.AllArgsConstructor;

import java.util.List;

@AllArgsConstructor
public class WorkflowRepositoryImpl implements WorkflowRepository {

    private final WorkflowEntityRepository workflowEntityRepository;

    @Override
    public void save(Workflow workflow) {
        WorkflowEntity entity = WorkflowConvertor.convert(workflow);
        workflowEntityRepository.save(entity);
    }

    @Override
    public Workflow getById(String id) {
        WorkflowEntity entity = workflowEntityRepository.getWorkflowEntityById(id);
        return WorkflowConvertor.convert(entity);
    }

    @Override
    public Workflow getByCode(String code) {
        WorkflowEntity entity = workflowEntityRepository.getWorkflowEntityByCode(code);
        return WorkflowConvertor.convert(entity);
    }

    @Override
    public List<Workflow> findAll() {
        return workflowEntityRepository.findAll()
                .stream()
                .map(WorkflowConvertor::convert)
                .toList();
    }

    @Override
    public void lockById(String id) {
        workflowEntityRepository.lockById(id);
    }

    @Override
    public void delete(String workId) {
        workflowEntityRepository.deleteById(workId);
    }
}
