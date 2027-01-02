export const byId = id => document.getElementById(id);
const meta = name => document.querySelector('meta[name="' + name + '"]').content;
export const url = path => new URL(meta('app-root') + path, location.origin);

export async function api(path, method = 'GET', fields) {
    const headers = {'X-Requested-With': 'XMLHttpRequest', 'Accept': 'application/json'};
    if (method !== 'GET') headers[meta('_csrf_header')] = meta('_csrf');

    let response;
    try {
        response = await fetch(url(path), {
            method, headers, cache: 'no-store',
            body: fields ? new URLSearchParams(fields) : undefined
        });
    } catch {
        throw new Error('网络连接失败，请检查网络后重试');
    }
    if (response.redirected || response.status === 401 || response.status === 403) {
        location.assign(url('login?expired'));
        const error = new Error('登录已过期，请重新登录');
        error.status = response.redirected ? 401 : response.status;
        throw error;
    }
    if (response.status === 204) return;
    const data = await response.json().catch(() => null);
    if (!response.ok || !data) {
        const error = new Error(data?.message || '操作失败，请稍后重试');
        // 收到成功状态但响应体不完整时，写入可能已经生效，需重新读取棋盘。
        if (!response.ok) error.status = response.status;
        throw error;
    }
    return data;
}

export function confirmAction(title, description, action, danger = false) {
    const dialog = byId('confirmDialog');
    byId('confirmTitle').textContent = title;
    byId('confirmText').textContent = description;
    byId('confirmButton').textContent = action;
    byId('confirmButton').classList.toggle('danger', danger);
    dialog.returnValue = 'cancel';
    dialog.showModal();
    return new Promise(resolve => {
        dialog.addEventListener('close', () => resolve(dialog.returnValue === 'ok'), {once: true});
    });
}
