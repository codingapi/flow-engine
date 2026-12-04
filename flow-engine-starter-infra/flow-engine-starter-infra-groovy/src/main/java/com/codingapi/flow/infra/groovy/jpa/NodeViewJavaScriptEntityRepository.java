package com.codingapi.flow.infra.groovy.jpa;

import com.codingapi.flow.infra.groovy.entity.NodeViewJavaScriptEntity;
import com.codingapi.springboot.fast.jpa.repository.FastRepository;

public interface NodeViewJavaScriptEntityRepository extends FastRepository<NodeViewJavaScriptEntity,String> {

    NodeViewJavaScriptEntity getNodeViewJavaScriptEntityByCode(String code);
}
