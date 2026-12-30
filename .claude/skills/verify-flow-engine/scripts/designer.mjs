#!/usr/bin/env node
// 桌面端设计器回归。脚本由仓库根目录执行，每次创建独立服务器及浏览器。
import { chromium } from 'playwright-core'
import { execFileSync } from 'node:child_process'
import { strict as assert } from 'node:assert'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import { parseArgs } from 'node:util'
import { fileURLToPath } from 'node:url'

const { values } = parseArgs({ options: {
  'run-id': { type: 'string' }, port: { type: 'string', default: '19460' }
} })
const run = values['run-id']
assert(/^[A-Za-z0-9][\w.-]*$/.test(run ?? ''), '需要独立的 --run-id')
const control = fileURLToPath(new URL('./control-flow-engine', import.meta.url))
const scratch = path.join(process.env.FLOW_VERIFY_SCRATCH_ROOT || path.join(os.tmpdir(), 'flow-engine-verify'), run)
const root = path.join(process.env.FLOW_VERIFY_ARTIFACTS_ROOT || 'artifacts/verify-flow-engine', run)
function ctl(...args) {
  const output = execFileSync(control, [...args, '--run-id', run], { encoding: 'utf8' })
  fs.appendFileSync(path.join(root, 'instance.log'), output)
  process.stdout.write(output)
}
const design = 'workflow-design'
const form = 'workflow-design-form'
const canvas = 'workflow-design-canvas'
const versions = 'workflow-versions-io'
const strategies = 'complex-approval-strategies'
const routing = 'complex-routing-flows'
const code = 'verify-config'
const title = '验证配置流程'
let browser, p, origin
let section = design
const results = []
const dir = () => path.join(root, section)
const l = x => p.locator(x)
const txt = (x, scope = p) => scope.getByText(x, { exact: true }).filter({ visible: true }).first()
const see = (x, scope) => txt(x, scope).waitFor()
const gone = (x, scope) => txt(x, scope).waitFor({ state: 'hidden' })
const row = (x, scope = p) => scope.getByRole('row').filter({ hasText: x }).filter({ visible: true }).first()
const item = x => l('.ant-form-item:visible').filter({ has: p.getByText(x, { exact: true }) }).last()
const controlInput = x => item(x).locator('input:visible, textarea:visible').first()
const pop = () => l('.ant-popover:not(.ant-popover-hidden):visible').last()
const modal = () => l('.ant-modal:visible').last()
const header = () => l('[role=tablist]:visible').filter({ hasText: '流程设计面板' }).first()
const act = (x, scope) => txt(x, scope).click()
const button = (x, scope = p) => scope.getByRole('button', {
  name: new RegExp(x.split('').join('\\s*') + '$')
}).filter({ visible: true }).last()
const click = (x, scope) => button(x, scope).click()
async function tab(x) {
  // 鼠标悬停在顶部消息上会暂停其消失倒计时并遮挡页签。
  await p.mouse.move(1, 1)
  await p.getByRole('tab', { name: x, exact: true }).click()
}

async function until(test, description) {
  const limit = Date.now() + 10000
  while (Date.now() < limit) {
    if (await test()) return
    await new Promise(resolve => setTimeout(resolve, 80))
  }
  throw new Error('未观察到' + description)
}

async function capture(area, action) {
  section = area
  fs.mkdirSync(dir(), { recursive: true })
  const output = path.join(dir(), action)
  console.log(section, action)
  await p.screenshot({ path: output + '.png', animations: 'disabled' })
  fs.writeFileSync(output + '.txt', [run, section, action, p.url(), await l('body').ariaSnapshot()].join('\n') + '\n')
  results.push({ section, action, url: p.url() })
}

async function fill(label, value) {
  const input = controlInput(label)
  await input.fill(value)
  await input.blur()
  assert.equal(await input.inputValue(), value, label)
}

async function select(label, option) {
  const field = item(label)
  await field.locator('.ant-select').first().click()
  await act(option, l('.ant-select-dropdown:visible'))
  await see(option, field)
}

async function toggle(switcher, on) {
  if (await switcher.isChecked() !== on) await switcher.click()
  await until(async () => await switcher.isChecked() === on, '开关状态 ' + on)
}

async function confirm(question, choice = '确定') {
  const dialog = l('.ant-popconfirm:visible').filter({ hasText: question })
  await click(choice, dialog)
  await dialog.waitFor({ state: 'hidden' })
}

async function login(account, destination) {
  await p.goto(origin + '/#/login')
  await p.getByRole('heading', { name: 'Login Page' }).waitFor()
  await l('input').nth(0).fill(account)
  await l('input').nth(1).fill(account === 'admin' ? 'admin' : '123456')
  await click('Login')
  await click(destination)
}

async function edit(key = code) {
  await act('编辑', row(key))
  await see('流程设计面板')
  await until(async () => await controlInput('流程编码').inputValue() === key, key)
}

async function closePanel() {
  await click('关闭', header())
  await gone('流程设计面板')
}

