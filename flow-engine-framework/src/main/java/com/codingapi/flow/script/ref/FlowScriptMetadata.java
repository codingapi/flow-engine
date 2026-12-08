package com.codingapi.flow.script.ref;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Map;

/**
 * 流程脚本执行元数据（框架自有契约）。
 * <p>
 * 只描述「怎么执行」，不关心「存在哪里」。infra-script 负责把它映射成脚本库的
 * {@code ScriptMetadata} 并注册，框架本身不依赖脚本库元数据实现。
 */
@Getter
@AllArgsConstructor
public class FlowScriptMetadata {

    /**
     * 脚本类型（metaType）
     */
    private final String type;

    /**
     * 脚本描述
     */
    private String description;

    /**
     * 脚本执行方法名
     */
    private String method;

    /**
     * 返回类型
     */
    private Class<?> returnType;

    /**
     * 绑定类型
     */
    private Map<String, Class<?>> binds;

    /**
     * 请求类型
     */
    private Map<String, Class<?>> requests;

    /**
     * 标记
     */
    private String tag;

    /**
     * 备注
     */
    private String remark;

    public FlowScriptMetadata(String type) {
        this.type = type;
    }

    public static Builder builder(String type) {
        return new Builder(type);
    }

    public static class Builder {

        private final FlowScriptMetadata metadata;

        public Builder(String type) {
            this.metadata = new FlowScriptMetadata(type);
        }

        public Builder description(String description) {
            this.metadata.description = description;
            return this;
        }

        public Builder method(String method) {
            this.metadata.method = method;
            return this;
        }

        public Builder returnType(Class<?> returnType) {
            this.metadata.returnType = returnType;
            return this;
        }

        public Builder binds(Map<String, Class<?>> binds) {
            this.metadata.binds = binds;
            return this;
        }

        public Builder requests(Map<String, Class<?>> requests) {
            this.metadata.requests = requests;
            return this;
        }

        public Builder tag(String tag) {
            this.metadata.tag = tag;
            return this;
        }

        public Builder remark(String remark) {
            this.metadata.remark = remark;
            return this;
        }

        public FlowScriptMetadata build() {
            return this.metadata;
        }
    }
}
