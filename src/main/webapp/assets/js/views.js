/* ============================================================
 * 知阅 · 图书借阅管理系统 - 业务页面
 * 数据看板 / 图书 / 分类 / 借阅 / 用户 / 日志 / 个人中心
 * ============================================================ */
(function () {
    'use strict';

    const {icon, esc, fmtDate, fmtDateTime, money, debounce, todayStr, avatarClass, coverHtml, resolveAsset,
        toast, modal, confirm: confirmDialog, bindPagination, emptyHtml} = UI;
    const API = window.API;
    const App = window.App;
    const state = App.state;
    const ROUTES = App.ROUTES;

    const DONUT_COLORS = ['#0e7a67', '#d98a2b', '#3b82f6', '#8b5cf6', '#e06c75', '#14a3a3', '#a38b5f', '#64748b'];
    const CAT_COLORS = [
        ['#0e7a67', '#0b5f51'], ['#c2710c', '#96560a'], ['#2563eb', '#1d4ed8'],
        ['#7c3aed', '#5b21b6'], ['#0e7490', '#155e75'], ['#be3a5a', '#97233f'],
        ['#4d7c0f', '#365314'], ['#b45309', '#7c2d12']
    ];

    function isAdmin() { return state.user && state.user.role === 'ADMIN'; }

    /* ============================================================
     * 公共展示块
     * ============================================================ */
    function borrowBadge(rec) {
        if (rec.status === 'BORROWED') return '<span class="badge badge-blue badge-dot">借阅中</span>';
        if (rec.status === 'RETURNED') return '<span class="badge badge-green badge-dot">已归还</span>';
        const days = rec.overdueDays > 0 ? ' · ' + rec.overdueDays + '天' : '';
        return '<span class="badge badge-red badge-dot">已逾期' + days + '</span>';
    }

    function bookStatusBadge(status) {
        return status === 'ON_SHELF'
            ? '<span class="badge badge-green badge-dot">在架</span>'
            : '<span class="badge badge-gray badge-dot">已下架</span>';
    }

    function userStatusBadge(status) {
        return Number(status) === 1
            ? '<span class="badge badge-green badge-dot">正常</span>'
            : '<span class="badge badge-red badge-dot">已禁用</span>';
    }

    function roleBadge(role) {
        return '<span class="badge ' + App.roleBadgeClass(role) + ' badge-dot">' + App.roleLabel(role) + '</span>';
    }

    function categoryOptions(selectedId) {
        let html = '<option value="">请选择分类</option>';
        (state.categories || []).forEach(function (c) {
            html += '<option value="' + c.id + '"' + (String(selectedId) === String(c.id) ? ' selected' : '') + '>' + esc(c.name) + '</option>';
        });
        return html;
    }

    /* ============================================================
     * 数据看板
     * ============================================================ */
    function buildDonut(items) {
        const total = items.reduce(function (s, i) { return s + (Number(i.value) || 0); }, 0);
        const R = 62, C = 2 * Math.PI * R;
        let offset = 0;
        let circles = '<circle cx="86" cy="86" r="' + R + '" fill="none" stroke="#eef1ee" stroke-width="22"/>';
        if (total > 0) {
            items.forEach(function (it, idx) {
                const val = Number(it.value) || 0;
                if (val <= 0) return;
                const len = C * val / total;
                circles += '<circle cx="86" cy="86" r="' + R + '" fill="none" stroke="' + DONUT_COLORS[idx % DONUT_COLORS.length] +
                    '" stroke-width="22" stroke-dasharray="' + len.toFixed(2) + ' ' + (C - len).toFixed(2) +
                    '" stroke-dashoffset="' + (-offset).toFixed(2) + '"><title>' + esc(it.name) + '：' + val + ' 种</title></circle>';
                offset += len;
            });
        }
        return '<div class="donut-box"><svg viewBox="0 0 172 172">' + circles + '</svg>' +
            '<div class="donut-center"><b>' + total + '</b><span>种图书</span></div></div>';
    }

    function niceMax(v) {
        if (v <= 4) return 4;
        const mag = Math.pow(10, Math.floor(Math.log10(v)));
        const n = v / mag;
        const mult = n <= 1 ? 1 : n <= 2 ? 2 : n <= 5 ? 5 : 10;
        return mult * mag;
    }

    function buildTrend(trend) {
        const W = 600, H = 238, padL = 36, padR = 14, padT = 22, padB = 36;
        const plotW = W - padL - padR, plotH = H - padT - padB;
        let maxRaw = 1;
        (trend || []).forEach(function (t) { maxRaw = Math.max(maxRaw, t.borrows || 0, t.returns || 0); });
        const max = niceMax(maxRaw);
        let svg = '<svg class="bars-svg" viewBox="0 0 ' + W + ' ' + H + '" role="img" aria-label="近六个月借阅与归还趋势">';
        const ticks = 4;
        for (let i = 0; i <= ticks; i++) {
            const val = max * i / ticks;
            const y = padT + plotH - plotH * i / ticks;
            svg += '<line x1="' + padL + '" y1="' + y.toFixed(1) + '" x2="' + (W - padR) + '" y2="' + y.toFixed(1) + '" stroke="' + (i === 0 ? '#dcd8cd' : '#efede6') + '" stroke-width="1"/>';
            svg += '<text x="' + (padL - 8) + '" y="' + (y + 4).toFixed(1) + '" text-anchor="end" font-size="11" fill="#7b8a85">' + (Math.round(val * 10) / 10) + '</text>';
        }
        const items = trend || [];
        const groupW = plotW / Math.max(items.length, 1);
        const barW = Math.min(15, Math.max(8, groupW / 4.2));
        items.forEach(function (t, i) {
            const center = padL + groupW * (i + 0.5);
            const bVal = t.borrows || 0, rVal = t.returns || 0;
            const bH = Math.max(0, plotH * bVal / max), rH = Math.max(0, plotH * rVal / max);
            const bx = center - barW - 2, rx = center + 2;
            if (bVal > 0) {
                svg += '<rect x="' + bx.toFixed(1) + '" y="' + (padT + plotH - bH).toFixed(1) + '" width="' + barW + '" height="' + bH.toFixed(1) + '" rx="3" fill="#0e7a67"><title>' + t.month + ' 借出 ' + bVal + ' 次</title></rect>';
                svg += '<text x="' + (bx + barW / 2).toFixed(1) + '" y="' + (padT + plotH - bH - 5).toFixed(1) + '" text-anchor="middle" font-size="10.5" fill="#0e6a5a" font-weight="600">' + bVal + '</text>';
            }
            if (rVal > 0) {
                svg += '<rect x="' + rx.toFixed(1) + '" y="' + (padT + plotH - rH).toFixed(1) + '" width="' + barW + '" height="' + rH.toFixed(1) + '" rx="3" fill="#e3a34b"><title>' + t.month + ' 归还 ' + rVal + ' 次</title></rect>';
                svg += '<text x="' + (rx + barW / 2).toFixed(1) + '" y="' + (padT + plotH - rH - 5).toFixed(1) + '" text-anchor="middle" font-size="10.5" fill="#b0741f" font-weight="600">' + rVal + '</text>';
            }
            const monthLabel = parseInt(String(t.month).slice(5), 10) + '月';
            svg += '<text x="' + center.toFixed(1) + '" y="' + (H - 12) + '" text-anchor="middle" font-size="11.5" fill="#7b8a85">' + monthLabel + '</text>';
        });
        svg += '</svg>';
        return svg;
    }

    ROUTES.dashboard = {
        title: '数据看板',
        subtitle: '馆藏、借阅与读者数据总览',
        async render(view) {
            const res = await API.get('/dashboard/stats');
            const d = res.data || {};
            const u = state.user;
            const ov = d.overview || {};
            const my = d.my || {active: 0, overdue: 0, returned: 0, total: 0};
            const hour = new Date().getHours();
            const greet = hour < 6 ? '夜深了' : hour < 12 ? '上午好' : hour < 14 ? '中午好' : hour < 18 ? '下午好' : '晚上好';
            const cats = d.categoryStats || [];
            const trend = d.monthlyTrend || [];
            const hotBooks = d.hotBooks || [];
            const recent = d.recentBorrows || [];
            const maxHot = Math.max(1, ...hotBooks.map(function (b) { return b.borrowCount || 0; }));

            const legendHtml = cats.map(function (c, i) {
                return '<div class="legend-item"><span class="legend-name"><i class="dot" style="background:' + DONUT_COLORS[i % DONUT_COLORS.length] + '"></i>' + esc(c.name) + '</span><span class="legend-value">' + c.value + ' 种</span></div>';
            }).join('');

            const hotHtml = hotBooks.length === 0 ? emptyHtml('暂无借阅排行', '有借阅记录后将在此展示') : hotBooks.map(function (b, i) {
                const pct = Math.max(6, Math.round((b.borrowCount || 0) / maxHot * 100));
                return '<div class="hot-item" data-hot-id="' + b.id + '" style="cursor:pointer;">' +
                    '<span class="rank ' + (i < 3 ? 'top' : '') + '">' + (i + 1) + '</span>' +
                    coverHtml(b, 'cover-sm') +
                    '<div class="hot-info"><div class="hot-title">' + esc(b.title) + '</div>' +
                    '<div class="hot-meta">' + esc(b.author) + ' · ' + esc(b.categoryName || '未分类') + '</div>' +
                    '<div class="hot-bar"><i style="width:' + pct + '%"></i></div></div>' +
                    '<span class="hot-count">' + (b.borrowCount || 0) + ' 次</span></div>';
            }).join('');

            const recentHtml = recent.length === 0 ? emptyHtml('暂无借阅记录', '借阅图书后会出现在这里') : recent.map(function (r) {
                return '<div class="recent-item" data-book-id="' + r.bookId + '" style="cursor:pointer;">' +
                    '<span class="avatar ' + avatarClass(r.realName || r.username) + '">' + esc(App.initials(r.realName || r.username)) + '</span>' +
                    '<div class="recent-info"><b>' + esc(r.realName || r.username) + ' 借阅了《' + esc(r.bookTitle) + '》</b>' +
                    '<span>借出 ' + fmtDate(r.borrowDate) + ' · 应还 ' + fmtDate(r.dueDate) + (r.returnDate ? ' · 归还 ' + fmtDate(r.returnDate) : '') + '</span></div>' +
                    borrowBadge(r) + '</div>';
            }).join('');

            view.innerHTML =
                '<div class="greeting">' +
                '  <div><h2>' + greet + '，' + esc(u.realName) + '</h2>' +
                '    <p>' + (isAdmin() ? '欢迎回到知阅后台，今天也一起把图书馆管理得井井有条。' : '欢迎回到知阅，发现一本好书，开启今天的阅读时光。') + '</p></div>' +
                '  <div class="greet-chips">' +
                '    <div class="greet-chip"><b>' + (my.active || 0) + '</b><span>当前借阅</span></div>' +
                '    <div class="greet-chip ' + (my.overdue > 0 ? 'alert' : '') + '"><b>' + (my.overdue || 0) + '</b><span>逾期未还</span></div>' +
                '    <div class="greet-chip"><b>' + (my.returned || 0) + '</b><span>已归还</span></div>' +
                '  </div>' +
                '  <a class="btn btn-soft btn-sm dash-screen-btn" href="#/screen" title="全屏可视化数据大屏">' + icon('eye', 15) + '<span>数据大屏</span></a>' +
                '</div>' +
                '<div class="stat-grid">' +
                '  <div class="stat-card"><div class="stat-icon teal">' + icon('book', 19) + '</div><div><div class="stat-label">馆藏图书</div><div class="stat-value">' + (ov.bookTitles || 0) + '</div><div class="stat-foot">共 ' + (ov.totalStock || 0) + ' 册馆藏</div></div></div>' +
                '  <div class="stat-card"><div class="stat-icon green">' + icon('layers', 19) + '</div><div><div class="stat-label">当前可借</div><div class="stat-value">' + (ov.availableStock || 0) + '</div><div class="stat-foot">在架可借册数</div></div></div>' +
                '  <div class="stat-card"><div class="stat-icon blue">' + icon('users', 19) + '</div><div><div class="stat-label">系统用户</div><div class="stat-value">' + (ov.userCount || 0) + '</div><div class="stat-foot">管理员与读者</div></div></div>' +
                '  <div class="stat-card"><div class="stat-icon amber">' + icon('swap', 19) + '</div><div><div class="stat-label">当前借出</div><div class="stat-value">' + (ov.activeBorrows || 0) + '</div><div class="stat-foot ' + (ov.overdueCount > 0 ? 'text-red' : '') + '">其中逾期 ' + (ov.overdueCount || 0) + ' 本</div></div></div>' +
                '  <div class="stat-card"><div class="stat-icon ' + (ov.overdueCount > 0 ? 'red' : 'green') + '">' + icon('clock', 19) + '</div><div><div class="stat-label">今日借阅</div><div class="stat-value">' + (ov.todayBorrows || 0) + '</div><div class="stat-foot">历史累计 ' + (ov.totalBorrows || 0) + ' 次</div></div></div>' +
                '</div>' +
                '<div class="dash-grid">' +
                '  <div class="card card-pad"><div class="card-head"><h3>馆藏分类分布</h3><span class="card-sub">按图书种数统计</span></div>' +
                '    <div class="chart-donut">' + buildDonut(cats) + '<div class="legend">' + (legendHtml || emptyHtml('暂无分类', '')) + '</div></div>' +
                '  </div>' +
                '  <div class="card card-pad"><div class="card-head"><h3>近 6 个月借还趋势</h3><span class="card-sub">借出与归还次数</span></div>' +
                '    ' + buildTrend(trend) +
                '    <div class="chart-legend"><span><i class="dot" style="background:#0e7a67"></i>借出次数</span><span><i class="dot" style="background:#e3a34b"></i>归还次数</span></div>' +
                '  </div>' +
                '</div>' +
                '<div class="dash-grid-2">' +
                '  <div class="card card-pad"><div class="card-head"><h3>热门图书 TOP 5</h3><span class="card-sub">按累计借阅次数</span></div>' +
                '    <div class="hot-list">' + hotHtml + '</div>' +
                '  </div>' +
                '  <div class="card card-pad"><div class="card-head"><h3>' + (isAdmin() ? '最近借阅动态' : '我的最近借阅') + '</h3><span class="card-sub">按借阅时间倒序</span></div>' +
                '    <div class="recent-list">' + recentHtml + '</div>' +
                '  </div>' +
                '</div>';

            view.querySelectorAll('[data-hot-id]').forEach(function (el) {
                el.addEventListener('click', function () { openBookDetail(Number(el.getAttribute('data-hot-id'))); });
            });
            view.querySelectorAll('[data-book-id]').forEach(function (el) {
                el.addEventListener('click', function () { openBookDetail(Number(el.getAttribute('data-book-id'))); });
            });
        }
    };

    /* ============================================================
     * 图书详情 / 借阅 / 图书表单
     * ============================================================ */
    async function doBorrow(book, after) {
        const ok = await confirmDialog({
            title: '确认借阅',
            message: '确定要借阅《' + book.title + '》吗？借期 30 天，请按期归还；逾期将按 ¥0.50/天 计收罚金。',
            confirmText: '确认借阅'
        });
        if (!ok) return;
        try {
            const res = await API.post('/borrows', {bookId: book.id});
            toast('借阅成功！应还日期：' + fmtDate(res.data.dueDate));
            if (after) after();
        } catch (e) {
            toast(e.message, 'error');
        }
    }

    async function openBookDetail(bookId) {
        let book;
        try {
            const res = await API.get('/books/' + bookId);
            book = res.data;
        } catch (e) {
            toast(e.message, 'error');
            return;
        }
        const available = book.status === 'ON_SHELF' && book.availableStock > 0;
        modal({
            title: '图书详情',
            size: 'lg',
            body: '<div class="book-detail">' +
                coverHtml(book, 'cover-lg') +
                '<div class="book-detail-info">' +
                '  <h3>' + esc(book.title) + '</h3>' +
                '  <p class="book-sub">' + esc(book.author) + ' 著 · ' + esc(book.publisher || '出版社未知') + '</p>' +
                '  <div class="stock-line">' + bookStatusBadge(book.status) +
                '    <span class="badge badge-teal">' + esc(book.categoryName || '未分类') + '</span>' +
                '    <span class="badge badge-blue">可借 ' + book.availableStock + ' / 馆藏 ' + book.totalStock + '</span>' +
                '    <span class="badge badge-gray">累计借阅 ' + (book.borrowCount || 0) + ' 次</span></div>' +
                '  <div class="detail-grid" style="margin-top:16px;">' +
                '    <div class="detail-item"><div class="detail-label">ISBN</div><div class="detail-value">' + esc(book.isbn) + '</div></div>' +
                '    <div class="detail-item"><div class="detail-label">定价</div><div class="detail-value">¥' + money(book.price) + '</div></div>' +
                '    <div class="detail-item"><div class="detail-label">出版日期</div><div class="detail-value">' + fmtDate(book.publishDate) + '</div></div>' +
                '    <div class="detail-item"><div class="detail-label">上架时间</div><div class="detail-value">' + fmtDateTime(book.createdAt) + '</div></div>' +
                '  </div>' +
                '  <p class="book-detail-desc">' + esc(book.description || '暂无简介。') + '</p>' +
                '</div></div>',
            footer: '<button type="button" class="btn btn-ghost" data-act="close">关闭</button>' +
                (available ? '<button type="button" class="btn btn-primary" data-act="borrow">' + icon('swap', 16) + '借阅此书</button>' : ''),
            onMount(el, close) {
                el.querySelector('[data-act="close"]').addEventListener('click', close);
                const borrowBtn = el.querySelector('[data-act="borrow"]');
                if (borrowBtn) borrowBtn.addEventListener('click', function () {
                    close();
                    doBorrow(book, function () { App.route(); });
                });
            }
        });
    }

    function openBookForm(book, onSaved) {
        const editing = !!book;
        const borrowed = editing ? Math.max(0, (book.totalStock || 0) - (book.availableStock || 0)) : 0;
        const b = book || {};
        modal({
            title: editing ? '编辑图书' : '新增图书',
            size: 'lg',
            body: '<form id="book-form" autocomplete="off" novalidate>' +
                '<div class="form-row">' +
                '  <div class="field"><label>书名<span class="req">*</span></label><input class="input" id="bf-title" value="' + esc(b.title || '') + '" placeholder="请输入书名"></div>' +
                '  <div class="field"><label>作者<span class="req">*</span></label><input class="input" id="bf-author" value="' + esc(b.author || '') + '" placeholder="请输入作者"></div>' +
                '</div>' +
                '<div class="form-row">' +
                '  <div class="field"><label>ISBN<span class="req">*</span></label><input class="input" id="bf-isbn" value="' + esc(b.isbn || '') + '" placeholder="10~20 位数字、X 或连字符"></div>' +
                '  <div class="field"><label>图书分类<span class="req">*</span></label><select class="input" id="bf-category">' + categoryOptions(b.categoryId) + '</select></div>' +
                '</div>' +
                '<div class="form-row">' +
                '  <div class="field"><label>出版社</label><input class="input" id="bf-publisher" value="' + esc(b.publisher || '') + '" placeholder="选填"></div>' +
                '  <div class="field"><label>出版日期</label><input class="input" id="bf-publish-date" type="date" value="' + esc(b.publishDate ? fmtDate(b.publishDate) : '') + '"></div>' +
                '</div>' +
                '<div class="form-row">' +
                '  <div class="field"><label>定价（元）</label><input class="input" id="bf-price" type="number" min="0" step="0.01" value="' + (b.price !== undefined && b.price !== null ? esc(b.price) : '') + '" placeholder="0.00"></div>' +
                '  <div class="field"><label>馆藏总库存（册）<span class="req">*</span></label><input class="input" id="bf-stock" type="number" min="0" step="1" value="' + (b.totalStock !== undefined && b.totalStock !== null ? esc(b.totalStock) : '1') + '" placeholder="请输入整数">' +
                (editing && borrowed > 0 ? '<div class="form-hint">当前有 ' + borrowed + ' 册在借，总库存不能小于 ' + borrowed + '</div>' : '') + '</div>' +
                '</div>' +
                '<div class="form-row">' +
                '  <div class="field"><label>上架状态</label><select class="input" id="bf-status">' +
                '    <option value="ON_SHELF"' + (b.status !== 'OFF_SHELF' ? ' selected' : '') + '>在架（可借阅）</option>' +
                '    <option value="OFF_SHELF"' + (b.status === 'OFF_SHELF' ? ' selected' : '') + '>已下架</option>' +
                '  </select></div>' +
                '  <div class="field"><label>封面图片</label>' +
                '    <div class="upload-box">' +
                '      <div class="upload-preview" id="bf-preview">' + (b.coverUrl ? '<img src="' + esc(resolveAsset(b.coverUrl)) + '" alt="封面">' : icon('image', 22)) + '</div>' +
                '      <div class="upload-meta"><b>上传封面（可选）</b>支持 jpg / png / gif / webp，不超过 5MB<br>' +
                '        <button type="button" class="btn btn-ghost btn-sm" id="bf-upload-btn" style="margin-top:7px;">' + icon('upload', 14) + '选择图片</button>' +
                '        <button type="button" class="btn btn-link" id="bf-remove-cover" style="margin-left:8px;' + (b.coverUrl ? '' : 'display:none;') + '">移除</button>' +
                '      </div>' +
                '      <input type="file" id="bf-file" accept="image/png,image/jpeg,image/gif,image/webp" class="hidden">' +
                '      <input type="hidden" id="bf-cover" value="' + esc(b.coverUrl || '') + '">' +
                '    </div></div>' +
                '</div>' +
                '<div class="field"><label>图书简介</label><textarea class="input" id="bf-desc" placeholder="选填，最多 2000 字">' + esc(b.description || '') + '</textarea></div>' +
                '<div class="form-error hidden" id="bf-error"></div>' +
                '</form>',
            footer: '<button type="button" class="btn btn-ghost" data-act="cancel">取消</button>' +
                '<button type="submit" form="book-form" class="btn btn-primary" id="bf-save">' + icon('check', 16) + (editing ? '保存修改' : '新增图书') + '</button>',
            onMount(el, close) {
                const errEl = el.querySelector('#bf-error');
                const showErr = function (msg) { errEl.textContent = msg; errEl.classList.remove('hidden'); };
                const clearErr = function () { errEl.classList.add('hidden'); };
                const fileInput = el.querySelector('#bf-file');
                const uploadBtn = el.querySelector('#bf-upload-btn');
                const preview = el.querySelector('#bf-preview');
                const coverInput = el.querySelector('#bf-cover');
                const removeBtn = el.querySelector('#bf-remove-cover');

                uploadBtn.addEventListener('click', function () { fileInput.click(); });
                fileInput.addEventListener('change', async function () {
                    const file = fileInput.files && fileInput.files[0];
                    if (!file) return;
                    if (file.size > 5 * 1024 * 1024) { toast('图片大小不能超过 5MB', 'error'); fileInput.value = ''; return; }
                    if (!/^image\/(png|jpeg|gif|webp)$/.test(file.type)) { toast('仅支持 jpg / png / gif / webp 图片', 'error'); fileInput.value = ''; return; }
                    uploadBtn.disabled = true;
                    const oldHtml = uploadBtn.innerHTML;
                    uploadBtn.innerHTML = '<span class="spin" style="display:inline-flex;">' + icon('refresh', 14) + '</span>上传中...';
                    try {
                        const res = await API.upload('/upload/image', file);
                        coverInput.value = res.data.url;
                        preview.innerHTML = '<img src="' + esc(resolveAsset(res.data.url)) + '" alt="封面">';
                        removeBtn.style.display = 'inline';
                        toast('封面上传成功');
                    } catch (e) {
                        toast(e.message, 'error');
                    } finally {
                        uploadBtn.disabled = false;
                        uploadBtn.innerHTML = oldHtml;
                        fileInput.value = '';
                    }
                });
                removeBtn.addEventListener('click', function () {
                    coverInput.value = '';
                    preview.innerHTML = icon('image', 22);
                    removeBtn.style.display = 'none';
                });

                el.querySelector('[data-act="cancel"]').addEventListener('click', close);
                el.querySelector('#book-form').addEventListener('submit', async function (e) {
                    e.preventDefault();
                    clearErr();
                    const payload = {
                        title: el.querySelector('#bf-title').value.trim(),
                        author: el.querySelector('#bf-author').value.trim(),
                        isbn: el.querySelector('#bf-isbn').value.trim(),
                        categoryId: el.querySelector('#bf-category').value ? Number(el.querySelector('#bf-category').value) : null,
                        publisher: el.querySelector('#bf-publisher').value.trim() || null,
                        publishDate: el.querySelector('#bf-publish-date').value || null,
                        price: el.querySelector('#bf-price').value === '' ? 0 : Number(el.querySelector('#bf-price').value),
                        totalStock: el.querySelector('#bf-stock').value === '' ? null : Number(el.querySelector('#bf-stock').value),
                        status: el.querySelector('#bf-status').value,
                        coverUrl: coverInput.value || null,
                        description: el.querySelector('#bf-desc').value.trim() || null
                    };
                    if (!payload.title || !payload.author || !payload.isbn) { showErr('请填写书名、作者和 ISBN'); return; }
                    if (!payload.categoryId) { showErr('请选择图书分类'); return; }
                    if (payload.totalStock === null || !Number.isInteger(payload.totalStock) || payload.totalStock < 0) { showErr('馆藏总库存需为不小于 0 的整数'); return; }
                    if (payload.price === null || isNaN(payload.price) || payload.price < 0) { showErr('请输入正确的定价'); return; }
                    const saveBtn = el.querySelector('#bf-save');
                    const oldHtml = saveBtn.innerHTML;
                    saveBtn.disabled = true;
                    saveBtn.innerHTML = '<span class="spin" style="display:inline-flex;">' + icon('refresh', 16) + '</span>保存中...';
                    try {
                        const res = editing ? await API.put('/books/' + book.id, payload) : await API.post('/books', payload);
                        toast(res.message || '保存成功');
                        close();
                        if (onSaved) onSaved();
                    } catch (e2) {
                        showErr(e2.message);
                        saveBtn.disabled = false;
                        saveBtn.innerHTML = oldHtml;
                    }
                });
            }
        });
    }

    /* ============================================================
     * 图书管理 / 图书检索
     * ============================================================ */
    ROUTES.books = {
        title: '图书管理',
        subtitle: '多条件检索、分页浏览与馆藏维护',
        async render(view, params) {
            const admin = isAdmin();
            document.querySelector('.topbar-title h2').textContent = admin ? '图书管理' : '图书检索';
            document.querySelector('.topbar-title p').textContent = admin ? '维护馆藏图书，支持多条件检索、分页浏览与封面上传' : '按书名、作者、ISBN、分类快速查找馆藏图书';
            await App.ensureCategories();
            const q = {
                keyword: '', categoryId: params.categoryId || '', status: '', availableOnly: false,
                sort: 'newest', page: 1, size: 8
            };
            let currentList = [];

            view.innerHTML =
                '<div class="page-head"><div><h1>' + (admin ? '图书管理' : '图书检索') + '</h1>' +
                '<p>' + (admin ? '支持按关键词、分类、状态组合查询，并可新增、编辑、下架或删除图书。' : '在馆藏中寻找你想读的那一本，查看库存后即可一键借阅。') + '</p></div>' +
                '<div class="page-head-actions">' + (admin ? '<button type="button" class="btn btn-primary" id="bk-add">' + icon('plus', 16) + '新增图书</button>' : '') + '</div></div>' +
                '<div class="filters">' +
                '  <div class="input-icon">' + icon('search', 16) + '<input class="input" id="bk-kw" placeholder="搜索书名 / 作者 / ISBN / 出版社"></div>' +
                '  <select class="input" id="bk-cat"><option value="">全部分类</option>' + (state.categories || []).map(function (c) {
                    return '<option value="' + c.id + '"' + (String(q.categoryId) === String(c.id) ? ' selected' : '') + '>' + esc(c.name) + '</option>';
                }).join('') + '</select>' +
                '  <select class="input" id="bk-status"><option value="">全部状态</option><option value="ON_SHELF">在架</option><option value="OFF_SHELF">已下架</option></select>' +
                '  <select class="input" id="bk-sort"><option value="newest">最新上架</option><option value="hot">借阅热度</option><option value="title">书名排序</option><option value="stock">库存优先</option></select>' +
                '  <label class="check"><input type="checkbox" id="bk-avail">仅看可借</label>' +
                '  <span class="spacer"></span>' +
                '  <button type="button" class="btn btn-ghost btn-sm" id="bk-reset">' + icon('refresh', 14) + '重置</button>' +
                '</div>' +
                '<div class="card"><div class="card-pad">' +
                '  <div class="table-wrap" id="bk-table"></div>' +
                '  <div class="pagination" id="bk-pager"></div>' +
                '</div></div>';

            const tableEl = view.querySelector('#bk-table');
            const pagerEl = view.querySelector('#bk-pager');

            async function load() {
                tableEl.innerHTML = '<div class="empty"><b>正在加载图书</b><span>请稍候…</span></div>';
                try {
                    const res = await API.get('/books', {
                        keyword: q.keyword, categoryId: q.categoryId, status: q.status,
                        availableOnly: q.availableOnly ? true : undefined, sort: q.sort, page: q.page, size: q.size
                    });
                    const pageData = res.data;
                    currentList = pageData.list || [];
                    renderRows(pageData);
                    bindPagination(pagerEl, pageData, function (p) { q.page = p; load(); });
                } catch (e) {
                    if (e.code === 401) return;
                    tableEl.innerHTML = emptyHtml('加载失败', e.message);
                    pagerEl.innerHTML = '';
                }
            }

            function renderRows(pageData) {
                const list = pageData.list || [];
                if (list.length === 0) {
                    tableEl.innerHTML = emptyHtml('没有找到匹配的图书', '试试调整关键词或筛选条件');
                    return;
                }
                let html = '<table class="table"><thead><tr>' +
                    '<th>图书</th><th>分类</th><th>出版社 / 出版日期</th><th>定价</th><th>可借 / 馆藏</th><th>借阅热度</th><th>状态</th><th>操作</th>' +
                    '</tr></thead><tbody>';
                list.forEach(function (b) {
                    const canBorrow = b.status === 'ON_SHELF' && b.availableStock > 0;
                    const stockCls = b.availableStock > 0 ? 'badge-green' : 'badge-red';
                    html += '<tr>' +
                        '<td><div class="book-cell">' + coverHtml(b) + '<div><div class="book-title">' + esc(b.title) + '</div>' +
                        '<div class="book-meta">' + esc(b.author) + ' · ISBN ' + esc(b.isbn) + '</div></div></div></td>' +
                        '<td><span class="badge badge-teal">' + esc(b.categoryName || '未分类') + '</span></td>' +
                        '<td><div>' + esc(b.publisher || '—') + '</div><div class="cell-sub">' + fmtDate(b.publishDate) + '</div></td>' +
                        '<td class="nowrap">¥' + money(b.price) + '</td>' +
                        '<td><span class="badge ' + stockCls + '">' + b.availableStock + ' / ' + b.totalStock + '</span></td>' +
                        '<td class="nowrap">' + (b.borrowCount || 0) + ' 次</td>' +
                        '<td>' + bookStatusBadge(b.status) + '</td>' +
                        '<td><div class="actions">' +
                        '  <button type="button" class="btn btn-sm btn-soft" data-act="borrow" data-id="' + b.id + '" ' + (canBorrow ? '' : 'disabled') + ' title="' + (canBorrow ? '借阅这本书' : '当前不可借阅') + '">借阅</button>' +
                        '  <button type="button" class="btn btn-sm btn-ghost" data-act="detail" data-id="' + b.id + '">详情</button>' +
                        (admin ? '  <button type="button" class="btn btn-sm btn-ghost btn-icon-sm" data-act="edit" data-id="' + b.id + '" title="编辑图书" aria-label="编辑图书">' + icon('edit', 14) + '</button>' +
                            '  <button type="button" class="btn btn-sm btn-danger btn-icon-sm" data-act="delete" data-id="' + b.id + '" title="删除图书" aria-label="删除图书">' + icon('trash', 14) + '</button>' : '') +
                        '</div></td></tr>';
                });
                html += '</tbody></table>';
                tableEl.innerHTML = html;
            }

            tableEl.addEventListener('click', async function (e) {
                const btn = e.target.closest('[data-act]');
                if (!btn || btn.disabled) return;
                const id = Number(btn.getAttribute('data-id'));
                const act = btn.getAttribute('data-act');
                const book = currentList.find(function (x) { return x.id === id; });
                if (!book) return;
                if (act === 'borrow') {
                    doBorrow(book, load);
                } else if (act === 'detail') {
                    openBookDetail(id);
                } else if (act === 'edit') {
                    openBookForm(book, function () { state.categories = []; load(); });
                } else if (act === 'delete') {
                    const ok = await confirmDialog({
                        title: '删除图书', message: '确定要删除《' + book.title + '》吗？删除后不可恢复；若存在借阅记录将无法删除。',
                        confirmText: '删除', danger: true
                    });
                    if (!ok) return;
                    try {
                        await API.del('/books/' + id);
                        toast('图书已删除');
                        state.categories = [];
                        load();
                    } catch (err) {
                        toast(err.message, 'error');
                    }
                }
            });

            view.querySelector('#bk-kw').addEventListener('input', debounce(function (e) {
                q.keyword = e.target.value.trim(); q.page = 1; load();
            }, 320));
            view.querySelector('#bk-cat').addEventListener('change', function (e) { q.categoryId = e.target.value; q.page = 1; load(); });
            view.querySelector('#bk-status').addEventListener('change', function (e) { q.status = e.target.value; q.page = 1; load(); });
            view.querySelector('#bk-sort').addEventListener('change', function (e) { q.sort = e.target.value; q.page = 1; load(); });
            view.querySelector('#bk-avail').addEventListener('change', function (e) { q.availableOnly = e.target.checked; q.page = 1; load(); });
            view.querySelector('#bk-reset').addEventListener('click', function () {
                q.keyword = ''; q.categoryId = ''; q.status = ''; q.availableOnly = false; q.sort = 'newest'; q.page = 1;
                view.querySelector('#bk-kw').value = '';
                view.querySelector('#bk-cat').value = '';
                view.querySelector('#bk-status').value = '';
                view.querySelector('#bk-sort').value = 'newest';
                view.querySelector('#bk-avail').checked = false;
                load();
            });
            const addBtn = view.querySelector('#bk-add');
            if (addBtn) addBtn.addEventListener('click', function () {
                openBookForm(null, function () { state.categories = []; load(); });
            });

            await load();
        }
    };

    /* ============================================================
     * 图书分类
     * ============================================================ */
    function openCategoryForm(cat, onSaved) {
        const editing = !!cat;
        const c = cat || {};
        modal({
            title: editing ? '编辑分类' : '新增分类',
            body: '<form id="cat-form" autocomplete="off" novalidate>' +
                '<div class="form-row">' +
                '  <div class="field"><label>分类名称<span class="req">*</span></label><input class="input" id="cf-name" value="' + esc(c.name || '') + '" placeholder="2~20 个字符"></div>' +
                '  <div class="field"><label>分类编码<span class="req">*</span></label><input class="input" id="cf-code" value="' + esc(c.code || '') + '" placeholder="如 LIT、CS（大写字母/数字/_）"></div>' +
                '</div>' +
                '<div class="form-row">' +
                '  <div class="field"><label>排序值</label><input class="input" id="cf-sort" type="number" step="1" value="' + (c.sortOrder !== undefined && c.sortOrder !== null ? esc(c.sortOrder) : '0') + '"><div class="form-hint">数值越小越靠前</div></div>' +
                '  <div class="field"><label>分类描述</label><input class="input" id="cf-desc" value="' + esc(c.description || '') + '" placeholder="选填，最多 200 字"></div>' +
                '</div>' +
                '<div class="form-error hidden" id="cf-error"></div>' +
                '</form>',
            footer: '<button type="button" class="btn btn-ghost" data-act="cancel">取消</button>' +
                '<button type="submit" form="cat-form" class="btn btn-primary" id="cf-save">' + icon('check', 16) + (editing ? '保存修改' : '新增分类') + '</button>',
            onMount(el, close) {
                const errEl = el.querySelector('#cf-error');
                el.querySelector('[data-act="cancel"]').addEventListener('click', close);
                el.querySelector('#cat-form').addEventListener('submit', async function (e) {
                    e.preventDefault();
                    errEl.classList.add('hidden');
                    const payload = {
                        name: el.querySelector('#cf-name').value.trim(),
                        code: el.querySelector('#cf-code').value.trim(),
                        sortOrder: Number(el.querySelector('#cf-sort').value || 0),
                        description: el.querySelector('#cf-desc').value.trim() || null
                    };
                    if (!payload.name || !payload.code) { errEl.textContent = '请填写分类名称和编码'; errEl.classList.remove('hidden'); return; }
                    const btn = el.querySelector('#cf-save');
                    const oldHtml = btn.innerHTML;
                    btn.disabled = true;
                    btn.innerHTML = '<span class="spin" style="display:inline-flex;">' + icon('refresh', 16) + '</span>保存中...';
                    try {
                        const res = editing ? await API.put('/categories/' + cat.id, payload) : await API.post('/categories', payload);
                        toast(res.message || '保存成功');
                        state.categories = [];
                        close();
                        if (onSaved) onSaved();
                    } catch (e2) {
                        errEl.textContent = e2.message;
                        errEl.classList.remove('hidden');
                        btn.disabled = false;
                        btn.innerHTML = oldHtml;
                    }
                });
            }
        });
    }

    ROUTES.categories = {
        title: '图书分类',
        subtitle: '按主题浏览馆藏分类',
        async render(view) {
            const admin = isAdmin();
            const cats = await App.ensureCategories(true);
            view.innerHTML =
                '<div class="page-head"><div><h1>图书分类</h1><p>' + (admin ? '维护馆藏分类体系，点击分类卡片可查看该分类下的图书。' : '点击任意分类卡片，查看该分类下的全部图书。') + '</p></div>' +
                '<div class="page-head-actions">' + (admin ? '<button type="button" class="btn btn-primary" id="cat-add">' + icon('plus', 16) + '新增分类</button>' : '') + '</div></div>' +
                '<div class="cat-grid" id="cat-grid"></div>';

            const grid = view.querySelector('#cat-grid');
            if (cats.length === 0) {
                grid.innerHTML = '<div class="card card-pad" style="grid-column:1/-1;">' + emptyHtml('还没有图书分类', admin ? '点击右上角“新增分类”创建第一个分类' : '请联系管理员添加分类') + '</div>';
            } else {
                grid.innerHTML = cats.map(function (c, idx) {
                    const color = CAT_COLORS[idx % CAT_COLORS.length];
                    const actionHtml = admin ? '<div class="cat-actions">' +
                        '<button type="button" class="btn btn-sm btn-ghost" data-act="edit" data-id="' + c.id + '">' + icon('edit', 13) + '编辑</button>' +
                        '<button type="button" class="btn btn-sm btn-danger" data-act="delete" data-id="' + c.id + '">' + icon('trash', 13) + '</button>' +
                        '</div>' : '<span class="text-muted" style="font-size:12px;">查看图书 ' + icon('chevronRight', 13) + '</span>';
                    return '<div class="cat-card" data-cat-id="' + c.id + '">' +
                        '<div class="cat-head"><div class="cat-icon" style="background:linear-gradient(140deg,' + color[0] + ',' + color[1] + ')">' + esc(String(c.name || '分').charAt(0)) + '</div>' +
                        '<span class="cat-code">' + esc(c.code) + '</span></div>' +
                        '<h3 class="cat-name">' + esc(c.name) + '</h3>' +
                        '<p class="cat-desc">' + esc(c.description || '暂无分类描述') + '</p>' +
                        '<div class="cat-foot"><span><b>' + (c.bookCount || 0) + '</b>种图书</span>' + actionHtml + '</div>' +
                        '</div>';
                }).join('');
            }

            grid.addEventListener('click', async function (e) {
                const btn = e.target.closest('[data-act]');
                const card = e.target.closest('.cat-card');
                if (!card) return;
                const id = Number(card.getAttribute('data-cat-id'));
                const cat = cats.find(function (x) { return x.id === id; });
                if (btn) {
                    e.stopPropagation();
                    if (!cat) return;
                    if (btn.getAttribute('data-act') === 'edit') {
                        openCategoryForm(cat, function () { App.route(); });
                    } else if (btn.getAttribute('data-act') === 'delete') {
                        const ok = await confirmDialog({
                            title: '删除分类', message: '确定要删除分类“' + cat.name + '”吗？分类下存在图书时无法删除。',
                            confirmText: '删除', danger: true
                        });
                        if (!ok) return;
                        try {
                            await API.del('/categories/' + id);
                            toast('分类已删除');
                            state.categories = [];
                            App.route();
                        } catch (err) {
                            toast(err.message, 'error');
                        }
                    }
                    return;
                }
                App.navigate('#/books?categoryId=' + id);
            });

            const addBtn = view.querySelector('#cat-add');
            if (addBtn) addBtn.addEventListener('click', function () {
                openCategoryForm(null, function () { App.route(); });
            });
        }
    };

    /* ============================================================
     * 我的借阅
     * ============================================================ */
    async function doReturn(rec, after) {
        const extra = rec.status === 'OVERDUE'
            ? '该书已逾期 ' + (rec.overdueDays || 0) + ' 天，归还时将按 ¥0.50/天 计算逾期罚金。'
            : '归还后库存将立即恢复，感谢按时归还。';
        const ok = await confirmDialog({
            title: '确认归还', message: '确定归还《' + rec.bookTitle + '》吗？' + extra,
            confirmText: '确认归还'
        });
        if (!ok) return;
        try {
            const res = await API.post('/borrows/' + rec.id + '/return');
            const fine = Number((res.data && res.data.fine) || 0);
            toast(fine > 0 ? '归还成功，逾期罚金 ¥' + fine.toFixed(2) : '归还成功，感谢按时归还');
            if (after) after();
        } catch (e) {
            toast(e.message, 'error');
        }
    }

    async function doRenew(rec, after) {
        const ok = await confirmDialog({
            title: '确认续借', message: '确定续借《' + rec.bookTitle + '》吗？应还日期将延长 15 天，每本图书最多续借 1 次。',
            confirmText: '确认续借'
        });
        if (!ok) return;
        try {
            const res = await API.post('/borrows/' + rec.id + '/renew');
            toast('续借成功，新的应还日期：' + fmtDate(res.data.dueDate));
            if (after) after();
        } catch (e) {
            toast(e.message, 'error');
        }
    }

    /* ---------------- 罚金缴纳：支付宝沙箱 / 本地模拟收银台 ---------------- */
    async function doPayFine(rec, after) {
        let order;
        try {
            const res = await API.post('/fines/' + rec.id + '/pay', {});
            order = res.data;
        } catch (e) {
            toast(e.message, 'error');
            return;
        }
        if (!order) return;
        if (order.payUrl) {
            modal({
                title: '前往支付宝沙箱收银台',
                size: 'sm',
                body: '<div class="pay-box pay-box-alipay">' +
                    '<div class="pay-amount">¥' + money(order.amount) + '</div>' +
                    '<p class="pay-desc">《' + esc(rec.bookTitle || order.bookTitle || '') + '》逾期罚金</p>' +
                    '<p class="pay-tip">商户订单号：' + esc(order.outTradeNo) + '</p>' +
                    '<p class="pay-tip">即将在新窗口打开支付宝沙箱收银台（RSA2 加签）。请使用沙箱买家账号完成付款，支付成功后将自动回跳并确认订单。</p>' +
                    '</div>',
                footer: '<button type="button" class="btn btn-ghost" data-act="cancel">取消</button>' +
                    '<a class="btn btn-primary" href="' + esc(order.payUrl) + '" target="_blank" rel="noopener" data-act="alipay-go">' + icon('shield', 15) + '前往支付</a>',
                onMount: function (el, close) {
                    el.querySelector('[data-act="cancel"]').addEventListener('click', close);
                    const go = el.querySelector('[data-act="alipay-go"]');
                    if (go) go.addEventListener('click', function () { close(); });
                }
            });
            return;
        }
        modal({
            title: '模拟收银台（支付宝沙箱未配置）',
            size: 'sm',
            body: '<div class="pay-box">' +
                '<div class="pay-amount">¥' + money(order.amount) + '</div>' +
                '<p class="pay-desc">《' + esc(rec.bookTitle || order.bookTitle || '') + '》逾期罚金</p>' +
                '<p class="pay-tip">商户订单号：' + esc(order.outTradeNo) + '</p>' +
                '<p class="pay-tip">当前未检测到支付宝沙箱 APPID / 密钥配置，系统自动切换为本地模拟收银台：点击“确认支付”即模拟支付成功并完成罚金结清。</p>' +
                '</div>',
            footer: '<button type="button" class="btn btn-ghost" data-act="cancel">取消</button>' +
                '<button type="button" class="btn btn-primary" data-act="pay">' + icon('shield', 15) + '确认支付 ¥' + money(order.amount) + '</button>',
            onMount: function (el, close) {
                el.querySelector('[data-act="cancel"]').addEventListener('click', close);
                const okBtn = el.querySelector('[data-act="pay"]');
                okBtn.addEventListener('click', async function () {
                    okBtn.disabled = true;
                    try {
                        await API.post('/fines/mock-confirm', {outTradeNo: order.outTradeNo});
                        close();
                        toast('支付成功，罚金已结清');
                        if (after) after();
                    } catch (e) {
                        toast(e.message, 'error');
                        okBtn.disabled = false;
                    }
                });
            }
        });
    }

    ROUTES['my-borrows'] = {
        title: '我的借阅',
        subtitle: '查看借阅记录，办理续借与归还',
        async render(view) {
            const q = {keyword: '', status: '', page: 1, size: 8};
            let currentList = [];
            let paidMap = {};
            view.innerHTML =
                '<div class="page-head"><div><h1>我的借阅</h1><p>这里记录了你借出的每一本书：可在应还日期前续借一次，逾期将按 ¥0.50/天 计收罚金。</p></div>' +
                '<div class="page-head-actions"><button type="button" class="btn btn-ghost" id="my-refresh">' + icon('refresh', 15) + '刷新</button></div></div>' +
                '<div class="filters">' +
                '  <div class="input-icon">' + icon('search', 16) + '<input class="input" id="my-kw" placeholder="搜索书名 / ISBN"></div>' +
                '  <select class="input" id="my-status"><option value="">全部状态</option><option value="BORROWED">借阅中</option><option value="OVERDUE">已逾期</option><option value="RETURNED">已归还</option></select>' +
                '  <span class="spacer"></span>' +
                '  <span class="text-muted" style="font-size:12px;">每本最多续借 1 次 · 单次延长 15 天</span>' +
                '</div>' +
                '<div class="card"><div class="card-pad"><div class="table-wrap" id="my-table"></div><div class="pagination" id="my-pager"></div></div></div>';

            const tableEl = view.querySelector('#my-table');
            const pagerEl = view.querySelector('#my-pager');

            function renderRows(pageData) {
                const list = pageData.list || [];
                if (list.length === 0) {
                    tableEl.innerHTML = emptyHtml('暂无借阅记录', '去图书检索页挑选一本喜欢的书吧');
                    return;
                }
                let html = '<table class="table"><thead><tr><th>图书</th><th>借出日期</th><th>应还日期</th><th>归还日期</th><th>状态</th><th>续借 / 罚金</th><th>操作</th></tr></thead><tbody>';
                list.forEach(function (r) {
                    const isReturned = r.status === 'RETURNED';
                    const fineNum = Number(r.fine) || 0;
                    const finePaid = paidMap[r.id] === 'PAID';
                    const needPay = isReturned && fineNum > 0 && !finePaid;
                    const canRenew = !isReturned && (r.renewCount || 0) < 1 && r.status !== 'OVERDUE' && todayStr() <= fmtDate(r.dueDate);
                    const renewTitle = isReturned ? '已归还，无需续借' : (r.renewCount >= 1 ? '已续借 1 次，不可再次续借' : (r.status === 'OVERDUE' ? '已逾期，请先归还' : '续借 15 天'));
                    html += '<tr>' +
                        '<td><div class="book-cell">' + coverHtml({title: r.bookTitle, coverUrl: r.bookCover}) +
                        '<div><div class="book-title">' + esc(r.bookTitle) + '</div><div class="book-meta">' + esc(r.bookAuthor || '') + ' · ISBN ' + esc(r.bookIsbn || '') + '</div></div></div></td>' +
                        '<td class="nowrap">' + fmtDate(r.borrowDate) + '</td>' +
                        '<td class="nowrap">' + fmtDate(r.dueDate) + (r.overdueDays > 0 && !isReturned ? '<div class="cell-sub text-red">已逾期 ' + r.overdueDays + ' 天</div>' : '') + '</td>' +
                        '<td class="nowrap">' + fmtDate(r.returnDate) + '</td>' +
                        '<td>' + borrowBadge(r) + '</td>' +
                        '<td><div>续借 ' + (r.renewCount || 0) + ' 次</div><div class="cell-sub ' + (fineNum > 0 ? 'text-red' : '') + '">罚金 ¥' + money(r.fine) +
                        (fineNum > 0 && isReturned ? (finePaid ? ' · <span class="text-ok">已结清</span>' : ' · <span class="text-amber">待缴</span>') : '') + '</div></td>' +
                        '<td><div class="actions">' +
                        (isReturned ? (needPay
                            ? '<button type="button" class="btn btn-sm btn-primary" data-act="payfine" data-id="' + r.id + '">' + icon('shield', 13) + '缴纳罚金</button>'
                            : '<span class="text-muted" style="font-size:12px;">已完成</span>') :
                            '<button type="button" class="btn btn-sm btn-soft" data-act="return" data-id="' + r.id + '">归还</button>' +
                            '<button type="button" class="btn btn-sm btn-ghost" data-act="renew" data-id="' + r.id + '" ' + (canRenew ? '' : 'disabled') + ' title="' + renewTitle + '">续借</button>') +
                        '</div></td></tr>';
                });
                html += '</tbody></table>';
                tableEl.innerHTML = html;
            }

            async function load() {
                tableEl.innerHTML = '<div class="empty"><b>正在加载</b><span>请稍候…</span></div>';
                try {
                    const results = await Promise.all([
                        API.get('/borrows/my', {keyword: q.keyword, status: q.status, page: q.page, size: q.size}),
                        API.get('/fines/my').catch(function () { return {data: []}; })
                    ]);
                    const res = results[0];
                    const pageData = res.data;
                    currentList = pageData.list || [];
                    paidMap = {};
                    (results[1].data || []).forEach(function (p) {
                        if (paidMap[p.borrowRecordId] === undefined) paidMap[p.borrowRecordId] = p.status;
                    });
                    renderRows(pageData);
                    bindPagination(pagerEl, pageData, function (p) { q.page = p; load(); });
                } catch (e) {
                    if (e.code === 401) return;
                    tableEl.innerHTML = emptyHtml('加载失败', e.message);
                }
            }

            tableEl.addEventListener('click', function (e) {
                const btn = e.target.closest('[data-act]');
                if (!btn || btn.disabled) return;
                const rec = currentList.find(function (x) { return x.id === Number(btn.getAttribute('data-id')); });
                if (!rec) return;
                if (btn.getAttribute('data-act') === 'return') doReturn(rec, load);
                if (btn.getAttribute('data-act') === 'renew') doRenew(rec, load);
                if (btn.getAttribute('data-act') === 'payfine') doPayFine(rec, load);
            });
            view.querySelector('#my-kw').addEventListener('input', debounce(function (e) {
                q.keyword = e.target.value.trim(); q.page = 1; load();
            }, 320));
            view.querySelector('#my-status').addEventListener('change', function (e) { q.status = e.target.value; q.page = 1; load(); });
            view.querySelector('#my-refresh').addEventListener('click', load);
            // 从支付宝收银台标签页切回本页时自动同步一次（后端会对未支付订单主动查单，状态即时刷新）
            const onVisible = function () { if (document.visibilityState === 'visible') load(); };
            document.addEventListener('visibilitychange', onVisible);
            window.addEventListener('hashchange', function () {
                document.removeEventListener('visibilitychange', onVisible);
            }, { once: true });
            await load();
            if (state.routeParams && state.routeParams.paid) {
                toast(state.routeParams.paid === '1' ? '支付成功，罚金已结清' : '支付未完成，请稍后重试', state.routeParams.paid === '1' ? '' : 'warn');
                history.replaceState(null, '', '#/my-borrows');
            }
        }
    };

    /* ============================================================
     * 借阅管理（管理员）
     * ============================================================ */
    ROUTES.borrows = {
        title: '借阅管理',
        subtitle: '查看全部借阅记录并办理归还',
        admin: true,
        async render(view) {
            const q = {keyword: '', status: '', page: 1, size: 10};
            let currentList = [];
            view.innerHTML =
                '<div class="page-head"><div><h1>借阅管理</h1><p>查看全部读者的借阅记录，支持按读者、书名、状态筛选，并可代为办理归还。</p></div>' +
                '<div class="page-head-actions"><button type="button" class="btn btn-ghost" id="br-refresh">' + icon('refresh', 15) + '刷新</button></div></div>' +
                '<div class="filters">' +
                '  <div class="input-icon">' + icon('search', 16) + '<input class="input" id="br-kw" placeholder="搜索读者 / 书名 / ISBN"></div>' +
                '  <select class="input" id="br-status"><option value="">全部状态</option><option value="BORROWED">借阅中</option><option value="OVERDUE">已逾期</option><option value="RETURNED">已归还</option></select>' +
                '  <span class="spacer"></span>' +
                '  <button type="button" class="btn btn-ghost btn-sm" id="br-reset">' + icon('refresh', 14) + '重置</button>' +
                '</div>' +
                '<div class="card"><div class="card-pad"><div class="table-wrap" id="br-table"></div><div class="pagination" id="br-pager"></div></div></div>';
            const tableEl = view.querySelector('#br-table');
            const pagerEl = view.querySelector('#br-pager');

            function renderRows(pageData) {
                const list = pageData.list || [];
                if (list.length === 0) { tableEl.innerHTML = emptyHtml('没有匹配的借阅记录', '调整筛选条件后再试试'); return; }
                let html = '<table class="table"><thead><tr><th>读者</th><th>图书</th><th>借出日期</th><th>应还日期</th><th>归还日期</th><th>状态</th><th>续借</th><th>罚金</th><th>操作</th></tr></thead><tbody>';
                list.forEach(function (r) {
                    const isReturned = r.status === 'RETURNED';
                    html += '<tr>' +
                        '<td><div style="display:flex;align-items:center;gap:9px;"><span class="avatar ' + avatarClass(r.realName || r.username) + '" style="width:30px;height:30px;font-size:12px;">' + esc(App.initials(r.realName || r.username)) + '</span>' +
                        '<div><div class="cell-title">' + esc(r.realName || '—') + '</div><div class="cell-sub">@' + esc(r.username) + '</div></div></div></td>' +
                        '<td><div class="book-cell" style="min-width:170px;">' + coverHtml({title: r.bookTitle, coverUrl: r.bookCover}, 'cover-sm') +
                        '<div><div class="book-title">' + esc(r.bookTitle) + '</div><div class="book-meta">ISBN ' + esc(r.bookIsbn || '') + '</div></div></div></td>' +
                        '<td class="nowrap">' + fmtDate(r.borrowDate) + '</td>' +
                        '<td class="nowrap">' + fmtDate(r.dueDate) + (r.overdueDays > 0 && !isReturned ? '<div class="cell-sub text-red">逾期 ' + r.overdueDays + ' 天</div>' : '') + '</td>' +
                        '<td class="nowrap">' + fmtDate(r.returnDate) + '</td>' +
                        '<td>' + borrowBadge(r) + '</td>' +
                        '<td>' + (r.renewCount || 0) + ' 次</td>' +
                        '<td class="' + (Number(r.fine) > 0 ? 'text-red' : 'text-muted') + '">¥' + money(r.fine) + '</td>' +
                        '<td>' + (isReturned ? '<span class="text-muted" style="font-size:12px;">已完成</span>' :
                            '<button type="button" class="btn btn-sm btn-soft" data-act="return" data-id="' + r.id + '">代还</button>') + '</td></tr>';
                });
                html += '</tbody></table>';
                tableEl.innerHTML = html;
            }

            async function load() {
                tableEl.innerHTML = '<div class="empty"><b>正在加载</b><span>请稍候…</span></div>';
                try {
                    const res = await API.get('/borrows', {keyword: q.keyword, status: q.status, page: q.page, size: q.size});
                    const pageData = res.data;
                    currentList = pageData.list || [];
                    renderRows(pageData);
                    bindPagination(pagerEl, pageData, function (p) { q.page = p; load(); });
                } catch (e) {
                    if (e.code === 401) return;
                    tableEl.innerHTML = emptyHtml('加载失败', e.message);
                }
            }

            tableEl.addEventListener('click', function (e) {
                const btn = e.target.closest('[data-act="return"]');
                if (!btn) return;
                const rec = currentList.find(function (x) { return x.id === Number(btn.getAttribute('data-id')); });
                if (rec) doReturn(rec, load);
            });
            view.querySelector('#br-kw').addEventListener('input', debounce(function (e) {
                q.keyword = e.target.value.trim(); q.page = 1; load();
            }, 320));
            view.querySelector('#br-status').addEventListener('change', function (e) { q.status = e.target.value; q.page = 1; load(); });
            view.querySelector('#br-reset').addEventListener('click', function () {
                q.keyword = ''; q.status = ''; q.page = 1;
                view.querySelector('#br-kw').value = '';
                view.querySelector('#br-status').value = '';
                load();
            });
            view.querySelector('#br-refresh').addEventListener('click', load);
            await load();
        }
    };

    /* ============================================================
     * 用户管理（管理员）
     * ============================================================ */
    function openUserForm(user, onSaved) {
        const editing = !!user;
        const u = user || {};
        const self = editing && u.id === state.user.id;
        modal({
            title: editing ? '编辑用户' : '新增用户',
            body: '<form id="user-form" autocomplete="off" novalidate>' +
                '<div class="form-row">' +
                '  <div class="field"><label>用户名<span class="req">*</span></label>' +
                (editing ? '<input class="input" value="' + esc(u.username) + '" disabled>' : '<input class="input" id="uf-username" placeholder="字母开头，3~20 位">') +
                '  </div>' +
                '  <div class="field"><label>真实姓名<span class="req">*</span></label><input class="input" id="uf-realname" value="' + esc(u.realName || '') + '" placeholder="2~20 个字符"></div>' +
                '</div>' +
                (editing ? '' : '<div class="field"><label>初始密码<span class="req">*</span></label><input class="input" id="uf-password" type="password" placeholder="6~20 位"><div class="form-hint">新增用户默认使用此密码登录，请提醒用户及时修改</div></div>') +
                '<div class="form-row">' +
                '  <div class="field"><label>手机号</label><input class="input" id="uf-phone" value="' + esc(u.phone || '') + '" placeholder="选填"></div>' +
                '  <div class="field"><label>邮箱</label><input class="input" id="uf-email" value="' + esc(u.email || '') + '" placeholder="选填"></div>' +
                '</div>' +
                '<div class="form-row">' +
                '  <div class="field"><label>角色</label><select class="input" id="uf-role" ' + (self ? 'disabled' : '') + '>' +
                '    <option value="READER"' + (u.role !== 'ADMIN' ? ' selected' : '') + '>读者 READER</option>' +
                '    <option value="ADMIN"' + (u.role === 'ADMIN' ? ' selected' : '') + '>管理员 ADMIN</option>' +
                '  </select>' + (self ? '<div class="form-hint">不能修改当前登录账号的角色</div>' : '') + '</div>' +
                '  <div class="field"><label>账号状态</label><select class="input" id="uf-status" ' + (self ? 'disabled' : '') + '>' +
                '    <option value="1"' + (Number(u.status) !== 0 ? ' selected' : '') + '>正常</option>' +
                '    <option value="0"' + (Number(u.status) === 0 ? ' selected' : '') + '>禁用（不可登录）</option>' +
                '  </select>' + (self ? '<div class="form-hint">不能禁用当前登录账号</div>' : '') + '</div>' +
                '</div>' +
                '<div class="form-error hidden" id="uf-error"></div>' +
                '</form>',
            footer: '<button type="button" class="btn btn-ghost" data-act="cancel">取消</button>' +
                '<button type="submit" form="user-form" class="btn btn-primary" id="uf-save">' + icon('check', 16) + (editing ? '保存修改' : '新增用户') + '</button>',
            onMount(el, close) {
                const errEl = el.querySelector('#uf-error');
                el.querySelector('[data-act="cancel"]').addEventListener('click', close);
                el.querySelector('#user-form').addEventListener('submit', async function (e) {
                    e.preventDefault();
                    errEl.classList.add('hidden');
                    const payload = {
                        realName: el.querySelector('#uf-realname').value.trim(),
                        phone: el.querySelector('#uf-phone').value.trim() || null,
                        email: el.querySelector('#uf-email').value.trim() || null,
                        role: el.querySelector('#uf-role').value,
                        status: Number(el.querySelector('#uf-status').value)
                    };
                    if (!editing) {
                        payload.username = el.querySelector('#uf-username').value.trim();
                        payload.password = el.querySelector('#uf-password').value;
                        if (!payload.username || !payload.password) { errEl.textContent = '请填写用户名和初始密码'; errEl.classList.remove('hidden'); return; }
                    }
                    if (!payload.realName) { errEl.textContent = '请填写真实姓名'; errEl.classList.remove('hidden'); return; }
                    const btn = el.querySelector('#uf-save');
                    const oldHtml = btn.innerHTML;
                    btn.disabled = true;
                    btn.innerHTML = '<span class="spin" style="display:inline-flex;">' + icon('refresh', 16) + '</span>保存中...';
                    try {
                        const res = editing ? await API.put('/users/' + user.id, payload) : await API.post('/users', payload);
                        toast(res.message || '保存成功');
                        close();
                        if (onSaved) onSaved();
                    } catch (e2) {
                        errEl.textContent = e2.message;
                        errEl.classList.remove('hidden');
                        btn.disabled = false;
                        btn.innerHTML = oldHtml;
                    }
                });
            }
        });
    }

    function openResetPassword(user, onSaved) {
        modal({
            title: '重置密码 · ' + user.realName,
            size: 'sm',
            body: '<form id="reset-form" autocomplete="off" novalidate>' +
                '<div class="field"><label>新密码<span class="req">*</span></label><input class="input" id="rp-password" type="password" placeholder="6~20 位"></div>' +
                '<div class="field"><label>确认新密码<span class="req">*</span></label><input class="input" id="rp-confirm" type="password" placeholder="再次输入新密码"></div>' +
                '<div class="form-hint">重置后用户需使用新密码重新登录，请妥善告知用户。</div>' +
                '<div class="form-error hidden" id="rp-error"></div>' +
                '</form>',
            footer: '<button type="button" class="btn btn-ghost" data-act="cancel">取消</button>' +
                '<button type="submit" form="reset-form" class="btn btn-primary" id="rp-save">确认重置</button>',
            onMount(el, close) {
                const errEl = el.querySelector('#rp-error');
                el.querySelector('[data-act="cancel"]').addEventListener('click', close);
                el.querySelector('#reset-form').addEventListener('submit', async function (e) {
                    e.preventDefault();
                    errEl.classList.add('hidden');
                    const pwd = el.querySelector('#rp-password').value;
                    const confirm = el.querySelector('#rp-confirm').value;
                    if (pwd.length < 6 || pwd.length > 20) { errEl.textContent = '密码长度需为 6~20 位'; errEl.classList.remove('hidden'); return; }
                    if (pwd !== confirm) { errEl.textContent = '两次输入的密码不一致'; errEl.classList.remove('hidden'); return; }
                    const btn = el.querySelector('#rp-save');
                    const oldHtml = btn.innerHTML;
                    btn.disabled = true;
                    btn.innerHTML = '<span class="spin" style="display:inline-flex;">' + icon('refresh', 16) + '</span>提交中...';
                    try {
                        const res = await API.put('/users/' + user.id + '/password', {password: pwd});
                        toast(res.message || '密码已重置');
                        close();
                        if (onSaved) onSaved();
                    } catch (e2) {
                        errEl.textContent = e2.message;
                        errEl.classList.remove('hidden');
                        btn.disabled = false;
                        btn.innerHTML = oldHtml;
                    }
                });
            }
        });
    }

    ROUTES.users = {
        title: '用户管理',
        subtitle: '管理读者与管理员账号',
        admin: true,
        async render(view) {
            const q = {keyword: '', role: '', status: '', page: 1, size: 10};
            let currentList = [];
            view.innerHTML =
                '<div class="page-head"><div><h1>用户管理</h1><p>维护系统账号：新增读者、调整角色与状态、重置密码；存在借阅记录的账号不可删除，可改为禁用。</p></div>' +
                '<div class="page-head-actions"><button type="button" class="btn btn-primary" id="us-add">' + icon('plus', 16) + '新增用户</button></div></div>' +
                '<div class="filters">' +
                '  <div class="input-icon">' + icon('search', 16) + '<input class="input" id="us-kw" placeholder="搜索用户名 / 姓名 / 手机号"></div>' +
                '  <select class="input" id="us-role"><option value="">全部角色</option><option value="ADMIN">管理员</option><option value="READER">读者</option></select>' +
                '  <select class="input" id="us-status"><option value="">全部状态</option><option value="1">正常</option><option value="0">已禁用</option></select>' +
                '  <span class="spacer"></span>' +
                '  <button type="button" class="btn btn-ghost btn-sm" id="us-reset">' + icon('refresh', 14) + '重置</button>' +
                '</div>' +
                '<div class="card"><div class="card-pad"><div class="table-wrap" id="us-table"></div><div class="pagination" id="us-pager"></div></div></div>';
            const tableEl = view.querySelector('#us-table');
            const pagerEl = view.querySelector('#us-pager');

            function renderRows(pageData) {
                const list = pageData.list || [];
                if (list.length === 0) { tableEl.innerHTML = emptyHtml('没有匹配的用户', '调整筛选条件后再试试'); return; }
                let html = '<table class="table"><thead><tr><th>用户</th><th>角色</th><th>联系方式</th><th>状态</th><th>注册时间</th><th>操作</th></tr></thead><tbody>';
                list.forEach(function (u) {
                    const self = u.id === state.user.id;
                    html += '<tr>' +
                        '<td><div style="display:flex;align-items:center;gap:10px;"><span class="avatar ' + avatarClass(u.realName) + '">' + esc(App.initials(u.realName)) + '</span>' +
                        '<div><div class="cell-title">' + esc(u.realName) + (self ? ' <span class="badge badge-teal" style="margin-left:4px;">当前账号</span>' : '') + '</div><div class="cell-sub">@' + esc(u.username) + '</div></div></div></td>' +
                        '<td>' + roleBadge(u.role) + '</td>' +
                        '<td><div>' + esc(u.phone || '—') + '</div><div class="cell-sub">' + esc(u.email || '未填写邮箱') + '</div></td>' +
                        '<td>' + userStatusBadge(u.status) + '</td>' +
                        '<td class="nowrap">' + fmtDate(u.createdAt) + '</td>' +
                        '<td><div class="actions">' +
                        '  <button type="button" class="btn btn-sm btn-ghost" data-act="edit" data-id="' + u.id + '">' + icon('edit', 13) + '编辑</button>' +
                        '  <button type="button" class="btn btn-sm btn-ghost" data-act="resetPwd" data-id="' + u.id + '">重置密码</button>' +
                        (self ? '' : '  <button type="button" class="btn btn-sm btn-danger" data-act="delete" data-id="' + u.id + '">' + icon('trash', 13) + '删除</button>') +
                        '</div></td></tr>';
                });
                html += '</tbody></table>';
                tableEl.innerHTML = html;
            }

            async function load() {
                tableEl.innerHTML = '<div class="empty"><b>正在加载</b><span>请稍候…</span></div>';
                try {
                    const res = await API.get('/users', {keyword: q.keyword, role: q.role, status: q.status, page: q.page, size: q.size});
                    const pageData = res.data;
                    currentList = pageData.list || [];
                    renderRows(pageData);
                    bindPagination(pagerEl, pageData, function (p) { q.page = p; load(); });
                } catch (e) {
                    if (e.code === 401) return;
                    tableEl.innerHTML = emptyHtml('加载失败', e.message);
                }
            }

            tableEl.addEventListener('click', async function (e) {
                const btn = e.target.closest('[data-act]');
                if (!btn) return;
                const id = Number(btn.getAttribute('data-id'));
                const user = currentList.find(function (x) { return x.id === id; });
                if (!user) return;
                const act = btn.getAttribute('data-act');
                if (act === 'edit') {
                    openUserForm(user, load);
                } else if (act === 'resetPwd') {
                    openResetPassword(user, null);
                } else if (act === 'delete') {
                    const ok = await confirmDialog({
                        title: '删除用户', message: '确定要删除用户“' + user.realName + '（' + user.username + '）”吗？存在借阅记录的账号无法删除。',
                        confirmText: '删除', danger: true
                    });
                    if (!ok) return;
                    try {
                        await API.del('/users/' + id);
                        toast('用户已删除');
                        load();
                    } catch (err) {
                        toast(err.message, 'error');
                    }
                }
            });
            view.querySelector('#us-kw').addEventListener('input', debounce(function (e) {
                q.keyword = e.target.value.trim(); q.page = 1; load();
            }, 320));
            view.querySelector('#us-role').addEventListener('change', function (e) { q.role = e.target.value; q.page = 1; load(); });
            view.querySelector('#us-status').addEventListener('change', function (e) { q.status = e.target.value; q.page = 1; load(); });
            view.querySelector('#us-reset').addEventListener('click', function () {
                q.keyword = ''; q.role = ''; q.status = ''; q.page = 1;
                view.querySelector('#us-kw').value = '';
                view.querySelector('#us-role').value = '';
                view.querySelector('#us-status').value = '';
                load();
            });
            view.querySelector('#us-add').addEventListener('click', function () { openUserForm(null, load); });
            await load();
        }
    };

    /* ============================================================
     * 操作日志（管理员）
     * ============================================================ */
    function prettyParams(raw) {
        if (!raw) return '（无参数）';
        try {
            return JSON.stringify(JSON.parse(raw), null, 2);
        } catch (e) {
            return raw;
        }
    }

    function openLogDetail(log) {
        const ok = log.success === 1;
        modal({
            title: '操作日志详情',
            size: 'lg',
            body: '<div class="detail-grid">' +
                '<div class="detail-item"><div class="detail-label">操作时间</div><div class="detail-value">' + fmtDateTime(log.createdAt) + '</div></div>' +
                '<div class="detail-item"><div class="detail-label">操作人</div><div class="detail-value">' + esc(log.username || '匿名') + (log.userId ? '（ID: ' + log.userId + '）' : '') + '</div></div>' +
                '<div class="detail-item"><div class="detail-label">业务模块 / 动作</div><div class="detail-value"><span class="badge badge-teal">' + esc(log.module || '—') + '</span> ' + esc(log.action || '') + '</div></div>' +
                '<div class="detail-item"><div class="detail-label">执行结果</div><div class="detail-value">' + (ok ? '<span class="badge badge-green badge-dot">成功</span>' : '<span class="badge badge-red badge-dot">失败</span>') + ' · 耗时 ' + log.durationMs + ' ms</div></div>' +
                '<div class="detail-item"><div class="detail-label">请求方式与地址</div><div class="detail-value">' + esc(log.httpMethod || '—') + ' ' + esc(log.requestUri || '—') + '</div></div>' +
                '<div class="detail-item"><div class="detail-label">客户端 IP</div><div class="detail-value">' + esc(log.ip || '—') + '</div></div>' +
                '<div class="detail-item full"><div class="detail-label">Controller 方法</div><div class="detail-value cell-mono">' + esc(log.method || '—') + '</div></div>' +
                (log.errorMsg ? '<div class="detail-item full"><div class="detail-label">异常 / 失败信息</div><div class="detail-value text-red">' + esc(log.errorMsg) + '</div></div>' : '') +
                '<div class="detail-item full"><div class="detail-label">请求参数（密码字段已脱敏）</div><pre class="json-pre">' + esc(prettyParams(log.params)) + '</pre></div>' +
                '</div>',
            footer: '<button type="button" class="btn btn-primary" data-act="close">关闭</button>',
            onMount(el, close) { el.querySelector('[data-act="close"]').addEventListener('click', close); }
        });
    }

    ROUTES.logs = {
        title: '操作日志',
        subtitle: '基于 AOP 的全流程操作审计',
        admin: true,
        async render(view) {
            const q = {keyword: '', success: '', dateFrom: '', dateTo: '', page: 1, size: 12};
            let currentList = [];
            view.innerHTML =
                '<div class="page-head"><div><h1>操作日志</h1><p>系统通过 Spring AOP 切面自动记录每一次 Controller 调用：操作人、模块、参数（已脱敏）、耗时与结果。</p></div>' +
                '<div class="page-head-actions"><button type="button" class="btn btn-ghost" id="lg-refresh">' + icon('refresh', 15) + '刷新</button></div></div>' +
                '<div class="filters">' +
                '  <div class="input-icon">' + icon('search', 16) + '<input class="input" id="lg-kw" placeholder="搜索操作人 / 模块 / 动作 / 地址 / IP"></div>' +
                '  <select class="input" id="lg-success"><option value="">全部结果</option><option value="1">成功</option><option value="0">失败</option></select>' +
                '  <input class="input" type="date" id="lg-from" title="开始日期">' +
                '  <span class="text-muted">至</span>' +
                '  <input class="input" type="date" id="lg-to" title="结束日期">' +
                '  <span class="spacer"></span>' +
                '  <button type="button" class="btn btn-ghost btn-sm" id="lg-reset">' + icon('refresh', 14) + '重置</button>' +
                '</div>' +
                '<div class="card"><div class="card-pad"><div class="table-wrap" id="lg-table"></div><div class="pagination" id="lg-pager"></div></div></div>';
            const tableEl = view.querySelector('#lg-table');
            const pagerEl = view.querySelector('#lg-pager');

            function renderRows(pageData) {
                const list = pageData.list || [];
                if (list.length === 0) { tableEl.innerHTML = emptyHtml('暂无操作日志', '调整筛选条件后再试试'); return; }
                let html = '<table class="table"><thead><tr><th>操作时间</th><th>操作人</th><th>模块 / 动作</th><th>请求</th><th>耗时</th><th>结果</th><th>IP</th><th>操作</th></tr></thead><tbody>';
                list.forEach(function (log) {
                    const ok = log.success === 1;
                    const ms = log.durationMs || 0;
                    const msCls = ms < 200 ? 'badge-green' : (ms < 1000 ? 'badge-amber' : 'badge-red');
                    html += '<tr>' +
                        '<td class="nowrap">' + fmtDateTime(log.createdAt) + '</td>' +
                        '<td><div class="cell-title">' + esc(log.username || '匿名') + '</div><div class="cell-sub">' + (log.userId ? 'ID ' + log.userId : '—') + '</div></td>' +
                        '<td><div><span class="badge badge-teal">' + esc(log.module || '—') + '</span></div><div class="cell-sub">' + esc(log.action || '') + '</div></td>' +
                        '<td><div class="cell-mono"><span class="badge badge-gray" style="margin-right:4px;">' + esc(log.httpMethod || '') + '</span>' + esc(log.requestUri || '') + '</div></td>' +
                        '<td><span class="badge ' + msCls + '">' + ms + ' ms</span></td>' +
                        '<td>' + (ok ? '<span class="badge badge-green badge-dot">成功</span>' : '<span class="badge badge-red badge-dot">失败</span>') + '</td>' +
                        '<td class="cell-mono">' + esc(log.ip || '—') + '</td>' +
                        '<td><button type="button" class="btn btn-sm btn-ghost" data-act="detail" data-id="' + log.id + '">' + icon('eye', 13) + '详情</button></td></tr>';
                });
                html += '</tbody></table>';
                tableEl.innerHTML = html;
            }

            async function load() {
                tableEl.innerHTML = '<div class="empty"><b>正在加载</b><span>请稍候…</span></div>';
                try {
                    const res = await API.get('/logs', {
                        keyword: q.keyword, success: q.success, dateFrom: q.dateFrom, dateTo: q.dateTo,
                        page: q.page, size: q.size
                    });
                    const pageData = res.data;
                    currentList = pageData.list || [];
                    renderRows(pageData);
                    bindPagination(pagerEl, pageData, function (p) { q.page = p; load(); });
                } catch (e) {
                    if (e.code === 401) return;
                    tableEl.innerHTML = emptyHtml('加载失败', e.message);
                    pagerEl.innerHTML = '';
                }
            }

            tableEl.addEventListener('click', function (e) {
                const btn = e.target.closest('[data-act="detail"]');
                if (!btn) return;
                const log = currentList.find(function (x) { return x.id === Number(btn.getAttribute('data-id')); });
                if (log) openLogDetail(log);
            });
            view.querySelector('#lg-kw').addEventListener('input', debounce(function (e) {
                q.keyword = e.target.value.trim(); q.page = 1; load();
            }, 320));
            view.querySelector('#lg-success').addEventListener('change', function (e) { q.success = e.target.value; q.page = 1; load(); });
            view.querySelector('#lg-from').addEventListener('change', function (e) { q.dateFrom = e.target.value; q.page = 1; load(); });
            view.querySelector('#lg-to').addEventListener('change', function (e) { q.dateTo = e.target.value; q.page = 1; load(); });
            view.querySelector('#lg-reset').addEventListener('click', function () {
                q.keyword = ''; q.success = ''; q.dateFrom = ''; q.dateTo = ''; q.page = 1;
                view.querySelector('#lg-kw').value = '';
                view.querySelector('#lg-success').value = '';
                view.querySelector('#lg-from').value = '';
                view.querySelector('#lg-to').value = '';
                load();
            });
            view.querySelector('#lg-refresh').addEventListener('click', load);
            await load();
        }
    };

    /* ============================================================
     * 个人中心
     * ============================================================ */
    ROUTES.profile = {
        title: '个人中心',
        subtitle: '维护个人资料与登录密码',
        async render(view) {
            const res = await API.get('/auth/me');
            const u = res.data;
            state.user = u;
            App.refreshShell();
            view.innerHTML =
                '<div class="page-head"><div><h1>个人中心</h1><p>管理你的基本资料与账号安全，修改后立即生效。</p></div></div>' +
                '<div class="profile-grid">' +
                '  <div class="card card-pad">' +
                '    <div class="profile-hero"><span class="avatar avatar-lg ' + avatarClass(u.realName) + '">' + esc(App.initials(u.realName)) + '</span>' +
                '      <div><h2>' + esc(u.realName) + '</h2><p>@' + esc(u.username) + ' · 加入于 ' + fmtDate(u.createdAt) + '</p>' + roleBadge(u.role) + '</div></div>' +
                '    <form id="profile-form" autocomplete="off" novalidate>' +
                '      <div class="field"><label>用户名</label><input class="input" value="' + esc(u.username) + '" disabled><div class="form-hint">用户名是登录凭证，暂不支持修改</div></div>' +
                '      <div class="field"><label>真实姓名<span class="req">*</span></label><input class="input" id="pf-realname" value="' + esc(u.realName) + '"></div>' +
                '      <div class="form-row">' +
                '        <div class="field"><label>手机号</label><input class="input" id="pf-phone" value="' + esc(u.phone || '') + '" placeholder="选填"></div>' +
                '        <div class="field"><label>邮箱</label><input class="input" id="pf-email" value="' + esc(u.email || '') + '" placeholder="选填"></div>' +
                '      </div>' +
                '      <div class="form-error hidden" id="pf-error"></div>' +
                '      <button type="submit" class="btn btn-primary" id="pf-save">' + icon('check', 16) + '保存资料</button>' +
                '    </form>' +
                '  </div>' +
                '  <div class="card card-pad">' +
                '    <div class="card-head"><h3>修改密码</h3><span class="card-sub">BCrypt 加密存储</span></div>' +
                '    <form id="pwd-form" autocomplete="off" novalidate>' +
                '      <div class="field"><label>原密码<span class="req">*</span></label><input class="input" id="pw-old" type="password" placeholder="请输入当前密码"></div>' +
                '      <div class="field"><label>新密码<span class="req">*</span></label><input class="input" id="pw-new" type="password" placeholder="6~20 位，不能与原密码相同"></div>' +
                '      <div class="field"><label>确认新密码<span class="req">*</span></label><input class="input" id="pw-confirm" type="password" placeholder="再次输入新密码"></div>' +
                '      <div class="form-error hidden" id="pw-error"></div>' +
                '      <button type="submit" class="btn btn-primary" id="pw-save">' + icon('shield', 16) + '更新密码</button>' +
                '      <div class="form-hint" style="margin-top:10px;">为保障账号安全，密码经 BCrypt 单向加密后保存，管理员也无法查看你的原始密码。</div>' +
                '    </form>' +
                '  </div>' +
                '</div>';

            const pfErr = view.querySelector('#pf-error');
            view.querySelector('#profile-form').addEventListener('submit', async function (e) {
                e.preventDefault();
                pfErr.classList.add('hidden');
                const payload = {
                    realName: view.querySelector('#pf-realname').value.trim(),
                    phone: view.querySelector('#pf-phone').value.trim() || null,
                    email: view.querySelector('#pf-email').value.trim() || null
                };
                if (!payload.realName) { pfErr.textContent = '请填写真实姓名'; pfErr.classList.remove('hidden'); return; }
                const btn = view.querySelector('#pf-save');
                const oldHtml = btn.innerHTML;
                btn.disabled = true;
                btn.innerHTML = '<span class="spin" style="display:inline-flex;">' + icon('refresh', 16) + '</span>保存中...';
                try {
                    const r = await API.put('/auth/profile', payload);
                    state.user = r.data;
                    toast('个人资料已更新');
                    App.route();
                } catch (err2) {
                    pfErr.textContent = err2.message;
                    pfErr.classList.remove('hidden');
                    btn.disabled = false;
                    btn.innerHTML = oldHtml;
                }
            });

            const pwErr = view.querySelector('#pw-error');
            view.querySelector('#pwd-form').addEventListener('submit', async function (e) {
                e.preventDefault();
                pwErr.classList.add('hidden');
                const oldPwd = view.querySelector('#pw-old').value;
                const newPwd = view.querySelector('#pw-new').value;
                const confirmPwd = view.querySelector('#pw-confirm').value;
                if (!oldPwd || !newPwd) { pwErr.textContent = '请填写原密码和新密码'; pwErr.classList.remove('hidden'); return; }
                if (newPwd.length < 6 || newPwd.length > 20) { pwErr.textContent = '新密码长度需为 6~20 位'; pwErr.classList.remove('hidden'); return; }
                if (newPwd !== confirmPwd) { pwErr.textContent = '两次输入的新密码不一致'; pwErr.classList.remove('hidden'); return; }
                const btn = view.querySelector('#pw-save');
                const oldHtml = btn.innerHTML;
                btn.disabled = true;
                btn.innerHTML = '<span class="spin" style="display:inline-flex;">' + icon('refresh', 16) + '</span>提交中...';
                try {
                    const r = await API.put('/auth/password', {oldPassword: oldPwd, newPassword: newPwd, confirmPassword: confirmPwd});
                    toast(r.message || '密码修改成功');
                    view.querySelector('#pw-old').value = '';
                    view.querySelector('#pw-new').value = '';
                    view.querySelector('#pw-confirm').value = '';
                } catch (err2) {
                    pwErr.textContent = err2.message;
                    pwErr.classList.remove('hidden');
                } finally {
                    btn.disabled = false;
                    btn.innerHTML = oldHtml;
                }
            });
        }
    };

    /* ============================================================
     * AI 图书助手（大模型问答 + 本地馆藏检索降级）
     * ============================================================ */
    ROUTES.ai = {
        title: 'AI 图书助手',
        subtitle: '大模型馆藏问答与智能荐书',
        async render(view) {
            view.innerHTML =
                '<div class="page-head"><div><h1>AI 图书助手</h1><p>接入大模型的馆藏咨询与图书推荐：可以问“学 Java 看什么”“历史类有什么好书”，也可以让它根据馆藏推荐阅读清单。</p></div>' +
                '<div class="page-head-actions"><button type="button" class="btn btn-ghost" id="ai-clear">' + icon('refresh', 15) + '清空对话</button></div></div>' +
                '<div class="card card-pad ai-card">' +
                '  <div class="ai-messages" id="ai-messages"></div>' +
                '  <div class="ai-suggest" id="ai-suggest">' +
                '    <button type="button" class="ai-chip" data-q="推荐 3 本 Java 入门书籍">推荐 3 本 Java 入门书籍</button>' +
                '    <button type="button" class="ai-chip" data-q="历史类有哪些值得一读的书？">历史类有哪些好书？</button>' +
                '    <button type="button" class="ai-chip" data-q="有哪些科幻小说可以借？">有哪些科幻小说？</button>' +
                '    <button type="button" class="ai-chip" data-q="逾期罚金是怎么计算的？">逾期罚金怎么算？</button>' +
                '  </div>' +
                '  <form class="ai-form" id="ai-form" autocomplete="off">' +
                '    <input class="input" id="ai-input" maxlength="300" placeholder="输入你的问题，例如：帮我推荐两本讲设计的书">' +
                '    <button type="submit" class="btn btn-primary" id="ai-send">' + icon('star', 16) + '<span>发送</span></button>' +
                '  </form>' +
                '  <div class="ai-note">AI 生成内容仅供参考；大模型未配置或不可用时自动降级为本地馆藏关键词检索。</div>' +
                '</div>';
            const msgsEl = view.querySelector('#ai-messages');
            const inputEl = view.querySelector('#ai-input');
            const sendBtn = view.querySelector('#ai-send');
            const answers = [];

            function scrollDown() { msgsEl.scrollTop = msgsEl.scrollHeight; }
            function pushMsg(role, html) {
                const div = document.createElement('div');
                div.className = 'ai-msg ' + role;
                div.innerHTML = (role === 'bot' ? '<span class="ai-avatar">' + icon('star', 15) + '</span>' : '') +
                    '<div class="ai-bubble">' + html + '</div>';
                msgsEl.appendChild(div);
                scrollDown();
                return div;
            }
            function welcome() {
                msgsEl.innerHTML = '';
                pushMsg('bot', '<b>你好，我是知阅 AI 图书助手。</b><br>我可以根据馆藏为你推荐图书、介绍借阅规则，或帮你规划阅读清单。试试下方的问题，或直接输入你想找的书。');
            }
            welcome();

            async function ask(text) {
                const q = (text || '').trim();
                if (!q) return;
                pushMsg('user', esc(q));
                inputEl.value = '';
                sendBtn.disabled = true;
                const holder = pushMsg('bot', '<span class="ai-thinking">' + icon('refresh', 14) + ' 正在思考…</span>');
                try {
                    const res = await API.post('/ai/chat', {message: q});
                    const d = res.data || {};
                    let html = '<div class="ai-answer">' + esc(d.answer || '').replace(/\n/g, '<br>') + '</div>';
                    if (d.books && d.books.length) {
                        html += '<div class="ai-books">' + d.books.map(function (b) {
                            return '<button type="button" class="ai-book" data-book-id="' + b.id + '">《' + esc(b.title) + '》' +
                                '<span>' + esc(b.author || '') + ' · 可借 ' + (b.availableStock == null ? 0 : b.availableStock) + ' 册</span></button>';
                        }).join('') + '</div>';
                    }
                    html += '<div class="ai-src">' + (d.source === 'AI' ? '由大模型生成（DeepSeek）' : '本地馆藏检索（降级模式）') + '</div>';
                    holder.querySelector('.ai-bubble').innerHTML = '<span class="ai-avatar">' + icon('star', 15) + '</span>' + html;
                    holder.querySelector('.ai-bubble').classList.add('has-rich');
                    holder.querySelectorAll('.ai-book').forEach(function (btn) {
                        btn.addEventListener('click', function () { openBookDetail(Number(btn.getAttribute('data-book-id'))); });
                    });
                } catch (e) {
                    holder.querySelector('.ai-bubble').innerHTML = '<span class="text-red">' + esc(e.message || '请求失败') + '</span>';
                } finally {
                    sendBtn.disabled = false;
                    answers.push(q);
                    scrollDown();
                }
            }

            view.querySelector('#ai-form').addEventListener('submit', function (e) {
                e.preventDefault();
                ask(inputEl.value);
            });
            view.querySelectorAll('.ai-chip').forEach(function (chip) {
                chip.addEventListener('click', function () { ask(chip.getAttribute('data-q')); });
            });
            view.querySelector('#ai-clear').addEventListener('click', welcome);
        }
    };

    /* ============================================================
     * 运行监控（管理员）：基于 AOP 操作日志的二次统计
     * ============================================================ */
    ROUTES.monitor = {
        title: '运行监控',
        subtitle: '基于 AOP 操作日志的运行画像',
        admin: true,
        async render(view) {
            view.innerHTML =
                '<div class="page-head"><div><h1>运行监控</h1><p>复用 AOP 操作日志（sys_log）做二次统计：近 24 小时调用量、成功率、耗时排行、模块分布与罚金收入。</p></div>' +
                '<div class="page-head-actions"><button type="button" class="btn btn-ghost" id="mon-refresh">' + icon('refresh', 15) + '刷新</button></div></div>' +
                '<div id="mon-body"><div class="card card-pad"><div class="empty"><b>正在加载</b><span>请稍候…</span></div></div></div>';
            const body = view.querySelector('#mon-body');

            function hourlySvg(hourly) {
                const W = 760, H = 190, padL = 34, padB = 26, padT = 14, padR = 8;
                const plotW = W - padL - padR, plotH = H - padT - padB;
                const max = Math.max(1, ...hourly.map(function (x) { return x.count || 0; }));
                let svg = '<svg class="mon-bars" viewBox="0 0 ' + W + ' ' + H + '" role="img" aria-label="近 24 小时调用趋势">';
                for (let i = 0; i <= 3; i++) {
                    const y = padT + plotH * i / 3;
                    svg += '<line x1="' + padL + '" y1="' + y + '" x2="' + (W - padR) + '" y2="' + y + '" stroke="#efede6" stroke-width="1"/>';
                    svg += '<text x="' + (padL - 6) + '" y="' + (y + 4) + '" text-anchor="end" font-size="10" fill="#7b8a85">' + Math.round(max * (3 - i) / 3) + '</text>';
                }
                const gw = plotW / Math.max(hourly.length, 1);
                hourly.forEach(function (h, i) {
                    const bh = Math.max(h.count ? 3 : 0, plotH * (h.count || 0) / max);
                    const x = padL + gw * i + gw * 0.18, bw = gw * 0.64;
                    if (bh > 0) {
                        svg += '<rect x="' + x.toFixed(1) + '" y="' + (padT + plotH - bh).toFixed(1) + '" width="' + bw.toFixed(1) + '" height="' + bh.toFixed(1) + '" rx="3" fill="#0e7a67"><title>' + h.hour + ' 调用 ' + h.count + ' 次</title></rect>';
                    }
                    if (i % 3 === 0) {
                        svg += '<text x="' + (x + bw / 2).toFixed(1) + '" y="' + (H - 8) + '" text-anchor="middle" font-size="10" fill="#7b8a85">' + h.label + '</text>';
                    }
                });
                svg += '</svg>';
                return svg;
            }

            function render(d) {
                const fin = d.finance || {};
                const modules = d.modules || [];
                const slow = d.slowActions || [];
                const maxModule = Math.max(1, ...modules.map(function (m) { return m.count || 0; }));
                const moduleHtml = modules.length === 0 ? emptyHtml('暂无模块数据', '产生操作日志后将在此展示') : modules.map(function (m) {
                    const pct = Math.max(6, Math.round((m.count || 0) / maxModule * 100));
                    return '<div class="mon-bar-row"><span class="mon-bar-name">' + esc(m.module || '未分类') + '</span>' +
                        '<span class="mon-bar"><i style="width:' + pct + '%"></i></span><b>' + (m.count || 0) + '</b></div>';
                }).join('');
                const slowHtml = slow.length === 0 ? '<tr><td colspan="5" class="text-muted">暂无数据</td></tr>' : slow.map(function (s) {
                    return '<tr><td>' + esc(s.module || '-') + '</td><td>' + esc(s.action || '-') + '</td><td class="nowrap">' + (s.count || 0) + ' 次</td>' +
                        '<td class="nowrap">' + Number(s.avgMs || 0).toFixed(1) + ' ms</td><td class="nowrap">' + (s.maxMs || 0) + ' ms</td></tr>';
                }).join('');
                body.innerHTML =
                    '<div class="mon-grid">' +
                    '  <div class="mon-card"><span class="mon-label">近 24h 调用量</span><b class="mon-val">' + (d.calls || 0) + '</b><span class="mon-sub">成功 ' + (d.success || 0) + ' · 失败 ' + (d.failed || 0) + '</span></div>' +
                    '  <div class="mon-card"><span class="mon-label">请求成功率</span><b class="mon-val">' + Number(d.successRate || 0).toFixed(1) + '%</b><span class="mon-sub">基于 sys_log.success 统计</span></div>' +
                    '  <div class="mon-card"><span class="mon-label">平均响应耗时</span><b class="mon-val">' + Number(d.avgMs || 0).toFixed(1) + ' ms</b><span class="mon-sub">最大 ' + (d.maxMs || 0) + ' ms</span></div>' +
                    '  <div class="mon-card mon-card-gold"><span class="mon-label">已收逾期罚金</span><b class="mon-val">¥' + money(fin.paidAmount || 0) + '</b><span class="mon-sub">已结清 ' + (fin.paidCount || 0) + ' 笔 · 支付宝沙箱 / 模拟支付</span></div>' +
                    '</div>' +
                    '<div class="card card-pad"><div class="card-head"><h3>近 24 小时调用趋势</h3><span class="card-sub">数据生成时间 ' + esc(d.generatedAt || '') + '</span></div>' + hourlySvg(d.hourly || []) + '</div>' +
                    '<div class="mon-two">' +
                    '  <div class="card card-pad"><div class="card-head"><h3>模块调用分布</h3><span class="card-sub">按业务模块</span></div>' + moduleHtml + '</div>' +
                    '  <div class="card card-pad"><div class="card-head"><h3>耗时最高操作 TOP 6</h3><span class="card-sub">按平均耗时降序</span></div>' +
                    '    <div class="table-wrap"><table class="table"><thead><tr><th>模块</th><th>操作</th><th>次数</th><th>平均耗时</th><th>最大耗时</th></tr></thead><tbody>' + slowHtml + '</tbody></table></div>' +
                    '  </div>' +
                    '</div>';
            }

            async function load() {
                try {
                    const res = await API.get('/monitor/overview');
                    render(res.data || {});
                } catch (e) {
                    if (e.code === 401) return;
                    body.innerHTML = emptyHtml('加载失败', e.message);
                }
            }
            view.querySelector('#mon-refresh').addEventListener('click', load);
            await load();
        }
    };

    /* ============================================================
     * 数据大屏（全屏可视化，30s 自动刷新）
     * ============================================================ */
    ROUTES.screen = {
        title: '数据大屏',
        subtitle: '实时数据可视化大屏',
        async render(view) {
            document.body.classList.add('screen-mode');
            let timer = null;
            let alive = true;
            const cleanup = function () {
                alive = false;
                document.body.classList.remove('screen-mode');
                if (timer) { clearInterval(timer); timer = null; }
                window.removeEventListener('hashchange', cleanup);
            };
            window.addEventListener('hashchange', cleanup);
            view.innerHTML = '<div class="screen-root" id="screen-root"><div class="sc-empty">正在加载大屏数据…</div></div>';
            const root = view.querySelector('#screen-root');

            function draw(d) {
                if (!alive) return;
                const ov = d.overview || {};
                const cats = d.categoryStats || [];
                const trend = d.monthlyTrend || [];
                const hot = d.hotBooks || [];
                const recent = d.recentBorrows || [];
                const metrics = [
                    ['馆藏品种', ov.bookTitles || 0, '种'], ['馆藏总册', ov.totalStock || 0, '册'], ['当前可借', ov.availableStock || 0, '册'], ['注册用户', ov.userCount || 0, '人'],
                    ['当前借出', ov.activeBorrows || 0, '本'], ['逾期未还', ov.overdueCount || 0, '本'], ['今日借阅', ov.todayBorrows || 0, '次'], ['历史借阅', ov.totalBorrows || 0, '次']
                ];
                const metricHtml = metrics.map(function (m) {
                    return '<div class="sc-metric"><div class="sc-metric-val">' + m[1] + '<i>' + m[2] + '</i></div><div class="sc-metric-label">' + m[0] + '</div></div>';
                }).join('');
                const legendHtml = cats.map(function (c, i) {
                    return '<span><i style="background:' + DONUT_COLORS[i % DONUT_COLORS.length] + '"></i>' + esc(c.name) + ' ' + c.value + ' 种</span>';
                }).join('');
                const hotHtml = hot.length === 0 ? '<div class="sc-empty">暂无数据</div>' : hot.map(function (b, i) {
                    return '<div class="sc-hot"><span class="sc-rank">' + (i + 1) + '</span><span class="sc-hot-title">《' + esc(b.title) + '》</span><span class="sc-hot-meta">' + esc(b.author || '') + '</span><b>' + (b.borrowCount || 0) + ' 次</b></div>';
                }).join('');
                const recentHtml = recent.length === 0 ? '<div class="sc-empty">暂无数据</div>' : recent.slice(0, 6).map(function (r) {
                    return '<div class="sc-recent"><b>' + esc(r.realName || r.username || '读者') + '</b> 借阅《' + esc(r.bookTitle || '') + '》<span>' + fmtDate(r.borrowDate) + '</span></div>';
                }).join('');
                root.innerHTML =
                    '<div class="sc-head"><div class="sc-brand"><span class="sc-logo">' + icon('book', 26) + '</span><div><h1>知阅图书馆 · 数据可视化大屏</h1><p>ZHIYUE LIBRARY DATA SCREEN</p></div></div>' +
                    '<div class="sc-head-right"><span class="sc-clock">' + new Date().toLocaleString('zh-CN', {hour12: false}) + '</span><span class="sc-live">● 每 30 秒自动刷新</span>' +
                    '<button type="button" class="sc-exit" id="sc-exit">退出大屏</button></div></div>' +
                    '<div class="sc-metrics">' + metricHtml + '</div>' +
                    '<div class="sc-row"><div class="sc-panel"><h3>馆藏分类分布</h3><div class="sc-chart">' + buildDonut(cats) + '<div class="sc-legend">' + legendHtml + '</div></div></div>' +
                    '<div class="sc-panel"><h3>近 6 个月借还趋势</h3><div class="sc-chart">' + buildTrend(trend) + '</div></div></div>' +
                    '<div class="sc-row"><div class="sc-panel"><h3>热门图书 TOP 5</h3><div class="sc-list">' + hotHtml + '</div></div>' +
                    '<div class="sc-panel"><h3>最近借阅动态</h3><div class="sc-list">' + recentHtml + '</div></div></div>';
                const exitBtn = root.querySelector('#sc-exit');
                if (exitBtn) exitBtn.addEventListener('click', function () { location.hash = '#/dashboard'; });
            }

            async function paint() {
                try {
                    const res = await API.get('/dashboard/stats');
                    draw(res.data || {});
                } catch (e) {
                    if (!alive || e.code === 401) return;
                    root.innerHTML = '<div class="sc-empty">数据加载失败：' + esc(e.message) + '</div>';
                }
            }
            await paint();
            timer = setInterval(paint, 30000);
        }
    };
})();
