package com.codingapi.flow.exception;

/**
 * Flow state exception
 * <p>
 * Thrown when the flow state does not allow the current operation
 * For example: workflow is finished and cannot be operated, record is processed and cannot be processed again, etc.
 *
 * @since 1.0.0
 */
public class FlowStateException extends FlowException {


    /**
     * Constructor
     *
     * @param code    error code
     * @param message error message
     */
    public FlowStateException(String code, String message) {
        super(code, message);
    }

    /**
     * Repository not registered
     *
     * @return exception
     */
    public static FlowStateException repositoryNotRegistered() {
        return new FlowStateException("state.repository.notRegistered", "Flow repository components not registered");
    }

    /**
     * Current node cannot be null
     *
     * @return exception
     */
    public static FlowStateException currentNodeNotNull() {
        return new FlowStateException("state.node.current.required", "Current node cannot be null");
    }

    /**
     * Edge configuration error
     *
     * @param reason reason
     * @return exception
     */
    public static FlowStateException edgeConfigError(String reason) {
        return new FlowStateException("state.edge.error", String.format("Edge configuration error: %s", reason));
    }

    /**
     * Record is already done, operation not allowed
     *
     * @return exception
     */
    public static FlowStateException recordAlreadyDone() {
        return new FlowStateException("state.record.alreadyDone", "Flow record is already completed, duplicate operation not allowed");
    }


    /**
     * Record is already todo, operation not allowed
     *
     * @return exception
     */
    public static FlowStateException recordAlreadyTodo() {
        return new FlowStateException("state.record.alreadyTodo", "Flow record is already todo, duplicate operation not allowed");
    }

    /**
     * Operator does not match
     *
     * @return exception
     */
    public static FlowStateException operatorNotMatch() {
        return new FlowStateException("state.operator.notMatch", "Current operator has no permission to process this flow record");
    }


    /**
     *
     * Workflow is already disable
     *
     * @param workflowId workflowId
     * @return exception
     */
    public static FlowStateException workflowAlreadyDisable(String workflowId) {
        return new FlowStateException("state.workflow.disable",
                String.format("Workflow is disable: %s", workflowId));
    }

    /**
     * Record not support revoke
     *
     * @return exception
     */
    public static FlowStateException recordNotSupportRevoke() {
        return new FlowStateException("record.notSupportRevoke", "record not support revoke");
    }


    /**
     * Node not support revoke
     *
     * @return exception
     */
    public static FlowStateException nodeNotSupportRevoke() {
        return new FlowStateException("node.notSupportRevoke", "Node not support revoke");
    }


    /**
     * Node not support return (start node has no history node to return)
     *
     * @return exception
     */
    public static FlowStateException nodeNotSupportReturn() {
        return new FlowStateException("node.notSupportReturn", "Node not support return");
    }

    /**
     * Return target node is not executed in current process
     *
     * @param nodeId node id
     * @return exception
     */
    public static FlowStateException backNodeNotInHistory(String nodeId) {
        return new FlowStateException("node.backNode.notInHistory",
                String.format("Return target node %s is not in the executed history", nodeId));
    }

    /**
     * Record not support urge
     *
     * @return exception
     */
    public static FlowStateException recordLimitUrgeError() {
        return new FlowStateException("record.urge.limit", "record urge limit error");
    }

    /**
     * Record not support delete (not a todo / finished / revoked)
     *
     * @return exception
     */
    public static FlowStateException recordNotSupportDelete() {
        return new FlowStateException("state.record.notSupportDelete", "Flow record is not a todo, delete not allowed");
    }

    /**
     * Record is not on the start node, delete not allowed
     *
     * @return exception
     */
    public static FlowStateException nodeNotStartNode() {
        return new FlowStateException("state.node.notStart", "Flow record is not on the start node, delete not allowed");
    }

    /**
     * Flow already running (has subsequent records), delete not allowed
     *
     * @return exception
     */
    public static FlowStateException recordAlreadyRunning() {
        return new FlowStateException("state.record.alreadyRunning", "Flow is already running, delete not allowed");
    }

