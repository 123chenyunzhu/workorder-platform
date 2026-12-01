#!/usr/bin/env node
/**
 * 只读冒烟：拿真实 HTTP 请求打一遍线上接口，确认九项硬需求的关键契约还在。
 *
 * 为什么是"只读"：这是一条会在生产库上反复跑的检查，写操作会往演示数据里堆垃圾。
 * 所以它只登录、只查询、只导出，不建单、不流转、不指派——写入路径由 MockMvc/JUnit 覆盖。
 *
 * 用法：
 *   node scripts/smoke.mjs                        # 默认打 http://localhost:8080
 *   BASE_URL=https://xxx.up.railway.app node scripts/smoke.mjs
 *
 * 退出码：0 全通过；1 有失败项。失败信息里带 traceId，可直接去后台日志按 traceId 定位。
 */

const BASE = (process.env.BASE_URL ?? 'http://localhost:8080').replace(/\/+$/, '');
const TIMEOUT_MS = Number(process.env.SMOKE_TIMEOUT_MS ?? 20_000);
const COLDSTART_RETRIES = Number(process.env.SMOKE_COLDSTART_RETRIES ?? 8);
const COLDSTART_DELAY_MS = Number(process.env.SMOKE_COLDSTART_DELAY_MS ?? 5_000);

const ACCOUNTS = {
  admin: [process.env.SMOKE_ADMIN_USER ?? 'admin', process.env.SMOKE_ADMIN_PASS ?? 'Admin@123'],
  employee1: [process.env.SMOKE_EMP1_USER ?? 'employee1', process.env.SMOKE_EMP1_PASS ?? 'Emp@123'],
  employee2: [process.env.SMOKE_EMP2_USER ?? 'employee2', process.env.SMOKE_EMP2_PASS ?? 'Emp@123'],
};

class SmokeError extends Error {}

function expect(condition, message) {
  if (!condition) throw new SmokeError(message);
}

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

/** 一次请求，返回 { status, headers, json, buffer }；4xx/5xx 不抛，交给断言判断。 */
async function request(path, { method = 'GET', token, body, raw = false } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';

  const response = await fetch(BASE + path, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
    signal: AbortSignal.timeout(TIMEOUT_MS),
  });

  const buffer = Buffer.from(await response.arrayBuffer());
  const contentType = response.headers.get('content-type') ?? '';
  // actuator 的健康检查回的是 application/vnd.spring-boot.actuator.v3+json，所以只匹配 json 字样
  const json = !raw && contentType.includes('json')
    ? JSON.parse(buffer.toString('utf8'))
    : null;

  return { status: response.status, headers: response.headers, json, buffer };
}

/** 从统一返回体里挑出错因，带上 traceId，让失败信息可以直接拿去查日志。 */
function describeFailure(result, expectation) {
  const body = result.json
    ? `code=${result.json.code} message=${result.json.message}`
    : `body=${result.buffer.toString('utf8').slice(0, 120)}`;
  const traceId = result.json?.traceId ? ` traceId=${result.json.traceId}` : '';
  return `${expectation}，实际 ${result.status}（${body}）${traceId}`;
}

async function login([username, password]) {
  const result = await request('/api/auth/login', {
    method: 'POST',
    body: { username, password },
  });
  expect(result.status === 200 && result.json?.code === 0, describeFailure(result, `登录 ${username} 期望 200`));
  expect(result.json.data?.token, `登录 ${username} 没有返回 token`);
  return result.json.data;
}

const cases = [];
const check = (name, fn) => cases.push({ name, fn });

// ── 可用性 ────────────────────────────────────────────────────────────────
check('health 健康检查', async () => {
  // 免费实例会冷启动，链路也可能偶发重置，所以这一条自带重试；其余用例失败就是真失败。
  let result;
  let lastError;
  for (let attempt = 1; attempt <= COLDSTART_RETRIES; attempt += 1) {
    try {
      result = await request('/actuator/health');
      lastError = undefined;
      if (result.status === 200 && result.json?.status === 'UP') {
        return attempt === 1 ? 'UP' : `UP（第 ${attempt} 次才通，冷启动或链路抖动）`;
      }
    } catch (error) {
      lastError = error;
    }
    if (attempt < COLDSTART_RETRIES) await sleep(COLDSTART_DELAY_MS);
  }
  if (result) throw new SmokeError(describeFailure(result, '健康检查期望 200 UP'));
  throw new SmokeError(`健康检查连不上 ${BASE}（${COLDSTART_RETRIES} 次重试后仍失败：${lastError?.cause?.code ?? lastError?.message}）`);
});

check('前端入口可访问', async () => {
  const result = await request('/', { raw: true });
  expect(result.status === 200, describeFailure(result, 'GET / 期望 200'));
  const html = result.buffer.toString('utf8');
  expect(html.includes('id="app"'), 'GET / 返回的不是 SPA 首页（没找到 #app）');
  return `${result.buffer.length} B`;
});

