/* PharmaSmart shared behaviour: navigation drawer, confirm dialogs, toasts,
   loading indicators and double-submit protection. No dependencies besides Bootstrap. */
(function () {
    'use strict';

    const body = document.body;
    const progress = document.getElementById('psProgress');

    /* ----- Navigation drawer (small screens) ----- */
    document.addEventListener('click', function (event) {
        if (event.target.closest('[data-ps-nav-toggle]')) {
            body.classList.add('ps-nav-open');
        } else if (event.target.closest('[data-ps-nav-close]')) {
            body.classList.remove('ps-nav-open');
        }
    });

    /* ----- Loading indicator ----- */
    function startProgress() {
        if (progress) {
            progress.classList.add('is-active');
        }
    }
    function stopProgress() {
        if (progress) {
            progress.classList.remove('is-active');
        }
    }
    window.addEventListener('pageshow', stopProgress);

    document.addEventListener('click', function (event) {
        const link = event.target.closest('a[href]');
        if (!link || link.dataset.confirm || link.target === '_blank' || event.defaultPrevented) {
            return;
        }
        const url = new URL(link.href, window.location.href);
        const plainClick = !(event.metaKey || event.ctrlKey || event.shiftKey || event.altKey || event.button !== 0);
        if (plainClick && url.origin === window.location.origin && url.hash === '' && !link.hasAttribute('download')) {
            startProgress();
        }
    });

    /* ----- Confirm dialog: <form data-confirm="..."> and <a data-confirm="..."> ----- */
    const modalEl = document.getElementById('psConfirmModal');
    let pendingAction = null;

    function askConfirmation(message, onConfirm) {
        if (!modalEl || !window.bootstrap) {
            if (window.confirm(message)) {
                onConfirm();
            }
            return;
        }
        document.getElementById('psConfirmBody').textContent = message;
        pendingAction = onConfirm;
        window.bootstrap.Modal.getOrCreateInstance(modalEl).show();
    }

    if (modalEl) {
        document.getElementById('psConfirmOk').addEventListener('click', function () {
            const action = pendingAction;
            pendingAction = null;
            window.bootstrap.Modal.getOrCreateInstance(modalEl).hide();
            if (action) {
                action();
            }
        });
    }

    document.addEventListener('click', function (event) {
        const link = event.target.closest('a[data-confirm]');
        if (link) {
            event.preventDefault();
            askConfirmation(link.dataset.confirm, function () {
                startProgress();
                window.location.href = link.href;
            });
        }
    });

    document.addEventListener('submit', function (event) {
        const form = event.target;
        if (form.dataset.confirm && form.dataset.confirmed !== 'true') {
            event.preventDefault();
            askConfirmation(form.dataset.confirm, function () {
                form.dataset.confirmed = 'true';
                startProgress();
                lockSubmitButtons(form);
                form.submit();
            });
            return;
        }
        if (!event.defaultPrevented) {
            startProgress();
            lockSubmitButtons(form);
        }
    });

    /* Prevents double submission: a second click on a slow connection must not post twice. */
    function lockSubmitButtons(form) {
        form.querySelectorAll('button[type="submit"], input[type="submit"]').forEach(function (button) {
            button.disabled = true;
            if (button.tagName === 'BUTTON' && !button.querySelector('.spinner-border')) {
                const spinner = document.createElement('span');
                spinner.className = 'spinner-border spinner-border-sm me-2';
                spinner.setAttribute('aria-hidden', 'true');
                button.prepend(spinner);
            }
        });
    }
    window.addEventListener('pageshow', function (event) {
        if (event.persisted) {
            document.querySelectorAll('form').forEach(function (form) {
                form.dataset.confirmed = '';
                form.querySelectorAll('button[type="submit"], input[type="submit"]').forEach(function (b) {
                    b.disabled = false;
                    const spinner = b.querySelector('.spinner-border');
                    if (spinner) {
                        spinner.remove();
                    }
                });
            });
        }
    });

    /* ----- Repeating form rows: <button data-ps-add-row="containerId"> clones the last .ps-row and renumbers indexed names ----- */
    document.addEventListener('click', function (event) {
        const add = event.target.closest('[data-ps-add-row]');
        if (add) {
            const box = document.getElementById(add.dataset.psAddRow);
            const rows = box.querySelectorAll('.ps-row');
            const lastName = rows[rows.length - 1].querySelector('input, select').getAttribute('name');
            const next = parseInt(lastName.match(/\[(\d+)\]/)[1], 10) + 1;
            const copy = rows[rows.length - 1].cloneNode(true);
            copy.querySelectorAll('input, select, textarea').forEach(function (el) {
                ['name', 'id'].forEach(function (attr) {
                    if (el.getAttribute(attr)) { el.setAttribute(attr, el.getAttribute(attr).replace(/\[\d+\]/, '[' + next + ']').replace(/(\D)\d+(\.)/, '$1' + next + '$2')); }
                });
                if (el.type === 'hidden') { return; }
                if (el.tagName === 'SELECT') { el.selectedIndex = 0; } else { el.value = ''; }
            });
            box.appendChild(copy);
            return;
        }
        const del = event.target.closest('[data-ps-remove-row]');
        if (del) {
            const row = del.closest('.ps-row');
            const box = row.parentElement;
            if (box.querySelectorAll('.ps-row').length > 1) { row.remove(); } else { row.querySelectorAll('input, select').forEach(function (el) { if (el.tagName === 'SELECT') { el.selectedIndex = 0; } else { el.value = ''; } }); }
        }
    });

    /* ----- Toasts ----- */
    document.querySelectorAll('.ps-flash .toast').forEach(function (el) {
        window.bootstrap && window.bootstrap.Toast.getOrCreateInstance(el).show();
    });

    /** Shows a toast from JavaScript: PS.toast('Saved', 'success' | 'warning' | 'danger'). */
    window.PS = window.PS || {};
    window.PS.toast = function (message, type) {
        const host = document.getElementById('psToastHost');
        if (!host || !window.bootstrap) {
            return;
        }
        const kind = type || 'success';
        const el = document.createElement('div');
        el.className = 'toast ps-toast ps-toast-' + kind;
        el.setAttribute('role', kind === 'danger' ? 'alert' : 'status');
        const inner = document.createElement('div');
        inner.className = 'toast-body';
        inner.textContent = message;
        el.appendChild(inner);
        host.appendChild(el);
        el.addEventListener('hidden.bs.toast', function () { el.remove(); });
        window.bootstrap.Toast.getOrCreateInstance(el, { delay: kind === 'danger' ? 8000 : 5000 }).show();
    };
})();
