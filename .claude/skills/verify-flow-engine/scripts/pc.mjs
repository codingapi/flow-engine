#!/usr/bin/env node
// 从仓库根执行。每个场景独占示例数据库与 Chrome，断言失败也保留现场快照。
import { chromium } from 'playwright-core';
import { execFileSync } from 'node:child_process';
import { parseArgs } from 'node:util';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import fs from 'node:fs';
import assert from 'node:assert/strict';

const { values: options } = parseArgs({ options: {
  'run-id': { type: 'string' }, feature: { type: 'string', default: 'all' },
  port: { type: 'string', default: '19421' }
} });
const run = options['run-id'];
assert(run && /^[a-zA-Z0-9][\w.-]*$/.test(run), '请指定安全的 --run-id');
const root = join(process.env.FLOW_VERIFY_ARTIFACTS_ROOT || 'artifacts/verify-flow-engine', run);
const scratch = process.env.FLOW_VERIFY_SCRATCH_ROOT || join(tmpdir(), 'flow-engine-verify');
const ctl = '.claude/skills/verify-flow-engine/scripts/control-flow-engine';
let browser, page, url, dir, entry;
const text = (s, area = page) => area.getByText(s, { exact: true }).filter({visible:true}).first();
const button = (s, area = page) => area.getByRole('button', { name: new RegExp('^' + s.split('').join('\\s*') + '$') }).first();
const press = (s, area) => button(s, area).click();
const click = (s, area) => text(s, area).click();
const visible = async s => text(s).waitFor();
const modal = () => page.locator('.ant-modal:visible').last();
const panel = () => page.getByRole('dialog').first();
const rows = () => page.locator('tr.ant-table-row:visible');
const row = s => rows().filter({ hasText: s }).first();
const goto = target => page.goto(url + '/#/' + target);
const home = 'Flow-Engine Home Page';
const password = name => name === 'admin' ? 'admin' : '123456';
const close = async () => {
  await press('关闭');
  await page.getByRole('dialog').waitFor({ state: 'hidden' });
};

async function record(label) {
  let base = join(dir, label);
  if (fs.existsSync(base + '.png')) base += '-' + Date.now();
  fs.writeFileSync(base + '.txt', [run, entry, page.url(), await page.locator('body').ariaSnapshot()].join('\n') + '\n');
  await page.screenshot({ path: base + '.png', animations: 'disabled', fullPage: true });
  console.log('  ' + label);
}

async function count(n, list = rows()) {
  await list.nth(n).waitFor({ state: 'hidden' });
  if (n) await list.nth(n - 1).waitFor();
  assert.equal(await list.count(), n);
}

function watch(p) {
  p.setDefaultTimeout(7000);
  p.on('response', res => {
    const path = new URL(res.url()).pathname;
    if (!path.startsWith('/api/')) return;
    const req = res.request();
    const identity = req.headers()['x-operator-identity'] || '';
    fs.appendFileSync(join(dir, 'http.ndjson'), JSON.stringify({ path, method: req.method(), status: res.status(), identity }) + '\n');
  });
}

async function login(name, failed = false) {
  page = await browser.newPage({ viewport: {width: 1536, height: 960} });
  watch(page);
  await goto('login');
  await visible('Login Page');
  await page.locator('#username').fill(name);
  if (failed) {
    await page.locator('#password').fill('wrong');
    await press('Login');
    await visible('Bad credentials');
    assert.equal(await page.evaluate(() => localStorage.getItem('token')), null);
    await record('login-fail');
  }
  await page.locator('#password').fill(password(name));
  await press('Login');
  await visible(home);
  assert(await page.evaluate(() => !!localStorage.getItem('token')));
  assert.equal(await page.locator('button').filter({hasText: '流程模拟'}).count(), 0);
}

