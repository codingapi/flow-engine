package com.codingapi.flow.node;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NodeTypeDrillTest {

    @Test
    void should_keep_expected_node_types() {
        Set<String> names = Arrays.stream(NodeType.values())
                .map(Enum::name)
                .collect(Collectors.toSet());

        assertEquals(NodeType.values().length, names.size());
        assertEquals(19, NodeType.values().length);
        assertTrue(names.containsAll(Set.of("START", "APPROVAL", "ROUTER", "SUB_PROCESS", "TRIGGER")));
    }
}