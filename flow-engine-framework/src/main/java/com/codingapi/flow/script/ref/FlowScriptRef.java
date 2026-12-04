package com.codingapi.flow.script.ref;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记流程定义中的脚本引用字段。
 * <p>
 * 字段值是不透明字符串：可以是脚本 key、脚本正文或业务实现方自定义的任何形态，
 * 由 {@code IScriptExecutor} / {@code IScriptResolver} / {@code IScriptEditor} 解释。
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface FlowScriptRef {
}