// ── 认证与鉴权 ────────────────────────────────────────────────────────────
check('未登录被拦', async () => {
  const result = await request('/api/tickets');
  expect(result.status === 401 && result.json?.code === 40100, describeFailure(result, '无 token 期望 401/40100'));
  return '401 / 40100';
});

check('错误密码被拒', async () => {
  const result = await request('/api/auth/login', {
    method: 'POST',
    body: { username: 'admin', password: 'definitely-wrong' },
  });
  expect(result.status === 401 && result.json?.code === 40101, describeFailure(result, '错误密码期望 401/40101'));
  return '401 / 40101';
});

check('管理员登录 + /me 一致', async () => {
  const session = await login(ACCOUNTS.admin);
  const me = await request('/api/auth/me', { token: session.token });
  expect(me.status === 200 && me.json?.code === 0, describeFailure(me, '/api/auth/me 期望 200'));
  expect(me.json.data.username === ACCOUNTS.admin[0], `me 返回的用户名是 ${me.json.data.username}`);
  expect(me.json.data.role === 'ADMIN', `me 返回的角色是 ${me.json.data.role}`);
  return `${me.json.data.username} / ADMIN`;
});

// ── 列表：分页、排序、筛选、参数校验 ──────────────────────────────────────
check('列表分页与排序', async () => {
  const session = await login(ACCOUNTS.admin);
  const result = await request('/api/tickets?page=1&size=3', { token: session.token });
  expect(result.status === 200 && result.json?.code === 0, describeFailure(result, '列表期望 200'));
  const page = result.json.data;
  expect(page.size === 3, `返回的 size 是 ${page.size}`);
  expect(page.records.length <= 3, `一页返回了 ${page.records.length} 条`);
  for (let i = 1; i < page.records.length; i += 1) {
    expect(
      page.records[i - 1].createdAt >= page.records[i].createdAt,
      `第 ${i} 条早于前一条，默认排序不是 createdAt desc`,
    );
  }
  const first = page.records[0];
  expect(/^WO-\d{8}-\d{4}$/.test(first.ticketNo ?? ''), `工单号格式不对：${first.ticketNo}`);
  expect(first.statusLabel, '列表项缺 statusLabel（前端标签靠它显示中文）');
  return `total=${page.total} size=${page.size}`;
});

check('分页上限 100', async () => {
  const session = await login(ACCOUNTS.admin);
  const result = await request('/api/tickets?size=5000', { token: session.token });
  expect(result.status === 400 && result.json?.code === 40000, describeFailure(result, 'size=5000 期望 400/40000'));
  expect(result.json.message.includes('100'), `报错没提到上限：${result.json.message}`);
  return result.json.message;
});

check('排序字段走白名单', async () => {
  const session = await login(ACCOUNTS.admin);
  const result = await request(`/api/tickets?sortBy=${encodeURIComponent('id;drop')}`, { token: session.token });
  expect(result.status === 400 && result.json?.code === 40000, describeFailure(result, '非法 sortBy 期望 400'));
  return result.json.message;
});

check('枚举取值被校验', async () => {
  const session = await login(ACCOUNTS.admin);
  const result = await request('/api/tickets?status=NOPE', { token: session.token });
  expect(result.status === 400 && result.json?.code === 40000, describeFailure(result, 'status=NOPE 期望 400'));
  return result.json.message;
});

check('关键词筛选真的生效', async () => {
  const session = await login(ACCOUNTS.admin);
  const keyword = '打印机';
  const result = await request(`/api/tickets?keyword=${encodeURIComponent(keyword)}&size=50`, { token: session.token });
  expect(result.status === 200 && result.json?.code === 0, describeFailure(result, '关键词查询期望 200'));
  const records = result.json.data.records;
  expect(records.length > 0, `关键词「${keyword}」一条都没查到，演示数据可能被清空`);
  for (const record of records) {
    const haystack = `${record.title} ${record.ticketNo}`;
    expect(haystack.includes(keyword), `筛选结果里混进了不含关键词的工单：${record.ticketNo} ${record.title}`);
  }
  return `${records.length} 条命中`;
});

// ── 详情与数据边界 ────────────────────────────────────────────────────────
check('详情带时间线与可执行动作', async () => {
  const session = await login(ACCOUNTS.admin);
  const list = await request('/api/tickets?size=1', { token: session.token });
  const summary = list.json.data.records[0];
  const detail = await request(`/api/tickets/${summary.id}`, { token: session.token });
  expect(detail.status === 200 && detail.json?.code === 0, describeFailure(detail, `详情 ${summary.id} 期望 200`));
  const data = detail.json.data;
  expect(data.summary.id === summary.id, `详情返回的 id 是 ${data.summary.id}`);
  expect(Array.isArray(data.activities) && data.activities.length > 0, '详情没有时间线');
  expect(data.activities.every((a) => a.type && a.typeLabel), '时间线节点缺 typeLabel');
  expect(Array.isArray(data.allowedActions), '详情缺 allowedActions（前端按钮靠它渲染）');
  expect(typeof data.version === 'number', `version 不是数字：${data.version}`);
  return `#${data.summary.ticketNo} 时间线 ${data.activities.length} 条，可执行 ${data.allowedActions.length} 个`;
});

