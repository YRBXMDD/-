/* ============================================================
 * 知阅 · 图书借阅管理系统 - 公共视图组件（弹窗 / 图表 / 通用操作）
 * ============================================================ */
(function () {
    'use strict';

    const {icon, esc, fmtDate, fmtDateTime, money, coverHtml, resolveAsset, toast, modal,
        confirm: confirmDialog} = UI;
    const API = window.API;
    const App = window.App;
    const state = App.state;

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
        const canReserve = book.status === 'ON_SHELF' && !(book.availableStock > 0);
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
                (available ? '<button type="button" class="btn btn-primary" data-act="borrow">' + icon('swap', 16) + '借阅此书</button>' : '') +
                (canReserve ? '<button type="button" class="btn btn-primary" data-act="reserve">' + icon('clock', 16) + '预约此书</button>' : ''),
            onMount(el, close) {
                el.querySelector('[data-act="close"]').addEventListener('click', close);
                const borrowBtn = el.querySelector('[data-act="borrow"]');
                if (borrowBtn) borrowBtn.addEventListener('click', function () {
                    close();
                    doBorrow(book, function () { App.route(); });
                });
                const reserveBtn = el.querySelector('[data-act="reserve"]');
                if (reserveBtn) reserveBtn.addEventListener('click', async function () {
                    reserveBtn.disabled = true;
                    try {
                        const res = await API.post('/reserves', {bookId: book.id});
                        close();
                        toast(res.message || '预约成功');
                    } catch (e) {
                        toast(e.message, 'error');
                        reserveBtn.disabled = false;
                    }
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

    window.ZhiyueViews = {
        isAdmin: isAdmin, borrowBadge: borrowBadge, bookStatusBadge: bookStatusBadge,
        userStatusBadge: userStatusBadge, roleBadge: roleBadge, categoryOptions: categoryOptions,
        DONUT_COLORS: DONUT_COLORS, CAT_COLORS: CAT_COLORS, buildDonut: buildDonut,
        niceMax: niceMax, buildTrend: buildTrend, doBorrow: doBorrow,
        openBookDetail: openBookDetail, openBookForm: openBookForm,
        openCategoryForm: openCategoryForm, doReturn: doReturn, doRenew: doRenew,
        doPayFine: doPayFine, openUserForm: openUserForm, openResetPassword: openResetPassword,
        prettyParams: prettyParams, openLogDetail: openLogDetail
    };
})();
