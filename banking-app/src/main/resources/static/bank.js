'use strict';

const view = document.querySelector('#view');
const navigation = document.querySelector('#navigation');
let customer;
let renderVersion = 0;

const escapeHtml = value => String(value).replace(/[&<>"']/g, character => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
}[character]));

function cents(value) {
    const [whole, fraction = ''] = String(value).split('.');
    return BigInt(whole) * 100n + BigInt(fraction.padEnd(2, '0'));
}

function decimal(value) {
    return (value / 100n) + '.' + String(value % 100n).padStart(2, '0');
}

async function api(path, method = 'GET', body) {
    const response = await fetch('/api' + path, {
        method,
        headers: body ? {'Content-Type': 'application/json'} : {},
        body: body ? JSON.stringify(body) : undefined,
        cache: 'no-store'
    });
    if (response.status === 204) return;
    const data = await response.json();
    if (!response.ok) throw Object.assign(new Error(data.message || 'Request could not be completed'), {status: response.status});
    return data;
}

function field(label, name, type = 'text', extra = '') {
    return '<label>' + label + '<input name="' + name + '" type="' + type + '" ' + extra + '></label>';
}

function form(title, fields, action, links = '') {
    return '<section class="panel narrow"><h1>' + title + '</h1><form novalidate>' +
        fields + '<button type="submit">' + action + '</button></form>' +
        '<p id="error" role="alert"></p><p id="confirmation" role="status"></p>' + links + '</section>';
}

function submit(handler) {
    const currentForm = view.querySelector('form');
    const error = view.querySelector('#error');
    const confirmation = view.querySelector('#confirmation');
    currentForm.addEventListener('submit', async event => {
        event.preventDefault();
        const button = currentForm.querySelector('button');
        button.disabled = true;
        error.textContent = '';
        confirmation.textContent = '';
        try {
            await handler(Object.fromEntries(new FormData(currentForm)), confirmation);
        } catch (failure) {
            error.textContent = failure.message;
        } finally {
            button.disabled = false;
        }
    });
}

function table(rows) {
    if (!rows.length) return '<p>No transactions yet.</p>';
    return '<div class="table-wrap"><table><thead><tr><th>Reference</th><th>Direction</th><th>Amount</th><th>Status</th></tr></thead><tbody>' +
        rows.map(row => '<tr><td><a href="#transaction/' + row.accountId + '/' + row.reference + '">' +
            escapeHtml(row.reference) + '</a></td><td>' + row.direction +
            '</td><td>' + decimal(cents(row.amount)) + '</td><td>' + row.status + '</td></tr>').join('') +
        '</tbody></table></div>';
}

function accountOptions(accounts) {
    return accounts.map(account => '<option value="' + account.id + '">' + account.id + ' · ' +
        account.type + '</option>').join('');
}