async function save() {
  const [response] = await Promise.all([
    p.waitForResponse(r => new URL(r.url()).pathname === '/api/cmd/workflow/save'),
    click('保存', header())
  ])
  const saved = await response.json()
  assert.equal(saved.success, true)
  await see('流程已经保存.')
  await p.mouse.move(1, 1)
  return saved.data
}

async function script(label, name, body, area, meta = '{}') {
  await click('编辑', item(label))
  await see(name, modal())
  if (await button('高级配置', modal()).isVisible()) await click('高级配置', modal())
  const editor = modal().locator('.cm-content')
  await editor.click()
  await editor.press('ControlOrMeta+a')
  await p.keyboard.insertText('// @CUSTOM_SCRIPT\n// @SCRIPT_TITLE ' + label + '验证\n// @SCRIPT_META ' + meta +
    '\ndef run(request){\n    return ' + body + '\n}')
  const [compiled] = await Promise.all([
    p.waitForResponse(r => new URL(r.url()).pathname === '/api/script/compile'),
    act('编译验证', modal())
  ])
  assert.equal((await compiled.json()).success, true)
  await see('脚本编译成功')
  await p.mouse.move(1, 1)
  await capture(area, '编译-' + label + '-' + results.length)
  await click('确认', modal())
  await gone(name, modal())
  await see(label + '验证', item(label))
}

async function createBase() {
  await click('创建流程')
  await see('流程设计面板')
  assert((await controlInput('流程编码').inputValue()).length > 0)
  assert.equal(await controlInput('流程标题').inputValue(), '')
  await fill('流程标题', title)
  await fill('流程编码', code)
  await fill('流程备注', '流程配置验证')
}

async function list() {
  await login('admin', '流程设计')
  const seed = row('identity-demo')
  for (const label of ['流程标题', '流程描述', '流程编码', '创建时间', '更新时间', '状态', '操作']) await see(label)
  await see('身份标识验证流程', seed)
  await capture(design, '流程列表')
  await act('启用', seed)
  await confirm('确认要禁用吗', '取消')
  await see('启用', seed)
  await edit('identity-demo')
  assert.equal(await controlInput('流程标题').inputValue(), '身份标识验证流程')
  await capture(design, '编辑种子流程')
  await tab('表单设计')
  await see('申请事项')
  await see('备注')
  await capture(design, '种子表单')
  await tab('流程设计')
  await see('审批节点')
  await click('版本共1条')
  await see('当前', pop())
  await capture(design, '种子版本列表')
  await click('版本另存')
  await see('版本名称', pop())
  await click('取消', pop())
  await gone('版本名称', pop())
  await closePanel()
  await click('导入流程')
  await see('流程导入')
  await click('取消', modal())
  await gone('流程导入')
  await createBase()
  await tab('表单设计')
  await fill('表单名称', '导入样例')
  await fill('表单编码', 'example')
  await click('导入表单')
  await row('leave_form').getByRole('radio').click()
  await capture(form, '选择请假模板')
  await click('导入', modal())
  await see('主表:请假申请表单')
  await see('请假天数')
  await see('请假原因')
  await capture(form, '导入表单后')
  await closePanel()
}

async function addField(name, key, type, detailed = false, scope = p) {
  await click('添加字段', scope)
  await see('编辑字段')
  await fill('字段名称', name)
  await fill('字段编码', key)
  await select('字段类型', type)
  if (detailed) {
    await toggle(item('是否必填').getByRole('switch'), true)
    await toggle(item('是否隐藏').getByRole('switch'), true)
    await toggle(item('是否隐藏').getByRole('switch'), false)
    for (const key of ['输入提示信息', '默认值', '提示信息', '帮助提示']) await fill(key, '示例' + key)
    await click('添加属性')
    await p.getByPlaceholder('请输入附加属性名称').fill('unit')
    await p.getByPlaceholder('请输入附加属性值').fill('元')
    await capture(form, '字段属性')
  }
  await click('确定', modal())
  await gone('编辑字段')
  await see(name, row(key))
}

