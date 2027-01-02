import {api, byId, confirmAction} from './common.js';

document.querySelectorAll('[data-record]').forEach(button => {
    button.addEventListener('click', async () => {
        if (!await confirmAction('删除这份存档？', '该操作无法撤销。', '删除', true)) return;
        button.disabled = true;
        try {
            await api('game/delete/' + button.dataset.record, 'DELETE');
            location.reload();
        } catch (error) {
            const status = byId('statusMessage');
            status.textContent = error.message;
            status.classList.add('error');
            button.disabled = false;
        }
    });
});

document.querySelectorAll('.delete-user').forEach(form => {
    form.addEventListener('submit', async event => {
        event.preventDefault();
        if (await confirmAction('删除此账号？', '仍有棋局存档的账号无法删除。', '删除', true)) form.submit();
    });
});
