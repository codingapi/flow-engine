package com.codingapi.flow.script.ref;

import com.codingapi.flow.script.request.GroovyScriptBind;
import com.codingapi.flow.script.request.GroovyScriptRequest;
import com.codingapi.flow.script.request.GroovyWorkflowRequest;
import com.codingapi.script.context.ScriptMetadataContext;
import com.codingapi.script.domain.ScriptMetadata;

import java.util.List;
import java.util.Map;

/**
 * 流程脚本槽位的元信息类型与执行元数据（唯一真源）。
 * <p>
 * 类型命名与历史 {@code t_groovy_script.type_one='flow'} + {@code type_two} 对齐：
 * 统一为 {@code flow.<typeTwo>}，迁移脚本可直接用 {@code 'flow.' || type_two} 回填
 * {@code t_script_key.meta_type}。
 * <p>
 * 元数据从旧脚本行搬到代码：一个脚本都没建也能拿到方法名、返回类型、绑定与请求对象，
 * 编辑器 schema 与执行器共用同一份定义。{@link #ensureRegistered()} 是给无 Spring 容器
 * （framework 单测、程序化接入）的兜底；引入 starter 时由 {@code ScriptMetadataProvider}
 * 在启动阶段完成同一份注册（同 type 覆盖，幂等）。
 */
public final class FlowScriptTypes {

    public static final String ROUTER = "flow.router-script";
    public static final String NODE_TITLE = "flow.node-title";
    public static final String CONDITION = "flow.condition";
    public static final String TRIGGER = "flow.trigger";
    public static final String SUB_PROCESS = "flow.sub-process";
    public static final String SUB_PROCESS_RESULT = "flow.sub-process-result";
    public static final String OPERATOR_LOAD = "flow.operator-load";
    public static final String OPERATOR_MATCH = "flow.operator-match";
    public static final String ERROR_TRIGGER = "flow.error-trigger";
    public static final String ACTION_DISPLAY = "flow.action-display";
    public static final String ACTION_CUSTOM = "flow.action-custom";
    public static final String ACTION_REJECT = "flow.action-reject";

    private static volatile boolean registered;

    private FlowScriptTypes() {
    }

