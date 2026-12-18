/* Billing screen. Keyboard first: F2 focus search, Enter add the first result (barcode scanners send Enter),
   Ctrl+Enter complete the sale. The server decides batches, tax and the final total. */
(function () {
    'use strict';

    const root = document.getElementById('pos');
    const csrfToken = document.querySelector('meta[name="_csrf"]');
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]');
    const canOverride = root.dataset.pharmacist === 'true';
    const searchEl = document.getElementById('posSearch');
    const resultsEl = document.getElementById('posResults');
    const cartEl = document.getElementById('posCart');
    const emptyEl = document.getElementById('posEmpty');
    const totalEl = document.getElementById('posTotal');
    const checkoutBtn = document.getElementById('posCheckout');
    const paymentsEl = document.getElementById('posPayments');
    const rupees = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' });

    let cart = [];
    let results = [];
    let active = -1;
    let timer = null;
    let idempotencyKey = newKey();
    let payments = [{ method: 'CASH', amount: '', reference: '' }];
    let busy = false;

    function newKey() {
        return (window.crypto && crypto.randomUUID) ? crypto.randomUUID()
            : 'k-' + Date.now() + '-' + Math.random().toString(16).slice(2);
    }
    function headers() {
        const h = { 'Content-Type': 'application/json' };
        if (csrfToken && csrfHeader) { h[csrfHeader.content] = csrfToken.content; }
        return h;
    }
    function el(tag, attrs, children) {
        const e = document.createElement(tag);
        Object.entries(attrs || {}).forEach(function (kv) {
            if (kv[0] === 'class') { e.className = kv[1]; } else if (kv[0] === 'text') { e.textContent = kv[1]; } else { e.setAttribute(kv[0], kv[1]); }
        });
        (children || []).forEach(function (c) { e.appendChild(c); });
        return e;
    }

    /* ---------- search ---------- */
    searchEl.addEventListener('input', function () {
        clearTimeout(timer);
        timer = setTimeout(runSearch, 180);
    });
    searchEl.addEventListener('keydown', function (e) {
        if (e.key === 'ArrowDown') { e.preventDefault(); move(1); }
        else if (e.key === 'ArrowUp') { e.preventDefault(); move(-1); }
        else if (e.key === 'Escape') { searchEl.value = ''; showResults([]); }
        else if (e.key === 'Enter') {
            e.preventDefault();
            clearTimeout(timer);
            if (active >= 0 && results[active]) { add(results[active]); return; }
            runSearch().then(function () { if (results.length >= 1) { add(results[0]); } });
        }
    });
    function runSearch() {
        const q = searchEl.value.trim();
        if (q.length < 2) { showResults([]); return Promise.resolve(); }
        return fetch('/api/medicines/search?q=' + encodeURIComponent(q), { headers: headers() })
            .then(function (r) { return r.json(); }).then(showResults).catch(function () { PS.toast('Search failed', 'danger'); });
    }
    function showResults(list) {
        results = list; active = list.length ? 0 : -1;
        resultsEl.replaceChildren();
        list.forEach(function (m, i) {
            const b = el('button', { type: 'button', class: 'list-group-item list-group-item-action d-flex justify-content-between', role: 'option' }, [
                el('span', { text: m.name + (m.strength ? ' ' + m.strength : '') + (m.brand ? ' (' + m.brand + ')' : '') + (m.restricted ? '  [' + m.schedule + ']' : '') }),
                el('small', { class: m.stock > 0 ? 'text-muted' : 'text-danger', text: m.stock > 0 ? 'stock ' + m.stock : 'out of stock' })
            ]);
            if (i === active) { b.classList.add('active'); }
            b.addEventListener('click', function () { add(m); });
            resultsEl.appendChild(b);
        });
    }
    function move(d) {
        if (!results.length) { return; }
        active = (active + d + results.length) % results.length;
        Array.from(resultsEl.children).forEach(function (c, i) { c.classList.toggle('active', i === active); });
    }

    /* ---------- cart ---------- */
    function add(m) {
        if (m.stock <= 0) { PS.toast(m.name + ' is out of stock', 'warning'); return; }
        const unit = (m.units.find(function (u) { return u.name === 'STRIP'; }) || m.units[0]);
        const same = cart.find(function (l) { return l.m.id === m.id && l.unit === unit.name && !l.overrideBatchId; });
        if (same) { same.qty = Number(same.qty) + 1; preview(same); }
        else { const l = { m: m, unit: unit.name, qty: 1, disc: 0, overrideBatchId: '', overrideReason: '', preview: null }; cart.push(l); preview(l); }
        searchEl.value = ''; showResults([]); searchEl.focus(); render();
    }
    function priceOf(l) { const u = l.m.units.find(function (x) { return x.name === l.unit; }); return u ? Number(u.price) : 0; }
    function lineTotal(l) { return priceOf(l) * Number(l.qty) * (1 - Number(l.disc || 0) / 100); }

    function preview(l) {
        if (!(Number(l.qty) > 0)) { l.preview = null; return; }
        const url = '/api/fefo/preview?medicineId=' + l.m.id + '&unit=' + encodeURIComponent(l.unit) + '&quantity=' + encodeURIComponent(l.qty)
            + (l.overrideBatchId ? '&batchId=' + l.overrideBatchId : '');
        fetch(url, { headers: headers() }).then(function (r) { return r.json(); }).then(function (p) { l.preview = p; render(true); });
    }

    function render(keepFocus) {
        const focused = keepFocus ? document.activeElement : null;
        const focusKey = focused && focused.dataset ? focused.dataset.k : null;
        cartEl.replaceChildren();
        cart.forEach(function (l, i) {
            const unitSel = el('select', { class: 'form-select form-select-sm', 'data-k': 'u' + i, 'aria-label': 'Unit' },
                l.m.units.map(function (u) { const o = el('option', { value: u.name, text: u.name }); if (u.name === l.unit) { o.selected = true; } return o; }));
            unitSel.addEventListener('change', function () { l.unit = unitSel.value; preview(l); render(); });
            const qty = el('input', { class: 'form-control form-control-sm', type: 'number', min: '0.001', step: '1', value: l.qty, 'data-k': 'q' + i, 'aria-label': 'Quantity' });
            qty.addEventListener('input', function () { l.qty = qty.value; clearTimeout(l.t); l.t = setTimeout(function () { preview(l); }, 250); updateTotals(); });
            const disc = el('input', { class: 'form-control form-control-sm', type: 'number', min: '0', max: '100', step: '0.5', value: l.disc, 'data-k': 'd' + i, 'aria-label': 'Discount percent' });
            disc.addEventListener('input', function () { l.disc = disc.value; updateTotals(); });
            const del = el('button', { type: 'button', class: 'btn btn-sm btn-outline-danger', 'aria-label': 'Remove ' + l.m.name }, [el('i', { class: 'bi bi-x-lg' })]);
            del.addEventListener('click', function () { cart.splice(i, 1); render(); });

            const info = [el('strong', { text: l.m.name + (l.m.strength ? ' ' + l.m.strength : '') })];
            if (l.m.restricted) { info.push(el('span', { class: 'ps-badge ps-badge-bad ms-2', text: l.m.schedule })); }
            if (l.preview) {
                const txt = l.preview.sufficient
                    ? l.preview.slices.map(function (s) { return s.batchNumber + ' (exp ' + s.expiryDate + ') x' + s.baseQuantity; }).join(', ')
                    : l.preview.message;
                info.push(el('div', { class: 'small ' + (l.preview.sufficient ? 'text-muted' : 'text-danger'), text: txt }));
                if (canOverride && l.preview.eligibleBatches.length > 1) {
                    const bs = el('select', { class: 'form-select form-select-sm mt-1', 'aria-label': 'Choose batch (FEFO override)' },
                        [el('option', { value: '', text: 'FEFO (earliest expiry first)' })].concat(l.preview.eligibleBatches.map(function (b) {
                            const o = el('option', { value: b.id, text: b.batchNumber + ' - exp ' + b.expiryDate + ' - ' + b.usable }); if (String(b.id) === String(l.overrideBatchId)) { o.selected = true; } return o; })));
                    bs.addEventListener('change', function () { l.overrideBatchId = bs.value; if (!bs.value) { l.overrideReason = ''; } preview(l); render(); });
                    info.push(bs);
                    if (l.overrideBatchId) {
                        const why = el('input', { class: 'form-control form-control-sm mt-1', placeholder: 'Reason for overriding FEFO (required)', value: l.overrideReason, maxlength: '500' });
                        why.addEventListener('input', function () { l.overrideReason = why.value; updateTotals(); });
                        info.push(why);
                    }
                }
            }
            const row = el('tr', {}, [
                el('td', {}, info), el('td', {}, [unitSel]), el('td', {}, [qty]), el('td', {}, [disc]),
                el('td', { class: 'text-end ps-num', text: rupees.format(priceOf(l)) }),
                el('td', { class: 'text-end ps-num', 'data-total': i, text: rupees.format(lineTotal(l)) }), el('td', {}, [del])]);
            cartEl.appendChild(row);
        });
        emptyEl.classList.toggle('d-none', cart.length > 0);
        document.getElementById('posRestricted').classList.toggle('d-none', !cart.some(function (l) { return l.m.restricted; }));
        renderPayments();
        updateTotals();
        if (focusKey) { const t = root.querySelector('[data-k="' + focusKey + '"]'); if (t) { t.focus(); } }
    }

    function updateTotals() {
        cart.forEach(function (l, i) { const c = cartEl.querySelector('[data-total="' + i + '"]'); if (c) { c.textContent = rupees.format(lineTotal(l)); } });
        const total = cart.reduce(function (s, l) { return s + lineTotal(l); }, 0);
        totalEl.textContent = rupees.format(total);
        const ok = cart.length > 0 && cart.every(function (l) { return Number(l.qty) > 0 && (!l.preview || l.preview.sufficient) && (!l.overrideBatchId || l.overrideReason.trim()); });
        checkoutBtn.disabled = !ok || busy;
    }

    /* ---------- payments ---------- */
    function renderPayments() {
        paymentsEl.replaceChildren();
        payments.forEach(function (p, i) {
            const m = el('select', { class: 'form-select form-select-sm', 'aria-label': 'Payment method' },
                ['CASH', 'UPI', 'CARD'].map(function (x) { const o = el('option', { value: x, text: x }); if (x === p.method) { o.selected = true; } return o; }));
            m.addEventListener('change', function () { p.method = m.value; });
            const a = el('input', { class: 'form-control form-control-sm', type: 'number', min: '0.01', step: '0.01', placeholder: i === payments.length - 1 ? 'Balance' : 'Amount', value: p.amount, 'aria-label': 'Payment amount' });
            a.addEventListener('input', function () { p.amount = a.value; });
            const r = el('input', { class: 'form-control form-control-sm', placeholder: 'Ref', value: p.reference, maxlength: '100', 'aria-label': 'Payment reference' });
            r.addEventListener('input', function () { p.reference = r.value; });
            paymentsEl.appendChild(el('div', { class: 'd-flex gap-1 mb-2' }, [m, a, r]));
        });
    }
    document.getElementById('posAddPayment').addEventListener('click', function () {
        payments[payments.length - 1].amount = payments[payments.length - 1].amount || '';
        payments.push({ method: 'UPI', amount: '', reference: '' }); renderPayments();
    });

    /* ---------- checkout ---------- */
    function checkout() {
        if (checkoutBtn.disabled || busy) { return; }
        busy = true; checkoutBtn.disabled = true;
        const rx = document.getElementById('posRx').value;
        const body = {
            idempotencyKey: idempotencyKey,
            customerId: document.getElementById('posCustomer').value || null,
            patientName: document.getElementById('posPatient').value || null,
            prescriptionId: rx || null,
            lines: cart.map(function (l) { return { medicineId: l.m.id, unit: l.unit, quantity: Number(l.qty), discountPercent: Number(l.disc || 0),
                overrideBatchId: l.overrideBatchId || null, overrideReason: l.overrideReason || null }; }),
            payments: payments.map(function (p) { return { method: p.method, amount: p.amount === '' ? null : Number(p.amount), reference: p.reference || null }; })
        };
        fetch('/api/sales/checkout', { method: 'POST', headers: headers(), body: JSON.stringify(body) })
            .then(function (r) { return r.json().then(function (j) { return { ok: r.ok, j: j }; }); })
            .then(function (res) {
                busy = false;
                if (!res.ok) { PS.toast(res.j.message || 'Sale failed', 'danger'); updateTotals(); return; }
                PS.toast((res.j.duplicate ? 'Already recorded: ' : 'Sale complete: ') + res.j.invoiceNumber + ' - ' + rupees.format(res.j.grandTotal));
                window.open('/sales/' + res.j.saleId + '/invoice.pdf', '_blank');
                cart = []; payments = [{ method: 'CASH', amount: '', reference: '' }]; idempotencyKey = newKey();
                document.getElementById('posRx').value = ''; document.getElementById('posPatient').value = '';
                render(); searchEl.focus();
            })
            .catch(function () { busy = false; updateTotals(); PS.toast('Network problem. Press Complete sale again: the same request key is reused, so it cannot bill twice.', 'danger'); });
    }
    checkoutBtn.addEventListener('click', checkout);
    document.addEventListener('keydown', function (e) {
        if (e.key === 'F2') { e.preventDefault(); searchEl.focus(); }
        if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) { e.preventDefault(); checkout(); }
    });

    render();
})();