async function forms() {
  await createBase()
  await capture(form, '编辑基本信息')
  await script('发起人范围', '发起人员配置', 'request.getCurrentOperator().getUserId() > 0', form, '{"type":"any"}')
  await tab('表单设计')
  await fill('表单名称', '验证表单')
  await fill('表单编码', code)
  await addField('金额', 'amount', '字符串', true)
  for (const [i, type] of ['布尔值', '整数', '长整数', '小数', '日期格式'].entries()) {
    await addField(type + '字段', 'test' + i, type)
  }
  await capture(form, '字段类型')
  await act('↓', row('amount'))
  const fields = l('[role=dialog] tbody tr:visible')
  await see('金额', fields.nth(1))
  await act('↑', row('amount'))
  await see('金额', fields.first())
  await act('编辑', row('amount'))
  assert.equal(await p.getByPlaceholder('请输入附加属性名称').inputValue(), 'unit')
  await click('移除', modal())
  await fill('默认值', '')
  await click('确定', modal())
  await gone('编辑字段')
  for (let i = 0; i < 5; i++) {
    await act('删除', row('test' + i))
    await confirm('确认要删除该字段吗')
    await row('test' + i).waitFor({ state: 'hidden' })
  }
  for (const name of ['临时明细', '明细']) {
    await click('添加子表')
    await fill('子表名称', name)
    await fill('子表编码', 'detail')
    await click('确定', modal())
    await act('子表:' + name)
    if (name === '临时明细') {
      await addField('项目', 'project', '字符串', false, l('[role=tabpanel]:visible'))
      await click('删除子表')
      await confirm('确认要删除子表吗')
      await gone('子表:' + name)
    }
  }
  await capture(form, '主表与子表')
  await save()
  await closePanel()
  await p.reload()
  await see(title, row(code))
  await capture(design, '保存后刷新列表')
  await edit()
  assert.equal(await controlInput('流程备注').inputValue(), '流程配置验证')
  await tab('表单设计')
  await see('金额', row('amount'))
  await see('子表:明细')
  await capture(form, '重开确认表单')
}

const nodes = text => l('.gedit-flow-activity-node').filter({ has: p.getByText(text, { exact: true }) })
const adders = () => l('.flow-canvas-adder')
const toolbar = name => p.getByRole('button', { name, exact: true })
const sidebarClose = async () => {
  await toolbar('close').click()
  await button('复制节点 ID').waitFor({ state: 'hidden' })
}

async function add(name, adder = adders().first()) {
  const before = await l('.gedit-flow-activity-node').count()
  await until(async () => {
    await adder.hover()
    return adder.locator('.anticon-plus-circle').click({ timeout: 1000 }).then(() => true, () => false)
  }, '连接线加号')
  await act(name, pop())
  await until(async () => await l('.gedit-flow-activity-node').count() > before, name)
}

async function openNode(name, index = 0) {
  const node = nodes(name).nth(index)
  await act(name, node)
  await button('复制节点 ID').waitFor()
}

async function download(trigger, file) {
  const waiting = p.waitForEvent('download', { timeout: 20000 })
  await trigger()
  const data = await waiting
  const dest = path.join(dir(), file || data.suggestedFilename())
  await data.saveAs(dest)
  assert(fs.statSync(dest).size > 50)
  return dest
}

async function tools() {
  await tab('流程设计')
  await see('开始节点')
  await capture(canvas, '默认流程')
  for (const [label, expected] of [['Mouse-Friendly', 'MOUSE'], ['Touchpad-Friendly', 'PAD']]) {
    await l('.ui-mouse-pad-selector').click()
    await act(label, pop())
    await until(async () => await p.evaluate(() => localStorage.getItem('workflow_prefer_interactive_type')) === expected, label)
    await header().getByText('流程设计面板').click()
  }
  await click('retweet')
  const gap = async () => Math.abs((await nodes('开始节点').boundingBox()).x - (await nodes('结束节点').boundingBox()).x)
  await until(async () => await gap() > 150, '横向布局')
  await capture(canvas, '横向布局')
  await click('retweet')
  await until(async () => await gap() < 100, '纵向布局')
  await act('100%')
  await act('50%', l('.ant-dropdown:visible'))
  await see('50%', l('[role=dialog]'))
  await click('arrows-alt')
  await click('insert-row-below')
  await l('canvas').first().waitFor()
  await click('unlock')
  await toolbar('lock').waitFor()
  await capture(canvas, '只读与小地图')
  await toolbar('lock').click()
  await click('insert-row-below')
  await l('canvas').waitFor({ state: 'hidden' })
  await add('审批节点')
  await see('审批节点')
  await click('undo')
  await gone('审批节点')
  await click('redo')
  await see('审批节点')
  await capture(canvas, '重做后恢复审批节点')
  const approval = nodes('审批节点')
  await approval.hover()
  await approval.locator('.anticon-close-circle').click()
  await gone('审批节点')
  await capture(canvas, '删除审批节点')
  await click('undo')
  await see('审批节点')
  for (const format of ['PNG', 'JPEG']) {
    await click('download')
    const file = await download(() => act(format), 'diagram.' + format.toLowerCase())
    const signature = fs.readFileSync(file).subarray(0, 2).toString('hex')
    assert.equal(signature, format === 'PNG' ? '8950' : 'ffd8')
  }
}

async function nodeView() {
  await openNode('审批节点')
  await see('视图名称')
  await fill('视图标题', '费用审批')
  await click('代码')
  const drawer = p.getByRole('dialog', { name: '视图代码' })
  await click('深色模式', drawer)
  await click('全屏模式', drawer)
  await click('退出全屏', drawer)
  const editor = drawer.locator('.cm-content')
  await editor.click()
  await p.keyboard.insertText('// 视图验证')
  await capture(canvas, '编辑节点视图代码')
  await click('保存代码', drawer)
  await see('保存成功')
  await click('关闭', drawer)
  await drawer.waitFor({ state: 'hidden' })
  await click('代码')
  await editor.filter({ hasText: '视图验证' }).waitFor()
  await capture(canvas, '重开节点视图代码')
  await click('关闭', drawer)
  await drawer.waitFor({ state: 'hidden' })
}

