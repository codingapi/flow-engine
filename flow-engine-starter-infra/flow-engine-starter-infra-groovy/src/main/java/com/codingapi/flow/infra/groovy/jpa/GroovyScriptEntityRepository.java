package com.codingapi.flow.infra.groovy.jpa;

import com.codingapi.flow.infra.groovy.entity.GroovyScriptEntity;
import com.codingapi.springboot.fast.jpa.repository.FastRepository;

public interface GroovyScriptEntityRepository extends FastRepository<GroovyScriptEntity,String> {

    GroovyScriptEntity getGroovyScriptEntityByKey(String id);

}