async function navigation() {
  await login('user1', true);
  await record('login-success');
  for (const [name, target] of Object.entries({用户管理:'创建用户', 流程设计:'创建流程', 待办中心:'我的待办', 登陆界面:'Login Page'})) {
    await click(name);
    await visible(target);
    await record('home-nav-' + name);
    await goto('');
    await visible(home);
  }
  page = await browser.newPage();
  watch(page);
  await goto('todo');
  await visible('登录已过期，请退出再重新打开');
  await visible('Login Page');
  assert.match(page.url(), /#\/?login$/);
  await record('unauth-redirect');
  await login('admin');
  await goto('mock');
  await visible('模拟流程测试');
  await record('mock-route');
}

async function users() {
  await login('admin');
  await click('用户管理');
  await count(3);
  assert.equal(await row('admin').getByText('删除').count(), 0);
  await record('user-list');
  await click('创建用户');
  await visible('编辑用户');
  await press('确定');
  await visible('名称不能为空');
  await record('user-create-open');
  for (const [id, value] of Object.entries({name:'验证用户', account:'verify01', password:'123456'})) {
    await modal().locator('#' + id).fill(value);
  }
  await press('确定');
  await count(4);
  await visible('verify01');
  await record('user-create-save');
  await click('编辑', row('verify01'));
  assert.equal(await modal().locator('#name').inputValue(), '验证用户');
  assert.equal(await modal().locator('#password').inputValue(), '');
  await press('取消');
  await modal().waitFor({ state: 'hidden' });
  await click('编辑', row('verify01'));
  await modal().locator('#name').fill('验证管理员');
  await modal().locator('#password').fill('123456');
  await modal().locator('#flowOperatorId').fill('2');
  await page.getByRole('switch').click();
  assert.equal(await page.getByRole('switch').getAttribute('aria-checked'), 'true');
  await record('user-edit-open');
  await press('确定');
  await visible('验证管理员');
  await page.reload();
  await count(4);
  await text('流程管理员', row('verify01')).waitFor();
  await text('2', row('verify01')).waitFor();
  await record('user-role-switch');
  await click('删除', row('verify01'));
  await visible('确认要删除该用户吗？');
  await record('user-delete-confirm');
  await press('确定');
  await visible('用户已删除');
  await count(3);
  await page.reload();
  await count(3);
  assert.equal(await row('verify01').count(), 0);
  await record('user-delete');
}

async function todo(name = 'user1') {
  await login(name);
  await click('待办中心');
  await visible('我的待办');
  await page.reload();
  await visible('操作身份（演示）');
  await page.locator('tr.ant-table-row:visible, .ant-empty:visible').first().waitFor();
}

async function handle(r = rows().first()) {
  await click('办理', r);
  await visible('流程记录');
  await button('通过').waitFor();
}

async function submitted() {
  await visible('操作成功');
  await page.getByRole('dialog').first().waitFor({state:'hidden'});
}

async function approve(action = '通过', note = '同意-浏览器验证') {
  await press(action);
  await visible('审批' + action);
  await page.getByPlaceholder('请输入审批意见').fill(note);
  await record('审批' + action);
  await press('确定');
  await submitted();
}

async function start(subject, operator = '2', title = '身份标识验证流程') {
  await click('发起流程');
  await visible('请选择发起流程');
  await click(title, modal());
  await visible('审批详情');
  const fields = page.getByRole('main').getByRole('textbox');
  await fields.nth(0).fill(subject);
  await fields.nth(1).fill('浏览器验证备注');
  await record(subject + '-填单');
  await press('通过');
  await visible('请选择操作人');
  await page.getByPlaceholder('请输入操作人ID，多个用逗号分隔').fill(operator);
  await record(subject + '-选人');
  await press('确定');
  await submitted();
}

async function center() {
  await todo('admin');
  await visible('暂无数据');
  await record('admin-empty');
  await todo();
  await count(2);
  await row('默认身份').waitFor();
  await row('department1').waitFor();
  await record('todo-list-seed');
  await click('我的抄送');
  await visible('暂无数据');
  await record('todo-notify-empty');
  await click('全部流程');
  await count(6);
  assert.equal(await page.getByText('同步流程').count(), 0);
  await record('todo-all-records');
  await click('详情', rows().first());
  await visible('流程记录');
  for (const action of ['通过','拒绝','保存']) assert.equal(await button(action).count(), 0);
  await record('todo-detail-readonly');
  await close();
  await click('我的待办');
  await count(2);
  await handle();
  for (const action of ['通过','拒绝','保存','加签','转办','退回','委派','关闭']) await button(action).waitFor();
  await record('todo-open-approval');
  await close();
  await handle();
  await approve();
  await click('我的已办');
  await count(1);
  await row('张三').waitFor();
  await record('todo-tabs');
  await click('详情', rows().first());
  await visible('流程记录');
  assert.equal(await button('通过').count(), 0);
  await record('todo-done-readonly');
}

async function identity() {
  await todo();
  await count(2);
  await record('identity-card-visible');
  async function change(value) {
    await page.getByRole('combobox', {name:'', exact:true}).last().fill(value);
    await Promise.all([page.waitForEvent('load'), press('切换')]);
    await visible('操作身份（演示）');
    assert.equal(await page.evaluate(() => localStorage.getItem('flow_operator_identity')), value);
  }
  await change('department2');
  await count(2);
  await record('identity-second');
  await change('department1');
  await count(2);
  await row('department1').waitFor();
  const r = row('默认身份');
  const id = await r.locator('td').first().innerText();
  await record('identity-cross-list');
  await handle(r);
  const action = page.waitForRequest(req => new URL(req.url()).pathname === '/api/cmd/record/action');
  await approve('通过', '以 department1 身份办理');
  assert.equal((await action).headers()['x-operator-identity'], 'department1');
  await count(1);
  await click('我的已办');
  await count(1);
  assert.equal(await rows().first().locator('td').first().innerText(), id);
  await row('department1').waitFor();
  await record('identity-handle-record');
  await change('');
  await count(1);
  await record('identity-reset-default');
}

async function initiate() {
  await todo();
  await count(2);
  await handle();
  assert.equal(await page.getByRole('main').getByRole('textbox').first().inputValue(), '部门一身份审批人');
  await record('approve-open');
  await approve();
  await count(1);
  await click('我的已办');
  await count(1);
  const doneId = await rows().first().locator('td').first().innerText();
  await record('approve-pass');
  await click('全部流程');
  await count(6);
  const approvedRow = rows().filter({has: page.getByRole('cell',{name:doneId,exact:true})});
  await text('已办',approvedRow).waitFor();
  assert.match(await approvedRow.innerText(), /张三\s*department1/);
  await record('approve-side-effects');
  await click('我的待办');
  await start('发起审批核验');
  await count(2);
  const processId = await rows().first().locator('td').nth(1).innerText();
  await record('initiate-submit');
  await handle();
  assert.equal(await page.getByRole('main').getByRole('textbox').first().inputValue(), '发起审批核验');
  await approve('拒绝','不同意-浏览器验证');
  await row('开始节点').waitFor();
  assert.match(await row('开始节点').innerText(), new RegExp(processId));
  await record('approve-reject');
  await click('我的已办');
  await row(processId).waitFor();
  await record('reject-done');
}

async function simulation() {
  await login('user1');
  await goto('mock');
  await visible('Access denied to operation: 张三');
  assert.equal(await text('模拟流程测试').count(), 0);
  await record('mock-access-control');
  await login('admin');
  await click('流程设计');
  const [popup] = await Promise.all([page.waitForEvent('popup'), click('流程模拟')]);
  const main = page;
  page = popup;
  watch(page);
  let query;
  page.on('request', request => {
    if (new URL(request.url()).pathname === '/api/query/record/todo') query = request;
  });
  await visible('模拟流程测试');
  await record('mock-entry-admin');
  for (const name of ['我的已办','我的抄送','全部流程','我的待办']) {
    await click(name);
    await visible('暂无数据');
    await record('mock-tabs-' + name);
  }
  await start('模拟申请');
  await click('全部流程');
  await count(2);
  const id = await rows().first().locator('td').nth(1).innerText();
  await count(2, rows().filter({hasText:id}));
  await row('张三').waitFor();
  await record('mock-approval-records');
  await click('我的待办');
  await start('模拟自审', '1');
  await handle();
  await approve();
  await click('我的已办');
  await row('审批节点').waitFor();
  await record('mock-approved');
  await Promise.all([popup.waitForEvent('close'), click('关闭模拟')]);
  page = main;
  await goto('todo');
  await click('全部流程');
  await count(6);
  assert.equal(await row(id).count(), 0);
  await record('mock-close');
  // 只读复查刚才的模拟待办。关窗本身无法证明清理请求已经生效。
  const request = new URL(query.url());
  assert(request.origin === url && request.searchParams.get('mockKey'));
  const headers = { Authorization: query.headers().authorization };
  const expired = await (await main.request.get(request.href, {headers})).json();
  fs.writeFileSync(join(dir,'closed.json'),JSON.stringify({success:expired.success, code:expired.errCode}) + '\n');
  assert.equal(expired.errCode,'mock.instance.notFound', '关闭模拟后原沙箱仍可访问');
}

async function selectAction(label, option) {
  await press(label);
  await visible(label + '审批');
  await modal().locator('.ant-select').first().click();
  const list = page.locator('.ant-select-item-option:visible');
  await list.filter({hasText:option}).first().click();
  await modal().locator('.ant-modal-title').click();
  await record(label + '-确认');
  await press('确定');
  await submitted();
}

async function forward(label) {
  await todo();
  await count(2);
  const id = await rows().first().locator('td').nth(1).innerText();
  await handle();
  await record(label + '-原待办');
  await selectAction(label, label === '退回' ? /开始/ : /admin/);
  if (label === '加签') {
    // 顺序审核的后继人先在队列中，当前审批人通过后才有可见待办。
    await todo('admin');
    await visible('暂无数据');
    await record('加签-等待前序');
    await todo();
    await handle(row(id));
    await selectAction('减签', /admin/);
    await handle(row(id));
    assert.equal(await button('减签').count(), 0);
    await record('减签-保留原待办');
    await selectAction('加签', /admin/);
    await handle(row(id));
    await button('减签').waitFor();
    await approve();
  }
  await count(1);
  await todo('admin');
  await row(id).waitFor();
  await text(label === '退回' ? '开始节点' : '审批节点', row(id)).waitFor();
  await record(label + '-接收方');
  await handle(row(id));
  assert.equal(await page.getByRole('main').getByRole('textbox').first().inputValue(), '部门一身份审批人');
  if (label === '委派') {
    await approve();
    await todo();
    await row(id).waitFor();
    await record('委派-交还');
  }

}

async function confirm(endpoint) {
  const [response] = await Promise.all([
    page.waitForResponse(res => new URL(res.url()).pathname.endsWith('/' + endpoint)),
    press('确定'),
  ]);
  assert.equal(response.status(), 200);
  const result = await response.json();
  assert.equal(result.success, true, result.errMessage);
  return result.data;
}

async function intervene() {
  await todo('admin');
  await click('全部流程');
  await count(6);
  await click('同步流程', rows().first());
  await visible('确认将该流程的配置同步为最新流程设计吗？');
  await record('force-sync');
  await press('确定');
  await visible('该流程已是最新设计，无需同步');
  await record('force-sync-current');
  await goto('design');
  await click('编辑', row('identity-demo'));
  const title = page.getByPlaceholder('请输入流程标题');
  await title.fill('同步审批核验');
  await click('保存');
  await visible('流程已经保存.');
  await click('关闭');
  await goto('todo');
  await click('全部流程');
  await count(6);
  const active = await rows().first().locator('td').nth(1).innerText();
  await click('同步流程',row(active));
  const result = await confirm('forceSync');
  assert.deepEqual(result.syncedProcessIds,[active]);
  await visible('同步成功');
  await record('force-sync-updated');
  await click('同步流程',row(active));
  const again = await confirm('forceSync');
  assert.deepEqual(again.skippedProcessIds,[active]);
  await record('force-sync-repeat');
  await click('我的已办');
  await count(3);
  const id = await rows().first().locator('td').nth(1).innerText();
  await click('详情', row(id));
  await press('催办');
  await visible('确认要催办审批用户吗？');
  await record('action-urge');
  await confirm('urge');
  await visible('已发送催办提醒.');
  await record('urge-confirmed');
  await press('撤回');
  await visible('确认要撤销审批吗？');
  await record('action-revoke');
  await confirm('revoke');
  await visible('流程已撤回');
  await click('我的待办');
  await row(id).waitFor();
  await row('开始节点').waitFor();
  await record('revoke-returned');
  await todo('user2');
  await visible('暂无数据');
  await record('revoke-removed');
}

async function actions() {
  await todo();
  await count(2);
  const id = await rows().first().locator('td').nth(1).innerText();
  await handle();
  for (const name of ['转办','委派','加签','退回']) {
    await press(name);
    await visible(name + '审批');
    await record(name + '-取消');
    await press('取消');
    await modal().waitFor({ state:'hidden' });
  }
  const field = fieldForSubject();
  await field.fill('浏览器保存的申请');
  await record('action-save');
  await press('保存');
  await visible('流程数据已保存');
  await close();
  await page.reload();
  await handle(row(id));
  assert.equal(await field.inputValue(),'浏览器保存的申请');
  await record('action-save-restored');
  await approve();
  await count(1);
  await click('我的已办');
  await click('详情',row(id));
  await visible('流程记录');
  assert.equal(await button('重新发起').count(),0);
  await record('action-pass');
  await todo('admin');
  await click('全部流程');
  await click('详情',row(id));
  await press('重新发起');
  await visible('确认要重新发起该流程吗？');
  await record('action-reissue');
  await press('取消');
  await press('重新发起');
  await confirm('reissue');
  await visible('已重新发起，新流程已回到发起人待办');
  await goto('todo');
  await page.reload();
  await row('开始节点').waitFor();
  assert.notEqual(await rows().first().locator('td').nth(1).innerText(),id);
  await handle();
  assert.equal(await fieldForSubject().inputValue(),'浏览器保存的申请');
  await record('action-reissue-restored');
}

function fieldForSubject() {
  return page.getByRole('main').getByRole('textbox').first();
}

// 用当前实例真正导出的文件准备带签名、抄送和自定义动作的可导入流程。
async function importDesign(title, configure) {
  await login('admin');
  await click('流程设计');
  await click('编辑', row('identity-demo'));
  const [download] = await Promise.all([page.waitForEvent('download'), click('导出流程')]);
  const source = join(dir, 'seed.json');
  await download.saveAs(source);
  const bundle = JSON.parse(fs.readFileSync(source, 'utf8')
    .replaceAll('identity-demo','signed-flow').replaceAll('身份标识验证流程',title));
  const version = bundle.versions[0];
  const audit = version.nodes[1];
  const strategy = name => audit.strategies.find(s => s.strategyType === name);
  configure({bundle,version,audit,strategy});
  const fixture = join(dir,'approval-import.json');
  fs.writeFileSync(fixture, JSON.stringify(bundle, null, 2) + '\n');
  await click('关闭');
  await page.getByRole('dialog').waitFor({state:'hidden'});
  await click('导入流程');
  await page.locator('input[type=file]').first().setInputFiles(fixture);
  await visible('流程名称');
  await record('custom-import');
  await press('导入');
  await row('signed-flow').waitFor();
  await text('启用',row('signed-flow')).waitFor();
}

async function signedApproval() {
  const title = '签名审批与抄送';
  await importDesign(title, ({bundle,version,audit,strategy}) => {
    strategy('AdviceStrategy').signRequired = true;
    const display = audit.actions[0].display;
    const custom = (id, title, config) => ({id, title, display:{...display,title}, enable:true, type:'CUSTOM', ...config});
    bundle.groovyScripts.browserPass = "def run(request){\n    return 'PASS';\n}\n";
    bundle.groovyScripts.browserNotify = "def run(request){ return [3L] }";
    audit.actions.push(custom('frontDemo', '前端事件', {triggerFrontEvent:'compile'}),
                       custom('passDemo', '签名同意', {script:'browserPass'}));
    version.nodes.splice(2,0,{type:'NOTIFY', name:'抄送节点', id:'ccNode', code:'ccView',
      display:true, view:'default', actions:[], strategies: [
        strategy('ErrorTriggerStrategy'), strategy('NodeTitleStrategy'), strategy('FormFieldPermissionStrategy'),
        {strategyType:'OperatorLoadStrategy',selectType:'SCRIPT',script:'browserNotify'}
      ]});
  });
  await todo('user1');
  await start('签名测试','2',title);
  await count(3);
  const id = await rows().first().locator('td').nth(1).innerText();
  await handle();
  await button('签名同意').waitFor();
  const commands = [];
  page.on('request',req => { if (new URL(req.url()).pathname === '/api/cmd/record/action') commands.push(req); });
  await record('custom-button');
  const alert = page.waitForEvent('dialog');
  const trigger = press('前端事件');
  const dialog = await alert;
  const message = dialog.message();
  await dialog.accept();
  await trigger;
  assert.equal(message, 'compile');
  fs.writeFileSync(join(dir, 'event.txt'), message + '\n');
  await button('签名同意').waitFor();
  const [check] = await Promise.all([
    page.waitForResponse(r => new URL(r.url()).pathname === '/api/cmd/record/precheck'),
    press('签名同意'),
  ]);
  assert.equal((await check.json()).success, true);
  await visible('审批签名');
  await press('确定');
  await visible('请设置审批签名');
  assert.equal(commands.length,0);
  await record('action-pass-precheck');
  await page.getByPlaceholder('请输入审批签名').fill('张三');
  await click('已核实，同意');
  assert.equal(await page.getByPlaceholder('请输入审批意见').inputValue(),'已核实，同意');
  await record('sign-confirm');
  await press('确定');
  await submitted();
  assert.equal(commands.length,1);
  await click('我的已办');
  await row(id).waitFor();
  await record('signed-done');
  await todo('user2');
  await click('我的抄送');
  await row(id).waitFor();
  await record('notify-row');
  await click('详情',row(id));
  await visible('流程记录');
  assert.equal(await fieldForSubject().inputValue(),'签名测试');
  assert.equal(await button('通过').count(),0);
  await record('notify-detail');
}

async function merged() {
  const title = '合并审批核验';
  await importDesign(title, ({strategy}) => {strategy('RecordMergeStrategy').enable = true;});
  await todo('admin');
  await start('合并甲','2',title);
  await start('合并乙','2',title);
  await todo();
  await count(3);
  await click('办理',rows().first());
  await button('通过').waitFor();
  assert.equal(await button('减签').count(), 0);
  await record('merged-list');
  await press('通过');
  await visible('请先选择审批流程.');
  await record('merged-empty');
  await click('查看',panel().getByRole('row').filter({hasText:'合并乙'}));
  assert.equal(await fieldForSubject().inputValue(),'合并乙');
  await record('merged-preview');
  await click('返回');
  const check = panel().getByRole('checkbox');
  await check.first().check();
  await record('merged-selection');
  await approve();
  await count(2);
  await click('我的已办');
  await count(2);
  const ids = await rows().locator('td:nth-child(2)').allInnerTexts();
  assert.equal(new Set(ids).size, 2);
  await record('merged-done');
}

async function manual() {
  const title = '选择审核路径';
  await importDesign(title, ({version, audit}) => {
    const blocks = ['线上','线下'].map((label,i) => {
      const next = structuredClone(audit);
      next.id = 'next' + i;
      next.code = 'view' + i;
      next.name = label + '复核';
      next.actions.forEach(a => a.id += i);
      next.strategies.find(s => s.strategyType === 'OperatorLoadStrategy').selectType = 'APPROVER_SELECT';
      return {type:'MANUAL_BRANCH',id:'path' + i, order:String(i+1), name:label + '分支',actions:[],strategies:[],blocks:[next]};
    });
    version.nodes.splice(2,0,{type:'MANUAL',id:'choose',name:'人工节点', order:'0',actions:[],strategies:[],blocks});
  });
  await todo('admin');
  await start('分支申请','2',title);
  await todo();
  await count(3);
  const id = await rows().first().locator('td').nth(1).innerText();
  await handle();
  await press('通过');
  await visible('下级节点');
  await modal().locator('.ant-select').first().click();
  await record('manual-choice');
  await page.locator('.ant-select-item-option:visible').filter({hasText:'线上分支'}).click();
  await page.getByPlaceholder('请输入操作人ID，多个用逗号分隔').fill('3');
  await record('manual-operator');
  await press('确定');
  await submitted();
  await todo('user2');
  await text('线上复核',row(id)).waitFor();
  assert.equal(await row('线下复核').count(),0);
  await record('manual-result');
}

async function multipleAuditors(type, title) {
  await importDesign(title, ({strategy}) => {
    Object.assign(strategy('MultiOperatorAuditStrategy'), {type, percent: '1.0'});
  });
  await todo('admin');
  await start(title, '2,3', title);
  await click('我的已办');
  await count(4);
  const id = await rows().first().locator('td').nth(1).innerText();
  const assigned = [];
  for (const [user, baseline] of [['user1',2], ['user2',1]]) {
    await todo(user);
    await record(title + '-' + user + '-列表');
    const has = await row(id).count();
    await count(baseline + has);
    if (!has) continue;
    assigned.push(user);
    await handle(row(id));
    assert.equal(await fieldForSubject().inputValue(), title);
    assert.equal(await button('减签').count(), type === 'MERGE' ? 1 : 0);
    await record(title + '-' + user + '-可用动作');
  }
  assert.equal(assigned.length, type === 'RANDOM_ONE' ? 1 : 2);
  await todo(assigned[0]);
  await handle(row(id));
  if (type === 'MERGE') {
    await selectAction('减签', /李四/);
    await handle(row(id));
    assert.equal(await button('减签').count(), 0);
    await record('会签-移除后隐藏减签');
  }
  await approve();
  for (const user of ['user1','user2']) {
    await todo(user);
    await count(user === 'user1' ? 2 : 1);
    assert.equal(await row(id).count(), 0);
    await record(title + '-' + user + '-待办移除');
  }
}

async function mergedPartial() {
  const title = '分组合并审批核验';
  await importDesign(title, ({bundle,version,audit,strategy}) => {
    const next = i => {
      const node = structuredClone(audit);
      node.id = 'next' + i;
      node.code = 'view' + i;
      node.name = '复核组' + i;
      node.actions.forEach(a => a.id += i);
      node.strategies.find(s => s.strategyType === 'OperatorLoadStrategy').selectType = 'APPROVER_SELECT';
      return node;
    };
    bundle.groovyScripts.chooseGroup = "def run(request){return request.getFormData('subject') != '合并乙'}";
    const review = next(0);
    review.strategies.find(s => s.strategyType === 'RecordMergeStrategy').enable = true;
    const paths = [2,3].map(i => ({type:'MANUAL_BRANCH',id:'path' + i, order:String(i-1), name:'人工分支' + i,actions:[],strategies:[],blocks:[next(i)]}));
    const choice = {type:'MANUAL',id:'choose',name:'人工节点',order:'0',actions:[],strategies:[],blocks:paths};
    const blocks = [
      {type:'CONDITION_BRANCH',id:'group',order:'1',name:'合并甲丙',script:'chooseGroup',display:false,actions:[],strategies:[],blocks:[review,choice]},
      {type:'CONDITION_ELSE_BRANCH',id:'other',order:'100',name:'其他情况',display:false,actions:[],strategies:[],blocks:[next(1)]}
    ];
    version.nodes.splice(2,0,{type:'CONDITION',id:'split',name:'条件节点',order:'0',actions:[],strategies:[],blocks});
    strategy('RecordMergeStrategy').enable = true;
  });
  await todo('admin');
  for (const label of ['合并甲','合并乙','合并丙']) await start(label,'2',title);
  await todo();
  await count(3);
  await click('办理',rows().first());
  await button('通过').waitFor();
  await panel().getByRole('checkbox').first().check();
  await record('partial-list');
  await press('通过');
  await visible('审批通过');
  await visible('请选择操作人（第 1/2 组，共 2 条流程记录）');
  await visible('请选择操作人（第 2/2 组，共 1 条流程记录）');
  assert.equal((await modal().innerText()).split('本组选人需求与其余 1 组不同').length,3);
  await record('partial-groups');
  const picks = page.getByPlaceholder('请输入操作人ID，多个用逗号分隔');
  await count(2,picks);
  await picks.first().fill('3');
  await picks.last().fill('1');
  await record('partial-operators');
  await press('确定');
  await submitted();
  await count(2);
  await click('我的已办');
  await count(3);
  await record('partial-done');
  await todo('admin');
  await text('复核组1',row('复核组1')).waitFor();
  await record('partial-second-group');
  await todo('user2');
  const requests = [];
  page.on('request', req => {
    if (new URL(req.url()).pathname === '/api/cmd/record/action') requests.push(req.method());
  });
  await click('办理',row('复核组0'));
  const pending = () => panel().getByRole('row').filter({hasText:/合并[甲丙]/});
  await count(2,pending());
  const ids = await pending().locator('td:nth-child(2)').allInnerTexts();
  await panel().getByRole('checkbox').first().check();
  await press('通过');
  await visible('以下流程记录本次不提交');
  const blocked = () => modal().getByRole('listitem').filter({hasText:'需先人工选择下级分支'});
  await count(2,blocked());
  await record('partial-blocked');
  await press('确定');
  await visible('提交失败记录');
  await count(2,blocked());
  assert.deepEqual(requests,[]);
  await record('partial-failures');
  await todo('user2');
  await click('办理',row('复核组0'));
  await count(2,pending());
  assert.deepEqual(await pending().locator('td:nth-child(2)').allInnerTexts(),ids);
  await record('partial-retained');
}

const cases = {
  'action-partial': mergedPartial,
  'action-any': () => multipleAuditors('ANY','任意审核'),
  'action-random': () => multipleAuditors('RANDOM_ONE','任意一人'),
  'action-countersign': () => multipleAuditors('MERGE','合并审核'),
  'action-merge': merged, 'action-manual': manual,
  'action-custom': signedApproval,
  'approval-actions': actions, 'action-admin': intervene, 'action-transfer': () => forward('转办'),
  'action-delegate': () => forward('委派'), 'action-return': () => forward('退回'),
  'action-audit': () => forward('加签'),
  'login-and-home': navigation, 'user-management': users, 'todo-center': center,
  'identity-switch': identity, 'initiate-and-approve': initiate, 'workflow-mock': simulation,
};

async function drive(name, test) {
  entry = name;
  const id = run + '-' + name;
  const state = join(scratch, id, 'state.json');
  dir = join(root, name);
  assert(!fs.existsSync(join(scratch,id)) && !fs.existsSync(dir), '请换用新的 run-id');
  fs.mkdirSync(dir, {recursive:true});
  function control(...args) {
    const output = execFileSync(ctl, [...args,'--run-id',id], {encoding:'utf8'});
    fs.appendFileSync(join(dir,'instance.log'), output);
  }
  console.log(name);
  browser = page = url = undefined;
  try {
    control('server','start','--port',options.port);
    control('browser','start');
    control('doctor');
    const instance = JSON.parse(fs.readFileSync(state));
    url = instance.url;
    browser = await chromium.connectOverCDP('http://127.0.0.1:' + instance.browserPort);
    await test();
    const screens = fs.readdirSync(dir).filter(f => f.endsWith('.png'));
    assert(screens.length >= 2 && screens.every(f => fs.existsSync(join(dir, f.slice(0,-4) + '.txt'))));
    fs.writeFileSync(join(dir, 'result.json'), JSON.stringify({ run, name, url, jar:instance.jarSha256, status:'PASS' }) + '\n');
  } catch (err) {
    if (page && !page.isClosed()) await record('failure').catch(console.error);
    fs.writeFileSync(join(dir, 'result.json'), JSON.stringify({ run, name, url, status:'FAIL', error:err.message }) + '\n');
    if (browser) control('doctor');
    throw err;
  } finally {
    try { await browser?.close(); } finally { if (fs.existsSync(state)) control('down'); }
    assert(!fs.existsSync(state) && fs.existsSync(join(dir,'result.json')));
  }
}

assert(options.feature === 'all' || Object.hasOwn(cases,options.feature), '无此场景');
for (const [name, test] of Object.entries(cases)) {
  if (options.feature !== 'all' && options.feature !== name) continue;
  try { await drive(name,test); }
  catch (error) { console.error(name, error); process.exitCode = 1; }
}