check('不存在的工单返回 404', async () => {
  const session = await login(ACCOUNTS.admin);
  const result = await request('/api/tickets/999999', { token: session.token });
  expect(result.status === 404 && result.json?.code === 40400, describeFailure(result, '不存在工单期望 404'));
  return '404 / 40400';
});

check('报单人只能看到自己的工单', async () => {
  const session = await login(ACCOUNTS.employee1);
  const result = await request('/api/tickets?size=100', { token: session.token });
  expect(result.status === 200 && result.json?.code === 0, describeFailure(result, '报单人列表期望 200'));
  const records = result.json.data.records;
  expect(records.length > 0, '报单人一条工单都看不到');
  const leaked = records.filter((r) => r.requesterId !== session.user.id);
  expect(leaked.length === 0, `越权：看到 ${leaked.length} 条别人的工单，例如 ${leaked[0]?.ticketNo}`);
  return `${records.length} 条，均属本人`;
});

check('报单人看别人的单被拒', async () => {
  const admin = await login(ACCOUNTS.admin);
  const others = await request('/api/tickets?size=100', { token: admin.token });
  const employee = await login(ACCOUNTS.employee1);
  const foreign = others.json.data.records.find((r) => r.requesterId !== employee.user.id);
  expect(foreign, '找不到属于别人的工单，无法验证越权');
  const result = await request(`/api/tickets/${foreign.id}`, { token: employee.token });
  expect(result.status === 403 && result.json?.code === 40300, describeFailure(result, `越权访问 ${foreign.ticketNo} 期望 403`));
  return `${foreign.ticketNo} → 403`;
});

check('报单人进不了用户管理', async () => {
  const session = await login(ACCOUNTS.employee1);
  const result = await request('/api/users', { token: session.token });
  expect(result.status === 403, describeFailure(result, '报单人访问 /api/users 期望 403'));
  return '403';
});

// ── 导出 ──────────────────────────────────────────────────────────────────
check('导出返回真正的 xlsx', async () => {
  const session = await login(ACCOUNTS.admin);
  const result = await request('/api/tickets/export?status=CLOSED', { token: session.token, raw: true });
  expect(result.status === 200, describeFailure(result, '导出期望 200'));
  const contentType = result.headers.get('content-type') ?? '';
  expect(contentType.includes('spreadsheetml'), `Content-Type 不对：${contentType}`);
  const disposition = result.headers.get('content-disposition') ?? '';
  expect(disposition.includes('filename'), '缺少 Content-Disposition 文件名');
  // xlsx 是 zip，头四字节固定是 PK\x03\x04；只判长度会把 HTML 错误页当成成功
  expect(result.buffer.subarray(0, 4).equals(Buffer.from([0x50, 0x4b, 0x03, 0x04])), '导出的不是 zip 容器，不是合法 xlsx');
  expect(result.buffer.length > 4_000, `导出文件只有 ${result.buffer.length} B，像是空表`);
  return `${result.buffer.length} B xlsx`;
});

// ── 跑 ────────────────────────────────────────────────────────────────────
async function main() {
  const only = process.argv.slice(2).filter((arg) => !arg.startsWith('-'));
  const selected = only.length === 0 ? cases : cases.filter((c) => only.some((k) => c.name.includes(k)));
  if (selected.length === 0) {
    console.error(`没有匹配的用例。可用：\n${cases.map((c) => `  - ${c.name}`).join('\n')}`);
    process.exit(1);
  }

  console.log(`冒烟目标：${BASE}\n用例 ${selected.length} 条\n`);
  const started = Date.now();
  const failures = [];

  for (const item of selected) {
    const caseStarted = Date.now();
    try {
      const detail = await item.fn();
      const cost = String(Date.now() - caseStarted).padStart(5);
      console.log(`  PASS  ${cost}ms  ${item.name}${detail ? ` — ${detail}` : ''}`);
    } catch (error) {
      const cost = String(Date.now() - caseStarted).padStart(5);
      const reason = error instanceof SmokeError ? error.message : `${error.name}: ${error.message}`;
      console.log(`  FAIL  ${cost}ms  ${item.name}\n        ${reason}`);
      failures.push({ name: item.name, reason });
    }
  }

  const seconds = ((Date.now() - started) / 1000).toFixed(1);
  console.log(`\n通过 ${selected.length - failures.length} / ${selected.length}，用时 ${seconds}s`);
  if (failures.length > 0) {
    console.log('\n失败项：');
    for (const failure of failures) console.log(`  - ${failure.name}：${failure.reason}`);
    process.exit(1);
  }
}

main().catch((error) => {
  console.error(`冒烟脚本自身出错：${error.stack ?? error.message}`);
  process.exit(1);
});