    /**
     * Sub process group not support reset (no passed group / group not finished / already superseded)
     *
     * @return exception
     */
    public static FlowStateException subProcessNotSupportReset() {
        return new FlowStateException("state.subProcess.notSupportReset",
                "Sub process group not support reset, only a passed group with all instances finished can be reset");
    }

    /**
     * Sub process reset not allowed while any group is waiting
     *
     * @return exception
     */
    public static FlowStateException subProcessResetWaiting() {
        return new FlowStateException("state.subProcess.resetWaiting",
                "Sub process reset not allowed while any sub process group is waiting");
    }

    /**
     * Sub process reset only allowed on the locked merge node record
     *
     * @return exception
     */
    public static FlowStateException subProcessResetMergeNodeOnly() {
        return new FlowStateException("state.subProcess.resetMergeNodeOnly",
                "Sub process reset only allowed on the todo record of the locked merge node");
    }

    /**
     * Sub process reset script result does not match the original group instance count
     *
     * @param expected original group instance count
     * @param actual   create request count returned by the creation script
     * @return exception
     */
    public static FlowStateException subProcessResetScriptMismatch(int expected, int actual) {
        return new FlowStateException("state.subProcess.resetScriptMismatch",
                String.format("Sub process reset creation script returned %d create requests, "
                        + "but the original group has %d instances", actual, expected));
    }

    /**
     * Record not support reissue (only a normally finished record can be reissued)
     *
     * @return exception
     */
    public static FlowStateException recordNotSupportReissue() {
        return new FlowStateException("state.record.notSupportReissue",
                "Flow record is not finished normally, reissue not allowed");
    }

    /**
     * Force sync rejected because the latest workflow structure does not match the runtime snapshot
     *
     * @param processId flow instance process id
     * @param detail    structure differences
     * @return exception
     */
    public static FlowStateException forceSyncStructureInconsistent(String processId, String detail) {
        return new FlowStateException("state.forceSync.structureInconsistent",
                String.format("Flow instance %s cannot force sync, workflow structure changed: %s", processId, detail));
    }

    /**
     * Force sync only supports running flow instances
     *
     * @param processId flow instance process id
     * @return exception
     */
    public static FlowStateException forceSyncInstanceNotRunning(String processId) {
        return new FlowStateException("state.forceSync.notRunning",
                String.format("Flow instance %s is not running, force sync not allowed", processId));
    }

    /**
     * Records of one flow instance reference different runtime snapshots
     *
     * @param processId flow instance process id
     * @return exception
     */
    public static FlowStateException forceSyncRuntimeInconsistent(String processId) {
        return new FlowStateException("state.forceSync.runtimeInconsistent",
                String.format("Flow instance %s references different runtime snapshots, force sync not allowed", processId));
    }

    /**
     * Workflow script not found when executing a node or action
     *
     * @param key script key
     * @return exception
     */
    public static FlowStateException scriptNotFound(String key) {
        return new FlowStateException("state.script.notFound",
                String.format("Workflow script not found: %s. "
                        + "Please check that the script is persisted (GroovyScriptRepository is registered) "
                        + "and that the workflow version referencing it is saved correctly", key));
    }

    /**
     * Script reference has no key at the persistence boundary
     *
     * @param owner slot description
     * @return exception
     */
    public static FlowStateException scriptNotPersisted(String owner) {
        return new FlowStateException("state.script.notPersisted",
                String.format("Workflow script has no key at the persistence boundary: %s. "
                        + "Persist the workflow with GroovyScriptBatchStore before serializing it", owner));
    }

    /**
     * Script row exists but has no content to load into the business object
     *
     * @param key   script key
     * @param owner slot description
     * @return exception
     */
    public static FlowStateException scriptContentMissing(String key, String owner) {
        return new FlowStateException("state.script.contentMissing",
                String.format("Workflow script content missing: key=%s, slot=%s. "
                        + "Refusing to overwrite the script row with empty content", key, owner));
    }

    /**
     * The same script reference instance is shared by multiple slots
     *
     * @param owner slot description
     * @return exception
     */
    public static FlowStateException scriptRefShared(String owner) {
        return new FlowStateException("state.script.refShared",
                String.format("The same FlowScriptRef instance is shared by multiple workflow slots: %s. "
                        + "Each slot must own its own reference", owner));
    }
}