async function buttons() {
  await tab('按钮配置')
  const panel = p.getByRole('tabpanel', { name: '按钮配置' })
  for (const label of ['通过', '拒绝', '保存', '加签', '减签', '转办', '退回', '委派']) await see(label, panel)
  const saveRow = row('保存', panel)
  const enabled = saveRow.getByRole('switch')
  await toggle(enabled, false)
  await gone('编辑', saveRow)
  await toggle(enabled, true)
  await act('编辑', saveRow)
  await see('编辑按钮')
  await click('取消', modal())
  await gone('编辑按钮')
  await click('自定义按钮')
  await fill('按钮名称', '核对资料')
  await act('前端模式')
  await see('前端触发事件')
  await capture(canvas, '前端自定义按钮')
  await act('后端模式')
  await see('后端执行脚本')
  await click('确定', modal())
  const custom = row('核对资料', panel)
  await see('核对资料', custom)
  await act('↑', custom)
  await see('核对资料', panel.locator('tbody tr:visible').nth(-2))
  await act('↓', custom)
  await see('核对资料', panel.locator('tbody tr:visible').last())
  await capture(canvas, '后端自定义按钮')
  await act('删除', custom)
  await confirm('确认删除吗')
  await gone('核对资料', panel)
}

const flag = (name, on) => toggle(item(name).getByRole('switch'), on)

async function inspectScript(label, title, area) {
  await click('编辑', item(label))
  await see(title, modal())
  await capture(area, '检查-' + label)
  await click('取消', modal())
  await gone(title, modal())
}

async function policy() {
  await tab('权限配置')
  const amount = row('amount')
  const switches = amount.getByRole('switch')
  for (const i of [1, 2, 0, 0]) {
    await switches.nth(i).click()
    await until(async () => (await switches.evaluateAll(es => es.map(e => e.getAttribute('aria-checked') === 'true')))
      .every((active, j) => active === (i === j)), '权限互斥')
    await capture(strategies, '字段权限-' + i + '-' + results.length)
  }
  await tab('基础配置')
  await inspectScript('当前操作人', '操作人配置', strategies)
  await inspectScript('待办标题', '标题配置', canvas)
  await inspectScript('异常配置', '异常配置', strategies)
  await select('操作人设定方式', '审批人设定')
  await see('设定人员范围')
  await fill('最大可选人数', '2')
  await capture(strategies, '审批人设定')
  await select('操作人设定方式', '脚本指定')
  await see('当前操作人')
  await gone('最大可选人数')
  await select('操作人设定方式', '发起人设定')
  await fill('最大可选人数', '1')
  await select('多人审批策略', '合并审核')
  await fill('会签通过比例', '0.6')
  await capture(strategies, '发起人设定与会签比例')
  for (const option of ['任意审核', '任意一人', '循序提交']) await select('多人审批策略', option)
  await gone('会签通过比例')
  await select('相同人员提交配置', '自动通过')
  await select('相同人员提交配置', '手动审批')
  await select('重新提交配置', '从头逐级提交')
  await flag('隐藏审批意见', true)
  await flag('隐藏审批意见', false)
  await flag('审批签名是否必填', true)
  await flag('审批意见是否必填', true)
  await capture(strategies, '意见与签名必填')
  await flag('审批签名是否必填', false)
  assert.equal(await controlInput('超时时间(分钟)').inputValue(), '1440', '默认一天应显示 1440 分钟')
  await capture(strategies, '默认超时分钟')
  await select('超时类型', '自动拒绝')
  await fill('超时时间(分钟)', '1000')
  await capture(strategies, '自动拒绝与超时数值')
  await select('超时类型', '自动同意')
  await fill('超时时间(分钟)', '30')
  await select('超时类型', '自动提醒')
  await flag('启用合并审批', true)
  for (const type of ['发起人合并', '提交人合并', '审批人合并']) await select('合并类型', type)
  await flag('启动撤回功能', false)
  await gone('撤回方式')
  await flag('启动撤回功能', true)
  await select('撤回方式', '撤回上级节点')
  await capture(strategies, '合并与撤回')
  await flag('启用合并审批', false)
  await sidebarClose()
  await tab('更多参数')
  await see('干预配置')
  await see('催办策略')
  await see('循环防护配置')
  const params = l('[role=dialog]').getByRole('switch')
  for (const i of [0, 1]) {
    await toggle(params.nth(i), false)
    await toggle(params.nth(i), true)
  }
  await fill('催办间隔时间', '30')
  await fill('最大嵌套深度', '5')
  await capture(canvas, '更多参数')
  const saved = await save()
  const approval = saved.nodes.find(node => node.type === 'APPROVAL')
  const timeout = approval.strategies.find(strategy => strategy.strategyType === 'TimeoutStrategy')
  assert.equal(Number(timeout.timeoutTime), 1800000, '30 分钟应保存为 1800000 毫秒')
  report.timeout = { defaultMinutes: 1440, savedMillis: Number(timeout.timeoutTime), deadlines: [] }
  await closePanel()
  await edit()
  await tab('更多参数')
  assert.equal(await controlInput('催办间隔时间').inputValue(), '30')
  assert.equal(await controlInput('最大嵌套深度').inputValue(), '5')
  await tab('流程设计')
  await openNode('审批节点')
  await see('发起人设定', item('操作人设定方式'))
  assert.equal(await controlInput('最大可选人数').inputValue(), '1')
  assert(await item('审批意见是否必填').getByRole('switch').isChecked())
  const minutes = await controlInput('超时时间(分钟)').inputValue()
  assert.equal(minutes, '30', '重开时应还原分钟')
  report.timeout.reopenedMinutes = Number(minutes)
  await controlInput('超时时间(分钟)').scrollIntoViewIfNeeded()
  await capture(strategies, '重开后核对策略')
  await sidebarClose()
}

