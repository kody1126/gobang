import {byId} from './common.js';

const size = 15;
export const coordinate = ({x, y}) => String.fromCharCode(65 + x) + (y + 1);
export const colorName = color => color === 'black' ? '黑棋' : '白棋';

export function createBoard(onMove) {
    const root = byId('chessBoard');
    const cells = [];
    const playable = typeof onMove === 'function';
    root.setAttribute('role', playable ? 'group' : 'img');
    root.classList.toggle('playable', playable);
    for (let y = 0; y < size; y++) {
        for (let x = 0; x < size; x++) {
            const cell = document.createElement(playable ? 'button' : 'div');
            cell.dataset.x = x;
            cell.dataset.y = y;
            cell.className = 'cell';
            if (x === 0) cell.dataset.row = y + 1;
            if (y === 0) cell.dataset.col = String.fromCharCode(65 + x);
            if ((x === 7 && y === 7) || ([3, 11].includes(x) && [3, 11].includes(y))) {
                cell.classList.add('star');
            }
            if (playable) {
                cell.tabIndex = x === 7 && y === 7 ? 0 : -1;
                cell.setAttribute('aria-label', coordinate({x, y}));
            }
            cells.push(cell);
            root.append(cell);
        }
    }

    // 只绑定一次。回车和空格使用原生按钮的 click，避免一手发出两次请求。
    if (playable) {
        root.addEventListener('click', event => {
            const cell = event.target.closest('.cell');
            if (cell && !cell.classList.contains('occupied')) onMove(+cell.dataset.x, +cell.dataset.y);
        });
        root.addEventListener('focusin', event => {
            if (!event.target.matches('.cell')) return;
            root.querySelector('[tabindex="0"]').tabIndex = -1;
            event.target.tabIndex = 0;
        });
        root.addEventListener('keydown', event => {
            const delta = {ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1]}[event.key];
            if (!delta) return;
            event.preventDefault();
            const x = +event.target.dataset.x + delta[0], y = +event.target.dataset.y + delta[1];
            if (x >= 0 && x < size && y >= 0 && y < size) cells[y * size + x].focus();
        });
    }

    return function render(game) {
        const last = game.history.at(-1);
        const winning = new Set(game.winningLine.map(p => p.y * size + p.x));
        root.dataset.turn = game.currentPlayer;
        root.classList.toggle('finished', game.gameOver);
        for (let i = 0; i < cells.length; i++) {
            const cell = cells[i];
            const x = i % size, y = Math.floor(i / size);
            const color = game.board[y][x];
            const isLast = x === last?.x && y === last?.y;
            const key = [color, isLast, winning.has(i), game.gameOver].join('/');
            if (cell.dataset.state === key) continue;
            cell.dataset.state = key;
            cell.classList.toggle('occupied', Boolean(color));
            cell.replaceChildren();
            if (color) {
                const piece = document.createElement('span');
                piece.className = 'piece stone ' + color;
                piece.classList.toggle('last', isLast);
                piece.classList.toggle('win', winning.has(i));
                cell.append(piece);
            }
            if (playable) {
                cell.setAttribute('aria-label', coordinate({x, y}) + ' ' + (color ? colorName(color) : '空位')
                    + (isLast ? '，最后一手' : '') + (winning.has(i) ? '，获胜连线' : ''));
                cell.setAttribute('aria-disabled', String(Boolean(color) || game.gameOver));
            }
        }
        byId('turnIndicator').className = 'stone ' + (game.winner || game.currentPlayer);
        byId('turnIndicator').hidden = game.draw;
        byId('currentTurn').textContent = game.draw ? '和棋' : game.winner
            ? colorName(game.winner) + '获胜' : colorName(game.currentPlayer) + '落子';
        byId('moveCount').textContent = '已下 ' + game.moveCount + ' 手';
        byId('lastMove').textContent = last ? '上一手 · ' + colorName(game.board[last.y][last.x])
            + ' ' + coordinate(last) : game.moveCount ? '旧存档 · 无上手记录' : '黑棋先行';
    };
}
