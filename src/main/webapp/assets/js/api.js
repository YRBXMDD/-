/* ============================================================
 * 知阅 · 图书借阅管理系统 - 公共基础脚本
 * API 请求封装、图标、Toast、弹窗、格式化与分页工具
 * ============================================================ */
(function () {
    'use strict';

    // 根据当前部署路径推导 API 前缀，兼容部署为 ROOT 或 /library 等上下文路径
    const APP_BASE = (function () {
        let p = window.location.pathname;
        if (p.endsWith('/')) return p;
        const i = p.lastIndexOf('/');
        return i >= 0 ? p.slice(0, i + 1) : '/';
    })();
    const API_BASE = APP_BASE + 'api';

    class ApiError extends Error {
        constructor(message, code) {
            super(message);
            this.name = 'ApiError';
            this.code = code || 0;
        }
    }

    const API = {
        base: API_BASE,
        appBase: APP_BASE,
        async request(method, path, options) {
            options = options || {};
            let url = API_BASE + path;
            if (options.params) {
                const usable = {};
                Object.keys(options.params).forEach(function (k) {
                    const v = options.params[k];
                    if (v !== undefined && v !== null && v !== '') usable[k] = v;
                });
                const qs = new URLSearchParams(usable).toString();
                if (qs) url += (url.indexOf('?') >= 0 ? '&' : '?') + qs;
            }
            const init = {method: method, credentials: 'same-origin', headers: {}};
            if (options.formData) {
                init.body = options.formData;
            } else if (options.body !== undefined) {
                init.headers['Content-Type'] = 'application/json';
                init.body = JSON.stringify(options.body);
            }
            let res;
            try {
                res = await fetch(url, init);
            } catch (e) {
                throw new ApiError('网络异常，无法连接服务器，请确认服务已启动', 0);
            }
            let json = null;
            const text = await res.text();
            if (text) {
                try { json = JSON.parse(text); } catch (e) { /* 非 JSON 响应 */ }
            }
            if (res.status === 401 || (json && json.code === 401)) {
                if (!options.silentAuth && window.App && window.App.handleUnauthorized) {
                    window.App.handleUnauthorized();
                }
                throw new ApiError((json && json.message) || '登录状态已失效，请重新登录', 401);
            }
            if (!res.ok || !json || json.code !== 200) {
                const msg = (json && json.message) || ('请求失败（HTTP ' + res.status + '）');
                throw new ApiError(msg, json ? json.code : res.status);
            }
            return json;
        },
        get(path, params, options) {
            return this.request('GET', path, Object.assign({params: params}, options || {}));
        },
        post(path, body, options) {
            return this.request('POST', path, Object.assign({body: body}, options || {}));
        },
        put(path, body, options) {
            return this.request('PUT', path, Object.assign({body: body}, options || {}));
        },
        del(path, options) {
            return this.request('DELETE', path, options || {});
        },
        upload(path, file) {
            const fd = new FormData();
            fd.append('file', file);
            return this.request('POST', path, {formData: fd});
        }
    };

    /* ---------------- 图标 ---------------- */
    const PATHS = {
        dashboard: '<rect x="3" y="3" width="7" height="9" rx="1.5"/><rect x="14" y="3" width="7" height="5" rx="1.5"/><rect x="14" y="12" width="7" height="9" rx="1.5"/><rect x="3" y="16" width="7" height="5" rx="1.5"/>',
        book: '<path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20"/><path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z"/>',
        tag: '<path d="M20.59 13.41 13.42 20.58a2 2 0 0 1-2.83 0L2 12V2h10l8.59 8.59a2 2 0 0 1 0 2.82z"/><circle cx="7" cy="7" r="1.5"/>',
        swap: '<path d="M8 3 4 7l4 4"/><path d="M4 7h16"/><path d="m16 21 4-4-4-4"/><path d="M20 17H4"/>',
        users: '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>',
        logs: '<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6"/><path d="M8 13h8"/><path d="M8 17h8"/><path d="M8 9h2"/>',
        user: '<path d="M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/>',
        logout: '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><path d="m16 17 5-5-5-5"/><path d="M21 12H9"/>',
        plus: '<path d="M12 5v14"/><path d="M5 12h14"/>',
        search: '<circle cx="11" cy="11" r="7"/><path d="m21 21-4.3-4.3"/>',
        edit: '<path d="M12 20h9"/><path d="M16.5 3.5a2.12 2.12 0 0 1 3 3L7 19l-4 1 1-4z"/>',
        trash: '<path d="M3 6h18"/><path d="M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"/><path d="M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6"/><path d="M10 11v6"/><path d="M14 11v6"/>',
        upload: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><path d="m17 8-5-5-5 5"/><path d="M12 3v12"/>',
        refresh: '<path d="M3 12a9 9 0 0 1 15-6.7L21 8"/><path d="M21 3v5h-5"/><path d="M21 12a9 9 0 0 1-15 6.7L3 16"/><path d="M3 21v-5h5"/>',
        close: '<path d="M18 6 6 18"/><path d="m6 6 12 12"/>',
        menu: '<path d="M4 6h16"/><path d="M4 12h16"/><path d="M4 18h16"/>',
        chevronLeft: '<path d="m15 18-6-6 6-6"/>',
        chevronRight: '<path d="m9 18 6-6-6-6"/>',
        check: '<path d="M20 6 9 17l-5-5"/>',
        alert: '<path d="m21.73 18-8-14a2 2 0 0 0-3.46 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3z"/><path d="M12 9v4"/><path d="M12 17h.01"/>',
        clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
        layers: '<path d="m12 2 9 5-9 5-9-5 9-5z"/><path d="m3 12 9 5 9-5"/><path d="m3 17 9 5 9-5"/>',
        chart: '<path d="M3 3v18h18"/><path d="M7 15v3"/><path d="M12 10v8"/><path d="M17 6v12"/>',
        shield: '<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="m9 12 2 2 4-4"/>',
        image: '<rect x="3" y="3" width="18" height="18" rx="2"/><circle cx="9" cy="9" r="2"/><path d="m21 15-4.5-4.5L6 21"/>',
        inbox: '<path d="M22 12h-6l-2 3h-4l-2-3H2"/><path d="M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z"/>',
        eye: '<path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7z"/><circle cx="12" cy="12" r="3"/>',
        star: '<path d="m12 2 3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01z"/>',
        filter: '<path d="M22 3H2l8 9.46V19l4 2v-8.54z"/>',
        info: '<circle cx="12" cy="12" r="10"/><path d="M12 16v-4"/><path d="M12 8h.01"/>'
    };

    function icon(name, size, extraClass) {
        const p = PATHS[name] || '';
        const s = size || 18;
        return '<svg class="' + (extraClass || '') + '" width="' + s + '" height="' + s + '" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">' + p + '</svg>';
    }

    /* ---------------- 基础工具 ---------------- */
    function esc(value) {
        if (value === null || value === undefined) return '';
        return String(value)
            .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
    }

    function fmtDate(v) {
        if (!v) return '—';
        return String(v).slice(0, 10);
    }

    function fmtDateTime(v) {
        if (!v) return '—';
        return String(v).slice(0, 16);
    }

    function money(v) {
        const n = Number(v || 0);
        return n.toFixed(2);
    }

    function debounce(fn, wait) {
        let timer = null;
        return function () {
            const args = arguments, ctx = this;
            clearTimeout(timer);
            timer = setTimeout(function () { fn.apply(ctx, args); }, wait);
        };
    }

    function todayStr() {
        const d = new Date();
        const m = String(d.getMonth() + 1).padStart(2, '0');
        const day = String(d.getDate()).padStart(2, '0');
        return d.getFullYear() + '-' + m + '-' + day;
    }

    function avatarClass(name) {
        const list = ['', 'amber', 'blue', 'purple', 'rose'];
        let h = 0;
        const s = String(name || '知');
        for (let i = 0; i < s.length; i++) h = (h + s.charCodeAt(i)) % 997;
        return list[h % list.length];
    }

    function coverStyle(title) {
        const s = String(title || '书');
        let h = 0;
        for (let i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) % 360;
        const hue = (h + 150) % 360;
        return 'background:linear-gradient(140deg,hsl(' + hue + ',42%,50%),hsl(' + ((hue + 30) % 360) + ',45%,32%))';
    }

    function coverHtml(book, sizeClass) {
        const cls = 'cover ' + (sizeClass || '');
        const url = book.coverUrl || book.bookCover;
        if (url) {
            return '<div class="' + cls + '"><img src="' + esc(resolveAsset(url)) + '" alt="' + esc(book.title || book.bookTitle || '封面') + '"></div>';
        }
        const ch = String(book.title || book.bookTitle || '书').trim().charAt(0) || '书';
        return '<div class="' + cls + '" style="' + coverStyle(book.title || book.bookTitle) + '">' + esc(ch) + '</div>';
    }

    function resolveAsset(url) {
        if (!url) return '';
        // 仅允许站内路径与内联图片 data URI，拒绝外链与 javascript: 等协议
        if (/^data:image\//i.test(url)) return url;
        if (/^[a-zA-Z][a-zA-Z0-9+.-]*:/.test(url)) return '';
        return APP_BASE.replace(/\/$/, '') + (url.charAt(0) === '/' ? url : '/' + url);
    }

    /* ---------------- Toast ---------------- */
    function toast(message, type, duration) {
        const root = document.getElementById('toast-root');
        if (!root) return;
        const el = document.createElement('div');
        el.className = 'toast ' + (type || '');
        el.textContent = message;
        root.appendChild(el);
        setTimeout(function () {
            el.classList.add('out');
            setTimeout(function () { el.remove(); }, 240);
        }, duration || 2600);
    }

    /* ---------------- Modal ---------------- */
    let activeModal = null;

    function closeModal() {
        if (activeModal) {
            const m = activeModal;
            activeModal = null;
            if (m.onClose) m.onClose();
            (m.mask || m.el).remove();
            document.removeEventListener('keydown', m.keyHandler);
        }
    }

    function modal(options) {
        closeModal();
        const root = document.getElementById('modal-root');
        const mask = document.createElement('div');
        mask.className = 'modal-mask';
        const sizeCls = options.size === 'lg' ? ' modal-lg' : (options.size === 'sm' ? ' modal-sm' : '');
        mask.innerHTML =
            '<div class="modal' + sizeCls + '" role="dialog" aria-modal="true">' +
            '  <div class="modal-head"><h3>' + esc(options.title || '') + '</h3>' +
            '    <button type="button" class="modal-close" aria-label="关闭">' + icon('close', 18) + '</button></div>' +
            '  <div class="modal-body">' + (options.body || '') + '</div>' +
            (options.footer ? '  <div class="modal-foot">' + options.footer + '</div>' : '') +
            '</div>';
        root.appendChild(mask);
        const el = mask.querySelector('.modal');
        const keyHandler = function (e) {
            if (e.key === 'Escape') closeModal();
        };
        const state = {el: el, mask: mask, onClose: options.onClose, keyHandler: keyHandler};
        activeModal = state;

        mask.querySelector('.modal-close').addEventListener('click', closeModal);
        mask.addEventListener('mousedown', function (e) {
            if (e.target === mask) closeModal();
        });
        document.addEventListener('keydown', keyHandler);
        if (options.onMount) options.onMount(el, closeModal);
        return state;
    }

    function confirmDialog(options) {
        return new Promise(function (resolve) {
            let settled = false;
            function finish(v) {
                if (settled) return;
                settled = true;
                closeModal();
                resolve(v);
            }
            modal({
                title: options.title || '请确认',
                size: 'sm',
                body: '<p class="modal-text">' + esc(options.message || '') + '</p>',
                footer: '<button type="button" class="btn btn-ghost" data-act="cancel">取消</button>' +
                    '<button type="button" class="btn ' + (options.danger ? 'btn-danger' : 'btn-primary') + '" data-act="ok">' + esc(options.confirmText || '确认') + '</button>',
                onClose: function () { if (!settled) { settled = true; resolve(false); } },
                onMount: function (el) {
                    el.querySelector('[data-act="cancel"]').addEventListener('click', function () { finish(false); });
                    el.querySelector('[data-act="ok"]').addEventListener('click', function () { finish(true); });
                    const ok = el.querySelector('[data-act="ok"]');
                    ok.focus();
                }
            });
        });
    }

    /* ---------------- 分页 ---------------- */
    function bindPagination(container, pageData, onChange) {
        if (!container) return;
        const page = pageData.page || 1;
        const pages = Math.max(pageData.pages || 1, 1);
        const total = pageData.total || 0;
        const size = pageData.size || 10;
        const start = total === 0 ? 0 : (page - 1) * size + 1;
        const end = Math.min(total, page * size);

        let nums = [];
        if (pages <= 7) {
            for (let i = 1; i <= pages; i++) nums.push(i);
        } else if (page <= 4) {
            nums = [1, 2, 3, 4, 5, '...', pages];
        } else if (page >= pages - 3) {
            nums = [1, '...', pages - 4, pages - 3, pages - 2, pages - 1, pages];
        } else {
            nums = [1, '...', page - 1, page, page + 1, '...', pages];
        }

        let html = '<div class="page-info">共 ' + total + ' 条记录' + (total ? '，当前显示第 ' + start + '–' + end + ' 条' : '') + '</div><div class="page-btns">';
        html += '<button class="page-btn" data-page="' + (page - 1) + '" ' + (page <= 1 ? 'disabled' : '') + '>' + icon('chevronLeft', 14) + '</button>';
        nums.forEach(function (n) {
            if (n === '...') html += '<span class="page-ellipsis">···</span>';
            else html += '<button class="page-btn ' + (n === page ? 'active' : '') + '" data-page="' + n + '">' + n + '</button>';
        });
        html += '<button class="page-btn" data-page="' + (page + 1) + '" ' + (page >= pages ? 'disabled' : '') + '>' + icon('chevronRight', 14) + '</button></div>';
        container.innerHTML = html;
        container.querySelectorAll('.page-btn').forEach(function (btn) {
            btn.addEventListener('click', function () {
                const target = Number(btn.getAttribute('data-page'));
                if (!btn.disabled && target >= 1 && target <= pages && target !== page) onChange(target);
            });
        });
    }

    function emptyHtml(title, desc) {
        return '<div class="empty">' + icon('inbox', 40) + '<b>' + esc(title || '暂无数据') + '</b><span>' + esc(desc || '换个筛选条件试试吧') + '</span></div>';
    }

    function deburr(value) {
        return String(value || '').trim();
    }

    // 封面等图片加载失败时移除节点，回退到占位样式。
    // 使用捕获阶段监听替代原 <img onerror="..."> 内联处理器，满足 CSP script-src 'self'。
    document.addEventListener('error', function (ev) {
        const target = ev.target;
        if (target && target.tagName === 'IMG') {
            target.remove();
        }
    }, true);

    window.UI = {
        icon: icon, esc: esc, fmtDate: fmtDate, fmtDateTime: fmtDateTime, money: money,
        debounce: debounce, todayStr: todayStr, avatarClass: avatarClass, coverStyle: coverStyle,
        coverHtml: coverHtml, resolveAsset: resolveAsset, toast: toast, modal: modal, closeModal: closeModal,
        confirm: confirmDialog, bindPagination: bindPagination, emptyHtml: emptyHtml
    };
    window.API = API;
    window.ApiError = ApiError;
})();