async function branchChild(node) {
  await click('arrows-alt')
  const from = await node.getAttribute('data-node-id')
  await add('审批节点', l('.flow-canvas-adder[data-from="' + from + '"]'))
}

async function conditions() {
  await add('条件控制', adders().last())
  await see('其他情况')
  const branches = nodes('条件分支节点')
  await branches.nth(1).waitFor()
  assert.equal(await branches.count(), 2)
  await capture(routing, '条件控制默认分支')
  await click('添加条件分支')
  await branches.nth(2).waitFor()
  await capture(routing, '追加条件分支')
  await click('undo')
  await branches.nth(2).waitFor({ state: 'hidden' })
  for (const [i, expression] of ["request.getFormData('amount') == 'yes'", 'false'].entries()) {
    await openNode('条件分支节点', i)
    await see('优先级')
    await script('条件表达式', '条件配置', expression, routing, '{"variables":[],"groups":[],"relations":[]}')
    await sidebarClose()
  }
  await branchChild(branches.first())
  await nodes('审批节点').nth(1).waitFor()
  await capture(routing, '首分支添加审批')
  await save()
  await closePanel()
  await edit()
  await tab('流程设计')
  await nodes('审批节点').nth(1).waitFor()
  await see('其他情况')
  await capture(canvas, '持久化分支图')
  await closePanel()
}

async function versionActions() {
  await edit()
  await click('版本另存')
  await p.getByPlaceholder('请输入版本名称').fill('v1-branch')
  await capture(versions, '另存版本')
  await click('确定', pop())
  await see('版本已保存')
  await gone('版本名称', pop())
  await tab('流程设计')
  await click('版本共2条')
  await see('版本名称：v1-branch', pop())
  await act('编辑', pop())
  await pop().getByPlaceholder('请输入版本名称').fill('v1-branch-renamed')
  await act('确定', pop())
  await see('保存成功')
  const current = l('.ant-popover:visible .ant-badge').filter({ hasText: '当前' })
  await see('版本名称：v1-branch-renamed', current)
  await capture(versions, '重命名')
  await act('切换', pop())
  await confirm('确认要切换到该版本吗')
  await see('版本名称：', current)
  await capture(versions, '切换后核对当前版本')
  await act('切换', pop())
  await confirm('确认要切换到该版本吗')
  await see('版本名称：v1-branch-renamed', current)
  await capture(versions, '切回重命名版本')
  const file = await download(() => click('导出流程'))
  const data = JSON.parse(fs.readFileSync(file))
  assert.equal(path.basename(file), 'workflow_' + data.workflow.id + '.json')
  assert.equal(data.format, 'flow-engine-workflow')
  assert.equal(data.schemaVersion, 1)
  assert.equal(data.workflow.code, code)
  assert.equal(data.versions.length, 2)
  assert(data.versions.some(v => v.current && v.versionName === 'v1-branch-renamed'))
  await click('版本共2条')
  await act('删除', pop())
  await confirm('确认要删除到该版本吗')
  await see('版本已删除')
  await see('版本共1条')
  await capture(versions, '删除非当前版本')
  await closePanel()
  return file
}

