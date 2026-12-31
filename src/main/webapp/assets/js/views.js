/* ============================================================
 * 知阅 · 图书借阅管理系统 - 业务页面路由
 * 公共弹窗 / 图表 / 操作组件见 views-common.js
 * ============================================================ */
(function () {
    'use strict';

    if (!window.ZhiyueViews || !window.ZhiyueViews.DONUT_COLORS) {
        throw new Error('前端脚本版本不一致，请按 Ctrl+F5 强制刷新页面以加载最新脚本');
    }

    const {icon, esc, fmtDate, fmtDateTime, money, debounce, todayStr, avatarClass, coverHtml, resolveAsset,
        toast, modal, confirm: confirmDialog, bindPagination, emptyHtml, isAdmin, borrowBadge,
        bookStatusBadge, userStatusBadge, roleBadge, categoryOptions, DONUT_COLORS, CAT_COLORS,
        buildDonut, niceMax, buildTrend, doBorrow, openBookDetail, openBookForm, doReturn, doRenew,
        doPayFine, openCategoryForm, openUserForm, openResetPassword, prettyParams, openLogDetail}
        = Object.assign({}, UI, window.ZhiyueViews);
    const API = window.API;
    const App = window.App;
    const state = App.state;
    const ROUTES = App.ROUTES;

    let myBorrowsCleanup = null;

    function pStr(params, key, fallback) {
        const v = params && params[key];
        return v === undefined || v === null ? (fallback || '') : String(v);
    }

    function pInt(params, key, fallback) {
        const v = Number(pStr(params, key, ''));
        return Number.isInteger(v) && v > 0 ? v : fallback;
    }

    function pBool(params, key) {
        return String((params && params[key]) || '') === 'true';
    }

    /** 将当前筛选条件与页码同步到 URL hash，刷新或分享链接可还原视图 */
    function syncHash(routeName, q) {
        const sp = new URLSearchParams();
        Object.keys(q).forEach(function (k) {
            const v = q[k];
            if (v !== '' && v !== null && v !== undefined && v !== false && v !== 0) {
                sp.set(k, String(v));
            }
        });
        const qs = sp.toString();
        history.replaceState(null, '', '#/' + routeName + (qs ? '?' + qs : ''));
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
                keyword: pStr(params, 'keyword'), categoryId: pStr(params, 'categoryId'),
                status: pStr(params, 'status'), availableOnly: pBool(params, 'availableOnly'),
                sort: pStr(params, 'sort', 'newest'), page: pInt(params, 'page', 1), size: 8
            };
            let currentList = [];

            view.innerHTML =
                '<div class="page-head"><div><h1>' + (admin ? '图书管理' : '图书检索') + '</h1>' +
                '<p>' + (admin ? '支持按关键词、分类、状态组合查询，并可新增、编辑、下架或删除图书。' : '在馆藏中寻找你想读的那一本，查看库存后即可一键借阅。') + '</p></div>' +
                '<div class="page-head-actions">' + (admin
                    ? '<a class="btn btn-ghost" href="' + API.appBase + 'api/export/books">' + icon('inbox', 15) + '导出 CSV</a>' +
                      '<button type="button" class="btn btn-primary" id="bk-add">' + icon('plus', 16) + '新增图书</button>'
                    : '') + '</div></div>' +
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
            view.querySelector('#bk-kw').value = q.keyword;
            view.querySelector('#bk-status').value = q.status;
            view.querySelector('#bk-sort').value = q.sort;
            view.querySelector('#bk-avail').checked = q.availableOnly;

            async function load() {
                syncHash('books', q);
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


    ROUTES['my-borrows'] = {
        title: '我的借阅',
        subtitle: '查看借阅记录，办理续借与归还',
        async render(view, params) {
            const q = {keyword: pStr(params, 'keyword'), status: pStr(params, 'status'), page: pInt(params, 'page', 1), size: 8};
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
            view.querySelector('#my-kw').value = q.keyword;
            view.querySelector('#my-status').value = q.status;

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
                syncHash('my-borrows', q);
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
                        // 同一借阅记录存在多笔缴费单时，已结清优先于待支付
                        const prev = paidMap[p.borrowRecordId];
                        if (prev === undefined || prev !== 'PAID') paidMap[p.borrowRecordId] = p.status;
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
            // 从支付宝收银台标签页切回本页时自动同步一次；离开路由或重复进入时先清理旧监听
            if (myBorrowsCleanup) myBorrowsCleanup();
            const onVisible = function () { if (document.visibilityState === 'visible') load(); };
            const onHash = function () { if (myBorrowsCleanup) myBorrowsCleanup(); };
            document.addEventListener('visibilitychange', onVisible);
            window.addEventListener('hashchange', onHash);
            myBorrowsCleanup = function () {
                document.removeEventListener('visibilitychange', onVisible);
                window.removeEventListener('hashchange', onHash);
                myBorrowsCleanup = null;
            };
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
        async render(view, params) {
            const q = {keyword: pStr(params, 'keyword'), status: pStr(params, 'status'), page: pInt(params, 'page', 1), size: 10};
            let currentList = [];
            view.innerHTML =
                '<div class="page-head"><div><h1>借阅管理</h1><p>查看全部读者的借阅记录，支持按读者、书名、状态筛选，并可代为办理归还。</p></div>' +
                '<div class="page-head-actions">' +
                '  <a class="btn btn-ghost" href="' + API.appBase + 'api/export/borrows">' + icon('inbox', 15) + '借阅 CSV</a>' +
                '  <a class="btn btn-ghost" href="' + API.appBase + 'api/export/fines">' + icon('inbox', 15) + '罚金 CSV</a>' +
                '  <button type="button" class="btn btn-ghost" id="br-refresh">' + icon('refresh', 15) + '刷新</button></div></div>' +
                '<div class="filters">' +
                '  <div class="input-icon">' + icon('search', 16) + '<input class="input" id="br-kw" placeholder="搜索读者 / 书名 / ISBN"></div>' +
                '  <select class="input" id="br-status"><option value="">全部状态</option><option value="BORROWED">借阅中</option><option value="OVERDUE">已逾期</option><option value="RETURNED">已归还</option></select>' +
                '  <span class="spacer"></span>' +
                '  <button type="button" class="btn btn-ghost btn-sm" id="br-reset">' + icon('refresh', 14) + '重置</button>' +
                '</div>' +
                '<div class="card"><div class="card-pad"><div class="table-wrap" id="br-table"></div><div class="pagination" id="br-pager"></div></div></div>';
            const tableEl = view.querySelector('#br-table');
            const pagerEl = view.querySelector('#br-pager');
            view.querySelector('#br-kw').value = q.keyword;
            view.querySelector('#br-status').value = q.status;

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
                syncHash('borrows', q);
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


    ROUTES.users = {
        title: '用户管理',
        subtitle: '管理读者与管理员账号',
        admin: true,
        async render(view, params) {
            const q = {keyword: pStr(params, 'keyword'), role: pStr(params, 'role'),
                status: pStr(params, 'status'), page: pInt(params, 'page', 1), size: 10};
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

            view.querySelector('#us-kw').value = q.keyword;
            view.querySelector('#us-role').value = q.role;
            view.querySelector('#us-status').value = q.status;

            async function load() {
                syncHash('users', q);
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


    ROUTES.logs = {
        title: '操作日志',
        subtitle: '基于 AOP 的全流程操作审计',
        admin: true,
        async render(view, params) {
            const q = {keyword: pStr(params, 'keyword'), success: pStr(params, 'success'),
                dateFrom: pStr(params, 'dateFrom'), dateTo: pStr(params, 'dateTo'),
                page: pInt(params, 'page', 1), size: 12};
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

            view.querySelector('#lg-kw').value = q.keyword;
            view.querySelector('#lg-success').value = q.success;
            view.querySelector('#lg-from').value = q.dateFrom;
            view.querySelector('#lg-to').value = q.dateTo;

            async function load() {
                syncHash('logs', q);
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

    /* ============================================================
     * 消息中心（到期 / 逾期 / 预约到书提醒）
     * ============================================================ */
    ROUTES.notices = {
        title: '消息中心',
        subtitle: '借阅到期、逾期与预约到书提醒',
        async render(view) {
            view.innerHTML =
                '<div class="page-head"><div><h1>消息中心</h1><p>系统会在借阅即将到期、逾期或预约图书到馆时向你发送提醒。</p></div>' +
                '<div class="page-head-actions"><button type="button" class="btn btn-ghost" id="nt-read-all">' + icon('check', 15) + '全部已读</button>' +
                '<button type="button" class="btn btn-ghost" id="nt-refresh">' + icon('refresh', 15) + '刷新</button></div></div>' +
                '<div class="card card-pad"><div id="nt-list"></div></div>';
            const listEl = view.querySelector('#nt-list');
            const typeLabel = {DUE_SOON: '即将到期', OVERDUE: '逾期提醒', RESERVE_READY: '预约到书'};
            async function load() {
                try {
                    const res = await API.get('/notices/my');
                    const list = res.data || [];
                    if (!list.length) {
                        listEl.innerHTML = emptyHtml('暂无消息', '有借阅提醒时会显示在这里');
                        return;
                    }
                    listEl.innerHTML = list.map(function (n) {
                        return '<div class="recent-item" data-id="' + n.id + '" style="cursor:pointer;padding:12px 0;border-bottom:1px solid var(--line,#eef1ee);">' +
                            '<span class="badge ' + (n.isRead ? 'badge-gray' : (n.type === 'OVERDUE' ? 'badge-red' : 'badge-amber')) + '">' +
                            (typeLabel[n.type] || n.type) + '</span>' +
                            '<div class="recent-info" style="margin-left:12px;flex:1;"><b>' + esc(n.title) +
                            (n.isRead ? '' : ' <span class="text-red">● 未读</span>') + '</b>' +
                            '<span>' + esc(n.content) + '</span></div>' +
                            '<span class="text-muted" style="font-size:12px;">' + fmtDateTime(n.createdAt) + '</span></div>';
                    }).join('');
                    listEl.querySelectorAll('[data-id]').forEach(function (el) {
                        el.addEventListener('click', async function () {
                            try {
                                await API.put('/notices/' + el.getAttribute('data-id') + '/read', {});
                                App.refreshUnread();
                                load();
                            } catch (e) { toast(e.message, 'error'); }
                        });
                    });
                } catch (e) {
                    listEl.innerHTML = emptyHtml('加载失败', e.message);
                }
            }
            view.querySelector('#nt-read-all').addEventListener('click', async function () {
                try {
                    await API.put('/notices/read-all', {});
                    App.refreshUnread();
                    toast('已全部标记为已读');
                    load();
                } catch (e) { toast(e.message, 'error'); }
            });
            view.querySelector('#nt-refresh').addEventListener('click', load);
            await load();
        }
    };

    /* ============================================================
     * 我的预约（管理员可查看全部预约）
     * ============================================================ */
    ROUTES.reserves = {
        title: '我的预约',
        subtitle: '图书无库存时可预约，到书后优先借阅',
        async render(view) {
            const admin = isAdmin();
            view.innerHTML =
                '<div class="page-head"><div><h1>' + (admin ? '预约管理' : '我的预约') + '</h1>' +
                '<p>当图书全部借出时可提交预约，预约有效期 7 天；图书归还后系统会向首位预约人发送提醒。</p></div></div>' +
                '<div class="card card-pad"><div id="rs-list"></div></div>';
            const listEl = view.querySelector('#rs-list');
            const statusMap = {WAITING: ['预约中', 'badge-amber'], FULFILLED: ['已履约', 'badge-green'],
                CANCELLED: ['已取消', 'badge-gray'], EXPIRED: ['已过期', 'badge-gray']};
            async function load() {
                try {
                    const res = await API.get(admin ? '/reserves' : '/reserves/my');
                    const list = res.data || [];
                    if (!list.length) {
                        listEl.innerHTML = emptyHtml('暂无预约记录', '在图书详情中可预约暂无库存的图书');
                        return;
                    }
                    listEl.innerHTML = '<table class="table"><thead><tr><th>图书</th>' +
                        (admin ? '<th>预约人</th>' : '') +
                        '<th>预约时间</th><th>有效期至</th><th>状态</th><th>操作</th></tr></thead><tbody>' +
                        list.map(function (r) {
                            const st = statusMap[r.status] || [r.status, 'badge-gray'];
                            return '<tr><td><div class="book-cell">' + coverHtml({title: r.bookTitle, coverUrl: r.bookCover}, 'cover-sm') +
                                '<div><div class="book-title">' + esc(r.bookTitle) + '</div><div class="book-meta">' +
                                esc(r.bookAuthor || '') + ' · ISBN ' + esc(r.bookIsbn || '') + '</div></div></div></td>' +
                                (admin ? '<td>' + esc(r.realName || r.username) + ' (@' + esc(r.username) + ')</td>' : '') +
                                '<td class="nowrap">' + fmtDateTime(r.createdAt) + '</td>' +
                                '<td class="nowrap">' + fmtDateTime(r.expiresAt) + '</td>' +
                                '<td><span class="badge ' + st[1] + '">' + st[0] + '</span></td>' +
                                '<td>' + (r.status === 'WAITING'
                                    ? '<button type="button" class="btn btn-sm btn-ghost" data-act="cancel" data-id="' + r.id + '">取消预约</button>'
                                    : '<span class="text-muted">已完成</span>') + '</td></tr>';
                        }).join('') + '</tbody></table>';
                    listEl.querySelectorAll('[data-act="cancel"]').forEach(function (btn) {
                        btn.addEventListener('click', async function () {
                            const ok = await confirmDialog({title: '取消预约', message: '确定取消这条预约吗？', confirmText: '取消预约', danger: true});
                            if (!ok) return;
                            try {
                                const r = await API.del('/reserves/' + btn.getAttribute('data-id'));
                                toast(r.message || '预约已取消');
                                load();
                            } catch (e) { toast(e.message, 'error'); }
                        });
                    });
                } catch (e) {
                    listEl.innerHTML = emptyHtml('加载失败', e.message);
                }
            }
            await load();
        }
    };

})();