async function render() {
    const version = ++renderVersion;
    const [page, id, reference] = (location.hash.slice(1) || 'dashboard').split('/');
    const publicPage = page === 'login' || page === 'register';
    try {
        if (!publicPage) customer = await api('/session');
        if (version !== renderVersion) return;
        navigation.innerHTML = publicPage ? '<a href="#login">Sign in</a><a href="#register">Register</a>' :
            '<a href="#dashboard">Dashboard</a><a href="#create">New account</a><a href="#transfer">Transfer</a><button id="logout">Sign out</button>';
        navigation.querySelector('#logout')?.addEventListener('click', async () => {
            try {
                await api('/session', 'DELETE');
                customer = undefined;
                location.hash = 'login';
            } catch (failure) {
                view.textContent = failure.message;
            }
        });
        switch (page) {
            case 'login':
                view.innerHTML = form('Sign in', field('Email address', 'email', 'email', 'autocomplete="username"') +
                    field('Password', 'password', 'password', 'autocomplete="current-password"'), 'Sign in',
                    '<p><a href="#register">Create a customer profile</a></p>');
                submit(async values => { await api('/session', 'POST', values); location.hash = 'dashboard'; });
                break;
            case 'register':
                view.innerHTML = form('Customer registration', field('Full name', 'name', 'text', 'autocomplete="name"') +
                    field('Email address', 'email', 'email', 'autocomplete="email"') +
                    field('Password', 'password', 'password', 'autocomplete="new-password"'), 'Register',
                    '<p><a href="#login">Return to sign in</a></p>');
                submit(async (values, notice) => {
                    await api('/customers', 'POST', values);
                    notice.textContent = 'Registration complete. You can sign in.';
                });
                break;
            case 'dashboard': {
                const accounts = await api('/accounts');
                const rows = (await Promise.all(accounts.map(a => api('/accounts/' + a.id + '/transactions')))).flat();
                rows.sort((left, right) => right.createdAt.localeCompare(left.createdAt));
                if (version !== renderVersion) return;
                const total = direction => rows.filter(row => row.direction === direction)
                    .reduce((sum, row) => sum + cents(row.amount), 0n);
                view.innerHTML = '<h1>Welcome, <span id="customer">' + escapeHtml(customer.name) + '</span></h1>' +
                    '<div class="grid">' + accounts.map(a => '<section class="panel account"><h2>' + a.type +
                        ' account</h2><p>Account ' + a.id + '</p><p class="balance">' + decimal(cents(a.balance)) +
                        '</p><a href="#account/' + a.id + '">Account details</a></section>').join('') + '</div>' +
                    (accounts.length ? '' : '<p><a href="#create">Open your first account</a></p>') +
                    '<div class="grid"><section class="panel"><h2>Total credits</h2><div class="balance">' +
                    decimal(total('CREDIT')) + '</div></section><section class="panel"><h2>Total debits</h2><div class="balance">' +
                    decimal(total('DEBIT')) + '</div></section></div><section class="panel"><h2>Recent transactions</h2>' +
                    table(rows.slice(0, 8)) + '</section>';
                break;
            }
            case 'create':
                view.innerHTML = form('Open an account', '<label>Account type<select name="type">' +
                    '<option value="SAVINGS">SAVINGS</option><option value="CURRENT">CURRENT</option></select></label>', 'Open account');
                submit(async values => { const account = await api('/accounts', 'POST', values); location.hash = 'account/' + account.id; });
                break;
            case 'account': {
                const account = await api('/accounts/' + id);
                if (version !== renderVersion) return;
                view.innerHTML = '<section class="panel"><h1>Account details</h1><dl><dt>Account number</dt><dd id="account-id">' +
                    account.id + '</dd><dt>Owner</dt><dd id="owner">' + escapeHtml(customer.name) +
                    '</dd><dt>Type</dt><dd id="account-type">' + account.type + '</dd><dt>Available balance</dt><dd class="balance" id="balance">' +
                    decimal(cents(account.balance)) + '</dd></dl><div class="actions"><a href="#history/' + account.id +
                    '">Transaction history</a><a href="#deposit/' + account.id + '">Deposit funds</a></div></section>';
                break;
            }
            case 'deposit':
            case 'transfer': {
                const accounts = page === 'transfer' ? await api('/accounts') : [];
                if (version !== renderVersion) return;
                const transfer = page === 'transfer';
                const fields = transfer ? '<label>From account<select name="sender">' + accountOptions(accounts) +
                    '</select></label>' + field('To account number', 'receiver', 'text', 'inputmode="numeric"') : '';
                view.innerHTML = form(transfer ? 'Transfer funds' : 'Deposit funds',
                    fields + field('Amount', 'amount', 'text', 'inputmode="decimal"'), transfer ? 'Send transfer' : 'Deposit',
                    '<button id="new-payment" type="button" hidden>New transaction</button>');
                const next = view.querySelector('#new-payment');
                next.addEventListener('click', () => {
                    if (view.querySelector('form button').disabled) return;
                    view.querySelector('form').reset();
                    view.querySelector('#confirmation').textContent = '';
                    delete view.querySelector('#confirmation').dataset.reference;
                    view.querySelector('#error').textContent = '';
                    lastPayload = undefined;
                    next.hidden = true;
                });
                let lastPayload;
                let key;
                submit(async (values, notice) => {
                    const payload = JSON.stringify(values);
                    if (payload !== lastPayload) key = (globalThis.crypto.randomUUID?.() || Array.from(crypto.getRandomValues(new Uint8Array(16)), byte => byte.toString(16).padStart(2, '0')).join(''));
                    lastPayload = payload;
                    const receipt = await api(transfer ? '/transfers' : '/accounts/' + id + '/deposits', 'POST', {...values, key});
                    notice.textContent = receipt.status + ' · ' + receipt.reference;
                    notice.dataset.reference = receipt.reference;
                    next.hidden = false;
                });
                break;
            }
            case 'history': {
                const rows = await api('/accounts/' + id + '/transactions');
                if (version !== renderVersion) return;
                view.innerHTML = '<section class="panel"><h1>Transaction history</h1>' + table(rows) + '</section>';
                break;
            }
            case 'transaction': {
                const entry = await api('/accounts/' + id + '/transactions/' + encodeURIComponent(reference));
                if (version !== renderVersion) return;
                view.innerHTML = '<section class="panel"><h1>Transaction details</h1><dl><dt>Reference</dt><dd id="reference">' +
                    escapeHtml(entry.reference) + '</dd><dt>Direction</dt><dd id="direction">' + entry.direction +
                    '</dd><dt>Amount</dt><dd id="amount">' + decimal(cents(entry.amount)) + '</dd><dt>Status</dt><dd id="status">' +
                    entry.status + '</dd></dl><a href="#history/' + entry.accountId + '">Transaction history</a></section>';
                break;
            }
            default:
                location.hash = 'dashboard';
        }
    } catch (failure) {
        if (version !== renderVersion) return;
        if (failure.status === 401 && !publicPage) location.hash = 'login';
        else view.innerHTML = '<p role="alert">' + escapeHtml(failure.message) + '</p>';
    }
}

window.addEventListener('hashchange', render);
render();