async function importActions(file) {
  const legacy = JSON.parse(fs.readFileSync(file)).versions.find(v => v.current)
  await click('导入流程')
  await see('流程导入')
  await modal().locator('input[type=file]').setInputFiles({
    name: 'legacy.json', mimeType: 'application/json', buffer: Buffer.from(JSON.stringify(legacy))
  })
  await see(code, modal())
  await see(title, modal())
  await capture(versions, '旧版单流程文件预览')
  await click('取消', modal())
  await gone('流程导入')

  await click('导入流程')
  await see('流程导入')
  await modal().locator('input[type=file]').setInputFiles(file)
  await see('流程名称', modal())
  await capture(versions, '导入预览')
  await click('导入', modal())
  await see('确认导入流程')
  await capture(versions, '编码冲突')
  await click('确认导入', modal())
  await see('流程已导入成功')
  const copies = p.getByRole('row').filter({ hasText: title }).filter({ visible: true })
  await copies.nth(1).waitFor()
  const copy = copies.filter({ hasNotText: code })
  const newCode = await copy.getByRole('cell').nth(2).innerText()
  assert(newCode && newCode !== code)
  await capture(versions, '导入后新编码')
  await edit(newCode)
  await click('重置流程')
  await modal().locator('input[type=file]').setInputFiles(file)
  await see('流程名称', modal())
  await click('重置导入', modal())
  await p.getByText(/与当前流程编码.*不一致/).first().waitFor()
  await capture(versions, '重置拒绝错误编码')
  await click('取消', modal())
  await closePanel()
  await act('删除', row(newCode))
  await confirm('确认要删除该流程吗')
  await row(newCode).waitFor({ state: 'hidden' })
  await p.reload()
  await see(title, row(code))
  assert.equal(await copies.count(), 1)
  await capture(design, '删除导入副本后刷新')
  await edit()
  await click('重置流程')
  await modal().locator('input[type=file]').setInputFiles(file)
  await see('流程名称', modal())
  await click('重置导入', modal())
  await see('确认重置导入')
  await capture(versions, '重置相同编码')
  const [reset] = await Promise.all([
    p.waitForResponse(r => new URL(r.url()).pathname === '/api/cmd/workflow/import'),
    click('确认重置', modal())
  ])
  assert.equal((await reset.json()).success, true)
  await see('流程已导入成功')
  await closePanel()
  await p.reload()
  await edit()
  await tab('流程设计')
  await click('版本共2条')
  await see('版本名称：v1-branch-renamed', pop())
  await capture(versions, '重置后恢复两个版本')
  await closePanel()
}

async function toggleWorkflow() {
  const target = row(code)
  for (const [before, after] of [['禁用', '启用'], ['启用', '禁用'], ['禁用', '启用']]) {
    await act(before, target)
    await confirm('确认要' + after + '吗')
    await see(after, target)
    await p.reload()
    await see(after, target)
    await capture(design, after + '后刷新-' + results.length)
  }
}

const records = id => l('tbody tr:visible').filter({ hasText: id })
const todoRows = () => l('tbody tr:visible').filter({ hasText: '办理' })

async function approve(message, checkAdvice = false) {
  await click('通过')
  await see('审批通过')
  if (checkAdvice) {
    await click('确定', modal())
    await see('请输入审批意见', modal())
    await capture(strategies, '空意见被拒绝-' + message)
  }
  await p.getByPlaceholder('请输入审批意见').fill(message)
  await capture(routing, '填写意见-' + message)
  await click('确定', modal())
  await gone('流程记录')
}

async function runCondition(value) {
  await tab('我的待办')
  await until(async () => await todoRows().count() === 2, '两条种子待办')
  await click('发起流程')
  await act(title, modal())
  await fill('金额', value)
  await capture(routing, value + '-发起')
  await click('通过')
  await see('请选择操作人')
  const radio = modal().getByRole('radio', { name: '张三(2)' })
  await radio.check()
  await capture(strategies, value + '-发起人单选')
  const pending = p.waitForResponse(r => new URL(r.url()).pathname === '/api/query/record/todo')
  await click('确定', modal())
  await gone('流程记录')
  await until(async () => await todoRows().count() === 3, '新增待办')
  const first = todoRows().first()
  const id = await first.getByRole('cell').nth(1).innerText()
  const record = await first.getByRole('cell').first().innerText()
  const todo = (await (await pending).json()).data.list.find(entry => String(entry.recordId) === record)
  assert.equal(todo.processId, id)
  const duration = todo.timeoutTime - todo.createTime
  assert(Math.abs(duration - 1800000) < 1000, '实际待办超时期限应为 30 分钟，允许一秒写入时间差')
  report.timeout.deadlines.push({ branch: value, duration })
  await act('办理', row(id))
  assert.equal(await controlInput('金额').inputValue(), value)
  await approve('确认-' + value, true)
  await until(async () => await records(id).filter({ has: p.getByRole('cell', { name: record, exact: true }) }).count() === 0, '原待办移除')
  if (value === 'yes') {
    await act('办理', row(id))
    await p.getByText(/确认-yes/).first().waitFor()
    await capture(routing, '金额命中分支产生下一待办')
    await approve('分支节点通过')
  }
  await until(async () => await todoRows().count() === 2 && await records(id).count() === 0, '办结后待办恢复种子数量')
  await tab('我的已办')
  const expected = value === 'yes' ? 3 : 2
  await until(async () => await records(id).count() === expected, '已办记录条数 ' + expected)
  await act('详情', row(id))
  await p.getByText(new RegExp('确认-' + value)).first().waitFor()
  await capture(routing, value + '-已办详情核对分支')
  await click('关闭', p.getByRole('dialog'))
  await gone('流程记录')
}

