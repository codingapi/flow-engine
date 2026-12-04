package com.codingapi.flow.infra.groovy.repository.impl;

import com.codingapi.flow.infra.groovy.convert.NodeViewJavaScriptConvertor;
import com.codingapi.flow.infra.groovy.jpa.NodeViewJavaScriptEntityRepository;
import com.codingapi.flow.javscript.NodeViewJavaScript;
import com.codingapi.flow.repository.NodeViewJavaScriptRepository;
import lombok.AllArgsConstructor;

@AllArgsConstructor
public class NodeViewJavaScriptRepositoryImpl implements NodeViewJavaScriptRepository {

    private final NodeViewJavaScriptEntityRepository nodeViewJavaScriptEntityRepository;

    @Override
    public void save(NodeViewJavaScript javaScript) {
        nodeViewJavaScriptEntityRepository.save(NodeViewJavaScriptConvertor.convert(javaScript));
    }

    @Override
    public void delete(String code) {
        nodeViewJavaScriptEntityRepository.deleteById(code);
    }

    @Override
    public NodeViewJavaScript get(String code) {
        return NodeViewJavaScriptConvertor.convert(nodeViewJavaScriptEntityRepository.getNodeViewJavaScriptEntityByCode(code));
    }
}
