package com.codingapi.flow.exception;

/**
 * Flow not found exception
 * <p>
 * Thrown when a requested resource does not exist
 * For example: workflow definition not found, flow record not found, node not found, etc.
 *
 * @since 1.0.0
 */
public class FlowNotFoundException extends FlowException {


    /**
     * Constructor
     *
     * @param code    error code
     * @param message error message
     */
    public FlowNotFoundException(String code, String message) {
        super(code, message);
    }

    /**
     * Parallel end node cannot be null
     *
     * @return exception
     */
    public static FlowNotFoundException parallelEndNodeNotNull() {
        return new FlowNotFoundException("notFound.parallel.endNode.required", "Parallel end node cannot be null");
    }

    /**
     * Workflow definition not found
     *
     * @param workCode workCode
     * @return exception
     */
    public static FlowNotFoundException workflow(String workCode) {
        return new FlowNotFoundException("notFound.workflow.definition",
                String.format("Workflow definition not found: %s", workCode));
    }

    /**
     * Flow record not found
     *
     * @param recordId record ID
     * @return exception
     */
    public static FlowNotFoundException record(long recordId) {
        return new FlowNotFoundException("notFound.record.id",
                String.format("Flow record not found: %d", recordId));
    }

    /**
     * Flow instance not found
     *
     * @param processId flow instance process id
     * @return exception
     */
    public static FlowNotFoundException process(String processId) {
        return new FlowNotFoundException("notFound.process.id",
                String.format("Flow instance not found: %s", processId));
    }

    /**
     * Node not found
     *
     * @param nodeId node ID
     * @return exception
     */
    public static FlowNotFoundException node(String nodeId) {
        return new FlowNotFoundException("notFound.node.id", String.format("Node not found: %s", nodeId));
    }

    /**
     * Operator not found
     *
     * @param operatorId operator ID
     * @return exception
     */
    public static FlowNotFoundException operator(long operatorId) {
        return new FlowNotFoundException("notFound.operator.id",
                String.format("Operator not found: %d", operatorId));
    }

    /**
     * Action not found
     *
     * @param actionId action ID
     * @return exception
     */
    public static FlowNotFoundException action(String actionId) {
        return new FlowNotFoundException("notFound.action.id", String.format("Action not found: %s", actionId));
    }

    /**
     * 模拟沙箱实例不存在或已过期（issue #338）。
     * <p>
     * Mock 实例是纯内存态，进程重启或超过 15 分钟未操作即失效；旧实现会静默回落到真实数据，
     * 这里改为显式失败，避免用户在以为处于沙箱时误操作真实待办。
     *
     * @param mockKey mock key
     * @return exception
     */
    public static FlowNotFoundException mockInstance(String mockKey) {
        return new FlowNotFoundException("mock.instance.notFound",
                String.format("Mock sandbox instance not found or expired: %s. Please create a new sandbox", mockKey));
    }
}
