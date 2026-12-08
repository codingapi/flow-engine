package com.codingapi.flow.exception;

/**
 * Flow parameter validation exception
 * <p>
 * Thrown when input parameters to the flow engine do not meet requirements
 * For example: required parameter is empty, parameter format is incorrect, etc.
 *
 * @since 1.0.0
 */
public class FlowValidationException extends FlowException {


    /**
     * Constructor
     *
     * @param code    error code
     * @param message error message
     */
    public FlowValidationException(String code, String message) {
        super(code, message);
    }

    /**
     * node field is empty
     *
     * @param fieldName node field name
     * @return exception
     */
    public static FlowValidationException nodeRequired(String fieldName) {
        return new FlowValidationException("validation.node."+fieldName,
                String.format("Required field %s cannot be empty", fieldName));
    }

    /**
     * 节点 id 为空（issue #336）。
     *
     * @return exception
     */
    public static FlowValidationException nodeIdRequired() {
        return new FlowValidationException("validation.node.idRequired",
                "Node id cannot be empty");
    }

    /**
     * 节点 id 重复（issue #336）：同一流程内 id 必须唯一，否则运行期路由与记录关联会指向不确定的节点。
     *
     * @param nodeId 重复的节点 id
     * @return exception
     */
    public static FlowValidationException nodeIdDuplicated(String nodeId) {
        return new FlowValidationException("validation.node.idDuplicate",
                String.format("Node id duplicated: %s", nodeId));
    }

    /**
     * Reset selected instance not found in current sub process group
     *
     * @param processId selected instance process id
     * @return exception
     */
    public static FlowValidationException resetInstanceNotFound(String processId) {
        return new FlowValidationException("validation.resetInstance.notFound",
                String.format("Reset selected instance %s not found in current sub process group", processId));
    }


    /**
     * Field is read-only
     *
     * @param fieldName field name
     * @return exception
     */
    public static FlowValidationException fieldReadOnly(String fieldName) {
        return new FlowValidationException("validation.field.readOnly",
                String.format("Field '%s' is read-only and cannot be modified", fieldName));
    }

    /**
     * Field not found
     *
     * @param fieldName field name
     * @return exception
     */
    public static FlowValidationException fieldNotFound(String fieldName) {
        return new FlowValidationException("validation.field.notFound",
                String.format("Field '%s' does not exist", fieldName));
    }

    /**
     * workflow field is empty
     *
     * @param fieldName node field name
     * @return exception
     */
    public static FlowValidationException workflowRequired(String fieldName) {
        return new FlowValidationException("validation.workflow."+fieldName,
                String.format("Required field %s cannot be empty", fieldName));
    }

    /**
     * Required field is empty
     *
     * @param fieldName field name
     * @return exception
     */
    public static FlowValidationException required(String fieldName) {
        return new FlowValidationException("validation.field.required",
                String.format("Required field %s cannot be empty", fieldName));
    }

    /**
     * Field content exceeds the max length
     *
     * @param fieldName field name
     * @param maxLength max length
     * @return exception
     */
    public static FlowValidationException tooLong(String fieldName, int maxLength) {
        return new FlowValidationException("validation.field.tooLong",
                String.format("Field %s exceeds the max length %d", fieldName, maxLength));
    }

    /**
     * Max size must be positive
     *
     * @param fieldName field name
     * @return exception
     */
    public static FlowValidationException mustBePositive(String fieldName) {
        return new FlowValidationException("validation.value.mustBePositive",
                String.format("%s must be positive", fieldName));
    }

    /**
     * Selected operators exceed the allowed range
     *
     * @param nodeId node id
     * @return exception
     */
    public static FlowValidationException operatorOutOfRange(String nodeId) {
        return new FlowValidationException("validation.operator.outOfRange",
                String.format("Selected operators for node '%s' exceed the allowed range", nodeId));
    }

    /**
     * Selected operators exceed the max count
     *
     * @param nodeId           node id
     * @param maxOperatorCount max operator count
     * @return exception
     */
    public static FlowValidationException operatorCountExceeded(String nodeId, int maxOperatorCount) {
        return new FlowValidationException("validation.operator.countExceeded",
                String.format("Selected operators for node '%s' exceed the max count %d", nodeId, maxOperatorCount));
    }

    /**
     * Operator identity exceeds the max length
     *
     * @param actualLength actual length
     * @param maxLength    max length
     * @return exception
     */
    public static FlowValidationException operatorIdentityTooLong(int actualLength, int maxLength) {
        return new FlowValidationException("validation.operator.identity.tooLong",
                String.format("Operator identity length %d exceeds the max length %d", actualLength, maxLength));
    }

    /**
     * Operator identity contains an illegal character
     *
     * @param illegalCharacter illegal character description
     * @return exception
     */
    public static FlowValidationException operatorIdentityInvalid(String illegalCharacter) {
        return new FlowValidationException("validation.operator.identity.invalid",
                String.format("Operator identity contains an illegal character: %s", illegalCharacter));
    }

    /**
     * 参数取值不在允许范围内（issue #297，例如 {@code identityScope} 传了未知值）
     *
     * @param fieldName 参数名
     * @param value     实际取值
     * @param expected  允许的取值说明
     * @return exception
     */
    public static FlowValidationException invalidParameter(String fieldName, String value, String expected) {
        return new FlowValidationException("validation.parameter." + fieldName,
                String.format("Parameter %s has invalid value '%s', expected %s", fieldName, value, expected));
    }

    /**
     * 取人脚本返回值中存在不支持的元素（issue #303）。
     *
     * <p>替代原先的 {@code NumberFormatException}：脚本写出非法返回值时给出脚本类型、
     * 元素类型与元素内容，便于定位是哪个脚本、返回了什么。
     *
     * @param scriptType   脚本类型标识（如 {@code operatorLoad} / {@code errorTrigger}）
     * @param elementType  不支持的元素类型
     * @param elementValue 不支持的元素内容
     * @return exception
     */
    public static FlowValidationException operatorScriptResultInvalid(String scriptType,
                                                                     String elementType,
                                                                     String elementValue) {
        return new FlowValidationException("validation.operator.scriptResult.invalid",
                String.format("Unsupported operator script result element from %s: %s (%s), "
                                + "supported forms: List<Long>, List<OperatorKey>, List<IFlowOperator>",
                        scriptType, elementType, elementValue));
    }

    /**
     * 节点未匹配到审批人且异常处理配置为「异常提示」，需要阻断本次操作（issue #296）。
     * <p>
     * 提示信息优先使用流程配置的文案；未配置时回落为带节点名称的默认文案。
     *
     * @param nodeId   节点 id
     * @param nodeName 节点名称
     * @param message  流程配置的提示信息，可为空
     * @return exception
     */
    public static FlowValidationException nextNodeOperatorEmpty(String nodeId, String nodeName, String message) {
        String text = (message == null || message.isBlank())
                ? String.format("No operator matched for node '%s' (id: %s), the flow cannot continue",
                nodeName, nodeId)
                : message;
        return new FlowValidationException("validation.node.operatorEmpty", text);
    }
}
