package com.codingapi.flow.infra.groovy.jpa;

import com.codingapi.flow.infra.groovy.entity.TempGroovyScriptEntity;
import com.codingapi.springboot.fast.jpa.repository.FastRepository;

public interface TempGroovyScriptEntityRepository extends FastRepository<TempGroovyScriptEntity,String> {


    TempGroovyScriptEntity getTempGroovyScriptEntityByKey(String key);

}
