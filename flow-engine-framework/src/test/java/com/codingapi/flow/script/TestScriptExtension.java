package com.codingapi.flow.script;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * 所有 framework 单测自动装配内存脚本仓储。
 */
public class TestScriptExtension implements BeforeAllCallback {

    @Override
    public void beforeAll(ExtensionContext context) {
        TestScriptSupport.reset();
    }
}
