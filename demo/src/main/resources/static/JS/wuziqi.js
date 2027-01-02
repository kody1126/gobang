import {api, byId, confirmAction, url} from './common.js';
import {createBoard} from './board.js';

const board = byId('chessBoard');
const modes = document.querySelectorAll('[data-mode]');
const renderBoard = createBoard(move);
let game;
let busy = false;
let savedVersion;
let savedRecordId;
let sharedRoomId;
let listRequest = 0;

function message(text, error = false) {
    byId('statusMessage').textContent = text;
    byId('statusMessage').classList.toggle('error', error);
}

function render(next) {
    game = next;
    renderBoard(game);
    modes.forEach(button => button.setAttribute('aria-pressed', String(button.dataset.mode === String(game.aiMode))));
    byId('gameMode').textContent = game.aiMode
        ? '你执黑棋，电脑执白棋。黑棋先行。'
        : '双方轮流落子，先连成五子者胜。';
    byId('resetButton').textContent = game.gameOver ? '再来一局' : '重新开局';
    byId('retry').hidden = true;
}

function setBusy(value) {
    busy = value;
    board.setAttribute('aria-busy', String(busy));
    document.querySelectorAll('.play-panel button:not(#retry), .record-buttons button').forEach(button => {
        button.disabled = busy || !game;
    });
    byId('retry').disabled = busy;
}

async function sync() {
    render(await api('game/current'));
}

async function run(action) {
    if (busy) return;
    setBusy(true);
    message('');
    try {
        await action();
    } catch (error) {
        // 请求迟到或网络中断时，不能假定服务器没有落子，更不能直接重发。
        const shouldSync = action !== sync && error.status !== 401 && error.status !== 403
            && (error.status === 409 || !error.status || error.status >= 500);
        if (shouldSync) {
            try {
                await sync();
            } catch {
                byId('retry').hidden = false;
            }
        } else if (action === sync && error.status !== 401 && error.status !== 403) {
            byId('retry').hidden = false;
        }
        message(error.message, true);
    } finally {
        setBusy(false);
    }
}

function move(x, y) {
    if (!game || game.gameOver || game.board[y][x]) return;
    run(async () => render(await api('move', 'POST', {x, y, player: game.currentPlayer, version: game.version})));
}

async function canReplace(title, label) {
    const unsaved = game.moveCount > 0 && game.version !== savedVersion;
    const sharing = sharedRoomId === game.roomId;
    if (!unsaved && !sharing) return true;
    const description = unsaved && sharing
        ? '当前进度尚未保存，继续将替换棋盘并关闭本局观战链接。'
        : unsaved ? '当前进度尚未保存，继续将替换棋盘。'
        : '继续将替换棋盘并关闭本局观战链接。';
    return confirmAction(title, description, label);
}

function reset(aiMode) {
    run(async () => {
        if (!await canReplace('开始新对局？', '开新局')) return;
        render(await api('reset', 'POST', {version: game.version, aiMode}));
        sharedRoomId = undefined;
    });
}

async function loadRecord(id) {
    if (!await canReplace('载入这盘棋？', '载入')) return;
    render(await api('game/load/' + id, 'POST', {version: game.version}));
    savedVersion = game.version;
    savedRecordId = id;
    sharedRoomId = undefined;
    message('已载入棋局');
}

async function deleteRecord(id) {
    if (!await confirmAction('删除这份存档？', '删除后无法恢复，当前棋盘不受影响。', '删除', true)) return;
    await api('game/delete/' + id, 'DELETE');
    if (id === savedRecordId) {
        savedVersion = undefined;
        savedRecordId = undefined;
    }
    message('已删除存档');
    await loadRecords();
}

function recordItem(record) {
    const item = document.createElement('div');
    item.className = 'record-item';
    const info = document.createElement('div');
    const time = document.createElement('time');
    const date = new Date(record.saveTime);
    time.dateTime = date.toISOString();
    time.textContent = date.toLocaleString('zh-CN', {dateStyle: 'short', timeStyle: 'medium', hour12: false});
    const owner = document.createElement('small');
    owner.textContent = '#' + record.id + ' · ' + (record.username || '未知用户');
    info.append(time, owner);
    const actions = document.createElement('div');
    actions.className = 'record-buttons';
    for (const [label, callback] of [['载入', loadRecord], ['删除', deleteRecord]]) {
        const button = document.createElement('button');
        button.className = 'text-btn';
        button.textContent = label;
        button.disabled = busy || !game;
        button.addEventListener('click', () => run(() => callback(record.id)));
        actions.append(button);
    }
    item.append(info, actions);
    return item;
}

async function loadRecords() {
    const request = ++listRequest;
    const list = byId('recordsList');
    try {
        const records = await api('game/records');
        if (request !== listRequest) return;
        list.replaceChildren(...records.map(recordItem));
        if (!records.length) list.textContent = '暂无存档。保存后可在这里继续对局。';
    } catch {
        if (request === listRequest) list.textContent = '存档列表加载失败，请点击刷新。';
    }
}

byId('resetButton').addEventListener('click', () => reset(game.aiMode));
modes.forEach(button => button.addEventListener('click', () => {
    const aiMode = button.dataset.mode === 'true';
    if (game.aiMode !== aiMode) reset(aiMode);
}));
byId('saveButton').addEventListener('click', () => run(async () => {
    const saved = await api('game/save', 'POST', {version: game.version});
    savedVersion = game.version;
    savedRecordId = saved.id;
    message('棋局已保存');
    await loadRecords();
}));
byId('refreshRecords').addEventListener('click', loadRecords);
byId('shareButton').addEventListener('click', () => run(async () => {
    const alreadySaved = game.version === savedVersion;
    const state = await api('game/share', 'POST', {version: game.version});
    render(state);
    if (alreadySaved) savedVersion = game.version;
    sharedRoomId = state.roomId;
    const link = url('spectate');
    link.searchParams.set('room', state.roomId);
    byId('shareLink').value = link.href;
    byId('spectateButton').href = link.href;
    byId('copyMessage').textContent = '';
    byId('shareDialog').showModal();
}));
byId('revokeLink').addEventListener('click', () => {
    byId('shareDialog').close();
    run(async () => {
        const alreadySaved = game.version === savedVersion;
        render(await api('game/unshare', 'POST', {version: game.version}));
        if (alreadySaved) savedVersion = game.version;
        sharedRoomId = undefined;
        message('已撤销观战链接，棋局可继续');
    });
});
byId('copyLink').addEventListener('click', async () => {
    const input = byId('shareLink');
    try {
        await navigator.clipboard.writeText(input.value);
        byId('copyMessage').textContent = '观战链接已复制';
    } catch {
        input.select();
        byId('copyMessage').textContent = '请手动复制选中的链接';
    }
});
byId('retry').addEventListener('click', () => run(sync));
window.addEventListener('pageshow', event => {
    if (event.persisted) run(sync);
});
run(sync);
loadRecords();
