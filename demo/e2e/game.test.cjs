const { test } = require('node:test');
const assert = require('node:assert/strict');
const { spawn } = require('node:child_process');
const { once } = require('node:events');
const path = require('node:path');
const { chromium } = require('playwright');

async function startApp(t) {
    const jar = path.resolve(__dirname, '../target/demo-0.0.1-SNAPSHOT.jar');
    const app = spawn('java', [
        '-jar', jar, '--spring.profiles.active=local', '--server.port=0',
        '--server.address=127.0.0.1', '--gobang.rabbit.enabled=false', '--gobang.admin-password=',
        '--spring.datasource.url=jdbc:h2:mem:ui;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER'
    ], { stdio: ['ignore', 'pipe', 'inherit'] });
    t.after(async () => {
        if (app.exitCode === null && app.signalCode === null) {
            const stopped = once(app, 'exit');
            app.kill();
            await stopped;
        }
    });
    return new Promise((resolve, reject) => {
        let log = '';
        app.stdout.on('data', chunk => {
            log += chunk;
            const port = log.match(/Tomcat started on port (\d+)/);
            if (port) resolve('http://127.0.0.1:' + port[1]);
        });
        app.once('error', reject);
        app.once('exit', () => reject(new Error(log)));
    });
}

function cell(page, x, y) {
    return page.locator('.cell[data-x="' + x + '"][data-y="' + y + '"]');
}

async function position(page, count) {
    await page.waitForFunction(n => document.querySelectorAll('.piece').length === n
        && document.querySelector('#moveCount')?.textContent === '已下 ' + n + ' 手'
        && document.querySelector('#chessBoard')?.getAttribute('aria-busy') !== 'true', count);
}

test('真实浏览器对局、存档和只读观战', { timeout: 90000 }, async t => {
    const base = await startApp(t);
    const browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH || undefined });
    t.after(() => browser.close());
    const player = await browser.newContext();
    const page = await player.newPage();
    page.setDefaultTimeout(10000);
    const errors = [];
    page.on('pageerror', error => errors.push(error.message));
    await page.goto(base + '/register');
    await page.fill('#username', '示例棋手');
    await page.fill('#phone', '13900000001');
    await page.fill('#password', 'test-player-password');
    await page.click('button.primary');
    await page.waitForURL('**/login');
    await page.fill('#username', '示例棋手');
    await page.fill('#password', 'test-player-password');
    await page.click('button.primary');
    await position(page, 0);

    await t.test('单击只请求一次，刷新和窄屏仍可看见棋子', async () => {
        let requests = 0;
        page.on('request', request => {
            if (request.url() === base + '/move') requests++;
        });
        await cell(page, 0, 0).click();
        await position(page, 1);
        assert.equal(requests, 1);
        await page.reload();
        await position(page, 1);
        assert.equal(await page.innerText('#currentTurn'), '白棋落子');
        for (const width of [375, 1280]) {
            await page.setViewportSize({ width, height: 800 });
            const rect = await page.locator('.piece').boundingBox();
            assert.ok(rect.width > 15 && rect.height > 15);
            assert.equal(await page.evaluate(() => document.documentElement.scrollWidth), width);
        }
    });

    await t.test('胜后锁盘，保存和载入终局', async () => {
        const moves = [[0, 1], [1, 0], [1, 1], [2, 0], [2, 1], [3, 0], [3, 1], [4, 0]];
        let count = 1;
        for (const [x, y] of moves) {
            await cell(page, x, y).click();
            await position(page, ++count);
        }
        assert.equal(await page.innerText('#currentTurn'), '黑棋获胜');
        assert.ok(await cell(page, 7, 7).isDisabled());
        assert.equal(await page.locator('.piece.win').count(), 5);
        await page.click('#saveButton');
        await page.waitForSelector('.record-item');
        await page.click('#resetButton');
        await position(page, 0);
        await page.getByText('载入', { exact: true }).click();
        await position(page, 9);
        assert.equal(await page.innerText('#currentTurn'), '黑棋获胜');
    });

    await t.test('键盘落子、人机回复、跨标签页冲突与匿名观战', async () => {
        await page.click('#aiMode');
        await position(page, 0);
        const stale = await player.newPage();
        await stale.goto(base + '/startgame');
        await position(stale, 0);
        await page.click('#shareButton');
        await page.waitForSelector('#shareDialog[open]');
        const guest = await browser.newPage();
        guest.on('pageerror', error => errors.push(error.message));
        await guest.goto(await page.inputValue('#shareLink'));
        await position(guest, 0);
        await page.keyboard.press('Escape');
        await cell(page, 7, 7).focus();
        await page.keyboard.press('ArrowRight');
        await page.keyboard.press('Enter');
        await position(page, 2);
        assert.equal(await cell(page, 8, 7).locator('.piece.black').count(), 1);
        await position(guest, 2);
        assert.equal(await guest.locator('#moveHistory li').count(), 2);
        await cell(stale, 1, 1).click();
        await position(stale, 2);
        assert.match(await stale.innerText('#statusMessage'), /更新/);
        await page.click('#resetButton');
        await page.click('#confirmButton');
        await position(page, 0);
        await guest.getByText('观战已结束').waitFor();
    });
    await t.test('观战消息晚到仍可加入，撤销链接保留进度并允许重新邀请', async () => {
        await cell(page, 7, 7).click();
        await position(page, 2);
        await page.click('#shareButton');
        await page.waitForSelector('#shareDialog[open]');
        const first = await page.inputValue('#shareLink');
        const guest = await browser.newPage();
        guest.setDefaultTimeout(6000);
        guest.on('pageerror', error => errors.push(error.message));
        // 模拟观众先抵达另一实例，第一条广播仍在途中。
        await guest.route('**/api/game-state?*', route => route.fulfill({status: 404}), {times: 1});
        await guest.goto(first);
        await position(guest, 2);
        await page.click('#revokeLink');
        await page.getByText(/已撤销观战链接/).waitFor();
        await position(page, 2);
        await guest.getByText('观战已结束').waitFor();
        await page.click('#shareButton');
        await page.waitForSelector('#shareDialog[open]');
        const second = await page.inputValue('#shareLink');
        assert.notEqual(first, second);
        await page.keyboard.press('Escape');
        await guest.goto(second);
        await position(guest, 2);
        await cell(page, 1, 2).click();
        await position(guest, 4);
    });
    assert.deepEqual(errors, []);
});
