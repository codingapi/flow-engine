package com.codingapi.flow.infra.entity.convert;

import com.codingapi.flow.script.node.OperatorMatchScript;
import com.codingapi.flow.script.ref.FlowScriptJsonContext;
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.flow.script.ref.FlowScriptTypes;
import jakarta.persistence.AttributeConverter;
import org.springframework.util.StringUtils;

/**
 * 流程创建人脚本列转换器。
 * <p>
 * 数据库里只存 key；转回业务对象时必须通过 {@link FlowScriptJsonContext#fromJson} 按 key 回查正文，
 * 不能使用 {@code new OperatorMatchScript(key)} 的“延迟解析”构造器，否则设计器会拿到
 * 只有 key、没有 content 的引用，编辑态显示为空。
 */
public class OperatorMatchScriptConvertor implements AttributeConverter<OperatorMatchScript,String> {

    @Override
    public String convertToDatabaseColumn(OperatorMatchScript script) {
        if (script == null) {
            return null;
        }
        return script.getScript() == null ? null : script.getScript().key();
    }

    @Override
    public OperatorMatchScript convertToEntityAttribute(String dbData) {
        if (!StringUtils.hasText(dbData)) {
            return null;
        }
        FlowScriptRef ref = FlowScriptJsonContext.getInstance()
                .fromJson(FlowScriptTypes.OPERATOR_MATCH, dbData, "Workflow#operatorCreateScript");
        return new OperatorMatchScript(ref);
    }
}
