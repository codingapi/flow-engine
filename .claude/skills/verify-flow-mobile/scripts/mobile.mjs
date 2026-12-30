#!/usr/bin/env node
/** 真实 Chrome 触屏模式。只用公开接口准备业务前置数据并复查持久化结果。 */
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { chromium } from 'playwright-core';
import { existsSync, mkdirSync, readFileSync, writeFileSync, appendFileSync, mkdtempSync, rmdirSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import { parseArgs } from 'node:util';

const { values: flags } = parseArgs({ options: {
  'run-id': { type: 'string' }, port: { type: 'string', default: '19440' },
  feature: { type: 'string', default: 'all' },
} });
const run = flags['run-id'];
assert.match(run ?? '', /^[a-zA-Z0-9][a-zA-Z0-9._-]*$/, '请给出可用于证据目录的 --run-id');
const root = resolve('artifacts/verify-flow-mobile');
const folder = join(root, run);
const dist = resolve('flow-frontend/apps/app-mobile/dist');
const control = resolve('.claude/skills/verify-flow-engine/scripts/control-flow-engine');
const json = (file, data) => writeFileSync(file, JSON.stringify(data, null, 2) + '\n');
const index = readFileSync(join(dist, 'index.html'), 'utf8');
const results = [];
const features = {
  access: { login, identity },
  inbox: { lists, notify },
  approval: { save, pass, reject },
  routing: { transfer: () => route('转办'), delegate: () => route('委派'), back: () => route('退回'), add, reduce },
  configuration: { fields, custom },
  decisions: { signed, manual, merged },
  history: { any, family },
  management: { urge: () => manage('催办', 'urge'), revoke: () => manage('撤回', 'revoke'), reissue: () => manage('重新发起', 'reissue') },
};
assert(['all', 'doctor', ...Object.keys(features)].includes(flags.feature), '未知功能组');
assert(!existsSync(folder), '证据目录已存在，请换用新的 --run-id');
mkdirSync(folder, { recursive: true });
const scratch = mkdtempSync(join(tmpdir(), 'flow-mobile-'));
const env = { ...process.env, FLOW_VERIFY_SCRATCH_ROOT: scratch, FLOW_VERIFY_ARTIFACTS_ROOT: root,
  SERVER_ADDRESS: '127.0.0.1', SPRING_WEB_RESOURCES_STATIC_LOCATIONS: pathToFileURL(dist).href + '/' };
const log = join(folder, 'lifecycle.log');
function ctl(...args) {
  const out = execFileSync(control, [...args, '--run-id', run], { env, encoding: 'utf8' });
  appendFileSync(log, out);
  console.log(out.trim());
}

let state, browser, page, dir, step, admin, design;
async function doctor() {
  ctl('doctor');
  assert.equal(state.url, 'http://127.0.0.1:' + flags.port);
  assert.equal(await (await fetch(state.url)).text(), index, '服务未加载本次移动端构建');
}
function record(data) {
  appendFileSync(join(dir, 'steps.jsonl'), JSON.stringify({ time: new Date().toISOString(), url: page.url(), ...data }) + '\n');
}
async function proof(label) {
  const base = String(++step).padStart(2, '0') + '-' + label;
  await page.screenshot({ path: join(dir, base + '.png'), animations: 'disabled' });
  writeFileSync(join(dir, base + '.txt'), run + ' ' + dir.slice(folder.length + 1) + '\n' + page.url() + '\n' + await page.locator('body').ariaSnapshot() + '\n');
  record({ proof: base });
}
async function api(path, body, token = admin) {
  const response = await fetch(state.url + path, {
    method: body ? 'POST' : 'GET', headers: { 'Content-Type': 'application/json', Authorization: token || '' },
    body: body ? JSON.stringify(body) : undefined, signal: AbortSignal.timeout(12000),
  });
  assert(response.ok, path + ' HTTP ' + response.status);
  const data = await response.json();
  assert.equal(data.success, true, path + ' ' + data.errMessage);
  return data.data;
}
async function records(processId) {
  const rows = (await api('/api/query/record/list?current=1&pageSize=100')).list.filter(row => row.processId === processId);
  assert(rows.length, '全部流程缺失 ' + processId);
  record({ query: '全部流程', processId, rows });
  return rows;
}
const detail = id => api('/api/cmd/record/detail?id=' + id);
const designApi = (name, data = {}) => api('/api/cmd/workflow/' + name, data);

// 移动示例没有发起入口，每个动作独用一个经真实服务创建、提交的实例。
async function prepare(subject, { workflow = design, users = [2], fields = {} } = {}) {
  const start = workflow.nodes.find(node => node.type === 'START');
  const approval = workflow.nodes.find(node => node.type === 'APPROVAL');
  const actionId = start.actions.find(a => a.type === 'PASS').id;
  const formData = { subject, remark: '移动端测试', ...fields };
  const recordId = await api('/api/cmd/record/create', {
    workCode: workflow.code, formData, actionId,
    operatorSelectOperators: { [approval.id]: users.map(operatorId => ({ operatorId, identity: '' })) },
  });
  await api('/api/cmd/record/action', { recordId, formData, advice: { actionId } });
  const { processId } = await detail(recordId);
  record({ fixture: subject, recordId, processId, users });
  const task = (await records(processId)).find(row => row.nodeType === 'APPROVAL' && row.currentOperatorId === users[0]);
  assert(task, '缺少审批待办');
  return task;
}

const text = name => page.getByText(name, { exact: true }).filter({ visible: true });
const role = (type, name) => page.getByRole(type, { name, exact: true });
const button = name => role('button', name);
const visible = loc => loc.waitFor({ state: 'visible' });
const hidden = loc => loc.waitFor({ state: 'hidden' });
const rows = () => page.locator('.adm-list-item:visible');
const row = id => rows().filter({ hasText: '实例编码：' + id });
const inputs = () => page.locator('input:visible');
async function tap(name, loc = text(name)) {
  record({ tap: name });
  await loc.tap();
}
async function action(path, fn, success = true) {
  const [response] = await Promise.all([
    page.waitForResponse(r => new URL(r.url()).pathname === path, { timeout: 8000 }), fn(),
  ]);
  const data = await response.json();
  const identity = response.request().headers()['x-operator-identity'];
  record({ response: path, status: response.status(), success: data.success, message: data.errMessage, identity });
  if (!response.ok()) {
    if (path === '/api/cmd/record/action') {
      const submitted = response.request().postDataJSON();
      const errors = readFileSync(state.logPath, 'utf8').split('\n').filter(line => line.includes('HttpMessageNotReadableException'));
      record({ submitted, status: response.status(), error: data.error, serverError: errors.at(-1) });
      if (submitted.recordId) await records((await detail(submitted.recordId)).processId);
    }
    assert.fail(path + ' HTTP ' + response.status());
  }
  assert.equal(data.success, success, path + ' ' + data.errMessage);
  if (path === '/api/cmd/record/action') {
    const { advice } = response.request().postDataJSON();
    if (advice?.backNodeId != null) {
      assert.equal(typeof advice.backNodeId, 'string');
      record({ backNodeId: advice.backNodeId });
    }
  }
  return { result: data.data, identity };
}
async function enter(user = 'user1', failure = false) {
  await page.goto(state.url + '/#/');
  await tap('登陆界面');
  await role('textbox', '用户名').fill(user);
  await role('textbox', '密码').fill(failure ? 'wrong' : user === 'admin' ? 'admin' : '123456');
  record({ login: user, failure });
  await action('/user/login', () => tap('登陆'), !failure);
  if (!failure) {
    await visible(button('待办中心'));
    assert(await page.evaluate(() => Boolean(localStorage.getItem('token'))));
  }
}
async function inbox(identity) {
  const query = await action('/api/query/record/todo', () => tap('待办中心'));
  if (identity !== undefined) assert.equal(query.identity, identity);
  await page.waitForURL('**/#/todo');
  return query.result.list;
}
async function tab(title, path) {
  return (await action('/api/query/record/' + path, () => tap(title))).result.list;
}
async function open(loc) {
  const { result } = await action('/api/cmd/record/detail', () => tap('打开流程', loc));
  const { recordId, processId, reissue, urge, revoke, flowState } = result;
  record({ detail: { recordId, processId, reissue, urge, revoke, flowState } });
  await visible(text('流程详情'));
  await page.waitForURL('**/#/approval');
  return result;
}
async function taskPage(task, user = 'user1') {
  await enter(user);
  await inbox();
  await open(row(task.processId));
  await visible(button('通过'));
  await proof('待办详情');
}
async function history() {
  const { result } = await action('/api/cmd/record/processNodes', () => tap('流程记录'));
  await visible(text('开始节点').first());
  await proof('流程记录');
  return result.list ?? result;
}
async function leave() {
  await tap('返回', page.locator('.adm-nav-bar-back'));
  await page.waitForURL('**/#/todo');
  await visible(text('待办'));
}
async function more(name) {
  await tap('更多操作');
  await tap(name, role('option', name));
}
async function send(name) {
  await proof(name + '提交前');
  await action('/api/cmd/record/action', () => tap('确定'));
  await page.waitForURL('**/#/todo');
  await visible(text('待办'));
  await proof(name + '提交后');
}
async function approve() {
  await tap('通过');
  await page.getByPlaceholder('请输入审批意见').fill('移动端同意');
  await send('通过');
}

async function login() {
  await page.goto(state.url + '/#/');
  await visible(button('登陆界面'));
  assert.equal(await button('审批界面').count(), 0);
  await proof('首页');
  const [anonymous] = await Promise.all([
    page.waitForResponse(r => new URL(r.url()).pathname === '/api/query/record/todo'),
    tap('待办中心'),
  ]);
  const denied = await anonymous.json().catch(() => ({}));
  record({ anonymous: anonymous.status(), success: denied.success });
  assert(!denied.success && !denied.data?.list?.length, '无凭据不应返回待办');
  assert.equal(await rows().count(), 0);
  await proof('未登录无待办');
  await enter('user1', true);
  await page.waitForURL('**/#/login');
  assert(!await page.evaluate(() => Boolean(localStorage.getItem('token'))));
  await proof('登录失败');
  await enter();
  await page.reload();
  await visible(button('待办中心'));
  await proof('登录成功');
  assert.equal((await inbox()).length, 2);
}
async function switchTo(value) {
  await tap('切换');
  const label = value ? '部门' + value.at(-1) + '（' + value + '）' : '默认身份';
  await tap(label, role('option', label));
  await proof('选择' + (value || '默认'));
  await Promise.all([page.waitForEvent('load'), tap('确定')]);
  await visible(button('操作身份：' + (value || '默认身份') + '，点击切换'));
  assert.equal(await page.evaluate(() => localStorage.getItem('flow_operator_identity')), value);
  await proof('生效' + (value || '默认'));
}
async function identity() {
  await enter();
  await tap('切换');
  await visible(button('确定'));
  assert(await button('确定').isDisabled());
  await tap('部门1（department1）');
  await tap('遮罩取消', page.locator('.adm-popup > .adm-mask:visible'));
  await hidden(button('确定'));
  await visible(button('操作身份：默认身份，点击切换'));
  await proof('身份未变');
  const second = await page.context().newPage();
  await second.goto(state.url + '/#/');
  await visible(second.getByText('切换'));
  for (const value of ['department1', 'department2', '']) {
    await switchTo(value);
    await visible(second.getByRole('button', { name: '操作身份：' + (value || '默认身份') + '，点击切换' }));
    const list = await inbox(value);
    assert.deepEqual(list.map(r => r.currentOperatorIdentity).sort(), ['', 'department1']);
    await visible(text('department1'));
    await visible(text('默认身份'));
    await proof('跨身份列表');
    await page.goBack();
  }
}
async function lists() {
  await enter();
  await inbox();
  await visible(text('department1'));
  assert.equal(await rows().count(), 2);
  await proof('张三待办');
  await open(rows().first());
  assert(await inputs().first().isEditable());
  await history();
  await tap('流程详情');
  await leave();
  for (const [label, path] of [['已办', 'done'], ['抄送', 'notify']]) {
    assert.equal((await tab(label, path)).length, 0);
    await visible(text('暂无数据'));
    await proof(label + '空列表');
  }
  assert.equal((await tab('全部', 'list')).length, 6);
  await visible(text('李四').first());
  assert.equal(await rows().count(), 6);
  await proof('全部流程');
  await open(rows().last());
  await visible(inputs().first());
  assert(await inputs().first().isDisabled());
  assert.equal(await button('通过').count(), 0);
  await proof('只读详情');
  await leave();
  await enter('user2');
  assert.equal((await inbox()).length, 1);
  await visible(text('department2'));
  await proof('李四待办');
}
async function save() {
  const task = await prepare('待保存事项');
  await taskPage(task);
  await inputs().first().fill('');
  await tap('通过');
  await visible(text('申请事项不能为空'));
  await proof('必填约束');
  await inputs().first().fill('手机保存后重开');
  await proof('保存前');
  await action('/api/cmd/record/action', () => tap('保存'));
  await leave();
  await open(row(task.processId));
  assert.equal(await inputs().first().inputValue(), '手机保存后重开');
  assert.equal((await detail(task.recordId)).recordState, 0);
  await proof('保存后重开');
}
async function pass() {
  const task = await prepare('跨身份通过');
  await enter();
  await switchTo('department2');
  await inbox('department2');
  await open(row(task.processId));
  await tap('通过');
  await visible(page.getByPlaceholder('请输入审批意见'));
  await tap('取消');
  await hidden(page.getByPlaceholder('请输入审批意见'));
  assert.equal((await detail(task.recordId)).recordState, 0);
  await approve();
  const result = (await records(task.processId)).find(r => r.recordId === task.recordId);
  assert.equal(result.flowState, 2);
  assert.equal(result.handleOperatorIdentity, 'department2');
  await tab('已办', 'done');
  await visible(row(task.processId).getByText('department2'));
  await proof('已办身份');
  await open(row(task.processId));
  await history();
  await visible(text('移动端同意'));
  await proof('历史意见');
}
async function reject() {
  const task = await prepare('退回补充');
  await taskPage(task);
  await tap('拒绝');
  await page.getByPlaceholder('请输入拒绝意见').fill('资料有误');
  await send('拒绝');
  const after = await records(task.processId);
  assert(after.some(r => r.recordId === task.recordId && r.recordState === 1));
  assert(after.some(r => r.nodeType === 'START' && r.recordState === 0));
  await tab('已办', 'done');
  await open(row(task.processId));
  await history();
  await visible(text('已拒绝'));
}
async function route(name) {
  const task = await prepare('办理' + name);
  await taskPage(task);
  await more(name);
  await tap(name === '退回' ? '开始节点' : 'admin', page.getByRole('listbox').getByRole('option').first());
  await page.getByPlaceholder('请输入审批意见').fill('移动端' + name);
  await send(name);
  const after = await records(task.processId);
  assert(after.some(r => r.recordId === task.recordId && r.recordState === 1));
  const type = name === '退回' ? 'START' : 'APPROVAL';
  assert(after.some(r => r.nodeType === type && r.recordState === 0 && r.currentOperatorName === 'admin'));
  await enter('admin');
  await inbox();
  await visible(row(task.processId));
  await proof('接收人待办');
  await open(row(task.processId));
  await history();
}
async function add() {
  const task = await prepare('增加审批人');
  await taskPage(task);
  await more('加签');
  await tap('admin', role('option', 'admin'));
  await send('加签');
  await open(row(task.processId));
  await more('减签');
  await visible(role('option', 'admin'));
  await proof('加签对象进入队列');
}
async function reduce() {
  const task = await prepare('移除审批人', { users: [2, 3] });
  await taskPage(task);
  await more('减签');
  await tap('李四', role('option', '李四'));
  await send('减签');
  await open(row(task.processId));
  await tap('更多操作');
  await visible(role('option', '取消'));
  assert.equal(await role('option', '减签').count(), 0);
  await proof('减签后菜单');
  await tap('关闭菜单', page.locator('.adm-popup > .adm-mask:visible'));
  await hidden(role('option', '取消'));
  await approve();
  assert((await records(task.processId)).every(r => r.flowState === 2));
}

async function configured(code, change) {
  const wf = structuredClone(design);
  wf.id = (await designApi('create')).id;
  wf.code = wf.form.code = code;
  wf.title = '移动核验-' + code;
  for (const node of wf.nodes) {
    for (const strategy of node.strategies) {
      for (const field of strategy.fieldPermissions ?? []) field.formCode = code;
    }
  }
  await change(wf);
  return designApi('save', wf);
}
async function notify() {
  const workflow = await configured('mobile-notify', async wf => {
    wf.nodes.splice(1, 0, await designApi('create-node', { type: 'NOTIFY' }));
  });
  const task = await prepare('抄送详情', { workflow });
  await enter('admin');
  await inbox();
  await tab('抄送', 'notify');
  await visible(row(task.processId));
  await proof('收到抄送');
  await open(row(task.processId));
  assert.equal(await button('通过').count(), 0);
  await history();
  await visible(text('抄送节点').first());
}
async function custom() {
  const workflow = await configured('mobile-custom', async wf => {
    const node = wf.nodes.find(n => n.type === 'APPROVAL');
    for (const name of ['手机编译', '手机核准']) {
      const a = await designApi('create-custom-action');
      a.title = a.display.title = name;
      if (name === '手机编译') a.triggerFrontEvent = 'compile';
      node.actions.push(a);
    }
  });
  const task = await prepare('自定义按钮', { workflow });
  await taskPage(task);
  await tap('更多操作');
  await visible(text('手机编译'));
  await proof('自定义菜单');
  const dialog = page.waitForEvent('dialog');
  const click = tap('手机编译');
  const prompt = await dialog;
  const msg = prompt.message();
  await prompt.accept();
  await click;
  record({ alert: msg });
  assert.equal(msg, 'compile');
  assert.equal((await detail(task.recordId)).recordState, 0);
  if (!await text('手机核准').isVisible()) await tap('更多操作');
  await tap('手机核准');
  await page.getByPlaceholder('请输入审批意见').fill('移动端核准');
  await send('自定义通过');
  assert((await records(task.processId)).every(r => r.flowState === 2));
}
async function fields() {
  const workflow = await configured('mobile-fields', async wf => {
    for (const [type, name] of [['integer', '数量'], ['long', '编号'], ['double', '金额'], ['boolean', '同意'], ['date', '日期']]) {
      const dataType = type === 'date' ? 'STRING' : type.toUpperCase();
      wf.form.fields.push({ name, id: type, code: type, dataType, type, hidden: false, required: true });
      for (const node of wf.nodes) {
        const permission = node.strategies.find(s => s.strategyType === 'FormFieldPermissionStrategy');
        permission?.fieldPermissions.push({ formCode: wf.code, fieldCode: type, type: 'WRITE' });
      }
    }
  });
  const task = await prepare('表单录入', { workflow, fields: {
    integer: '1', long: '200', double: '3.5', boolean: 'false', date: '2026-12-20',
  } });
  await taskPage(task);
  const numbers = page.locator('input[type=number]');
  for (const [i, value] of ['2', '4000000000', '12.5'].entries()) await numbers.nth(i).fill(value);
  await tap('布尔开关', page.getByRole('switch'));
  await tap('2026-12-20');
  await proof('日期选择器');
  await tap('确定');
  await hidden(text('确定'));
  await proof('表单编辑');
  await action('/api/cmd/record/action', () => tap('保存'));
  await leave();
  await open(row(task.processId));
  await visible(numbers.first());
  assert.deepEqual(await numbers.evaluateAll(ns => ns.map(n => n.value)), ['2', '4000000000', '12.5']);
  assert.equal(await page.getByRole('switch').getAttribute('aria-checked'), 'true');
  await visible(text('2026-12-20'));
  await proof('重开表单');
}

async function signed() {
  const workflow = await configured('mobile-signed', async wf => {
    const approval = wf.nodes.find(n => n.type === 'APPROVAL');
    const strategy = approval.strategies.find(s => s.strategyType === 'AdviceStrategy');
    strategy.signRequired = true;
    strategy.adviceRequired = true;
  });
  const task = await prepare('签名检查', { workflow });
  await taskPage(task);
  await tap('通过');
  await visible(page.getByPlaceholder('请输入审批签名'));
  await tap('确定');
  await visible(text('请设置审批签名'));
  await proof('签名必填');
  await page.getByPlaceholder('请输入审批签名').fill('张三');
  await page.getByPlaceholder('请输入审批意见').fill('同意并签名');
  await send('签名通过');
  await tab('已办', 'done');
  await open(row(task.processId));
  const historyNodes = await history();
  const saved = historyNodes.flatMap(n => n.operators ?? []).find(r => r.advice === '同意并签名');
  await visible(text('同意并签名'));
  assert(saved, '审批历史缺少签名意见');
  record({ signed: saved });
  assert.equal(saved.signKey, '张三');
  assert.equal(saved.advice, '同意并签名');
}
async function manual() {
  const workflow = await configured('mobile-manual', async wf => {
    const branch = await designApi('create-node', { type: 'MANUAL' });
    for (const [i, block] of branch.blocks.entries()) {
      const next = await designApi('create-node', { type: 'APPROVAL' });
      block.name = i ? '线下处理' : '在线复核';
      next.name = i ? '线下审批' : '线上复核';
      const assignment = next.strategies.find(s => s.strategyType === 'OperatorLoadStrategy');
      assignment.selectType = 'APPROVER_SELECT';
      delete assignment.script;
      block.blocks = [next];
    }
    wf.nodes.splice(2, 0, branch);
  });
  const task = await prepare('选择下一审批人', { workflow });
  await taskPage(task);
  await tap('通过');
  await visible(role('option', '在线复核'));
  await proof('人工分支');
  await action('/api/cmd/record/precheck', () => tap('在线复核'));
  await page.getByPlaceholder('请输入操作人ID，多个用逗号分隔').fill('3');
  await proof('选定下游审批人');
  await send('分支审批');
  const after = await records(task.processId);
  assert(after.some(r => r.nodeName === '线上复核' && r.currentOperatorName === '李四' && r.recordState === 0));
  assert(!after.some(r => r.nodeName === '线下审批'));
  await enter('user2');
  await inbox();
  await visible(row(task.processId));
  await proof('下游待办');
}
async function merged() {
  const workflow = await configured('mobile-merge', async wf => {
    const approval = wf.nodes.find(n => n.type === 'APPROVAL');
    approval.strategies.find(s => s.strategyType === 'RecordMergeStrategy').enable = true;
  });
  const one = await prepare('合并甲', { workflow });
  const two = await prepare('合并乙', { workflow });
  await enter();
  await inbox();
  const opened = await open(rows().filter({ hasText: workflow.title }).first());
  const timestamp = value => {
    const date = new Date(value);
    const twoDigits = number => String(number).padStart(2, '0');
    return date.getFullYear() + '-' + [date.getMonth() + 1, date.getDate()].map(twoDigits).join('-') +
      ' ' + [date.getHours(), date.getMinutes(), date.getSeconds()].map(twoDigits).join(':');
  };
  const expected = opened.todos.map(todo => '时间: ' + timestamp(todo.createTime)).sort();
  assert.equal(expected.length, 2);
  async function checkDates(mode) {
    const displayed = page.locator('span:visible').filter({ hasText: /^时间: / });
    await visible(displayed.nth(1));
    const actual = (await displayed.allTextContents()).sort();
    record({ mode, expected, actual });
    await proof(mode + '日期');
    assert.deepEqual(actual, expected, mode + '日期必须匹配接口返回的本地年月日和时间');
  }
  await visible(text('逐条审批'));
  await checkDates('批量审批');
  await tap('通过');
  await visible(text('请先选择审批流程.'));
  await proof('未选择阻止通过');
  await tap('逐条审批');
  await visible(text('批量审批'));
  await checkDates('逐条审批');
  await tap('查看第二条', rows().nth(1));
  await visible(text('返回列表'));
  assert.match(await inputs().first().inputValue(), /^合并[甲乙]$/);
  await proof('单条表单');
  await tap('返回列表');
  await tap('批量审批');
  await tap('全选');
  await proof('批量全选');
  await approve();
  for (const item of [one, two]) {
    assert((await records(item.processId)).every(r => r.flowState === 2));
  }
}

async function any() {
  const workflow = await configured('mobile-any', async wf => {
    const approval = wf.nodes.find(n => n.type === 'APPROVAL');
    approval.strategies.find(s => s.strategyType === 'MultiOperatorAuditStrategy').type = 'ANY';
  });
  const task = await prepare('或签', { workflow, users: [2, 3] });
  await taskPage(task);
  await approve();
  await tab('已办', 'done');
  await open(row(task.processId));
  const nodes = await history();
  assert(nodes.flatMap(n => n.operators ?? []).some(o => o.autoSkip && o.flowOperator.name === '李四'));
  await visible(text('自动跳过: 李四'));
  await proof('其余候选人自动跳过');
  await enter('user2');
  assert(!(await inbox()).some(r => r.processId === task.processId));
}
async function family() {
  const child = await configured('mobile-child', async wf => {
    wf.nodes = wf.nodes.filter(n => n.type !== 'APPROVAL');
  });
  const parent = await configured('mobile-parent', async wf => {
    const sub = await designApi('create-node', { type: 'SUB_PROCESS' });
    const strategy = sub.strategies.find(s => s.strategyType === 'SubProcessStrategy');
    strategy.submit = false;
    strategy.showParentProcessRecords = true;
    const passId = child.nodes[0].actions.find(a => a.type === 'PASS').id;
    strategy.script.content = "def run(request){return request.toCreateRequest('mobile-child',3,'" + passId +
      "',[subject:'子流程',remark:'移动端测试'])}";
    wf.nodes.splice(2, 0, sub);
  });
  const task = await prepare('父子进度', { workflow: parent });
  await taskPage(task);
  await approve();
  await tab('已办', 'done');
  await open(row(task.processId));
  await history();
  await visible(text('子流程处理中（0/1）'));
  await proof('主流程等待');
  await enter('user2');
  const pending = (await inbox()).find(r => r.workCode === child.code);
  assert(pending, '李四应收到子流程待办');
  await open(row(pending.processId));
  await history();
  await visible(text('主流程').first());
  await proof('子流程中的主流程记录');
  await tap('流程详情');
  await proof('提交子流程开始节点前');
  await action('/api/cmd/record/action', () => tap('通过'));
  await page.waitForURL('**/#/todo');
  assert((await records(pending.processId)).every(r => r.flowState === 2));
  await enter();
  await inbox();
  await tab('已办', 'done');
  await open(row(task.processId));
  await history();
  await visible(text('子流程结果已确认（1/1）'));
  await proof('主流程收到结果');
  assert((await records(task.processId)).every(r => r.flowState === 2));
}
async function manage(name, cmd) {
  const task = await prepare('流程管理' + name);
  if (cmd === 'reissue') {
    await taskPage(task);
    await approve();
    assert((await records(task.processId)).every(r => r.flowState === 2));
  }
  await enter('admin');
  await inbox();
  await tab('已办', 'done');
  const source = await open(row(task.processId));
  assert.equal(source[cmd], true, '管理员详情必须允许' + name);
  await visible(inputs().first());
  // 已办页可能仍显示上一步审批成功的提示。等待权限按钮挂载后再判断入口是否存在。
  const allowed = () => button(name).waitFor({ state: 'visible', timeout: 4000 }).then(() => true, error => {
    if (error.name === 'TimeoutError') return false;
    throw error;
  });
  const hasOption = await allowed();
  await proof('已办管理入口');
  assert(hasOption, '已办详情应提供' + name);
  if (cmd === 'reissue') {
    await leave();
    await tab('全部', 'list');
    const other = await open(row(task.processId).filter({ hasText: '审批节点' }));
    assert.equal(other.reissue, true);
    await visible(inputs().first());
    const visibleInAll = await allowed();
    await proof('全部流程管理入口');
    assert(visibleInAll, '管理员全部流程详情应提供重新发起');
  }
  const path = '/api/cmd/record/' + cmd;
  const commands = [];
  page.on('request', req => {
    if (new URL(req.url()).pathname === path) commands.push(req.method());
  });
  await tap(name);
  await visible(role('option', '确认'));
  await proof(name + '弹窗');
  await tap('取消', role('option', '取消'));
  await hidden(role('option', '确认'));
  assert.deepEqual(commands, [], '取消不得发出业务请求');
  await tap(name);
  await visible(role('option', '确认'));
  await proof(name + '再次确认');
  const before = (await api('/api/query/record/list?current=1&pageSize=100')).total;
  const request = page.waitForRequest(r => new URL(r.url()).pathname === path, { timeout: 5000 }).catch(() => null);
  await tap('确认', role('option', '确认'));
  const sent = await request;
  const response = sent && await sent.response();
  const body = response && await response.json();
  const after = await records(task.processId);
  const total = (await api('/api/query/record/list?current=1&pageSize=100')).total;
  if (sent) await hidden(role('option', '确认'));
  record({ path, sent: !!sent, success: body?.success, before, total, commands });
  await proof(name + '确认后');
  assert(sent, name + '确认后 5 秒内未发出 ' + path);
  assert.equal(body.success, true);
  assert.deepEqual(commands, ['POST'], '确认应只提交一次');
  if (cmd === 'urge') {
    assert(after.some(r => r.recordId === task.recordId && r.recordState === 0));
  } else if (cmd === 'revoke') {
    assert(!after.some(r => r.recordId === task.recordId && r.recordState === 0));
    assert(after.some(r => r.nodeType === 'START' && r.recordState === 0 && r.currentOperatorName === 'admin'));
  } else {
    assert(total > before);
    assert(after.every(r => r.flowState === 2), '原实例应保持完成');
    const copy = await detail(body.data);
    assert.notEqual(copy.processId, task.processId);
    assert.equal(copy.nodeType, 'START');
    assert.equal(copy.todos[0].data.subject, '流程管理重新发起');
    record({ original: task.processId, copy: copy.processId, node: copy.nodeType });
    await enter('admin');
    await inbox();
    await visible(row(copy.processId));
    await proof('重新发起的新待办');
  }
}

async function drive(feature, name, execute) {
  dir = join(folder, feature, name);
  mkdirSync(dir, { recursive: true });
  const context = await browser.newContext({ viewport: { width: 390, height: 844 }, hasTouch: true, isMobile: true });
  page = await context.newPage();
  step = 0;
  page.setDefaultTimeout(7000);
  page.on('request', req => {
    const path = new URL(req.url()).pathname;
    if (path.startsWith('/api/') || path === '/user/login') record({ method: req.method(), path });
  });
  const result = { feature, name, passed: false };
  console.log('验证', feature, name);
  try {
    await execute();
    result.passed = true;
  } catch (error) {
    result.error = error.message.split('\n')[0];
    console.error(error.stack);
    writeFileSync(join(dir, 'error.txt'), error.stack + '\n');
    await proof('失败现场').catch(() => {});
    process.exitCode = 1;
  } finally {
    results.push(result);
    await context.close();
    if (!result.passed) await doctor();
  }
}

try {
  ctl('server', 'start', '--port', flags.port);
  ctl('browser', 'start');
  state = JSON.parse(readFileSync(join(scratch, run, 'state.json'), 'utf8'));
  await doctor();
  browser = await chromium.connectOverCDP('http://127.0.0.1:' + state.browserPort);
  admin = (await api('/user/login', { username: 'admin', password: 'admin' })).token;
  const seed = (await api('/api/query/workflow/list?current=1&pageSize=100')).list.find(w => w.code === 'identity-demo');
  design = await api('/api/cmd/workflow/load?id=' + seed.id);
  for (const [feature, cases] of Object.entries(features)) {
    if (![feature, 'all'].includes(flags.feature)) continue;
    for (const [name, execute] of Object.entries(cases)) await drive(feature, name, execute);
  }
} finally {
  await browser?.close().catch(console.error);
  ctl('down');
  rmdirSync(scratch);
  json(join(folder, 'results.json'), { run, url: state?.url, jarSha256: state?.jarSha256, results });
  for (const { feature, name, passed } of results) {
    if (passed) {
      const path = join(folder, feature, name);
      const proofs = readFileSync(join(path, 'steps.jsonl'), 'utf8').trim().split('\n').map(line => JSON.parse(line).proof).filter(Boolean);
      assert(proofs.length && proofs.every(key => ['.png', '.txt'].every(ext => existsSync(join(path, key + ext)))));
    }
  }
  console.table(results);
  console.log('清理后保留证据', folder);
}
