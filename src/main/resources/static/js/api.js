const TOKEN_KEY = 'vebrank_token';
const EMAIL_KEY = 'vebrank_email';

let unauthorizedHandler = null;

export class ApiError extends Error {
    constructor(message, status, validationErrors = null) {
        super(message);
        this.name = 'ApiError';
        this.status = status;
        this.validationErrors = validationErrors;
    }
}

export function setUnauthorizedHandler(handler) {
    unauthorizedHandler = handler;
}

export function safeReadStorage(key) {
    try {
        return localStorage.getItem(key);
    } catch {
        return null;
    }
}

export function safeWriteStorage(key, value) {
    try {
        localStorage.setItem(key, value);
    } catch {
        // Ignore storage errors in strict privacy or quota-restricted environments
    }
}

function safeRemoveStorage(key) {
    try {
        localStorage.removeItem(key);
    } catch {
        // Ignore storage errors in strict privacy modes
    }
}

export function getToken() {
    return safeReadStorage(TOKEN_KEY);
}

export function getUserEmail() {
    return safeReadStorage(EMAIL_KEY);
}

function isJwtExpiredOrMalformed(token) {
    if (!token || typeof token !== 'string') {
        return true;
    }
    const parts = token.trim().split('.');
    if (parts.length !== 3) {
        return true;
    }
    try {
        const base64 = parts[1].replaceAll('-', '+').replaceAll('_', '/');
        const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
        const payload = JSON.parse(atob(padded));
        if (!payload || typeof payload !== 'object') {
            return true;
        }
        if (typeof payload.exp === 'number' && payload.exp * 1000 <= Date.now()) {
            return true;
        }
        return false;
    } catch {
        return true;
    }
}

export function isAuthenticated() {
    const token = getToken();
    if (!token || !token.trim() || isJwtExpiredOrMalformed(token)) {
        if (token) {
            clearSession();
        }
        return false;
    }
    return true;
}

export function saveSession(token, email) {
    safeWriteStorage(TOKEN_KEY, token);
    safeWriteStorage(EMAIL_KEY, email);
}

export function clearSession() {
    safeRemoveStorage(TOKEN_KEY);
    safeRemoveStorage(EMAIL_KEY);
}

function buildErrorMessage(payload, status) {
    if (payload && typeof payload === 'object') {
        const base = payload.message || payload.error || `Request failed (${status})`;
        if (payload.validationErrors && typeof payload.validationErrors === 'object') {
            const details = Object.entries(payload.validationErrors)
                .map(([field, msg]) => `${field}: ${msg}`)
                .join('; ');
            return details ? `${base} — ${details}` : base;
        }
        return base;
    }
    return `Request failed with status ${status}`;
}

async function request(path, { method = 'GET', body = null, authRequired = true } = {}) {
    const headers = {};
    if (body !== null) {
        headers['Content-Type'] = 'application/json';
    }
    if (authRequired) {
        const token = getToken();
        if (token) {
            headers['Authorization'] = `Bearer ${token}`;
        }
    }

    const response = await fetch(path, {
        method,
        headers,
        body: body !== null ? JSON.stringify(body) : undefined,
    });

    if (response.status === 204) {
        return null;
    }

    const contentType = response.headers.get('content-type') || '';
    const isJson = contentType.includes('application/json');
    const payload = isJson ? await response.json().catch(() => null) : null;

    if (response.status === 401 && authRequired) {
        const hadToken = Boolean(getToken());
        clearSession();
        if (hadToken && typeof unauthorizedHandler === 'function') {
            unauthorizedHandler('Session expired or unauthorized. Please sign in again.');
        }
        throw new ApiError(buildErrorMessage(payload, 401), 401, payload?.validationErrors || null);
    }

    if (!response.ok) {
        throw new ApiError(
            buildErrorMessage(payload, response.status),
            response.status,
            payload?.validationErrors || null
        );
    }

    return payload;
}

export function login(email, password) {
    return request('/api/v1/auth/login', {
        method: 'POST',
        body: { email, password },
        authRequired: false,
    });
}

export function register(email, password) {
    return request('/api/v1/auth/register', {
        method: 'POST',
        body: { email, password },
        authRequired: false,
    });
}

export function analyzeDomain(domain) {
    return request('/api/v1/ranking/analyze', {
        method: 'POST',
        body: { domain },
    });
}

export function getKeywordRankings(domain, { minPos = 1, maxPos = 100, page = 0, size = 20, sort = 'estTraffic,desc' } = {}) {
    const params = new URLSearchParams({
        minPos: String(minPos),
        maxPos: String(maxPos),
        page: String(page),
        size: String(size),
        sort,
    });
    return request(`/api/v1/ranking/${encodeURIComponent(domain)}/keywords?${params.toString()}`);
}

export function getTrafficSources(domain) {
    return request(`/api/v1/ranking/${encodeURIComponent(domain)}/sources`);
}

export function listReports() {
    return request('/api/v1/reports');
}

export function createReport(domain, label) {
    return request('/api/v1/reports', {
        method: 'POST',
        body: { domain, label: label && label.trim() ? label.trim() : null },
    });
}

export function refreshReport(id) {
    return request(`/api/v1/reports/${encodeURIComponent(id)}/refresh`, {
        method: 'POST',
    });
}

export function getReportHistory(id, days = 90) {
    const params = new URLSearchParams({ days: String(days) });
    return request(`/api/v1/reports/${encodeURIComponent(id)}/history?${params.toString()}`);
}

export function deleteReport(id) {
    return request(`/api/v1/reports/${encodeURIComponent(id)}`, {
        method: 'DELETE',
    });
}

export function compareDomains(domains) {
    return request('/api/v1/reports/compare', {
        method: 'POST',
        body: { domains },
    });
}
