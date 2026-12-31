/* ============================================================
 * 知阅 · 图书借阅管理系统 - 应用核心
 * 登录 / 注册、会话状态、侧边栏与顶栏、Hash 路由
 * ============================================================ */
(function () {
    'use strict';

    const {icon, esc, toast, modal, confirm: confirmDialog, avatarClass, todayStr} = UI;
    const API = window.API;

    const ROUTES = {};

    const state = {
        user: null,
        categories: [],
        route: '',
        routeParams: {},
        meta: null,
        unreadCount: 0
    };

    const WEEKDAYS = ['星期日', '星期一', '星期二', '星期三', '星期四', '星期五', '星期六'];

    function $(id) { return document.getElementById(id); }

    function parseHash() {
        let raw = (location.hash || '').replace(/^#\/?/, '');
        const qIndex = raw.indexOf('?');
        let query = {};
        if (qIndex >= 0) {
            const qs = raw.slice(qIndex + 1);
            raw = raw.slice(0, qIndex);
            new URLSearchParams(qs).forEach(function (v, k) { query[k] = v; });
        }
        return {name: raw.replace(/\/$/, '') || 'dashboard', params: query};
    }

    function navigate(hash) {
        if (location.hash === hash) {
            if (state.user) route();
        } else {
            location.hash = hash;
        }
    }

    function showAuth(mode, prefill) {
        state.user = null;
        state.authMode = mode || 'login';
        state.prefill = prefill || '';
        document.body.classList.remove('screen-mode');
        if (window.UI && UI.closeModal) UI.closeModal();
        closeSidebar();
        $('app-root').classList.add('hidden');
        $('auth-root').classList.remove('hidden');
        document.title = (state.authMode === 'register' ? '注册' : '登录') + ' · 知阅图书借阅管理系统';
        renderAuth();
    }

    function renderAuth() {
        const root = $('auth-root');
        const isLogin = state.authMode !== 'register';
        root.innerHTML =
            '<section class="auth-brand">' +
            '  <div class="brand-logo">' +
            '    <div class="brand-mark">' + bookMarkSvg() + '</div>' +
            '    <div><b>知阅</b><span>ZHIYUE LIBRARY</span></div>' +
            '  </div>' +
            '  <div class="auth-hero">' +
            '    <div class="auth-kicker">Zhiyue Library · 智慧馆藏</div>' +
            '    <h1>让每一本书，<br>都被认真阅读。</h1>' +
            '    <p>知阅图书借阅管理系统，用清晰高效的借阅流程连接读者与馆藏，让查找、借阅、归还与数据洞察都变得简单从容。</p>' +
            '    <div class="feature-list">' +
            '      <div class="feature-item"><div class="feature-ic">' + icon('book', 17) + '</div><span>馆藏图书多条件检索与分页浏览</span></div>' +
            '      <div class="feature-item"><div class="feature-ic">' + icon('swap', 17) + '</div><span>借阅、续借、归还全流程闭环管理</span></div>' +
            '      <div class="feature-item"><div class="feature-ic">' + icon('shield', 17) + '</div><span>角色权限控制与全链路操作日志</span></div>' +
            '      <div class="feature-item"><div class="feature-ic">' + icon('chart', 17) + '</div><span>Redis 缓存加速与可视化数据看板</span></div>' +
            '    </div>' +
            '    <div class="auth-quote">「书卷多情似故人，晨昏忧乐每相亲。」</div>' +
            '  </div>' +
            '  <div class="auth-meta">泉州职业技术大学 · 软件体系结构与架构技术实训 · 知阅项目组</div>' +
            '</section>' +
            '<section class="auth-panel">' +
            '  <div class="auth-card">' +
            '    <div class="auth-eyebrow">Zhiyue Library</div>' +
            '    <h2>' + (isLogin ? '欢迎回来' : '创建读者账号') + '</h2>' +
            '    <p class="auth-desc">' + (isLogin ? '登录后即可开始借阅图书、管理馆藏与查看数据看板。' : '只需一分钟完成注册，开启你的阅读之旅。') + '</p>' +
            '    <div class="auth-tabs">' +
            '      <button type="button" data-tab="login" class="' + (isLogin ? 'active' : '') + '">登录</button>' +
            '      <button type="button" data-tab="register" class="' + (!isLogin ? 'active' : '') + '">注册</button>' +
            '    </div>' +
            (isLogin ? loginFormHtml() : registerFormHtml()) +
            '  </div>' +
            '</section>';
        if (!isLogin) {
            root.querySelector('[data-captcha-img]').addEventListener('click', loadCaptcha);
            loadCaptcha();
        }

        root.querySelectorAll('[data-tab]').forEach(function (btn) {
            btn.addEventListener('click', function () {
                if (btn.getAttribute('data-tab') !== state.authMode) showAuth(btn.getAttribute('data-tab'));
            });
        });
        root.querySelectorAll('[data-demo]').forEach(function (chip) {
            chip.addEventListener('click', function () {
                const u = root.querySelector('#login-username');
                const p = root.querySelector('#login-password');
                if (u) u.value = chip.getAttribute('data-user');
                if (p) p.value = chip.getAttribute('data-pass');
            });
        });

        if (isLogin) {
            const usernameInput = root.querySelector('#login-username');
            if (state.prefill) usernameInput.value = state.prefill;
            const form = root.querySelector('#login-form');
            form.addEventListener('submit', function (e) {
                e.preventDefault();
                submitLogin(form);
            });
            (state.prefill ? root.querySelector('#login-password') : usernameInput).focus();
        } else {
            const form = root.querySelector('#register-form');
            form.addEventListener('submit', function (e) {
                e.preventDefault();
                submitRegister(form);
            });
            root.querySelector('#reg-username').focus();
        }
    }

    function loginFormHtml() {
        return '<form id="login-form" autocomplete="off" novalidate>' +
            '<div class="field"><label for="login-username">用户名</label>' +
            '  <div class="input-icon">' + icon('user', 16) + '<input class="input" id="login-username" name="username" placeholder="请输入用户名" autocomplete="username"></div></div>' +
            '<div class="field"><label for="login-password">密码</label>' +
            '  <div class="input-icon">' + icon('shield', 16) + '<input class="input" id="login-password" name="password" type="password" placeholder="请输入密码" autocomplete="current-password"></div></div>' +
            '<div class="form-error hidden" id="login-error"></div>' +
            '<button type="submit" class="btn btn-primary btn-block" style="height:44px;margin-top:4px;" id="login-submit">' + icon('logout', 16) + '<span>登 录</span></button>' +
            '<div class="demo-box"><p>演示账号 · 点击快速填充</p><div class="demo-chips">' +
            '  <button type="button" class="demo-chip" data-demo data-user="admin" data-pass="admin123">管理员 admin / admin123</button>' +
            '  <button type="button" class="demo-chip" data-demo data-user="reader" data-pass="123456">读者 reader / 123456</button>' +
            '</div></div>' +
            '<div class="auth-foot">还没有账号？<a data-goto-register>立即注册</a></div>' +
            '</form>';
    }

    function registerFormHtml() {
        return '<form id="register-form" autocomplete="off" novalidate>' +
            '<div class="form-row">' +
            '  <div class="field"><label for="reg-username">用户名<span class="req">*</span></label><input class="input" id="reg-username" placeholder="3~20 位字母/数字/下划线"></div>' +
            '  <div class="field"><label for="reg-realname">姓名<span class="req">*</span></label><input class="input" id="reg-realname" placeholder="请输入真实姓名"></div>' +
            '</div>' +
            '<div class="form-row">' +
            '  <div class="field"><label for="reg-phone">手机号</label><input class="input" id="reg-phone" placeholder="选填"></div>' +
            '  <div class="field"><label for="reg-email">邮箱</label><input class="input" id="reg-email" placeholder="选填"></div>' +
            '</div>' +
            '<div class="form-row">' +
            '  <div class="field"><label for="reg-password">密码<span class="req">*</span></label><input class="input" id="reg-password" type="password" placeholder="6~20 位"></div>' +
            '  <div class="field"><label for="reg-confirm">确认密码<span class="req">*</span></label><input class="input" id="reg-confirm" type="password" placeholder="再次输入密码"></div>' +
            '</div>' +
            '<div class="field"><label for="reg-captcha">验证码<span class="req">*</span></label>' +
            '  <div style="display:flex;gap:10px;align-items:center;">' +
            '    <input class="input" id="reg-captcha" placeholder="请输入右侧计算结果" maxlength="4">' +
            '    <img data-captcha-img alt="点击刷新验证码" title="点击刷新验证码" style="height:40px;width:120px;cursor:pointer;border-radius:6px;border:1px solid var(--line,#d9e2dd);">' +
            '  </div></div>' +
            '<div class="form-error hidden" id="reg-error"></div>' +
            '<button type="submit" class="btn btn-primary btn-block" style="height:44px;margin-top:4px;" id="reg-submit">' + icon('check', 16) + '<span>注 册</span></button>' +
            '<div class="auth-foot">已有账号？<a data-goto-login>返回登录</a></div>' +
            '</form>';
    }

    function setButtonLoading(btn, loading, loadingText, normalHtml) {
        if (!btn) return;
        btn.disabled = loading;
        if (loading) {
            btn.innerHTML = '<span class="spin" style="display:inline-flex;">' + icon('refresh', 16) + '</span><span>' + loadingText + '</span>';
        } else {
            btn.innerHTML = normalHtml;
        }
    }

    async function submitLogin(form) {
        const username = form.querySelector('#login-username').value.trim();
        const password = form.querySelector('#login-password').value;
        const errEl = form.querySelector('#login-error');
        const btn = form.querySelector('#login-submit');
        const normal = btn.innerHTML;
        errEl.classList.add('hidden');
        if (!username || !password) {
            errEl.textContent = '请输入用户名和密码';
            errEl.classList.remove('hidden');
            return;
        }
        setButtonLoading(btn, true, '登录中...', normal);
        try {
            const res = await API.post('/auth/login', {username: username, password: password}, {silentAuth: true});
            state.user = res.data;
            state.categories = [];
            toast('欢迎回来，' + res.data.realName);
            showApp();
        } catch (err) {
            errEl.textContent = err.message || '登录失败';
            errEl.classList.remove('hidden');
            setButtonLoading(btn, false, '', normal);
        }
    }

    async function loadCaptcha() {
        const img = document.querySelector('[data-captcha-img]');
        if (!img) return;
        try {
            const res = await API.get('/auth/captcha', null, {silentAuth: true});
            img.src = res.data.image;
        } catch (err) {
            toast('验证码加载失败，请刷新页面', 'warn');
        }
    }

    async function submitRegister(form) {
        const payload = {
            username: form.querySelector('#reg-username').value.trim(),
            realName: form.querySelector('#reg-realname').value.trim(),
            phone: form.querySelector('#reg-phone').value.trim(),
            email: form.querySelector('#reg-email').value.trim(),
            password: form.querySelector('#reg-password').value,
            confirmPassword: form.querySelector('#reg-confirm').value,
            captcha: form.querySelector('#reg-captcha').value.trim()
        };
        const errEl = form.querySelector('#reg-error');
        const btn = form.querySelector('#reg-submit');
        const normal = btn.innerHTML;
        errEl.classList.add('hidden');
        if (!payload.username || !payload.realName || !payload.password || !payload.captcha) {
            errEl.textContent = '请填写用户名、姓名、密码和验证码';
            errEl.classList.remove('hidden');
            return;
        }
        if (payload.password !== payload.confirmPassword) {
            errEl.textContent = '两次输入的密码不一致';
            errEl.classList.remove('hidden');
            return;
        }
        setButtonLoading(btn, true, '注册中...', normal);
        try {
            const res = await API.post('/auth/register', payload, {silentAuth: true});
            toast(res.message || '注册成功，请登录');
            showAuth('login', payload.username);
        } catch (err) {
            errEl.textContent = err.message || '注册失败';
            errEl.classList.remove('hidden');
            setButtonLoading(btn, false, '', normal);
            loadCaptcha();
            const cap = form.querySelector('#reg-captcha');
            if (cap) cap.value = '';
        }
    }

    function showApp() {
        const authRoot = $('auth-root');
        const appRoot = $('app-root');
        authRoot.classList.add('hidden');
        appRoot.classList.remove('hidden');
        if (!location.hash || location.hash === '#/' || location.hash === '#/login' || location.hash === '#/register') {
            history.replaceState(null, '', '#/dashboard');
        }
        renderSidebar();
        route();
    }

    function handleUnauthorized() {
        if (!state.user && !$('auth-root').classList.contains('hidden')) return;
        toast('登录状态已失效，请重新登录', 'warn');
        showAuth('login');
    }

    function logout() {
        const finish = function () {
            state.user = null;
            state.categories = [];
            closeSidebar();
            showAuth('login');
            history.replaceState(null, '', location.pathname + location.search);
            toast('已安全退出');
        };
        API.post('/auth/logout', {}).catch(function () { /* 忽略退出异常 */ }).finally(finish);
    }

    /* ---------------- 侧边栏 / 顶栏 ---------------- */
    function navItem(routeName, iconName, label, count) {
        return '<a class="nav-item ' + (state.route === routeName ? 'active' : '') + '" href="#/' + routeName + '">' +
            icon(iconName, 18) + '<span>' + label + '</span>' +
            (count ? '<span class="nav-count">' + count + '</span>' : '') + '</a>';
    }

    function roleLabel(role) { return role === 'ADMIN' ? '管理员' : '读者'; }
    function roleBadgeClass(role) { return role === 'ADMIN' ? 'badge-amber' : 'badge-teal'; }

    function renderSidebar() {
        const sidebar = $('sidebar');
        if (!state.user) return;
        const u = state.user;
        const admin = u.role === 'ADMIN';
        let html = '<div class="side-brand"><div class="brand-mark">' + bookMarkSvg() + '</div>' +
            '<div><b>知阅</b><span>图书借阅管理系统</span></div></div><div class="nav-scroll">';
        html += '<div class="nav-group-title">概 览</div>' + navItem('dashboard', 'dashboard', '数据看板') + navItem('screen', 'eye', '数据大屏');
        html += '<div class="nav-group-title">图 书</div>' + navItem('books', 'book', admin ? '图书管理' : '图书检索') + navItem('categories', 'tag', '图书分类') + navItem('ai', 'star', 'AI 图书助手');
        html += '<div class="nav-group-title">借 阅</div>' + navItem('my-borrows', 'swap', '我的借阅') +
            navItem('reserves', 'clock', '我的预约') +
            navItem('notices', 'info', '消息中心', state.unreadCount);
        if (admin) {
            html += '<div class="nav-group-title">系统管理</div>' + navItem('borrows', 'clock', '借阅管理') + navItem('users', 'users', '用户管理') + navItem('logs', 'logs', '操作日志') + navItem('monitor', 'chart', '运行监控');
        }
        html += '<div class="nav-group-title">账 户</div>' + navItem('profile', 'user', '个人中心');
        html += '</div><div class="side-foot"><div class="side-user">' +
            '<span class="avatar ' + avatarClass(u.realName) + '">' + esc(initials(u.realName)) + '</span>' +
            '<div class="side-user-info"><b>' + esc(u.realName) + '</b><span>' + roleLabel(u.role) + ' · @' + esc(u.username) + '</span></div>' +
            '<button type="button" class="side-logout" id="side-logout" title="退出登录">' + icon('logout', 16) + '</button>' +
            '</div></div>';
        sidebar.innerHTML = html;
        const logoutBtn = sidebar.querySelector('#side-logout');
        if (logoutBtn) logoutBtn.addEventListener('click', logout);
        sidebar.querySelectorAll('.nav-item').forEach(function (a) {
            a.addEventListener('click', function () { closeSidebar(); });
        });
    }

    function renderTopbar(meta) {
        const topbar = $('topbar');
        const d = new Date();
        const dateStr = d.getFullYear() + '年' + (d.getMonth() + 1) + '月' + d.getDate() + '日 · ' + WEEKDAYS[d.getDay()];
        const u = state.user;
        topbar.innerHTML =
            '<div class="topbar-left">' +
            '  <button type="button" class="btn btn-ghost btn-icon menu-btn" id="menu-btn" aria-label="打开菜单">' + icon('menu', 18) + '</button>' +
            '  <div class="topbar-title"><h2>' + esc(meta.title) + '</h2><p>' + esc(meta.subtitle || '') + '</p></div>' +
            '</div>' +
            '<div class="topbar-right">' +
            '  <span class="topbar-date">' + dateStr + '</span>' +
            '  <span class="badge badge-dot ' + roleBadgeClass(u.role) + '">' + roleLabel(u.role) + '</span>' +
            '</div>';
        const menuBtn = topbar.querySelector('#menu-btn');
        if (menuBtn) menuBtn.addEventListener('click', openSidebar);
    }

    function openSidebar() {
        $('sidebar').classList.add('open');
        let mask = document.querySelector('.sidebar-mask');
        if (!mask) {
            mask = document.createElement('div');
            mask.className = 'sidebar-mask';
            document.body.appendChild(mask);
            mask.addEventListener('click', closeSidebar);
        }
        mask.classList.add('show');
    }

    function closeSidebar() {
        const sb = $('sidebar');
        if (sb) sb.classList.remove('open');
        const mask = document.querySelector('.sidebar-mask');
        if (mask) mask.classList.remove('show');
    }

    /* ---------------- 路由 ---------------- */
    function route() {
        if (!state.user) return;
        const parsed = parseHash();
        const name = parsed.name;
        const meta = ROUTES[name];
        if (!meta) {
            history.replaceState(null, '', '#/dashboard');
            return route();
        }
        if (meta.admin && state.user.role !== 'ADMIN') {
            toast('该功能仅管理员可用', 'warn');
            history.replaceState(null, '', '#/dashboard');
            return route();
        }
        state.route = name;
        state.routeParams = parsed.params;
        state.meta = meta;
        document.title = meta.title + ' · 知阅图书借阅管理系统';
        renderTopbar(meta);
        renderSidebar();
        UI.closeModal();
        const view = $('view');
        view.innerHTML = '<div class="card card-pad"><div class="empty"><b>正在加载</b><span>请稍候…</span></div></div>';
        window.scrollTo(0, 0);
        Promise.resolve()
            .then(function () { return meta.render(view, parsed.params); })
            .catch(function (err) {
                if (err && err.code === 401) return;
                if (err && err.code === 403 && String(err.message || '').indexOf('首次登录') >= 0) {
                    toast('请先修改默认密码后再使用系统', 'warn');
                    history.replaceState(null, '', '#/profile');
                    return route();
                }
                view.innerHTML = '<div class="card card-pad"><div class="empty">' + icon('alert', 38) +
                    '<b>页面加载失败</b><span>' + esc((err && err.message) || '未知错误') + '</span>' +
                    '<div style="margin-top:16px;"><button class="btn btn-primary" id="retry-btn">' + icon('refresh', 16) + '重新加载</button></div></div></div>';
                const retry = view.querySelector('#retry-btn');
                if (retry) retry.addEventListener('click', function () { route(); });
            });
    }

    async function ensureCategories(force) {
        if (state.categories.length && !force) return state.categories;
        const res = await API.get('/categories');
        state.categories = res.data || [];
        return state.categories;
    }

    function refreshShell() {
        renderSidebar();
        if (state.meta) renderTopbar(state.meta);
    }

    async function refreshUnread() {
        try {
            const res = await API.get('/notices/unread-count', null, {silentAuth: true});
            state.unreadCount = res.data.count || 0;
            renderSidebar();
        } catch (e) { /* 忽略未读计数刷新失败 */ }
    }

    function initials(name) {
        const s = String(name || '知').trim();
        if (!s) return '知';
        return s.length <= 2 ? s : s.slice(-2);
    }

    function bookMarkSvg() {
        return '<svg width="22" height="22" viewBox="0 0 24 24" fill="none">' +
            '<path d="M4 5.5A2.5 2.5 0 0 1 6.5 3H12v16H6.5A2.5 2.5 0 0 0 4 21.5z" fill="#ffffff" opacity=".92"/>' +
            '<path d="M12 3h5.5A2.5 2.5 0 0 1 20 5.5v16a2.5 2.5 0 0 0-2.5-2.5H12z" fill="#ffffff" opacity=".7"/>' +
            '</svg>';
    }

    /* ---------------- 启动 ---------------- */
    async function boot() {
        // 让注册页底部的文字链接可跳转
        document.addEventListener('click', function (e) {
            const t = e.target;
            if (t && t.matches && t.matches('[data-goto-register]')) showAuth('register');
            if (t && t.matches && t.matches('[data-goto-login]')) showAuth('login');
        });
        try {
            const res = await API.get('/auth/me', null, {silentAuth: true});
            state.user = res.data;
            showApp();
            refreshUnread();
        } catch (err) {
            if (err && err.code === 0) toast('无法连接服务器，请确认服务已启动', 'warn');
            showAuth('login');
        }
    }

    window.addEventListener('hashchange', function () {
        if (state.user) route();
    });

    window.addEventListener('DOMContentLoaded', boot);

    window.App = {
        state: state,
        ROUTES: ROUTES,
        navigate: navigate,
        route: route,
        handleUnauthorized: handleUnauthorized,
        ensureCategories: ensureCategories,
        refreshShell: refreshShell,
        refreshUnread: refreshUnread,
        renderSidebar: renderSidebar,
        roleLabel: roleLabel,
        roleBadgeClass: roleBadgeClass,
        initials: initials,
        showAuth: showAuth
    };
})();