const arms = () => l('.gedit-flow-activity-node[data-node-id^="$blockOrderIcon$"]')
async function draft(suffix, key) {
  await click('创建流程')
  await fill('流程标题', '验证' + suffix)
  await fill('流程编码', 'p-' + key)
  await tab('表单设计')
  await fill('表单名称', '验证' + suffix)
  await fill('表单编码', 'f-' + key)
  await addField('内容', 'content', '字符串')
  await tab('流程设计')
  await see('开始节点')
}

async function fork(type) {
  const addLabel = '添加' + (type === '人工' ? '条件' : type) + '分支'
  await add(type + '控制')
  await see(addLabel)
  const initial = type === '包容' ? 3 : 2
  await arms().nth(initial - 1).waitFor()
  assert.equal(await arms().count(), initial)
  if (type === '人工') {
    await arms().first().locator('.anticon-edit').click()
    const input = p.getByPlaceholder('请输入标题名称')
    await input.fill('采购审批')
    await input.press('Enter')
    await see('采购审批')
  }
  await click(addLabel)
  await arms().nth(initial).waitFor()
  await capture(routing, type + '追加分支')
  await click('undo')
  await arms().nth(initial).waitFor({ state: 'hidden' })
  for (const index of [0, 1]) {
    const arm = arms().nth(index)
    await branchChild(arm)
    await nodes('审批节点').nth(index).waitFor()
  }
  await capture(routing, type + '两路审批')
  await save()
  await closePanel()
}

async function submit(name) {
  await tab('我的待办')
  await see('暂无数据')
  await click('发起流程')
  await act('验证' + name, modal())
  await fill('内容', name)
  await capture(routing, name + '-发起')
  await click('通过')
  if (name === '人工') {
    await modal().getByRole('combobox').click()
    await act('采购审批', l('.ant-select-dropdown:visible'))
    await capture(routing, name + '-选择采购审批')
    await click('确定', modal())
  }
  await gone('流程记录')
}

async function goThrough(name, count) {
  await submit(name)
  await until(async () => await todoRows().count() === count, name + '应办数 ' + count)
  await capture(routing, name + '-收到待办')
  const id = await todoRows().first().getByRole('cell').nth(1).innerText()
  for (let i = count; i > 0; i--) {
    await act('办理', records(id).first())
    assert.equal(await controlInput('内容').inputValue(), name)
    await approve(name + '-' + i)
    await until(async () => await todoRows().count() === i - 1, name + '处理后待办减少')
  }
  await tab('我的已办')
  await until(async () => await records(id).count() === count + 1, name + '已办记录')
  await capture(routing, name + '-已办')
}

async function specials() {
  await draft('特殊节点', 'special')
  await add('办理节点')
  await openNode('办理节点')
  await tab('按钮配置')
  await see('自定义按钮')
  await capture(routing, '办理节点按钮配置')
  await sidebarClose()
  await add('审批节点')
  await add('路由节点')
  await openNode('路由节点')
  const target = await nodes('办理节点').getAttribute('data-node-id')
  assert(target)
  await script('路由表达式', '路由配置', "'" + target + "'", routing)
  await sidebarClose()
  await add('触发节点')
  await openNode('触发节点')
  await inspectScript('触发表达式', '触发配置', routing)
  await sidebarClose()
  await add('抄送节点')
  await openNode('抄送节点')
  for (const label of ['当前操作人', '待办标题', '异常配置']) await see(label)
  await capture(routing, '抄送节点配置')
  await sidebarClose()
  await add('延迟节点')
  await openNode('延迟节点')
  for (const type of ['分', '时', '天', '秒']) await select('延迟时间类型', type)
  await fill('延迟时间', '3')
  await capture(routing, '延迟三秒')
  await sidebarClose()
  await click('arrows-alt')
  await capture(routing, '延迟抄送触发路由转办理')
  await save()
  await closePanel()
}

async function runSpecials() {
  const log = path.join(scratch, 'server.log')
  const offset = fs.statSync(log).size
  await submit('特殊节点')
  await capture(routing, '等待延迟触发')
  await until(() => fs.readFileSync(log).subarray(offset).toString().includes('hello trigger node.'), '触发脚本输出')
  fs.writeFileSync(path.join(dir(), '触发输出.txt'), fs.readFileSync(log).subarray(offset)
    .toString().split('\n').filter(line => line.includes('hello trigger node.')).join('\n') + '\n')
  // 定时任务在客户端提交后执行。重新加载页面，等待抄送和办理记录落库。
  await p.reload()
  await tab('我的抄送')
  await see('抄送节点')
  const id = await row('抄送节点').getByRole('cell').nth(1).innerText()
  await capture(routing, '抄送列表')
  await tab('我的待办')
  await see('办理节点', row(id))
  assert.equal(await records(id).count(), 1)
  await capture(routing, '路由直接到办理')
  await act('办理', row(id))
  await approve('特殊节点')
  await see('暂无数据')
  await tab('我的已办')
  await see('办理节点', row(id))
  assert.equal(await records(id).filter({ hasText: '审批节点' }).count(), 0)
  await capture(routing, '办理已完成')
}