    /**
     * 12 种脚本类型的执行元数据。
     */
    public static List<ScriptMetadata> metadata() {
        return List.of(
                meta(ROUTER, String.class, GroovyScriptRequest.class, """
                        <strong>路由触发脚本</strong>
                        传入对象为 <code>GroovyScriptRequest</code> 对象，返回数据格式为 <code>String</code> 类型。
                        返回的是为跳转的流程节点 id，即 <code>nodeId</code>。
                        """),
                meta(NODE_TITLE, String.class, GroovyScriptRequest.class, """
                        <strong>节点待办标题脚本</strong>
                        传入对象为 <code>GroovyScriptRequest</code> 对象，返回数据格式为 <code>String</code> 类型，即为展示的待办标题数据。
                        标题数据支持 HTML 语法格式，以适配不同的标题表现形式。例如：<br><code>return '你好，&lt;span style="color:red"&gt;XXX&lt;/span&gt;你有一个待办数据'</code>
                        """),
                meta(CONDITION, Boolean.class, GroovyScriptRequest.class, """
                        <strong>条件匹配脚本</strong>
                        传入对象为 <code>GroovyScriptRequest</code> 对象，返回数据格式为 <code>Boolean</code> 类型。返回 <code>true</code> 则为满足条件，执行后续操作；返回 <code>false</code> 则不执行后续条件。
                        当所有条件都不满足时，默认会执行其他情况，即 <code>else</code> 的操作逻辑。
                        """),
                meta(TRIGGER, Void.class, GroovyScriptRequest.class, """
                        <strong>触发节点脚本</strong>
                        脚本说明：即用户自定义处理逻辑。
                        传入对象为 <code>GroovyScriptRequest</code> 对象，返回数据格式为 <code>Void</code> 类型，即不需要返回数据。
                        """),
                meta(SUB_PROCESS, Object.class, GroovyScriptRequest.class, """
                        <strong>子流程任务脚本</strong>
                        传入对象为 <code>GroovyScriptRequest</code> 对象，返回数据格式为 <code>FlowCreateRequest</code> 类型。
                        该对象是流程发起的参数对象，通过构建该对象控制子流程触发的流程节点。
                        """),
                meta(SUB_PROCESS_RESULT, Boolean.class, GroovyScriptRequest.class, """
                        <strong>子流程结果确认脚本</strong>
                        每个子流程结束时执行，返回 true 时主流程继续；全部结束仍返回 false 时执行异常配置。
                        request 可获取子流程总数、本次结束记录以及指定节点的全部最终记录。
                        """),
                meta(OPERATOR_LOAD, List.class, GroovyScriptRequest.class, """
                        <strong>匹配人员列表脚本</strong>
                        传入对象为 <code>GroovyScriptRequest</code> 对象，返回数据格式支持三种，且允许在同一列表中混用：
                        <ul>
                        <li><code>List&lt;Long&gt;</code>：人员 id 列表（默认身份），示例 <code>[1,2,3]</code>；</li>
                        <li><code>List&lt;OperatorKey&gt;</code>：带身份的人员标识，示例 <code>[request.getCreatedOperatorKey()]</code>、<code>[$bind.getOperatorKey(2,'department1')]</code>；</li>
                        <li><code>List&lt;IFlowOperator&gt;</code>：操作者对象，直接采用且不回查，示例 <code>[$bind.getOperatorByIdentity(2,'department1')]</code>、<code>request.findPreviousNodeOperators()</code>。</li>
                        </ul>
                        返回的人员将会作为该节点的审批者，身份随记录落库。
                        """),
                meta(OPERATOR_MATCH, Boolean.class, GroovyWorkflowRequest.class, """
                        <strong>人员匹配脚本</strong>
                        传入对象为 <code>GroovyWorkflowRequest</code> 类型的 request 对象，返回数据为 <code>Boolean</code> 类型。返回 <code>true</code> 时表明该人拥有发起流程的权限，否则反之。
                        """),
                meta(ERROR_TRIGGER, Object.class, GroovyScriptRequest.class, """
                        <strong>异常触发脚本</strong>
                        脚本说明：所谓的异常脚本，是指流程在执行时没有匹配到审批人员时触发的情况。
                        传入对象为 <code>GroovyScriptRequest</code> 对象，返回数据格式为 <code>Object</code> 类型，实际支持以下数据结构：
                        <ul>
                        <li><strong>String 格式</strong>：对应的节点 id（<code>nodeId</code>）。当返回字符串类型的节点 id 时，出现异常时会跳转到对应的节点上执行审批。</li>
                        <li><strong>人员列表格式</strong>：支持 <code>List&lt;Long&gt;</code>（默认身份，示例 <code>return [1,2,3]</code>）、<code>List&lt;OperatorKey&gt;</code>（带身份，示例 <code>return [request.getCreatedOperatorKey()]</code>）、<code>List&lt;IFlowOperator&gt;</code>（对象直接采用，示例 <code>return [$bind.getOperatorByIdentity(2,'department1')]</code>）。当返回人员列表时，代表指定审批人员，即当异常时将会将这个流程转交给指定的这些人员来审批。</li>
                        <li><strong>Map 格式</strong>：<code>[type:'prompt', message:'...']</code> 异常提示，或 <code>[type:'node', node:'节点id']</code>、<code>[type:'operators', operators:[...]]</code> 显式声明类型。</li>
                        </ul>
                        """),
                meta(ACTION_DISPLAY, Boolean.class, GroovyScriptRequest.class, """
                        <strong>动作按钮展示脚本</strong>
                        脚本说明：实现是否展示改动作按钮的控制。
                        传入对象为 <code>GroovyScriptRequest</code> 对象，返回数据格式为 <code>boolean</code> 类型，当为true时则展示按钮：
                        """),
                meta(ACTION_CUSTOM, String.class, GroovyScriptRequest.class, """
                        <strong>自定义脚本</strong>
                        脚本说明：即当点击自定义按钮时的操作逻辑，在完成自定义的业务之后，需要再联动一个动作。
                        传入对象为 <code>GroovyScriptRequest</code> 对象，返回数据格式为 <code>String</code> 类型，为操作类型。数据分类及对应的业务含义如下：
                        <ul>
                        <li><code>SAVE</code> — 保存</li>
                        <li><code>PASS</code> — 通过</li>
                        <li><code>REJECT</code> — 拒绝</li>
                        <li><code>ADD_AUDIT</code> — 加签</li>
                        <li><code>DELEGATE</code> — 委派</li>
                        <li><code>RETURN</code> — 退回</li>
                        <li><code>TRANSFER</code> — 转办</li>
                        </ul>
                        """),
                meta(ACTION_REJECT, String.class, GroovyScriptRequest.class, """
                        <strong>拒绝操作脚本</strong>
                        脚本说明：即当用户点击拒绝时会发生的处理逻辑。
                        传入对象为 <code>GroovyScriptRequest</code> 对象，返回数据格式为 <code>String</code> 类型，数据分为两种情况：
                        <ul>
                        <li>返回固定的 <code>TERMINATE</code> 字符串，代表终止流程。</li>
                        <li>返回节点 id，即 <code>nodeId</code> 的字符串，代表跳转到指定的节点。</li>
                        </ul>
                        """)
        );
    }

    /**
     * 无 Spring 容器时把元数据注册进内存上下文（幂等）。
     */
    public static void ensureRegistered() {
        if (registered) {
            return;
        }
        synchronized (FlowScriptTypes.class) {
            if (registered) {
                return;
            }
            for (ScriptMetadata metadata : metadata()) {
                ScriptMetadataContext.getInstance().register(metadata);
            }
            registered = true;
        }
    }

    private static ScriptMetadata meta(String type, Class<?> returnType, Class<?> requestType, String description) {
        return ScriptMetadata.builder(type)
                .method("run")
                .returnType(returnType)
                .description(description)
                .tag("flow")
                .binds(Map.of("$bind", GroovyScriptBind.class))
                .requests(Map.of("request", requestType))
                .build();
    }
}
