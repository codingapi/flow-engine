package com.codingapi.flow.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 守护分层：Domain 主源码不得引用脚本引擎。
 */
class FrameworkScriptDependencyTest {

    @Test
    void main_sources_should_not_reference_any_script_engine() throws IOException {
        Path root = Path.of("src/main/java");
        assertTrue(Files.isDirectory(root), "测试需从 flow-engine-framework 模块目录执行");
        try (Stream<Path> stream = Files.walk(root)) {
            List<String> violations = stream
                    .filter(path -> path.toString().endsWith(".java"))
                    .filter(path -> {
                        try {
                            String text = Files.readString(path);
                            return text.contains("com.codingapi.springboot.script")
                                    || text.contains("org.apache.groovy");
                        } catch (IOException exception) {
                            throw new IllegalStateException(exception);
                        }
                    })
                    .map(Path::toString)
                    .toList();
            assertTrue(violations.isEmpty(),
                    "flow-engine-framework 主源码不得依赖脚本引擎，违规文件：" + violations);
        }
    }
}
