package com.codingapi.flow.script.request;

import com.codingapi.flow.operator.IFlowOperator;
import com.codingapi.flow.workflow.Workflow;
import lombok.AllArgsConstructor;

/**
 *  流程发起请求对象 request
 *  def run(request){
 *      request.getOperatorName()
 *  }
 */
@AllArgsConstructor

public class GroovyWorkflowRequest {

    private final IFlowOperator currentOperator;
    private final Workflow workflow;

    
    public IFlowOperator getCurrentOperator() {
        return currentOperator;
    }

    
    public Workflow getWorkflow() {
        return workflow;
    }
}
