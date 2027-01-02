import {byId, url} from './common.js';
import {createBoard, coordinate, colorName} from './board.js';

const room = new URLSearchParams(location.search).get('room');
const validRoom = value => /^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i.test(value);
const renderBoard = createBoard();
const status = byId('statusMessage');
let etag;
let initialMisses = 0;
let polling = false;
let closed = false;
let timer;

function render(game) {
    renderBoard(game);
    byId('gameMode').textContent = game.aiMode ? '人机对战 · 电脑执白' : '同屏双人';
    const history = byId('moveHistory');
    const unknown = game.moveCount - game.history.length;
    history.replaceChildren();
    if (unknown || !game.history.length) {
        const note = document.createElement('li');
        note.textContent = unknown ? '旧存档中前 ' + unknown + ' 手无顺序记录' : '等待第一手';
        history.append(note);
    }
    game.history.forEach((point, index) => {
        const item = document.createElement('li');
        const color = game.board[point.y][point.x];
        item.textContent = (unknown + index + 1) + '. ' + colorName(color) + '　' + coordinate(point);
        history.append(item);
    });
    history.scrollTop = history.scrollHeight;
}

async function refresh() {
    clearTimeout(timer);
    if (polling || closed || document.hidden) return;
    polling = true;
    const button = byId('refreshButton');
    button.disabled = true;
    try {
        const endpoint = url('api/game-state');
        endpoint.searchParams.set('room', room);
        const response = await fetch(endpoint, {
            headers: etag ? {'If-None-Match': etag} : {},
            cache: 'no-store'
        });
        if (response.status === 404) {
            status.classList.remove('error');
            // 刚生成的链接可能比观战广播更早到达另一实例。已同步过的棋局则立即关闭。
            if (!etag && initialMisses < 2) {
                initialMisses++;
                status.textContent = '等待棋局同步…';
                return;
            }
            closed = true;
            byId('currentTurn').textContent = '观战已结束';
            byId('turnIndicator').hidden = true;
            status.textContent = '链接已关闭或过期，请向棋手索取新链接。';
            button.hidden = true;
            return;
        }
        if (response.status !== 304) {
            if (!response.ok) throw new Error();
            render(await response.json());
            etag = response.headers.get('ETag');
        }
        status.textContent = '已同步 · 仅供观战';
        status.classList.remove('error');
    } catch {
        status.textContent = '同步失败，正在重试…';
        status.classList.add('error');
    } finally {
        polling = false;
        button.disabled = false;
        if (!closed && !document.hidden) timer = setTimeout(refresh, 1500);
    }
}

if (validRoom(room)) {
    byId('spectator').hidden = false;
    byId('refreshButton').addEventListener('click', refresh);
    document.addEventListener('visibilitychange', refresh);
    refresh();
} else {
    byId('join').hidden = false;
    if (room) byId('joinError').textContent = '链接格式不正确，请检查后重试。';
    byId('joinForm').addEventListener('submit', event => {
        event.preventDefault();
        const value = byId('roomInput').value.trim();
        try {
            const id = validRoom(value) ? value : new URL(value).searchParams.get('room');
            if (!validRoom(id)) throw new Error();
            const destination = url('spectate');
            destination.searchParams.set('room', id);
            location.assign(destination);
        } catch {
            byId('joinError').textContent = '链接格式不正确，请检查后重试。';
        }
    });
}