async function subprocess() {
  await draft('子单', 'child')
  await add('审批节点')
  await see('审批节点')
  await save()
  await closePanel()
  await edit('p-child')
  await capture(routing, '子流程导出')
  const file = await download(() => click('导出流程'))
  const data = JSON.parse(fs.readFileSync(file))
  const start = data.versions.find(v => v.current).nodes.find(n => n.type === 'START')
  const pass = start.actions.find(a => a.type === 'PASS')
  assert(pass.id)
  await closePanel()
  await draft('主单', 'parent')
  await add('审批节点')
  await add('子流程节点')
  await openNode('子流程')
  await inspectScript('结果判定脚本', '结果判定脚本', routing)
  await script('子流程表达式', '子流程配置',
    "request.toCreateRequest('p-child', 1L, '" + pass.id + "', [content:'子单'])", routing)
  for (const flagName of ['创建后并提交', '展示主流程记录', '允许重置子流程']) await flag(flagName, true)
  await see('异常配置')
  await capture(routing, '子流程及重置开关')
  await sidebarClose()
  await save()
  await closePanel()
}

async function runSubprocess() {
  await submit('主单')
  const first = todoRows().first()
  const childId = await first.getByRole('cell').nth(1).innerText()
  await act('办理', first)
  assert.equal(await controlInput('内容').inputValue(), '子单')
  await capture(routing, '子流程先收到待办')
  await approve('子单完成')
  await records(childId).waitFor({ state: 'hidden' })
  const parentId = await first.getByRole('cell').nth(1).innerText()
  assert.notEqual(parentId, childId)
  const pending = p.waitForResponse(r => new URL(r.url()).pathname === '/api/cmd/record/detail')
  await act('办理', first)
  const { data } = await (await pending).json()
  assert.equal(data.processId, parentId)
  assert.equal(data.resetSubProcess, true)
  assert.equal(await controlInput('内容').inputValue(), '主单')
  await capture(routing, '主流程汇聚后办理')
  fs.writeFileSync(path.join(dir(), '子流程重置能力.json'), JSON.stringify({
    childId, parentId, resetSubProcess: data.resetSubProcess
  }) + '\n')
  await approve('主单完成')
  await see('暂无数据')
  await tab('我的已办')
  await act('详情', row(parentId))
  await p.getByText(/主单完成/).first().waitFor()
  await capture(routing, '主流程已办')
  await click('关闭', p.getByRole('dialog'))
  await gone('流程记录')
}

async function verify() {
  await list()
  await forms()
  await tools()
  await nodeView()
  await buttons()
  await policy()
  await conditions()
  await importActions(await versionActions())
  await toggleWorkflow()
  await login('user1', '待办中心')
  await runCondition('yes')
  await runCondition('no')
  await login('admin', '流程设计')
  for (const [name, key] of [['并行', 'parallel'], ['包容', 'inclusive'], ['人工', 'manual']]) {
    await draft(name, key)
    await fork(name)
  }
  await specials()
  await subprocess()
  await login('admin', '待办中心')
  await goThrough('并行', 2)
  await goThrough('包容', 2)
  await goThrough('人工', 1)
  await runSpecials()
  await runSubprocess()
}

assert(!fs.existsSync(scratch) && !fs.existsSync(root), '请换用新的 --run-id')
fs.mkdirSync(root, { recursive: true })
const report = { runId: run, status: 'failed', results, cleaned: false }
try {
  ctl('server', 'start', '--port', values.port)
  ctl('browser', 'start')
  ctl('doctor')
  const state = JSON.parse(fs.readFileSync(path.join(scratch, 'state.json')))
  origin = state.url
  report.jar = state.jarSha256
  browser = await chromium.connectOverCDP('http://127.0.0.1:' + state.browserPort)
  p = browser.contexts()[0].pages()[0]
  p.setDefaultTimeout(10000)
  await verify()
  report.status = 'passed'
} catch (error) {
  report.error = error.message
  if (p && !p.isClosed()) await capture(section, '失败现场').catch(console.error)
  if (browser) ctl('doctor')
  throw error
} finally {
  try {
    try { await browser?.close() } finally {
      if (fs.existsSync(path.join(scratch, 'state.json'))) ctl('down')
    }
    report.cleaned = !fs.existsSync(scratch)
    assert(report.cleaned, '临时目录未清理')
    for (const { section, action } of results) {
      for (const suffix of ['.png', '.txt']) assert(fs.statSync(path.join(root, section, action + suffix)).size > 0)
    }
  } catch (error) {
    report.status = 'failed'
    report.cleanupError = error.message
    throw error
  } finally {
    fs.writeFileSync(path.join(root, 'summary.json'), JSON.stringify(report, null, 2) + '\n')
  }
}
