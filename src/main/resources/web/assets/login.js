(() => {
    'use strict';

    const form = document.getElementById('loginForm');
    const errorBox = document.getElementById('loginError');
    const button = document.getElementById('loginBtn');

    fetch('/api/auth/me', { credentials: 'same-origin' })
        .then(response => {
            if (response.ok) {
                location.href = '/';
            }
        })
        .catch(() => {
        });

    form.addEventListener('submit', async event => {
        event.preventDefault();
        errorBox.textContent = '';
        const username = document.getElementById('username').value.trim();
        const password = document.getElementById('password').value;
        if (!username || !password) {
            errorBox.textContent = '请输入用户名和密码。';
            return;
        }

        button.disabled = true;
        button.textContent = '登录中…';
        try {
            const response = await fetch('/api/auth/login', {
                method: 'POST',
                credentials: 'same-origin',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ username, password })
            });
            let data = null;
            try {
                data = await response.json();
            } catch (ignored) {
            }
            if (!response.ok) {
                throw new Error((data && data.error) || '登录失败');
            }
            location.href = '/';
        } catch (error) {
            errorBox.textContent = error.message || '登录失败，请稍后再试。';
            button.disabled = false;
            button.textContent = '登录';
        }
    });
})();
