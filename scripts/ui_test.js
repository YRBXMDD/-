/* 知阅图书借阅管理系统 - 前端界面自动化验证（Edge + playwright-core） */
const { chromium } = require('playwright-core');
const fs = require('fs');
const path = require('path');

const EDGE = process.env.ZHIYUE_EDGE_PATH || [
    'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
    'C:/Program Files/Microsoft/Edge/Application/msedge.exe'
].find(p => fs.existsSync(p));
const BASE = process.env.ZHIYUE_BASE_URL || 'http://127.0.0.1:8080';
const SHOTS = process.argv[2] || 'docs/screenshots';
const PNG_HEX = '89504e470d0a1a0a0000000d4948445200000001000000010802000000907753de0000000c49444154789c6378b2bf1d0004b5022be58763900000000049454e44ae426082';

let pass = 0, fail = 0;
const failures = [];
function check(name, cond, detail) {
    if (cond) { pass++; console.log('[PASS] ' + name); }
    else { fail++; failures.push(name + (detail ? ' -> ' + detail : '')); console.log('[FAIL] ' + name + (detail ? ' -> ' + detail : '')); }
}

(async () => {
    fs.mkdirSync(SHOTS, { recursive: true });
    const coverFile = path.join(require('os').tmpdir(), 'zhiyue-test-cover.png');
    fs.writeFileSync(coverFile, Buffer.from(PNG_HEX, 'hex'));

    const browser = await chromium.launch({ executablePath: EDGE, headless: true, args: ['--no-sandbox', '--disable-gpu'] });
    const context = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'zh-CN' });
    const page = await context.newPage();
    const consoleErrors = [];
    page.on('console', m => { if (m.type() === 'error') consoleErrors.push(m.text()); });
    page.on('pageerror', e => consoleErrors.push('PAGEERROR: ' + e.message));

    const shot = async (name) => { await page.screenshot({ path: path.join(SHOTS, name), fullPage: false }); };
    const sleep = (ms) => page.waitForTimeout(ms);

    // 1. 登录页
    await page.goto(BASE + '/', { waitUntil: 'networkidle' });
    await page.waitForSelector('#login-form');
    check('登录页正常渲染', await page.locator('.auth-hero h1').innerText().then(t => t.includes('每一本书')));
    await shot('01-login.png');

    // 2. 管理员登录
    await page.click('[data-demo][data-user="admin"]');
    await page.click('#login-submit');
    await page.waitForSelector('.stat-grid .stat-card', { timeout: 15000 });
    await sleep(500);
    check('管理员登录进入数据看板', (await page.locator('.greeting h2').innerText()).includes('余融斌'));
    check('看板 5 个指标卡片', await page.locator('.stat-grid .stat-card').count() === 5);
    check('看板渲染分类圆环图', await page.locator('.donut-box svg circle').count() >= 6);
    check('看板渲染借还趋势柱状图', await page.locator('.bars-svg rect').count() >= 6);
    check('侧边栏显示管理员菜单', await page.locator('.nav-item', { hasText: '用户管理' }).count() === 1);
    await shot('02-dashboard-admin.png');

    // 3. 图书管理页面
    await page.click('.nav-item[href="#/books"]');
    await page.waitForSelector('#bk-table table tbody tr', { timeout: 15000 });
    await sleep(300);
    check('图书列表渲染 8 行分页数据', await page.locator('#bk-table table tbody tr').count() === 8);
    check('分页组件显示总记录数', (await page.locator('#bk-pager .page-info').innerText()).includes('共'));
    await shot('03-books.png');

    // 3.1 关键词搜索
    await page.fill('#bk-kw', 'Java');
    await sleep(900);
    const kwRows = await page.locator('#bk-table table tbody tr').count();
    check('关键词搜索（Java）结果刷新', kwRows >= 1 && (await page.locator('#bk-table').innerText()).includes('Java'));
    await page.click('#bk-reset');
    await sleep(600);

    // 3.2 详情弹窗
    await page.locator('#bk-table [data-act="detail"]').first().click();
    await page.waitForSelector('.modal');
    await sleep(300);
    check('图书详情弹窗打开', (await page.locator('.modal-head h3').innerText()).includes('图书详情'));
    await shot('04-book-detail.png');
    await page.click('.modal-close');
    await sleep(200);

    // 3.3 新增图书（含封面上传）
    const ts = String(Date.now()).slice(-7);
    await page.click('#bk-add');
    await page.waitForSelector('#book-form');
    await page.fill('#bf-title', 'UI 测试图书' + ts);
    await page.fill('#bf-author', '界面测试');
    await page.fill('#bf-isbn', '978' + String(Date.now()).slice(-10));
    await page.selectOption('#bf-category', '2');
    await page.fill('#bf-price', '45.5');
    await page.fill('#bf-stock', '2');
    await page.setInputFiles('#bf-file', coverFile);
    await page.waitForSelector('#bf-preview img', { timeout: 10000 });
    check('封面上传后出现预览图', await page.locator('#bf-preview img').count() === 1);
    await shot('05-book-form.png');
    await page.click('#bf-save');
    await page.waitForSelector('.modal', { state: 'detached', timeout: 10000 });
    await sleep(700);
    await page.fill('#bk-kw', 'UI 测试图书' + ts);
    await sleep(1000);
    check('新增图书后可通过搜索找到', (await page.locator('#bk-table').innerText()).includes('UI 测试图书' + ts));
    check('新增图书展示上传的封面图片', await page.locator('#bk-table .cover img').count() >= 1);
    await shot('06-book-created.png');

    // 3.4 删除刚新增的图书
    await page.locator('#bk-table [data-act="delete"]').first().click();
    await page.waitForSelector('.modal');
    await page.click('.modal [data-act="ok"]');
    await sleep(900);
    check('删除图书后列表为空', (await page.locator('#bk-table .empty').count()) === 1);
    await page.click('#bk-reset');
    await sleep(500);

    // 4. 图书分类
    await page.click('.nav-item[href="#/categories"]');
    await page.waitForSelector('.cat-card');
    check('分类卡片渲染 6 个', await page.locator('.cat-card').count() === 6);
    await shot('07-categories.png');

    // 5. 我的借阅（管理员本人无记录）
    await page.click('.nav-item[href="#/my-borrows"]');
    await sleep(800);
    check('我的借阅页面可访问', await page.locator('#my-table').count() === 1);

    // 6. 借阅管理
    await page.click('.nav-item[href="#/borrows"]');
    await page.waitForSelector('#br-table table tbody tr', { timeout: 10000 });
    check('借阅管理列表渲染记录', await page.locator('#br-table table tbody tr').count() >= 5);
    await shot('08-borrows.png');

    // 7. 用户管理
    await page.click('.nav-item[href="#/users"]');
    await page.waitForSelector('#us-table table tbody tr', { timeout: 10000 });
    check('用户管理列表渲染用户', await page.locator('#us-table table tbody tr').count() >= 4);
    await shot('09-users.png');

    // 8. 操作日志
    await page.click('.nav-item[href="#/logs"]');
    await page.waitForSelector('#lg-table table tbody tr', { timeout: 10000 });
    check('操作日志列表渲染记录', await page.locator('#lg-table table tbody tr').count() >= 5);
    await shot('10-logs.png');
    await page.locator('#lg-table [data-act="detail"]').first().click();
    await page.waitForSelector('.modal');
    await sleep(250);
    check('日志详情弹窗包含 JSON 参数区', await page.locator('.modal .json-pre').count() === 1);
    await shot('11-log-detail.png');
    await page.click('.modal-close');
    await sleep(200);

    // 9. 个人中心
    await page.click('.nav-item[href="#/profile"]');
    await page.waitForSelector('#profile-form');
    await sleep(400);
    check('个人中心显示当前用户信息', (await page.locator('.profile-hero h2').innerText()).includes('余融斌'));
    await shot('12-profile.png');

    // 9.1 运行监控（管理员）：基于 AOP 日志的运行画像
    await page.click('.nav-item[href="#/monitor"]');
    await page.waitForSelector('.mon-card', { timeout: 10000 });
    await sleep(350);
    check('运行监控渲染 4 个指标卡', await page.locator('.mon-card').count() === 4);
    check('运行监控渲染逐小时趋势图', await page.locator('.mon-bars').count() >= 1);
    check('运行监控显示罚金收入指标', (await page.locator('.mon-card-gold').innerText()).includes('¥'));
    await shot('18-monitor.png');

    // 9.2 AI 图书助手：页面与对话区渲染（不发起大模型请求，避免外部网络依赖）
    await page.click('.nav-item[href="#/ai"]');
    await page.waitForSelector('#ai-input', { timeout: 10000 });
    await sleep(250);
    check('AI 图书助手渲染建议问题与初始对话', await page.locator('.ai-chip').count() === 4 && await page.locator('#ai-messages .ai-msg').count() >= 1);
    await shot('19-ai-assistant.png');

    // 9.3 数据大屏：全屏可视化模式
    await page.click('.nav-item[href="#/screen"]');
    await page.waitForSelector('.screen-root .sc-metric', { timeout: 10000 });
    await sleep(400);
    check('数据大屏渲染 8 项大指标', await page.locator('.screen-root .sc-metric').count() === 8);
    check('数据大屏模式隐藏侧边栏', await page.locator('#sidebar').isHidden());
    await shot('20-screen.png');
    await page.click('#sc-exit');
    await page.waitForSelector('.stat-grid .stat-card', { timeout: 10000 });
    await sleep(300);

    // 10. 退出登录 → 切换读者账号
    await page.click('#side-logout');
    await page.waitForSelector('#login-form', { timeout: 10000 });
    check('退出后返回登录页', await page.locator('#login-form').count() === 1);
    await page.click('[data-demo][data-user="reader"]');
    await page.click('#login-submit');
    await page.waitForSelector('.stat-grid .stat-card', { timeout: 15000 });
    await sleep(500);
    check('读者登录成功并进入看板', (await page.locator('.greeting h2').innerText()).includes('林小阅'));
    check('读者侧边栏不显示管理员菜单', await page.locator('.nav-item', { hasText: '用户管理' }).count() === 0);
    await shot('13-dashboard-reader.png');

    // 11. 读者：图书检索 + 借阅确认弹窗 + 取消
    await page.click('.nav-item[href="#/books"]');
    await page.waitForSelector('#bk-table table tbody tr', { timeout: 15000 });
    check('读者图书检索页面不显示新增按钮', await page.locator('#bk-add').count() === 0);
    await page.locator('#bk-table [data-act="borrow"]:not([disabled])').first().click();
    await page.waitForSelector('.modal');
    await sleep(250);
    check('点击借阅弹出确认框', (await page.locator('.modal').innerText()).includes('确认借阅'));
    await shot('14-borrow-confirm.png');
    await page.click('.modal [data-act="cancel"]');
    await sleep(200);

    // 12. 读者：我的借阅
    await page.click('.nav-item[href="#/my-borrows"]');
    await page.waitForSelector('#my-table table tbody tr', { timeout: 10000 });
    check('读者我的借阅列表渲染记录', await page.locator('#my-table table tbody tr').count() >= 1);
    await shot('15-my-borrows.png');

    // 12.1 读者缴纳逾期罚金（未配置支付宝沙箱时走本地模拟收银台）
    const payBtn = page.locator('#my-table [data-act="payfine"]').first();
    const hasPay = (await payBtn.count()) > 0;
    check('我的借阅显示“缴纳罚金”入口', hasPay);
    if (hasPay) {
        await payBtn.click();
        await page.waitForSelector('.pay-box', { timeout: 10000 });
        await sleep(250);
        check('缴费收银台弹窗展示待缴金额', (await page.locator('.pay-amount').innerText()).includes('¥'));
        await shot('21-fine-pay.png');
        const isAlipay = (await page.locator('.pay-box-alipay').count()) > 0;
        if (isAlipay) {
            const href = await page.locator('.modal [data-act="alipay-go"]').getAttribute('href');
            check('支付宝沙箱收银台弹窗携带 RSA2 签名支付链接', href.startsWith('https://openapi-sandbox.dl.alipaydev.com/gateway.do?') && href.includes('sign='));
            await page.click('.modal [data-act="cancel"]');
            await sleep(250);
        } else {
            await page.click('.modal [data-act="pay"]');
            await page.waitForSelector('.modal', { state: 'detached', timeout: 10000 });
            await sleep(900);
            check('模拟支付成功后罚金状态变为“已结清”', (await page.locator('#my-table').innerText()).includes('已结清'));
        }
    }

    // 13. 读者访问管理员路由被重定向
    await page.goto(BASE + '/#/users');
    await sleep(900);
    check('读者直接访问 #/users 被重定向到看板', await page.locator('.greeting').count() === 1);
    await shot('16-reader-redirect.png');

    // 14. 移动端布局截图（登录后看板）
    await page.setViewportSize({ width: 390, height: 844 });
    await sleep(500);
    await shot('17-mobile-dashboard.png');

    // 未登录时 /api/auth/me 返回 401 属于预期行为，浏览器会在控制台打印一条资源加载失败提示，将其排除
    const realErrors = consoleErrors.filter(e => !/status of 401/.test(e));
    check('浏览器控制台无 JS 报错', realErrors.length === 0, realErrors.slice(0, 3).join(' | '));

    await browser.close();
    console.log('\nUI 测试完成：通过 ' + pass + ' 项，失败 ' + fail + ' 项');
    if (failures.length) failures.forEach(f => console.log('  - ' + f));
    process.exit(fail ? 1 : 0);
})().catch(e => { console.error('UI TEST ERROR:', e); process.exit(2); });
