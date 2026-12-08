package com.codingapi.flow.infra.script;

import com.codingapi.flow.script.gateway.FlowScriptRecord;
import com.codingapi.flow.script.gateway.FlowScriptRepositoryGateway;
import com.codingapi.flow.script.ref.FlowScriptRef;
import com.codingapi.script.context.ScriptKeyRefContext;
import com.codingapi.script.domain.ScriptKeyRef;
import com.codingapi.script.repository.ScriptRecord;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 脚本存储 Gateway 的生产实现：委托 springboot-script 的 ScriptKeyRefContext / t_script_key。
 * <p>
 * 负责 flow 自有 {@link FlowScriptRef} 与脚本库 {@link ScriptKeyRef} 的互转与 key 回填。
 */
public class FlowScriptRepositoryGatewayImpl implements FlowScriptRepositoryGateway {

    @Override
    public FlowScriptRef load(String key) {
        ScriptKeyRef ref = ScriptKeyRefContext.getInstance().load(key);
        return ref == null ? null : toFlowRef(ref);
    }

    @Override
    public FlowScriptRef save(String metaType, FlowScriptRef ref) {
        if (ref == null) {
            return null;
        }
        ScriptKeyRef scriptRef = toScriptRef(ref);
        ScriptKeyRef saved = ScriptKeyRefContext.getInstance().save(metaType, scriptRef);
        bind(ref, saved);
        return ref;
    }

    @Override
    public void saveAll(List<FlowScriptRecord> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        List<ScriptRecord> converted = new ArrayList<>(records.size());
        for (FlowScriptRecord record : records) {
            converted.add(new ScriptRecord(record.metaType(), toScriptRef(record.ref())));
        }
        ScriptKeyRefContext.getInstance().saveAll(converted);
        for (int i = 0; i < records.size(); i++) {
            bind(records.get(i).ref(), converted.get(i).ref());
        }
    }

    @Override
    public FlowScriptRef saveDraft(String metaType, FlowScriptRef ref) {
        if (ref == null) {
            return null;
        }
        ScriptKeyRef scriptRef = toScriptRef(ref);
        ScriptKeyRef saved = ScriptKeyRefContext.getInstance().saveDraft(metaType, scriptRef);
        bind(ref, saved);
        return ref;
    }

    @Override
    public int deleteByKeys(Collection<String> keys) {
        return ScriptKeyRefContext.getInstance().deleteAll(keys);
    }

    @Override
    public String metaTypeOf(String key) {
        return ScriptKeyRefContext.getInstance().metaTypeOf(key);
    }

    private ScriptKeyRef toScriptRef(FlowScriptRef ref) {
        return ref.key() == null
                ? ScriptKeyRef.of(ref.content())
                : ScriptKeyRef.of(ref.key(), ref.content());
    }

    private FlowScriptRef toFlowRef(ScriptKeyRef ref) {
        return FlowScriptRef.of(ref.key(), ref.content());
    }

    private void bind(FlowScriptRef flowRef, ScriptKeyRef scriptRef) {
        if (flowRef.key() == null && scriptRef != null && scriptRef.key() != null) {
            flowRef.bindKey(scriptRef.key());
        }
    }
}
