(() => {
    'use strict';

    const state = {
        username: '',
        csrfToken: '',
        votes: [],
        filter: 'all',
        currentVote: null,
        editor: null,
        activeField: null
    };

    const view = document.getElementById('view');
    const nav = document.getElementById('nav');
    const userLabel = document.getElementById('userLabel');
    const logoutBtn = document.getElementById('logoutBtn');
    const modalRoot = document.getElementById('modalRoot');
    const toastRoot = document.getElementById('toastRoot');

    const $ = (selector, root = document) => root.querySelector(selector);
    const $$ = (selector, root = document) => Array.from(root.querySelectorAll(selector));

    function escapeHtml(value) {
        return String(value ?? '').replace(/[&<>"']/g, ch => ({
            '&': '&amp;',
            '<': '&lt;',
            '>': '&gt;',
            '"': '&quot;',
            "'": '&#39;'
        }[ch]));
    }

    const MC_COLORS = {
        '0': '#000000',
        '1': '#0000aa',
        '2': '#00aa00',
        '3': '#00aaaa',
        '4': '#aa0000',
        '5': '#aa00aa',
        '6': '#ffaa00',
        '7': '#aaaaaa',
        '8': '#555555',
        '9': '#5555ff',
        'a': '#55ff55',
        'b': '#55ffff',
        'c': '#ff5555',
        'd': '#ff55ff',
        'e': '#ffff55',
        'f': '#ffffff'
    };

    const MC_COLOR_NAMES = {
        '0': '黑色',
        '1': '深蓝色',
        '2': '深绿色',
        '3': '深青色',
        '4': '深红色',
        '5': '深紫色',
        '6': '金色',
        '7': '灰色',
        '8': '深灰色',
        '9': '蓝色',
        'a': '绿色',
        'b': '青色',
        'c': '红色',
        'd': '粉色',
        'e': '黄色',
        'f': '白色'
    };

    const MC_FORMATS = [
        ['l', '粗体', 'B'],
        ['o', '斜体', 'I'],
        ['n', '下划线', 'U'],
        ['m', '删除线', 'S'],
        ['k', '乱码', '?'],
        ['r', '重置', 'R']
    ];

    const MC_MAGIC_CHARS = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789#$%&?@';

    function scramble(value) {
        return Array.from(value).map(ch => {
            if (ch === ' ' || ch === '\n' || ch === '\t') {
                return ch;
            }
            return MC_MAGIC_CHARS[Math.floor(Math.random() * MC_MAGIC_CHARS.length)];
        }).join('');
    }

    function formatMinecraft(value, useColor, defaultColor = '#e8eaed') {
        const raw = String(value ?? '');
        if (!useColor) {
            return escapeHtml(raw);
        }
        let color = defaultColor;
        let bold = false;
        let italic = false;
        let underline = false;
        let strike = false;
        let magic = false;
        let buffer = '';
        let output = '';

        const flush = () => {
            if (!buffer) {
                return;
            }
            const text = escapeHtml(magic ? scramble(buffer) : buffer);
            const styles = [`color:${color}`];
            if (bold) {
                styles.push('font-weight:700');
            }
            if (italic) {
                styles.push('font-style:italic');
            }
            const decorations = [];
            if (underline) {
                decorations.push('underline');
            }
            if (strike) {
                decorations.push('line-through');
            }
            if (decorations.length) {
                styles.push(`text-decoration:${decorations.join(' ')}`);
            }
            output += `<span style="${styles.join(';')}">${text}</span>`;
            buffer = '';
        };

        for (let i = 0; i < raw.length; i++) {
            const ch = raw[i];
            if (ch === '&' && i + 1 < raw.length) {
                const code = raw[i + 1].toLowerCase();
                if (MC_COLORS[code] || 'klmnor'.includes(code)) {
                    flush();
                    if (MC_COLORS[code]) {
                        color = MC_COLORS[code];
                        bold = false;
                        italic = false;
                        underline = false;
                        strike = false;
                        magic = false;
                    } else if (code === 'r') {
                        color = '#ffffff';
                        bold = false;
                        italic = false;
                        underline = false;
                        strike = false;
                        magic = false;
                    } else if (code === 'l') {
                        bold = true;
                    } else if (code === 'o') {
                        italic = true;
                    } else if (code === 'n') {
                        underline = true;
                    } else if (code === 'm') {
                        strike = true;
                    } else if (code === 'k') {
                        magic = true;
                    }
                    i++;
                    continue;
                }
            }
            buffer += ch;
        }
        flush();
        return output;
    }

    function formatVoteText(value, colorCodes, defaultColor = '#e8eaed') {
        return formatMinecraft(value, Boolean(colorCodes), defaultColor);
    }

    function colorSwatchesHtml() {
        return Object.entries(MC_COLORS).map(([code, color]) => `
            <button type="button" class="color-swatch" data-code="&${code}"
                    style="--swatch:${color}"
                    title="${MC_COLOR_NAMES[code]} (&${code})"
                    aria-label="${MC_COLOR_NAMES[code]}"></button>`).join('');
    }

    function colorFormatsHtml() {
        return MC_FORMATS.map(([code, label, icon]) => `
            <button type="button" class="color-format-btn" data-code="&${code}"
                    title="${label} (&${code})">${icon} ${label}</button>`).join('');
    }

    function fmtDate(ms) {
        if (ms === null || ms === undefined) {
            return '—';
        }
        return new Date(ms).toLocaleString('zh-CN', {
            year: 'numeric',
            month: '2-digit',
            day: '2-digit',
            hour: '2-digit',
            minute: '2-digit',
            hour12: false
        });
    }

    function toLocalInput(ms) {
        const date = new Date(ms);
        const pad = value => String(value).padStart(2, '0');
        return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
    }

    function fromLocalInput(value) {
        return new Date(value).getTime();
    }

    function typeLabel(type) {
        if (type === 'MULTI') {
            return '多选';
        }
        if (type === 'RED_BLUE') {
            return '红蓝方';
        }
        return '单选';
    }

    function statusLabel(status) {
        if (status === 'ACTIVE') {
            return '进行中';
        }
        if (status === 'CLOSED') {
            return '已结束';
        }
        return '草稿';
    }

    function statusChip(status) {
        const cls = status === 'ACTIVE' ? 'chip-active' : status === 'CLOSED' ? 'chip-closed' : 'chip-draft';
        return `<span class="chip ${cls}">${statusLabel(status)}</span>`;
    }

    function toast(message, kind = 'info') {
        const element = document.createElement('div');
        element.className = `toast toast-${kind}`;
        element.textContent = message;
        toastRoot.appendChild(element);
        setTimeout(() => {
            element.classList.add('toast-hide');
            setTimeout(() => element.remove(), 220);
        }, 3200);
    }

    async function api(path, options = {}) {
        const method = (options.method || 'GET').toUpperCase();
        const headers = Object.assign({}, options.headers || {});
        if (options.body !== undefined && !(options.body instanceof FormData)) {
            headers['Content-Type'] = 'application/json';
        }
        if (state.csrfToken && method !== 'GET' && method !== 'HEAD') {
            headers['X-CSRF-Token'] = state.csrfToken;
        }

        const response = await fetch(path, {
            method,
            headers,
            credentials: 'same-origin',
            body: options.body === undefined
                ? undefined
                : (typeof options.body === 'string' ? options.body : JSON.stringify(options.body))
        });

        const contentType = response.headers.get('content-type') || '';
        let data = null;
        if (response.status !== 204) {
            if (contentType.includes('application/json')) {
                data = await response.json().catch(() => null);
            } else {
                data = await response.text().catch(() => null);
            }
        }

        if (!response.ok) {
            const error = new Error((data && data.error) || `请求失败 (${response.status})`);
            error.status = response.status;
            if (response.status === 401 && options.authRedirect !== false) {
                location.href = '/login';
            }
            throw error;
        }
        return data;
    }

    function barrierIcon() {
        return '<svg class="barrier-icon" viewBox="0 0 24 24" width="16" height="16" aria-hidden="true">'
            + '<circle cx="12" cy="12" r="9" fill="none" stroke="currentColor" stroke-width="2.2"></circle>'
            + '<path d="M5.8 5.8l12.4 12.4" stroke="currentColor" stroke-width="2.2"></path>'
            + '</svg>';
    }

    let activeModal = null;

    function openModal({ title, content, actions = [], dismissible = true }) {
        closeModal();
        const backdrop = document.createElement('div');
        backdrop.className = 'modal-backdrop';

        const modal = document.createElement('div');
        modal.className = 'modal';
        modal.setAttribute('role', 'dialog');
        modal.setAttribute('aria-modal', 'true');

        const head = document.createElement('div');
        head.className = 'modal-head';
        const heading = document.createElement('h2');
        heading.className = 'modal-title';
        heading.textContent = title;
        head.append(heading);

        const body = document.createElement('div');
        body.className = 'modal-body';
        if (content instanceof Node) {
            body.appendChild(content);
        } else {
            body.innerHTML = content;
        }

        modal.append(head, body);

        const footer = document.createElement('div');
        footer.className = 'modal-actions';
        const bottomClose = document.createElement('button');
        bottomClose.type = 'button';
        bottomClose.className = 'btn btn-ghost modal-close-bottom';
        bottomClose.innerHTML = `${barrierIcon()}<span>关闭</span>`;
        bottomClose.addEventListener('click', closeModal);
        footer.appendChild(bottomClose);

        actions.forEach(action => {
            const button = document.createElement('button');
            button.type = 'button';
            button.className = `btn ${action.className || 'btn-tonal'}`;
            if (action.label === '取消') {
                button.innerHTML = `${barrierIcon()}<span>${escapeHtml(action.label)}</span>`;
            } else {
                button.textContent = action.label;
            }
            button.addEventListener('click', async () => {
                if (!action.onClick) {
                    if (action.closeOnSuccess !== false) {
                        closeModal();
                    }
                    return;
                }
                button.disabled = true;
                const original = button.textContent;
                button.textContent = '处理中…';
                try {
                    await action.onClick();
                    if (action.closeOnSuccess !== false) {
                        closeModal();
                    }
                } catch (error) {
                    toast(error.message || '操作失败', 'error');
                    button.disabled = false;
                    button.textContent = original;
                }
            });
            footer.appendChild(button);
        });
        modal.appendChild(footer);

        backdrop.appendChild(modal);
        modalRoot.appendChild(backdrop);

        const keyHandler = event => {
            if (event.key === 'Escape' && dismissible) {
                closeModal();
            }
        };
        document.addEventListener('keydown', keyHandler);
        document.body.classList.add('modal-open');

        const dismiss = () => {
            if (dismissible) {
                closeModal();
            }
        };
        backdrop.addEventListener('click', event => {
            if (event.target === backdrop) {
                dismiss();
            }
        });

        activeModal = { keyHandler };
        setTimeout(() => {
            const focusable = modal.querySelector('input, textarea, button');
            if (focusable) {
                focusable.focus();
            }
        }, 0);
        return modal;
    }

    function closeModal() {
        if (activeModal) {
            document.removeEventListener('keydown', activeModal.keyHandler);
            activeModal = null;
        }
        modalRoot.innerHTML = '';
        document.body.classList.remove('modal-open');
    }

    function confirmModal({ title, message, confirmLabel = '确定', danger = false, onConfirm }) {
        openModal({
            title,
            content: `<p class="modal-message">${escapeHtml(message)}</p>`,
            actions: [
                { label: '取消', className: 'btn-ghost' },
                {
                    label: confirmLabel,
                    className: danger ? 'btn-danger' : 'btn-primary',
                    onClick: async () => {
                        await onConfirm();
                    }
                }
            ]
        });
    }

    function showLoading() {
        view.innerHTML = '<div class="loading"><span class="spinner"></span>加载中…</div>';
    }

    function showError(message) {
        view.innerHTML = `
            <div class="card error-card">
                <div class="error-title">加载失败</div>
                <p class="error-message">${escapeHtml(message)}</p>
                <button class="btn btn-tonal" id="retryButton" type="button">重试</button>
            </div>`;
        const retry = document.getElementById('retryButton');
        if (retry) {
            retry.addEventListener('click', route);
        }
    }

    function setNav(routeName) {
        $$('#nav a').forEach(link => {
            link.classList.toggle('active', link.dataset.route === routeName);
        });
    }

    function route() {
        closeModal();
        const hash = location.hash || '#/overview';
        const path = hash.replace(/^#/, '');
        let routeName = 'overview';
        let detailId = null;

        const editMatch = path.match(/^\/votes\/(\d+)\/edit$/);
        const detailMatch = path.match(/^\/votes\/(\d+)$/);
        if (path === '/votes/new') {
            routeName = 'new';
        } else if (path === '/votes') {
            routeName = 'votes';
        } else if (path === '/optouts') {
            routeName = 'optouts';
        } else if (path === '/overview' || path === '' || path === '/') {
            routeName = 'overview';
        } else if (editMatch) {
            routeName = 'edit';
            detailId = Number(editMatch[1]);
        } else if (detailMatch) {
            routeName = 'detail';
            detailId = Number(detailMatch[1]);
        } else {
            location.hash = '#/overview';
            return;
        }

        setNav(routeName === 'detail' || routeName === 'edit' ? 'votes' : routeName);
        window.scrollTo(0, 0);

        if (routeName === 'overview') {
            renderOverview();
        } else if (routeName === 'votes') {
            renderVotes();
        } else if (routeName === 'new') {
            renderNewVote();
        } else if (routeName === 'edit') {
            renderEditVote(detailId);
        } else if (routeName === 'detail') {
            renderDetail(detailId);
        } else if (routeName === 'optouts') {
            renderOptOuts();
        }
    }

    async function renderOverview() {
        showLoading();
        try {
            const data = await api('/api/overview');
            view.innerHTML = `
                <div class="page-head">
                    <div>
                        <h1>概览</h1>
                        <p class="muted">投票运行情况和最近活动</p>
                    </div>
                    <div class="page-actions">
                        <a class="btn btn-primary" href="#/votes/new">新建投票</a>
                    </div>
                </div>
                <div class="stat-grid">
                    <div class="stat-card">
                        <div class="stat-label">投票总数</div>
                        <div class="stat-value">${data.totalVotes}</div>
                        <div class="stat-hint">草稿 ${data.draftVotes}</div>
                    </div>
                    <div class="stat-card">
                        <div class="stat-label">进行中</div>
                        <div class="stat-value">${data.activeVotes}</div>
                        <div class="stat-hint">已结束 ${data.closedVotes}</div>
                    </div>
                    <div class="stat-card">
                        <div class="stat-label">参与人次</div>
                        <div class="stat-value">${data.totalBallots}</div>
                        <div class="stat-hint">全部投票累计</div>
                    </div>
                    <div class="stat-card">
                        <div class="stat-label">永久关闭</div>
                        <div class="stat-value">${data.totalOptOuts}</div>
                        <div class="stat-hint">已知玩家 ${data.knownPlayers}</div>
                    </div>
                </div>
                <section class="card">
                    <div class="card-head">
                        <h2>最近投票</h2>
                        <a href="#/votes">查看全部</a>
                    </div>
                    ${recentTable(data.recentVotes)}
                </section>`;
        } catch (error) {
            showError(error.message);
        }
    }

    function recentTable(votes) {
        if (!votes || votes.length === 0) {
            return '<div class="empty"><div class="empty-title">还没有投票</div><div>点击右上角“新建投票”开始。</div></div>';
        }
        return `
            <div class="table-wrap">
                <table>
                    <thead>
                    <tr>
                        <th>标题</th>
                        <th>类型</th>
                        <th>状态</th>
                        <th>参与</th>
                        <th>时间</th>
                    </tr>
                    </thead>
                    <tbody>
                    ${votes.map(vote => `
                        <tr>
                            <td><a class="title-link" href="#/votes/${vote.id}">${formatVoteText(vote.title, vote.colorCodes, '#e8eaed')}</a></td>
                            <td class="muted">${typeLabel(vote.type)}</td>
                            <td>${statusChip(vote.status)}</td>
                            <td>${vote.participants}</td>
                            <td class="muted">${vote.status === 'CLOSED' ? fmtDate(vote.closedAt) : (vote.endAt ? '截止 ' + fmtDate(vote.endAt) : '无截止')}</td>
                        </tr>`).join('')}
                    </tbody>
                </table>
            </div>`;
    }

    async function renderVotes() {
        showLoading();
        try {
            const query = state.filter === 'all' ? 'all' : state.filter;
            const data = await api(`/api/votes?status=${encodeURIComponent(query)}`);
            state.votes = data.votes || [];
            view.innerHTML = `
                <div class="page-head">
                    <div>
                        <h1>投票管理</h1>
                        <p class="muted">创建、发布、结束和查看历史投票</p>
                    </div>
                    <div class="page-actions">
                        <a class="btn btn-primary" href="#/votes/new">新建投票</a>
                    </div>
                </div>
                <div class="filters">
                    ${[
                        ['all', '全部'],
                        ['active', '进行中'],
                        ['draft', '草稿'],
                        ['closed', '已结束']
                    ].map(([value, label]) => `<button type="button" class="filter ${state.filter === value ? 'active' : ''}" data-filter="${value}">${label}</button>`).join('')}
                </div>
                <section class="card">
                    ${votesTable(state.votes)}
                </section>`;

            $$('.filter', view).forEach(button => {
                button.addEventListener('click', () => {
                    state.filter = button.dataset.filter;
                    renderVotes();
                });
            });
            bindVoteActions();
        } catch (error) {
            showError(error.message);
        }
    }

    function votesTable(votes) {
        if (!votes || votes.length === 0) {
            return '<div class="empty"><div class="empty-title">没有投票</div><div>点击右上角“新建投票”开始。</div></div>';
        }
        return `
            <div class="table-wrap">
                <table>
                    <thead>
                    <tr>
                        <th>标题</th>
                        <th>类型</th>
                        <th>状态</th>
                        <th>截止 / 结束</th>
                        <th>参与</th>
                        <th>操作</th>
                    </tr>
                    </thead>
                    <tbody>
                    ${votes.map(vote => {
                        const date = vote.status === 'ACTIVE'
                            ? (vote.endAt ? '截止 ' + fmtDate(vote.endAt) : '无截止')
                            : (vote.status === 'CLOSED' ? '结束 ' + fmtDate(vote.closedAt) : '—');
                        const actions = [];
                        if (vote.status === 'DRAFT') {
                            actions.push(`<a class="btn btn-sm btn-tonal" href="#/votes/${vote.id}/edit">编辑</a>`);
                            actions.push(`<button class="btn btn-sm btn-primary" type="button" data-action="publish" data-id="${vote.id}">发布</button>`);
                        } else if (vote.status === 'ACTIVE') {
                            actions.push(`<a class="btn btn-sm btn-tonal" href="#/votes/${vote.id}">详情</a>`);
                            actions.push(`<button class="btn btn-sm btn-tonal" type="button" data-action="deadline" data-id="${vote.id}">修改截止</button>`);
                            actions.push(`<button class="btn btn-sm btn-tonal" type="button" data-action="close" data-id="${vote.id}">结束</button>`);
                        } else {
                            actions.push(`<a class="btn btn-sm btn-tonal" href="#/votes/${vote.id}">详情</a>`);
                        }
                        actions.push(`<button class="btn btn-sm btn-danger" type="button" data-action="delete" data-id="${vote.id}">删除</button>`);
                        return `
                            <tr>
                                <td><a class="title-link" href="#/votes/${vote.id}">${formatVoteText(vote.title, vote.colorCodes, '#e8eaed')}</a></td>
                                <td class="muted">${typeLabel(vote.type)}</td>
                                <td>${statusChip(vote.status)}</td>
                                <td class="muted">${date}</td>
                                <td>${vote.participants}</td>
                                <td><div class="table-actions">${actions.join('')}</div></td>
                            </tr>`;
                    }).join('')}
                    </tbody>
                </table>
            </div>`;
    }

    function bindVoteActions() {
        $$('[data-action]', view).forEach(button => {
            button.addEventListener('click', () => {
                const action = button.dataset.action;
                const id = Number(button.dataset.id);
                const vote = state.votes.find(item => item.id === id);
                if (!vote) {
                    return;
                }
                if (action === 'publish') {
                    confirmModal({
                        title: '发布投票',
                        message: '确定发布这个投票吗？发布后玩家下次进服时才会看到。',
                        confirmLabel: '确认发布',
                        onConfirm: async () => {
                            await api(`/api/votes/${id}/publish`, { method: 'POST' });
                            toast('投票已发布', 'success');
                            renderVotes();
                        }
                    });
                } else if (action === 'close') {
                    confirmModal({
                        title: '结束投票',
                        message: '确定结束这个投票吗？结束后玩家只能查看统计结果。',
                        confirmLabel: '确认结束',
                        onConfirm: async () => {
                            await api(`/api/votes/${id}/close`, { method: 'POST' });
                            toast('投票已结束', 'success');
                            renderVotes();
                        }
                    });
                } else if (action === 'delete') {
                    confirmModal({
                        title: '删除投票',
                        message: '确定删除这个投票吗？相关选票和统计会一并删除，且无法恢复。',
                        confirmLabel: '确认删除',
                        danger: true,
                        onConfirm: async () => {
                            await api(`/api/votes/${id}`, { method: 'DELETE' });
                            toast('投票已删除', 'success');
                            renderVotes();
                        }
                    });
                } else if (action === 'deadline') {
                    deadlineModal(vote, () => renderVotes());
                }
            });
        });
    }

    function deadlineModal(vote, onSaved) {
        const enabled = vote.endAt !== null && vote.endAt !== undefined;
        const content = `
            <div class="form">
                <label class="switch">
                    <input type="checkbox" id="deadlineSwitch" ${enabled ? 'checked' : ''}>
                    <span class="switch-track"></span>
                    <span>启用截止日期</span>
                </label>
                <div id="deadlineField" ${enabled ? '' : 'hidden'}>
                    <label class="field">
                        <span>截止时间</span>
                        <input type="datetime-local" id="deadlineInput" value="${enabled ? toLocalInput(vote.endAt) : ''}">
                    </label>
                </div>
                <div class="field-hint">到达截止时间后，投票会自动结束。提前结束请使用“结束”按钮。</div>
                <div class="form-error" id="deadlineError"></div>
            </div>`;

        openModal({
            title: '修改截止时间',
            content,
            actions: [
                { label: '取消', className: 'btn-ghost' },
                {
                    label: '保存',
                    className: 'btn-primary',
                    onClick: async () => {
                        const switchInput = document.getElementById('deadlineSwitch');
                        const field = document.getElementById('deadlineField');
                        const input = document.getElementById('deadlineInput');
                        const errorBox = document.getElementById('deadlineError');
                        if (errorBox) {
                            errorBox.textContent = '';
                        }
                        let endAt = null;
                        if (switchInput && switchInput.checked) {
                            if (!input || !input.value) {
                                if (errorBox) {
                                    errorBox.textContent = '请选择截止时间。';
                                }
                                throw new Error('请选择截止时间');
                            }
                            endAt = fromLocalInput(input.value);
                            if (endAt <= Date.now()) {
                                if (errorBox) {
                                    errorBox.textContent = '截止时间必须晚于当前时间。';
                                }
                                throw new Error('截止时间必须晚于当前时间');
                            }
                        }
                        await api(`/api/votes/${vote.id}/deadline`, {
                            method: 'PUT',
                            body: { endAt }
                        });
                        toast('截止时间已更新', 'success');
                        if (onSaved) {
                            onSaved();
                        }
                    }
                }
            ]
        });

        const switchInput = document.getElementById('deadlineSwitch');
        const field = document.getElementById('deadlineField');
        if (switchInput && field) {
            switchInput.addEventListener('change', () => {
                field.hidden = !switchInput.checked;
            });
        }
    }

    function newEditor() {
        return {
            mode: 'new',
            id: null,
            type: null,
            title: '',
            body: '',
            options: ['', ''],
            redText: '',
            blueText: '',
            multi: false,
            allowAnonymous: false,
            allowRevote: false,
            colorCodes: false,
            deadlineEnabled: false,
            endAt: null
        };
    }

    function editorFromVote(vote) {
        return {
            mode: 'edit',
            id: vote.id,
            type: vote.type === 'RED_BLUE' ? 'RED_BLUE' : 'NORMAL',
            title: vote.title || '',
            body: vote.body || '',
            options: vote.options && vote.options.length >= 2
                ? vote.options.map(option => option.label)
                : ['', ''],
            redText: vote.redText || '',
            blueText: vote.blueText || '',
            multi: vote.type === 'MULTI',
            allowAnonymous: Boolean(vote.allowAnonymous),
            allowRevote: Boolean(vote.allowRevote),
            colorCodes: Boolean(vote.colorCodes),
            deadlineEnabled: vote.endAt !== null && vote.endAt !== undefined,
            endAt: vote.endAt
        };
    }

    function renderNewVote() {
        state.editor = newEditor();
        renderEditor();
    }

    async function renderEditVote(id) {
        showLoading();
        try {
            const data = await api(`/api/votes/${id}`);
            const vote = data.vote;
            if (vote.status !== 'DRAFT') {
                toast('只有草稿状态的投票可以编辑', 'error');
                location.hash = `#/votes/${id}`;
                return;
            }
            state.editor = editorFromVote(vote);
            renderEditor();
        } catch (error) {
            showError(error.message);
        }
    }

    function renderEditor() {
        if (!state.editor) {
            state.editor = newEditor();
        }
        if (!state.editor.type) {
            renderTypeChoice();
        } else {
            renderEditorForm();
        }
    }

    function renderTypeChoice() {
        view.innerHTML = `
            <div class="page-head">
                <div>
                    <h1>选择投票类型</h1>
                    <p class="muted">普通投票支持单选或多选，红蓝方固定两个立场。</p>
                </div>
                <div class="page-actions">
                    <a class="btn btn-ghost" href="#/votes">返回列表</a>
                </div>
            </div>
            <div class="type-grid">
                <button class="type-card" type="button" data-type="NORMAL">
                    <div class="type-icon">选</div>
                    <h3>普通投票</h3>
                    <p>自定义 2-10 个选项，可设置为单选或多选，可匿名、可改票、可设置截止日期。</p>
                </button>
                <button class="type-card" type="button" data-type="RED_BLUE">
                    <div class="type-icon">红蓝</div>
                    <h3>红蓝方</h3>
                    <p>填写红方与蓝方观点，玩家只能选择其中一方，适合立场类投票。</p>
                </button>
            </div>`;

        $$('.type-card', view).forEach(card => {
            card.addEventListener('click', () => {
                state.editor.type = card.dataset.type;
                renderEditor();
            });
        });
    }

    function renderEditorForm() {
        const editor = state.editor;
        const isEdit = editor.mode === 'edit';
        const title = isEdit ? '编辑草稿' : '新建投票';
        const subtitle = isEdit
            ? '修改草稿内容，保存后仍然是草稿状态。'
            : '填写投票内容，保存为草稿后可在列表中发布。';

        const optionsHtml = editor.options.map((option, index) => `
            <div class="option-row">
                <span class="option-index">${index + 1}</span>
                <input type="text" data-option-input value="${escapeHtml(option)}" maxlength="80"
                       placeholder="选项 ${index + 1}">
                <button class="btn btn-sm btn-ghost option-remove" type="button"
                        data-remove-option="${index}" ${editor.options.length <= 2 ? 'disabled' : ''}>删除</button>
            </div>`).join('');

        const normalOptions = `
            <div class="section">
                <h2 class="section-title">投票选项</h2>
                <p class="section-desc">至少 2 个选项，最多 10 个。开启“可多选”后玩家可以勾选多个选项。</p>
                <div class="option-list" id="optionList">${optionsHtml}</div>
                <div class="form-actions form-actions-start">
                    <button class="btn btn-tonal" type="button" id="addOption">添加选项</button>
                </div>
                <div class="toggle-grid mt-14">
                    <div class="toggle-card">
                        <label class="switch">
                            <input type="checkbox" id="multiSwitch" ${editor.multi ? 'checked' : ''}>
                            <span class="switch-track"></span>
                            <span>可多选（变为多选投票）</span>
                        </label>
                    </div>
                </div>
            </div>`;

        const redBlueFields = `
            <div class="section">
                <h2 class="section-title">红蓝方观点</h2>
                <p class="section-desc">玩家只能选择红方或蓝方其中一方。</p>
                <div class="form-grid">
                    <label class="field">
                        <span>红方观点</span>
                        <textarea id="redText" maxlength="2000" placeholder="填写红方观点">${escapeHtml(editor.redText)}</textarea>
                    </label>
                    <label class="field">
                        <span>蓝方观点</span>
                        <textarea id="blueText" maxlength="2000" placeholder="填写蓝方观点">${escapeHtml(editor.blueText)}</textarea>
                    </label>
                </div>
            </div>`;

        view.innerHTML = `
            <div class="page-head">
                <div>
                    <h1>${title}</h1>
                    <p class="muted">${subtitle}</p>
                </div>
                <div class="page-actions">
                    <button class="btn btn-ghost" type="button" id="backType">返回类型</button>
                    <a class="btn btn-tonal" href="#/votes">返回列表</a>
                </div>
            </div>
            <section class="card">
                <form class="form" id="voteForm">
                    <div class="section">
                        <h2 class="section-title">基本信息</h2>
                        <p class="section-desc">标题和正文会显示在玩家端的投票弹窗中。</p>
                        <div class="form-grid">
                            <label class="field">
                                <span>投票标题</span>
                                <input type="text" id="title" maxlength="80" value="${escapeHtml(editor.title)}"
                                       placeholder="例如：服务器玩法投票">
                            </label>
                            <label class="field">
                                <span>投票类型</span>
                                <input type="text" id="typeDisplay"
                                       value="${editor.type === 'RED_BLUE' ? '红蓝方' : (editor.multi ? '多选' : '单选')}" disabled>
                            </label>
                        </div>
                        <label class="field mt-16">
                            <span>投票正文</span>
                            <textarea id="body" maxlength="2000" placeholder="填写投票说明">${escapeHtml(editor.body)}</textarea>
                        </label>
                        <div class="color-editor">
                            <div class="color-editor-head">
                                <div>
                                    <h2 class="section-title">标题和正文颜色</h2>
                                    <p class="section-desc">开启后可以使用 &amp; 颜色代码，玩家端会按代码显示颜色、粗体、斜体、下划线、删除线和乱码。</p>
                                </div>
                                <button class="btn ${editor.colorCodes ? 'btn-primary' : 'btn-tonal'}" type="button"
                                        id="colorModeToggle" aria-pressed="${editor.colorCodes}">
                                    颜色代码：${editor.colorCodes ? '开启' : '关闭'}
                                </button>
                            </div>
                            <div class="color-tools" id="colorTools" ${editor.colorCodes ? '' : 'hidden'}>
                                <div class="color-tool-label">颜色</div>
                                <div class="color-swatches">${colorSwatchesHtml()}</div>
                                <div class="color-tool-label">格式</div>
                                <div class="color-formats">${colorFormatsHtml()}</div>
                                <p class="field-hint">先点击标题、正文或红蓝观点输入框，再点击代码，会插入到光标位置。</p>
                            </div>
                            <div class="vote-preview" id="votePreview"></div>
                        </div>
                    </div>
                    ${editor.type === 'RED_BLUE' ? redBlueFields : normalOptions}
                    <div class="section">
                        <h2 class="section-title">投票规则</h2>
                        <p class="section-desc">匿名和改票可以逐场配置。</p>
                        <div class="toggle-grid">
                            <div class="toggle-card">
                                <label class="switch">
                                    <input type="checkbox" id="allowAnonymous" ${editor.allowAnonymous ? 'checked' : ''}>
                                    <span class="switch-track"></span>
                                    <span>允许匿名投票</span>
                                </label>
                            </div>
                            <div class="toggle-card">
                                <label class="switch">
                                    <input type="checkbox" id="allowRevote" ${editor.allowRevote ? 'checked' : ''}>
                                    <span class="switch-track"></span>
                                    <span>允许改票</span>
                                </label>
                            </div>
                        </div>
                        <p class="field-hint mt-10">允许匿名后，玩家端会出现“匿名投票”按钮；匿名票在统计中不显示玩家 ID。</p>
                    </div>
                    <div class="section">
                        <h2 class="section-title">截止日期</h2>
                        <p class="section-desc">可选。到达截止时间后投票会自动结束。</p>
                        <label class="switch">
                            <input type="checkbox" id="deadlineSwitch" ${editor.deadlineEnabled ? 'checked' : ''}>
                            <span class="switch-track"></span>
                            <span>设置截止日期</span>
                        </label>
                        <div id="deadlineField" class="mt-12" ${editor.deadlineEnabled ? '' : 'hidden'}>
                            <label class="field">
                                <span>截止时间</span>
                                <input type="datetime-local" id="deadlineInput"
                                       value="${editor.endAt ? toLocalInput(editor.endAt) : ''}">
                            </label>
                        </div>
                    </div>
                    <div class="form-actions">
                        <button class="btn btn-ghost" type="button" id="cancelEditor">取消</button>
                        <button class="btn btn-primary" type="submit">确认提交</button>
                    </div>
                </form>
            </section>`;

        bindEditor();
    }

    function bindEditor() {
        const backType = document.getElementById('backType');
        if (backType) {
            backType.addEventListener('click', () => {
                collectEditor();
                state.editor.type = null;
                renderEditor();
            });
        }

        const addOption = document.getElementById('addOption');
        if (addOption) {
            addOption.addEventListener('click', () => {
                collectEditor();
                if (state.editor.options.length >= 10) {
                    toast('最多只能添加 10 个选项', 'error');
                    return;
                }
                state.editor.options.push('');
                renderEditorForm();
            });
        }

        $$('[data-remove-option]').forEach(button => {
            button.addEventListener('click', () => {
                collectEditor();
                if (state.editor.options.length <= 2) {
                    toast('至少需要保留两个选项', 'error');
                    return;
                }
                state.editor.options.splice(Number(button.dataset.removeOption), 1);
                renderEditorForm();
            });
        });

        const multiSwitch = document.getElementById('multiSwitch');
        const typeDisplay = document.getElementById('typeDisplay');
        if (multiSwitch && typeDisplay) {
            multiSwitch.addEventListener('change', () => {
                typeDisplay.value = multiSwitch.checked ? '多选' : '单选';
            });
        }

        const deadlineSwitch = document.getElementById('deadlineSwitch');
        const deadlineField = document.getElementById('deadlineField');
        if (deadlineSwitch && deadlineField) {
            deadlineSwitch.addEventListener('change', () => {
                deadlineField.hidden = !deadlineSwitch.checked;
            });
        }

        const cancel = document.getElementById('cancelEditor');
        if (cancel) {
            cancel.addEventListener('click', () => {
                location.hash = '#/votes';
            });
        }

        const form = document.getElementById('voteForm');
        if (form) {
            form.addEventListener('submit', event => {
                event.preventDefault();
                collectEditor();
                const error = validateEditor();
                if (error) {
                    toast(error, 'error');
                    return;
                }
                openReview();
            });
        }

        bindColorEditor();
    }

    function bindColorEditor() {
        const toggle = document.getElementById('colorModeToggle');
        if (toggle) {
            toggle.addEventListener('click', () => {
                if (!state.editor) {
                    return;
                }
                state.editor.colorCodes = !state.editor.colorCodes;
                updateEditorColorUI();
            });
        }

        const tools = document.getElementById('colorTools');
        if (tools) {
            tools.addEventListener('mousedown', event => {
                if (event.target.closest('[data-code]')) {
                    event.preventDefault();
                }
            });
            tools.addEventListener('click', event => {
                const button = event.target.closest('[data-code]');
                if (button) {
                    insertColorCode(button.dataset.code);
                }
            });
        }

        ['title', 'body', 'redText', 'blueText'].forEach(id => {
            const field = document.getElementById(id);
            if (!field) {
                return;
            }
            field.addEventListener('focus', () => {
                state.activeField = field;
            });
            field.addEventListener('input', updateVotePreview);
        });

        state.activeField = document.getElementById('title');
        updateEditorColorUI();
    }

    function updateEditorColorUI() {
        const editor = state.editor;
        if (!editor) {
            return;
        }
        const tools = document.getElementById('colorTools');
        const toggle = document.getElementById('colorModeToggle');
        if (tools) {
            tools.hidden = !editor.colorCodes;
        }
        if (toggle) {
            toggle.textContent = `颜色代码：${editor.colorCodes ? '开启' : '关闭'}`;
            toggle.setAttribute('aria-pressed', String(editor.colorCodes));
            toggle.classList.toggle('btn-primary', editor.colorCodes);
            toggle.classList.toggle('btn-tonal', !editor.colorCodes);
        }
        updateVotePreview();
    }

    function updateVotePreview() {
        const editor = state.editor;
        const preview = document.getElementById('votePreview');
        if (!editor || !preview) {
            return;
        }
        const titleField = document.getElementById('title');
        const bodyField = document.getElementById('body');
        const title = titleField ? titleField.value : editor.title;
        const body = bodyField ? bodyField.value : editor.body;
        const titleHtml = title
            ? formatMinecraft(title, editor.colorCodes, '#ffaa00')
            : '<span class="preview-placeholder">投票标题预览</span>';
        const bodyHtml = body
            ? formatMinecraft(body, editor.colorCodes, '#aaaaaa')
            : '<span class="preview-placeholder">投票正文预览</span>';
        preview.innerHTML = `<div class="vote-preview-title">${titleHtml}</div><div class="vote-preview-body">${bodyHtml}</div>`;
    }

    function insertColorCode(code) {
        if (!code) {
            return;
        }
        let field = state.activeField;
        if (!field || !document.body.contains(field)) {
            field = document.getElementById('title');
        }
        if (!field) {
            return;
        }
        const start = field.selectionStart ?? field.value.length;
        const end = field.selectionEnd ?? field.value.length;
        field.value = field.value.slice(0, start) + code + field.value.slice(end);
        const cursor = start + code.length;
        field.focus();
        field.setSelectionRange(cursor, cursor);
        field.dispatchEvent(new Event('input', { bubbles: true }));
        updateVotePreview();
    }

    function collectEditor() {
        if (!state.editor) {
            return;
        }
        const editor = state.editor;
        const titleInput = document.getElementById('title');
        const bodyInput = document.getElementById('body');
        const redInput = document.getElementById('redText');
        const blueInput = document.getElementById('blueText');
        if (titleInput) {
            editor.title = titleInput.value.trim();
        }
        if (bodyInput) {
            editor.body = bodyInput.value.trim();
        }
        if (redInput) {
            editor.redText = redInput.value.trim();
        }
        if (blueInput) {
            editor.blueText = blueInput.value.trim();
        }
        const optionInputs = $$('[data-option-input]');
        if (optionInputs.length > 0) {
            editor.options = optionInputs.map(input => input.value);
        }
        const multi = document.getElementById('multiSwitch');
        if (multi) {
            editor.multi = multi.checked;
        }
        const anonymous = document.getElementById('allowAnonymous');
        if (anonymous) {
            editor.allowAnonymous = anonymous.checked;
        }
        const revote = document.getElementById('allowRevote');
        if (revote) {
            editor.allowRevote = revote.checked;
        }
        const deadline = document.getElementById('deadlineSwitch');
        if (deadline) {
            editor.deadlineEnabled = deadline.checked;
        }
        if (!editor.deadlineEnabled) {
            editor.endAt = null;
        } else {
            const deadlineInput = document.getElementById('deadlineInput');
            editor.endAt = deadlineInput && deadlineInput.value
                ? fromLocalInput(deadlineInput.value)
                : null;
        }
    }

    function validateEditor() {
        const editor = state.editor;
        if (!editor.type) {
            return '请选择投票类型。';
        }
        if (!editor.title) {
            return '投票标题不能为空。';
        }
        if (editor.title.length > 80) {
            return '投票标题不能超过 80 个字符。';
        }
        if (!editor.body) {
            return '投票正文不能为空。';
        }
        if (editor.body.length > 2000) {
            return '投票正文不能超过 2000 个字符。';
        }
        if (editor.type === 'RED_BLUE') {
            if (!editor.redText || !editor.blueText) {
                return '红方和蓝方观点都不能为空。';
            }
        } else {
            const options = editor.options.map(option => option.trim());
            if (options.length < 2) {
                return '至少需要两个投票选项。';
            }
            if (options.length > 10) {
                return '投票选项不能超过 10 个。';
            }
            if (options.some(option => !option)) {
                return '投票选项不能为空。';
            }
            if (new Set(options).size !== options.length) {
                return '投票选项不能重复。';
            }
            if (options.some(option => option.length > 80)) {
                return '单个选项不能超过 80 个字符。';
            }
            editor.options = options;
        }
        if (editor.deadlineEnabled) {
            if (!editor.endAt) {
                return '请选择截止时间。';
            }
            if (editor.endAt <= Date.now()) {
                return '截止时间必须晚于当前时间。';
            }
        }
        return null;
    }

    function openReview() {
        const editor = state.editor;
        const isRedBlue = editor.type === 'RED_BLUE';
        const typeText = isRedBlue ? '红蓝方' : (editor.multi ? '多选' : '单选');
        const deadlineText = editor.deadlineEnabled ? fmtDate(editor.endAt) : '不设置';

        const optionsBlock = isRedBlue
            ? `<div class="review-row"><div class="review-label">红方</div><div class="review-value">${formatMinecraft(editor.redText, editor.colorCodes, '#f28b82')}</div></div>
               <div class="review-row"><div class="review-label">蓝方</div><div class="review-value">${formatMinecraft(editor.blueText, editor.colorCodes, '#8ab4f8')}</div></div>`
            : `<div class="review-row"><div class="review-label">选项</div><div class="review-value">
                    <ul class="check-list">${editor.options.map(option => `<li>${escapeHtml(option)}</li>`).join('')}</ul>
               </div></div>`;

        const content = `
            <div class="review-block">
                <div class="review-row"><div class="review-label">类型</div><div class="review-value">${typeText}</div></div>
                <div class="review-row"><div class="review-label">标题</div><div class="review-value">${formatMinecraft(editor.title, editor.colorCodes, '#ffaa00')}</div></div>
                <div class="review-row"><div class="review-label">正文</div><div class="review-value">${formatMinecraft(editor.body, editor.colorCodes, '#aaaaaa')}</div></div>
                ${optionsBlock}
                <div class="review-row"><div class="review-label">颜色代码</div><div class="review-value">${editor.colorCodes ? '开启' : '关闭'}</div></div>
                <div class="review-row"><div class="review-label">匿名</div><div class="review-value">${editor.allowAnonymous ? '允许' : '不允许'}</div></div>
                <div class="review-row"><div class="review-label">改票</div><div class="review-value">${editor.allowRevote ? '允许' : '不允许'}</div></div>
                <div class="review-row"><div class="review-label">截止</div><div class="review-value">${deadlineText}</div></div>
            </div>`;

        openModal({
            title: '确认提交',
            content,
            actions: [
                { label: '返回修改', className: 'btn-ghost' },
                {
                    label: '确认提交',
                    className: 'btn-primary',
                    onClick: async () => {
                        const wasEdit = editor.mode === 'edit';
                        const editId = editor.id;
                        await saveEditor();
                        state.editor = null;
                        toast(wasEdit ? '草稿已保存' : '投票已保存为草稿，请在列表中发布', 'success');
                        if (wasEdit) {
                            location.hash = `#/votes/${editId}`;
                        } else {
                            location.hash = '#/votes';
                        }
                    }
                }
            ]
        });
    }

    async function saveEditor() {
        const editor = state.editor;
        const type = editor.type === 'RED_BLUE' ? 'RED_BLUE' : (editor.multi ? 'MULTI' : 'SINGLE');
        const payload = {
            title: editor.title,
            body: editor.body,
            type,
            options: editor.type === 'RED_BLUE' ? [] : editor.options,
            redText: editor.type === 'RED_BLUE' ? editor.redText : null,
            blueText: editor.type === 'RED_BLUE' ? editor.blueText : null,
            allowAnonymous: Boolean(editor.allowAnonymous),
            allowRevote: Boolean(editor.allowRevote),
            colorCodes: Boolean(editor.colorCodes),
            endAt: editor.deadlineEnabled ? editor.endAt : null
        };
        if (editor.mode === 'edit') {
            await api(`/api/votes/${editor.id}`, { method: 'PUT', body: payload });
        } else {
            await api('/api/votes', { method: 'POST', body: payload });
        }
    }

    async function renderDetail(id) {
        showLoading();
        try {
            const data = await api(`/api/votes/${id}`);
            const vote = data.vote;
            state.currentVote = vote;
            const actions = [];
            if (vote.status === 'DRAFT') {
                actions.push(`<a class="btn btn-sm btn-tonal" href="#/votes/${vote.id}/edit">编辑</a>`);
                actions.push(`<button class="btn btn-sm btn-primary" type="button" data-action="publish" data-id="${vote.id}">发布</button>`);
            } else if (vote.status === 'ACTIVE') {
                actions.push(`<button class="btn btn-sm btn-tonal" type="button" data-action="deadline" data-id="${vote.id}">修改截止</button>`);
                actions.push(`<button class="btn btn-sm btn-tonal" type="button" data-action="close" data-id="${vote.id}">结束</button>`);
                actions.push(`<a class="btn btn-sm btn-tonal" href="/api/votes/${vote.id}/export.csv">导出 CSV</a>`);
            } else {
                actions.push(`<a class="btn btn-sm btn-tonal" href="/api/votes/${vote.id}/export.csv">导出 CSV</a>`);
            }
            actions.push(`<button class="btn btn-sm btn-danger" type="button" data-action="delete" data-id="${vote.id}">删除</button>`);
            actions.push(`<button class="btn btn-sm btn-ghost" type="button" id="refreshDetail">刷新</button>`);

            const viewpoints = vote.type === 'RED_BLUE'
                ? `<div class="viewpoint viewpoint-red">
                        <div class="viewpoint-title">红方观点</div>
                        <div>${formatVoteText(vote.redText || '', vote.colorCodes, '#f28b82')}</div>
                   </div>
                   <div class="viewpoint viewpoint-blue">
                        <div class="viewpoint-title">蓝方观点</div>
                        <div>${formatVoteText(vote.blueText || '', vote.colorCodes, '#8ab4f8')}</div>
                   </div>`
                : '';

            view.innerHTML = `
                <div class="page-head">
                    <div>
                        <h1>${formatVoteText(vote.title, vote.colorCodes, '#ffaa00')}</h1>
                        <div class="hero-chips">
                            ${statusChip(vote.status)}
                            <span class="chip chip-neutral">${typeLabel(vote.type)}</span>
                            ${vote.allowAnonymous ? '<span class="chip chip-active">允许匿名</span>' : ''}
                            ${vote.allowRevote ? '<span class="chip chip-neutral">允许改票</span>' : ''}
                        </div>
                    </div>
                    <div class="page-actions">${actions.join('')}</div>
                </div>
                <div class="detail-grid">
                    <div>
                        <section class="card">
                            <div class="card-head"><h2>投票内容</h2></div>
                            <p class="content-pre">${formatVoteText(vote.body, vote.colorCodes, '#aaaaaa')}</p>
                            ${viewpoints}
                            <div class="stat-bars">${optionBars(vote)}</div>
                            ${vote.type === 'MULTI' ? '<p class="bar-meta">多选票数可能大于参与人数。</p>' : ''}
                        </section>
                        <section class="card">
                            <div class="card-head">
                                <h2>选票明细</h2>
                                <span class="muted">实名选票 ${vote.ballots.length} 条</span>
                            </div>
                            ${vote.anonymousCount > 0 ? `<div class="anonymous-note">有 ${vote.anonymousCount} 张匿名票，未展示玩家身份。</div>` : ''}
                            ${ballotTable(vote)}
                        </section>
                    </div>
                    <div>
                        <section class="card">
                            <div class="card-head"><h2>信息</h2></div>
                            <div class="info-list">
                                <div class="info-row"><span class="info-label">创建时间</span><span class="info-value">${fmtDate(vote.createdAt)}</span></div>
                                <div class="info-row"><span class="info-label">发布时间</span><span class="info-value">${fmtDate(vote.publishedAt)}</span></div>
                                <div class="info-row"><span class="info-label">截止时间</span><span class="info-value">${fmtDate(vote.endAt)}</span></div>
                                <div class="info-row"><span class="info-label">结束时间</span><span class="info-value">${fmtDate(vote.closedAt)}</span></div>
                            </div>
                        </section>
                        <section class="card">
                            <div class="card-head"><h2>规则</h2></div>
                            <div class="info-list">
                                <div class="info-row"><span class="info-label">投票类型</span><span class="info-value">${typeLabel(vote.type)}</span></div>
                                <div class="info-row"><span class="info-label">匿名</span><span class="info-value">${vote.allowAnonymous ? '允许' : '不允许'}</span></div>
                                <div class="info-row"><span class="info-label">改票</span><span class="info-value">${vote.allowRevote ? '允许' : '不允许'}</span></div>
                            </div>
                        </section>
                        <section class="card">
                            <div class="card-head"><h2>统计</h2></div>
                            <div class="info-list">
                                <div class="info-row"><span class="info-label">参与人数</span><span class="info-value">${vote.participants}</span></div>
                                <div class="info-row"><span class="info-label">有效投票</span><span class="info-value">${vote.voters}</span></div>
                                <div class="info-row"><span class="info-label">弃权</span><span class="info-value">${vote.abstainCount}</span></div>
                                <div class="info-row"><span class="info-label">匿名票</span><span class="info-value">${vote.anonymousCount}</span></div>
                            </div>
                        </section>
                    </div>
                </div>`;
            bindDetailActions(vote);
        } catch (error) {
            showError(error.message);
        }
    }

    function optionBars(vote) {
        if (!vote.options || vote.options.length === 0) {
            return '<div class="empty"><div>暂无选项。</div></div>';
        }
        return vote.options.map(option => {
            const percentage = Number(option.percentage || 0);
            const width = Math.max(0, Math.min(100, percentage));
            return `
                <div class="bar-row">
                    <div class="bar-head">
                        <span class="bar-label">${escapeHtml(option.label)}</span>
                        <span class="muted">${option.count} 票 · ${percentage.toFixed(1)}%</span>
                    </div>
                    <progress class="vote-progress" value="${width}" max="100"></progress>
                </div>`;
        }).join('');
    }

    function ballotTable(vote) {
        if (!vote.ballots || vote.ballots.length === 0) {
            return '<div class="empty"><div class="empty-title">暂无实名选票</div><div>匿名票不会显示玩家身份。</div></div>';
        }
        const optionMap = new Map((vote.options || []).map(option => [option.id, option.label]));
        return `
            <div class="table-wrap">
                <table>
                    <thead>
                    <tr>
                        <th>玩家</th>
                        <th>UUID</th>
                        <th>选择</th>
                        <th>时间</th>
                    </tr>
                    </thead>
                    <tbody>
                    ${vote.ballots.map(ballot => {
                        const choice = ballot.abstained
                            ? '弃权'
                            : (ballot.optionIds || []).map(optionId => optionMap.get(optionId) || `#${optionId}`).join('、') || '—';
                        return `
                            <tr>
                                <td>${escapeHtml(ballot.name)}</td>
                                <td><span class="uuid">${escapeHtml(ballot.uuid)}</span></td>
                                <td>${escapeHtml(choice)}</td>
                                <td class="muted">${fmtDate(ballot.createdAt)}</td>
                            </tr>`;
                    }).join('')}
                    </tbody>
                </table>
            </div>`;
    }

    function bindDetailActions(vote) {
        const refresh = document.getElementById('refreshDetail');
        if (refresh) {
            refresh.addEventListener('click', () => renderDetail(vote.id));
        }

        $$('[data-action]', view).forEach(button => {
            button.addEventListener('click', () => {
                const action = button.dataset.action;
                if (action === 'publish') {
                    confirmModal({
                        title: '发布投票',
                        message: '确定发布这个投票吗？发布后玩家下次进服时才会看到。',
                        confirmLabel: '确认发布',
                        onConfirm: async () => {
                            await api(`/api/votes/${vote.id}/publish`, { method: 'POST' });
                            toast('投票已发布', 'success');
                            renderDetail(vote.id);
                        }
                    });
                } else if (action === 'close') {
                    confirmModal({
                        title: '结束投票',
                        message: '确定结束这个投票吗？结束后玩家只能查看统计结果。',
                        confirmLabel: '确认结束',
                        onConfirm: async () => {
                            await api(`/api/votes/${vote.id}/close`, { method: 'POST' });
                            toast('投票已结束', 'success');
                            renderDetail(vote.id);
                        }
                    });
                } else if (action === 'delete') {
                    confirmModal({
                        title: '删除投票',
                        message: '确定删除这个投票吗？相关选票和统计会一并删除，且无法恢复。',
                        confirmLabel: '确认删除',
                        danger: true,
                        onConfirm: async () => {
                            await api(`/api/votes/${vote.id}`, { method: 'DELETE' });
                            toast('投票已删除', 'success');
                            location.hash = '#/votes';
                        }
                    });
                } else if (action === 'deadline') {
                    deadlineModal(vote, () => renderDetail(vote.id));
                }
            });
        });
    }

    async function renderOptOuts() {
        showLoading();
        try {
            const data = await api('/api/optouts');
            const optOuts = data.optouts || [];
            view.innerHTML = `
                <div class="page-head">
                    <div>
                        <h1>永久关闭</h1>
                        <p class="muted">这些玩家不会再自动收到投票弹窗，但仍可通过 /vote 手动参与。</p>
                    </div>
                </div>
                <section class="card">
                    ${optOuts.length === 0
                        ? '<div class="empty"><div class="empty-title">暂无永久关闭的玩家</div><div>玩家在投票弹窗中确认永久关闭后会出现在这里。</div></div>'
                        : `<div class="table-wrap">
                            <table>
                                <thead>
                                <tr>
                                    <th>玩家</th>
                                    <th>UUID</th>
                                    <th>时间</th>
                                    <th>操作</th>
                                </tr>
                                </thead>
                                <tbody>
                                ${optOuts.map(optOut => `
                                    <tr>
                                        <td>${escapeHtml(optOut.name)}</td>
                                        <td><span class="uuid">${escapeHtml(optOut.uuid)}</span></td>
                                        <td class="muted">${fmtDate(optOut.createdAt)}</td>
                                        <td><button class="btn btn-sm btn-tonal" type="button" data-restore="${escapeHtml(optOut.uuid)}">恢复</button></td>
                                    </tr>`).join('')}
                                </tbody>
                            </table>
                        </div>`}
                </section>`;

            $$('[data-restore]', view).forEach(button => {
                button.addEventListener('click', () => {
                    const uuid = button.dataset.restore;
                    confirmModal({
                        title: '恢复玩家',
                        message: '确定恢复这个玩家的自动投票弹窗吗？',
                        confirmLabel: '确认恢复',
                        onConfirm: async () => {
                            await api(`/api/optouts/${encodeURIComponent(uuid)}`, { method: 'DELETE' });
                            toast('已恢复', 'success');
                            renderOptOuts();
                        }
                    });
                });
            });
        } catch (error) {
            showError(error.message);
        }
    }

    async function init() {
        try {
            const me = await api('/api/auth/me', { authRedirect: false });
            state.username = me.username;
            state.csrfToken = me.csrfToken;
            userLabel.textContent = me.username;
            document.body.classList.add('ready');
            logoutBtn.addEventListener('click', async () => {
                try {
                    await api('/api/auth/logout', { method: 'POST' });
                } catch (ignored) {
                }
                location.href = '/login';
            });
            window.addEventListener('hashchange', route);
            if (!location.hash) {
                location.hash = '#/overview';
            } else {
                route();
            }
        } catch (error) {
            if (error.status === 401) {
                location.href = '/login';
                return;
            }
            document.body.classList.add('ready');
            showError(error.message || '无法连接管理端');
        }
    }

    init();
})();
