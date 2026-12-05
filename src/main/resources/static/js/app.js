import {
    ApiError,
    analyzeDomain,
    clearSession,
    compareDomains,
    createReport,
    deleteReport,
    getKeywordRankings,
    getReportHistory,
    getTrafficSources,
    getUserEmail,
    isAuthenticated,
    listReports,
    login,
    refreshReport,
    register,
    safeReadStorage,
    safeWriteStorage,
    saveSession,
    setUnauthorizedHandler,
} from './api.js';
import {
    clearCharts,
    destroyChartById,
    handleChartsResize,
    isChartLibraryAvailable,
    refreshChartsTheme,
    renderChannelChart,
    renderHistoryChart,
} from './charts.js';

const THEME_KEY = 'vebrank_theme';

const state = {
    activeView: 'analyzer',
    currentDomain: null,
    keywordPage: 0,
    keywordTotalPages: 0,
    keywordTotalElements: 0,
    currentKeywords: [],
    reports: [],
    activeHistoryReportId: null,
    analyzeRequestId: 0,
    keywordsRequestId: 0,
    watchlistRequestId: 0,
    historyRequestId: 0,
    compareRequestId: 0,
};

const els = {
    navTabs: document.getElementById('navTabs'),
    themeToggleBtn: document.getElementById('themeToggleBtn'),
    userSessionBar: document.getElementById('userSessionBar'),
    userEmailBadge: document.getElementById('userEmailBadge'),
    logoutBtn: document.getElementById('logoutBtn'),
    toastContainer: document.getElementById('toastContainer'),

    authView: document.getElementById('authView'),
    authFeedback: document.getElementById('authFeedback'),
    loginForm: document.getElementById('loginForm'),
    loginEmail: document.getElementById('loginEmail'),
    loginPassword: document.getElementById('loginPassword'),
    loginSubmitBtn: document.getElementById('loginSubmitBtn'),
    registerForm: document.getElementById('registerForm'),
    registerEmail: document.getElementById('registerEmail'),
    registerPassword: document.getElementById('registerPassword'),
    registerSubmitBtn: document.getElementById('registerSubmitBtn'),

    analyzerView: document.getElementById('analyzerView'),
    analyzeForm: document.getElementById('analyzeForm'),
    analyzeDomainInput: document.getElementById('analyzeDomainInput'),
    analyzeSubmitBtn: document.getElementById('analyzeSubmitBtn'),
    analyzerSkeleton: document.getElementById('analyzerSkeleton'),
    analyzerEmptyState: document.getElementById('analyzerEmptyState'),
    analyzerContent: document.getElementById('analyzerContent'),
    analyzerDomainTitle: document.getElementById('analyzerDomainTitle'),
    analyzerCacheBadge: document.getElementById('analyzerCacheBadge'),
    analyzerTimestamp: document.getElementById('analyzerTimestamp'),
    trackInWatchlistBtn: document.getElementById('trackInWatchlistBtn'),
    analyzerMetricsGrid: document.getElementById('analyzerMetricsGrid'),
    channelChartBox: document.getElementById('channelChartBox'),
    channelChartCanvas: document.getElementById('channelChartCanvas'),
    channelOfflineFallback: document.getElementById('channelOfflineFallback'),
    channelEmptyState: document.getElementById('channelEmptyState'),
    countryBarsContainer: document.getElementById('countryBarsContainer'),
    keywordSearchInput: document.getElementById('keywordSearchInput'),
    exportCsvBtn: document.getElementById('exportCsvBtn'),
    keywordsFilterForm: document.getElementById('keywordsFilterForm'),
    minPosInput: document.getElementById('minPosInput'),
    maxPosInput: document.getElementById('maxPosInput'),
    pageSizeSelect: document.getElementById('pageSizeSelect'),
    sortSelect: document.getElementById('sortSelect'),
    applyKeywordFilterBtn: document.getElementById('applyKeywordFilterBtn'),
    keywordsTableBody: document.getElementById('keywordsTableBody'),
    keywordsPaginationInfo: document.getElementById('keywordsPaginationInfo'),
    prevPageBtn: document.getElementById('prevPageBtn'),
    nextPageBtn: document.getElementById('nextPageBtn'),
    pageNumberBadge: document.getElementById('pageNumberBadge'),

    watchlistView: document.getElementById('watchlistView'),
    createReportForm: document.getElementById('createReportForm'),
    reportDomainInput: document.getElementById('reportDomainInput'),
    reportLabelInput: document.getElementById('reportLabelInput'),
    createReportBtn: document.getElementById('createReportBtn'),
    watchlistSkeleton: document.getElementById('watchlistSkeleton'),
    watchlistContainer: document.getElementById('watchlistContainer'),
    historyPanel: document.getElementById('historyPanel'),
    historyDomainTitle: document.getElementById('historyDomainTitle'),
    closeHistoryBtn: document.getElementById('closeHistoryBtn'),
    historyChartBox: document.getElementById('historyChartBox'),
    historyChartCanvas: document.getElementById('historyChartCanvas'),
    historyOfflineFallback: document.getElementById('historyOfflineFallback'),
    historyEmptyState: document.getElementById('historyEmptyState'),

    compareView: document.getElementById('compareView'),
    compareForm: document.getElementById('compareForm'),
    compareDomain1: document.getElementById('compareDomain1'),
    compareDomain2: document.getElementById('compareDomain2'),
    compareDomain3: document.getElementById('compareDomain3'),
    compareSubmitBtn: document.getElementById('compareSubmitBtn'),
    compareSkeleton: document.getElementById('compareSkeleton'),
    compareEmptyState: document.getElementById('compareEmptyState'),
    compareResults: document.getElementById('compareResults'),
    compareOverviewGrid: document.getElementById('compareOverviewGrid'),
    sharedKeywordsHead: document.getElementById('sharedKeywordsHead'),
    sharedKeywordsBody: document.getElementById('sharedKeywordsBody'),
    keywordGapsBody: document.getElementById('keywordGapsBody'),
};

function escapeHtml(value) {
    if (value === null || value === undefined) {
        return '';
    }
    return String(value)
        .replaceAll('&', '&amp;')
        .replaceAll('<', '&lt;')
        .replaceAll('>', '&gt;')
        .replaceAll('"', '&quot;')
        .replaceAll("'", '&#39;');
}

function safeHttpUrl(rawUrl) {
    if (!rawUrl || typeof rawUrl !== 'string') {
        return null;
    }
    try {
        const parsed = new URL(rawUrl);
        if (parsed.protocol === 'http:' || parsed.protocol === 'https:') {
            return parsed.toString();
        }
    } catch {
        return null;
    }
    return null;
}

function formatNumber(value) {
    if (value === null || value === undefined || Number.isNaN(Number(value))) {
        return 'N/A';
    }
    return Number(value).toLocaleString();
}

function formatTimestamp(isoString) {
    if (!isoString) {
        return 'N/A';
    }
    const date = new Date(isoString);
    return Number.isNaN(date.getTime()) ? String(isoString) : date.toLocaleString();
}

function applyTheme(theme) {
    const normalized = theme === 'dark' ? 'dark' : 'light';
    if (normalized === 'dark') {
        document.documentElement.setAttribute('data-theme', 'dark');
        els.themeToggleBtn.textContent = 'Light Mode';
        els.themeToggleBtn.setAttribute('aria-pressed', 'true');
    } else {
        document.documentElement.removeAttribute('data-theme');
        els.themeToggleBtn.textContent = 'Dark Mode';
        els.themeToggleBtn.setAttribute('aria-pressed', 'false');
    }
    safeWriteStorage(THEME_KEY, normalized);
    refreshChartsTheme();
}

function initTheme() {
    const saved = safeReadStorage(THEME_KEY);
    applyTheme(saved === 'dark' ? 'dark' : 'light');
}

function showToast(message, type = 'info') {
    const toast = document.createElement('div');
    toast.className = `toast toast-${type}`;
    toast.setAttribute('role', 'status');
    toast.textContent = message;
    els.toastContainer.appendChild(toast);
    setTimeout(() => {
        toast.remove();
    }, 4000);
}

function handleActionError(err) {
    if (err instanceof ApiError && err.status === 401) {
        return;
    }
    showToast(err?.message || 'An unexpected error occurred', 'error');
}

function showAuthFeedback(message, isError = true) {
    els.authFeedback.textContent = message;
    els.authFeedback.className = `alert ${isError ? 'alert-error' : 'alert-success'}`;
    els.authFeedback.classList.remove('hidden');
}

function clearAuthFeedback() {
    els.authFeedback.classList.add('hidden');
    els.authFeedback.textContent = '';
}

async function withButtonLoading(button, loadingText, task) {
    const originalHtml = button.innerHTML;
    button.disabled = true;
    button.innerHTML = `<span class="spinner"></span> ${escapeHtml(loadingText)}`;
    try {
        return await task();
    } finally {
        button.disabled = false;
        button.innerHTML = originalHtml;
    }
}

function resetWorkspaceState() {
    state.currentDomain = null;
    state.keywordPage = 0;
    state.keywordTotalPages = 0;
    state.keywordTotalElements = 0;
    state.currentKeywords = [];
    state.reports = [];
    state.activeHistoryReportId = null;
    state.analyzeRequestId += 1;
    state.keywordsRequestId += 1;
    state.watchlistRequestId += 1;
    state.historyRequestId += 1;
    state.compareRequestId += 1;

    clearCharts();
    els.analyzerContent.classList.add('hidden');
    els.analyzerSkeleton.classList.add('hidden');
    els.analyzerEmptyState.classList.remove('hidden');
    els.channelOfflineFallback.classList.add('hidden');
    els.channelOfflineFallback.innerHTML = '';
    els.keywordsTableBody.innerHTML = '';
    els.watchlistContainer.innerHTML = '';
    els.historyPanel.classList.add('hidden');
    els.historyOfflineFallback.classList.add('hidden');
    els.historyOfflineFallback.innerHTML = '';
    els.compareResults.classList.add('hidden');
    els.compareSkeleton.classList.add('hidden');
    els.compareEmptyState.classList.remove('hidden');
}

function syncSessionUi(authNotice = null) {
    const authed = isAuthenticated();
    els.navTabs.classList.toggle('hidden', !authed);
    els.userSessionBar.classList.toggle('hidden', !authed);
    els.authView.classList.toggle('hidden', authed);

    if (authed) {
        const email = getUserEmail() || 'Signed in';
        els.userEmailBadge.textContent = email;
        els.userEmailBadge.title = email;
        switchView(state.activeView);
    } else {
        els.userEmailBadge.textContent = '';
        els.userEmailBadge.title = '';
        els.analyzerView.classList.add('hidden');
        els.watchlistView.classList.add('hidden');
        els.compareView.classList.add('hidden');
        resetWorkspaceState();
        if (authNotice) {
            showAuthFeedback(authNotice, true);
        }
    }
}

function switchView(viewName) {
    state.activeView = viewName;
    els.analyzerView.classList.toggle('hidden', viewName !== 'analyzer');
    els.watchlistView.classList.toggle('hidden', viewName !== 'watchlist');
    els.compareView.classList.toggle('hidden', viewName !== 'compare');

    document.querySelectorAll('.nav-tab').forEach((tab) => {
        const isActive = tab.dataset.view === viewName;
        tab.classList.toggle('active', isActive);
        tab.setAttribute('aria-selected', String(isActive));
    });

    if (viewName === 'watchlist' && isAuthenticated()) {
        loadWatchlist();
    }
    refreshChartsTheme();
}

function switchAuthTab(tabName) {
    clearAuthFeedback();
    const isLogin = tabName === 'login';
    els.loginForm.classList.toggle('hidden', !isLogin);
    els.registerForm.classList.toggle('hidden', isLogin);
    document.querySelectorAll('.auth-tab').forEach((btn) => {
        const isActive = btn.dataset.authTab === tabName;
        btn.classList.toggle('active', isActive);
        btn.setAttribute('aria-selected', String(isActive));
    });
}

function scoreColorClass(score) {
    if (score >= 80) return 'fill-success';
    if (score >= 50) return 'fill-warning';
    return 'fill-danger';
}

function renderProgressGauge(percent, fillClass) {
    if (percent === null || percent === undefined || Number.isNaN(percent)) {
        return '';
    }
    const clamped = Math.max(0, Math.min(100, Number(percent)));
    return `
        <div class="progress-track">
            <div class="progress-fill ${fillClass}" style="width: ${clamped}%"></div>
        </div>
    `;
}

function renderOverviewCards(overview) {
    const trust = overview.domainTrust !== null && overview.domainTrust !== undefined
        ? Number(overview.domainTrust)
        : null;
    const seo = overview.seoScore !== null && overview.seoScore !== undefined
        ? Number(overview.seoScore)
        : null;
    const perf = overview.performanceScore !== null && overview.performanceScore !== undefined
        ? Number(overview.performanceScore)
        : null;

    const cards = [
        {
            label: 'Domain Trust',
            value: trust !== null ? `${trust.toFixed(1)} / 10` : 'N/A',
            sub: 'Authority index',
            gauge: trust !== null ? renderProgressGauge(trust * 10, 'fill-accent') : '',
        },
        {
            label: 'Global Rank',
            value: overview.globalRank !== null && overview.globalRank !== undefined
                ? `#${formatNumber(overview.globalRank)}`
                : 'N/A',
            sub: 'Estimated web rank',
            gauge: '',
        },
        {
            label: 'SEO Score',
            value: seo !== null ? `${seo} / 100` : 'N/A',
            sub: 'Lighthouse SEO audit',
            gauge: seo !== null ? renderProgressGauge(seo, scoreColorClass(seo)) : '',
        },
        {
            label: 'Performance Score',
            value: perf !== null ? `${perf} / 100` : 'N/A',
            sub: 'Lighthouse desktop speed',
            gauge: perf !== null ? renderProgressGauge(perf, scoreColorClass(perf)) : '',
        },
        {
            label: 'Est. Organic Traffic',
            value: formatNumber(overview.estOrganicTraffic),
            sub: `${formatNumber(overview.totalKeywords)} tracked keywords`,
            gauge: '',
        },
    ];

    els.analyzerMetricsGrid.innerHTML = cards
        .map((card) => `
            <div class="metric-card">
                <span class="metric-label">${escapeHtml(card.label)}</span>
                <span class="metric-value">${escapeHtml(card.value)}</span>
                <span class="metric-sub">${escapeHtml(card.sub)}</span>
                ${card.gauge}
            </div>
        `)
        .join('');
}

function renderCountryBars(countries = []) {
    if (!countries || countries.length === 0) {
        els.countryBarsContainer.innerHTML = '<p class="muted text-sm">No country breakdown available.</p>';
        return;
    }

    els.countryBarsContainer.innerHTML = countries
        .map((item) => {
            const pct = Math.max(0, Math.min(100, Number(item.percentage || 0)));
            return `
                <div class="country-row">
                    <span class="country-code">${escapeHtml(item.country)}</span>
                    <div class="progress-track">
                        <div class="progress-fill fill-accent" style="width: ${pct}%"></div>
                    </div>
                    <span class="country-pct">${escapeHtml(pct.toFixed(1))}%</span>
                </div>
            `;
        })
        .join('');
}

function getFilteredKeywords() {
    const query = (els.keywordSearchInput.value || '').trim().toLowerCase();
    if (!query) {
        return state.currentKeywords;
    }
    return state.currentKeywords.filter((kw) =>
        (kw.keyword || '').toLowerCase().includes(query)
        || (kw.rankingUrl || '').toLowerCase().includes(query)
    );
}

function renderChannelOfflineFallback(channels = []) {
    els.channelOfflineFallback.innerHTML = `
        <p class="offline-fallback-note">Interactive chart unavailable offline — showing channel distribution.</p>
        <div class="country-bars">
            ${channels.map((item) => {
                const pct = Math.max(0, Math.min(100, Number(item.percentage || 0)));
                return `
                    <div class="country-row">
                        <span class="country-code">${escapeHtml(item.channel)}</span>
                        <div class="progress-track">
                            <div class="progress-fill fill-accent" style="width: ${pct}%"></div>
                        </div>
                        <span class="country-pct">${escapeHtml(pct.toFixed(1))}%</span>
                    </div>
                `;
            }).join('')}
        </div>
    `;
}

function renderHistoryOfflineFallback(points = []) {
    els.historyOfflineFallback.innerHTML = `
        <p class="offline-fallback-note">Interactive chart unavailable offline — showing snapshot history.</p>
        <div class="table-wrap">
            <table class="data-table">
                <thead>
                <tr>
                    <th>Captured</th>
                    <th class="num">SEO</th>
                    <th class="num">Perf</th>
                    <th class="num">Trust</th>
                    <th class="num">Traffic</th>
                </tr>
                </thead>
                <tbody>
                ${points.map((pt) => {
                    const trust = pt.domainTrust !== null && pt.domainTrust !== undefined
                        ? Number(pt.domainTrust).toFixed(1)
                        : 'N/A';
                    return `
                        <tr>
                            <td>${escapeHtml(formatTimestamp(pt.capturedAt))}</td>
                            <td class="num">${escapeHtml(pt.seoScore ?? 'N/A')}</td>
                            <td class="num">${escapeHtml(pt.performanceScore ?? 'N/A')}</td>
                            <td class="num">${escapeHtml(trust)}</td>
                            <td class="num">${escapeHtml(formatNumber(pt.estOrganicTraffic))}</td>
                        </tr>
                    `;
                }).join('')}
                </tbody>
            </table>
        </div>
    `;
}

function renderKeywordsTable() {
    const items = getFilteredKeywords();
    const hasSearchQuery = Boolean((els.keywordSearchInput.value || '').trim());

    if (items.length === 0) {
        const emptyMessage = !hasSearchQuery && state.keywordTotalElements === 0
            ? 'No keyword rankings available for this domain.'
            : 'No keywords match the current filter.';
        els.keywordsTableBody.innerHTML = `
            <tr>
                <td colspan="5" class="muted">${escapeHtml(emptyMessage)}</td>
            </tr>
        `;
    } else {
        els.keywordsTableBody.innerHTML = items
            .map((kw) => {
                const validUrl = safeHttpUrl(kw.rankingUrl);
                const urlCell = validUrl
                    ? `<a href="${escapeHtml(validUrl)}" target="_blank" rel="noopener noreferrer" class="mono text-sm">${escapeHtml(validUrl)}</a>`
                    : `<span class="muted mono text-sm">${escapeHtml(kw.rankingUrl || 'N/A')}</span>`;
                return `
                    <tr>
                        <td>${escapeHtml(kw.keyword)}</td>
                        <td class="num">#${escapeHtml(kw.position ?? 'N/A')}</td>
                        <td class="num">${escapeHtml(formatNumber(kw.searchVolume))}</td>
                        <td class="num">${escapeHtml(formatNumber(kw.estTraffic))}</td>
                        <td>${urlCell}</td>
                    </tr>
                `;
            })
            .join('');
    }

    const totalPagesDisplay = Math.max(1, state.keywordTotalPages);
    const searchNote = els.keywordSearchInput.value.trim()
        ? ` (${items.length} shown on page)`
        : '';
    els.keywordsPaginationInfo.textContent = `${formatNumber(state.keywordTotalElements)} matching keywords${searchNote}`;
    els.pageNumberBadge.textContent = `Page ${state.keywordPage + 1} of ${totalPagesDisplay}`;
    els.prevPageBtn.disabled = state.keywordPage <= 0;
    els.nextPageBtn.disabled = state.keywordPage + 1 >= state.keywordTotalPages;
}

function renderKeywordsPage(pageData) {
    state.currentKeywords = pageData?.content || [];
    const pageMeta = pageData?.page || { number: 0, totalPages: 0, totalElements: state.currentKeywords.length };
    state.keywordPage = pageMeta.number ?? 0;
    state.keywordTotalPages = pageMeta.totalPages ?? 0;
    state.keywordTotalElements = pageMeta.totalElements ?? state.currentKeywords.length;
    renderKeywordsTable();
}

function toCsvCell(value) {
    const raw = value === null || value === undefined ? '' : String(value);
    const neutralized = /^[=+\-@\t\r]/.test(raw) ? `'${raw}` : raw;
    return `"${neutralized.replaceAll('"', '""')}"`;
}

function exportKeywordsCsv() {
    const rows = getFilteredKeywords();
    if (!state.currentDomain || rows.length === 0) {
        showToast('No keyword rows available to export', 'info');
        return;
    }

    const header = ['Keyword', 'Position', 'Search Volume', 'Est. Traffic', 'Ranking URL'];
    const lines = [
        header.map(toCsvCell).join(','),
        ...rows.map((kw) => [
            kw.keyword,
            kw.position,
            kw.searchVolume,
            kw.estTraffic,
            kw.rankingUrl,
        ].map(toCsvCell).join(',')),
    ];

    const blob = new Blob([lines.join('\r\n')], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = `${state.currentDomain}-keywords-page-${state.keywordPage + 1}.csv`;
    document.body.appendChild(anchor);
    anchor.click();
    anchor.remove();
    URL.revokeObjectURL(url);
}

async function loadKeywordPage(page = 0) {
    if (!state.currentDomain) {
        return;
    }
    const minPosRaw = els.minPosInput.value.trim();
    const maxPosRaw = els.maxPosInput.value.trim();
    const minPos = minPosRaw === '' ? 1 : Number(minPosRaw);
    const maxPos = maxPosRaw === '' ? 100 : Number(maxPosRaw);
    if (!Number.isInteger(minPos) || !Number.isInteger(maxPos) || minPos < 1 || minPos > maxPos) {
        showToast('Position range must satisfy 1 <= Min Pos <= Max Pos', 'error');
        return;
    }

    const size = Number(els.pageSizeSelect.value) || 20;
    const sort = els.sortSelect.value || 'estTraffic,desc';
    const requestId = ++state.keywordsRequestId;

    els.prevPageBtn.disabled = true;
    els.nextPageBtn.disabled = true;
    els.applyKeywordFilterBtn.disabled = true;

    try {
        const pageData = await getKeywordRankings(state.currentDomain, {
            minPos,
            maxPos,
            page,
            size,
            sort,
        });
        if (requestId !== state.keywordsRequestId) {
            return;
        }
        renderKeywordsPage(pageData);
    } finally {
        if (requestId === state.keywordsRequestId) {
            els.applyKeywordFilterBtn.disabled = false;
            els.prevPageBtn.disabled = state.keywordPage <= 0;
            els.nextPageBtn.disabled = state.keywordPage + 1 >= state.keywordTotalPages;
        }
    }
}

function setSampleChipsDisabled(disabled) {
    document.querySelectorAll('.sample-domain-chip').forEach((chip) => {
        chip.disabled = disabled;
    });
}

async function runAnalyze(rawDomain) {
    const domain = (rawDomain || '').trim();
    if (!domain) {
        showToast('Please enter a domain to analyze', 'error');
        return;
    }

    const requestId = ++state.analyzeRequestId;
    state.keywordsRequestId += 1;

    els.analyzerEmptyState.classList.add('hidden');
    els.analyzerContent.classList.add('hidden');
    els.analyzerSkeleton.classList.remove('hidden');
    setSampleChipsDisabled(true);

    try {
        await withButtonLoading(els.analyzeSubmitBtn, 'Analyzing...', async () => {
            const overview = await analyzeDomain(domain);
            if (requestId !== state.analyzeRequestId) {
                return;
            }

            state.currentDomain = overview.domain;
            state.keywordPage = 0;
            els.keywordSearchInput.value = '';

            els.analyzerDomainTitle.textContent = overview.domain;
            els.analyzerCacheBadge.textContent = overview.cached ? 'Cached (24h)' : 'Live Snapshot';
            els.analyzerCacheBadge.className = `badge ${overview.cached ? 'badge-cached' : 'badge-live'}`;
            els.analyzerTimestamp.textContent = `Captured ${formatTimestamp(overview.capturedAt)}`;

            renderOverviewCards(overview);
            destroyChartById(els.channelChartCanvas.id);
            els.channelOfflineFallback.classList.add('hidden');
            els.channelEmptyState.classList.add('hidden');
            els.countryBarsContainer.innerHTML = '';
            els.keywordsTableBody.innerHTML = '';
            els.analyzerContent.classList.remove('hidden');

            const [sources] = await Promise.all([
                getTrafficSources(overview.domain),
                loadKeywordPage(0),
            ]);
            if (requestId !== state.analyzeRequestId) {
                return;
            }

            const channels = sources?.channels || [];
            if (channels.length === 0) {
                destroyChartById(els.channelChartCanvas.id);
                els.channelChartBox.classList.add('hidden');
                els.channelOfflineFallback.classList.add('hidden');
                els.channelEmptyState.classList.remove('hidden');
            } else if (!isChartLibraryAvailable()) {
                destroyChartById(els.channelChartCanvas.id);
                renderChannelOfflineFallback(channels);
                els.channelChartBox.classList.add('hidden');
                els.channelEmptyState.classList.add('hidden');
                els.channelOfflineFallback.classList.remove('hidden');
            } else {
                renderChannelChart(els.channelChartCanvas, channels);
                els.channelChartBox.classList.remove('hidden');
                els.channelOfflineFallback.classList.add('hidden');
                els.channelEmptyState.classList.add('hidden');
            }
            renderCountryBars(sources?.countries || []);
        });
    } catch (err) {
        if (requestId === state.analyzeRequestId) {
            if (!state.currentDomain) {
                els.analyzerEmptyState.classList.remove('hidden');
            } else {
                els.analyzerContent.classList.remove('hidden');
            }
            handleActionError(err);
        }
    } finally {
        if (requestId === state.analyzeRequestId) {
            els.analyzerSkeleton.classList.add('hidden');
            setSampleChipsDisabled(false);
        }
    }
}

function formatDelta(value, suffix = '') {
    const num = Number(value || 0);
    if (num > 0) {
        return `<span class="delta-pos">+${escapeHtml(formatNumber(num))}${escapeHtml(suffix)}</span>`;
    }
    if (num < 0) {
        return `<span class="delta-neg">${escapeHtml(formatNumber(num))}${escapeHtml(suffix)}</span>`;
    }
    return `<span class="delta-neutral">0${escapeHtml(suffix)}</span>`;
}

function formatTrustDelta(value) {
    const num = Number(value || 0);
    if (num > 0) {
        return `<span class="delta-pos">+${escapeHtml(num.toFixed(1))}</span>`;
    }
    if (num < 0) {
        return `<span class="delta-neg">${escapeHtml(num.toFixed(1))}</span>`;
    }
    return `<span class="delta-neutral">0.0</span>`;
}

function renderWatchlist(reports) {
    state.reports = reports || [];
    if (state.reports.length === 0) {
        els.watchlistContainer.innerHTML = `
            <div class="card empty-state">
                <p class="muted">No tracked domains yet. Add a domain above or click "Track in Watchlist" from the Analyzer.</p>
            </div>
        `;
        return;
    }

    els.watchlistContainer.innerHTML = state.reports
        .map((report) => {
            const labelHtml = report.label
                ? `<span class="badge badge-label">${escapeHtml(report.label)}</span>`
                : '';
            const trafficPct = Number(report.trafficChangePct || 0);
            const pctSuffix = trafficPct !== 0 ? ` (${trafficPct > 0 ? '+' : ''}${trafficPct.toFixed(1)}%)` : '';
            const trustVal = report.domainTrust !== null && report.domainTrust !== undefined
                ? Number(report.domainTrust).toFixed(1)
                : 'N/A';

            return `
                <article class="card report-card" data-report-id="${escapeHtml(report.id)}">
                    <div class="report-card-head">
                        <div>
                            <h3>${escapeHtml(report.domain)}</h3>
                            <p class="muted text-sm">Captured ${escapeHtml(formatTimestamp(report.capturedAt))}</p>
                        </div>
                        ${labelHtml}
                    </div>
                    <div class="report-stats">
                        <div class="report-stat">
                            <div class="report-stat-label">Trust</div>
                            <div class="report-stat-val">${escapeHtml(trustVal)}</div>
                            ${formatTrustDelta(report.domainTrustDelta)}
                        </div>
                        <div class="report-stat">
                            <div class="report-stat-label">Organic Traffic</div>
                            <div class="report-stat-val">${escapeHtml(formatNumber(report.estOrganicTraffic))}</div>
                            ${formatDelta(report.estOrganicTrafficDelta, pctSuffix)}
                        </div>
                        <div class="report-stat">
                            <div class="report-stat-label">SEO / Perf</div>
                            <div class="report-stat-val">${escapeHtml(report.seoScore ?? 'N/A')} / ${escapeHtml(report.performanceScore ?? 'N/A')}</div>
                            ${formatDelta(report.seoScoreDelta, ' seo')}
                        </div>
                        <div class="report-stat">
                            <div class="report-stat-label">Global Rank</div>
                            <div class="report-stat-val">${report.globalRank ? `#${escapeHtml(formatNumber(report.globalRank))}` : 'N/A'}</div>
                        </div>
                        <div class="report-stat">
                            <div class="report-stat-label">Keywords</div>
                            <div class="report-stat-val">${escapeHtml(formatNumber(report.totalKeywords))}</div>
                            ${formatDelta(report.totalKeywordsDelta)}
                        </div>
                    </div>
                    <div class="report-actions">
                        <button type="button" class="btn btn-outline btn-sm" data-action="refresh" data-id="${escapeHtml(report.id)}">
                            Refresh
                        </button>
                        <button type="button" class="btn btn-secondary btn-sm" data-action="history" data-id="${escapeHtml(report.id)}">
                            90-Day Trend
                        </button>
                        <button type="button" class="btn btn-danger btn-sm" data-action="delete" data-id="${escapeHtml(report.id)}">
                            Remove
                        </button>
                    </div>
                </article>
            `;
        })
        .join('');
}

async function loadWatchlist() {
    const requestId = ++state.watchlistRequestId;
    els.watchlistSkeleton.classList.remove('hidden');
    els.watchlistContainer.classList.add('hidden');
    try {
        const reports = await listReports();
        if (requestId !== state.watchlistRequestId) {
            return;
        }
        renderWatchlist(reports);
    } catch (err) {
        if (requestId === state.watchlistRequestId) {
            handleActionError(err);
        }
    } finally {
        if (requestId === state.watchlistRequestId) {
            els.watchlistSkeleton.classList.add('hidden');
            els.watchlistContainer.classList.remove('hidden');
        }
    }
}

async function handleWatchlistAction(event) {
    const button = event.target.closest('button[data-action]');
    if (!button || button.disabled) {
        return;
    }

    const action = button.dataset.action;
    const id = button.dataset.id;

    try {
        if (action === 'refresh') {
            await withButtonLoading(button, 'Refreshing...', async () => {
                const updated = await refreshReport(id);
                state.reports = state.reports.map((r) => (String(r.id) === String(id) ? updated : r));
                renderWatchlist(state.reports);
                showToast(`Refreshed ${updated.domain}`, 'success');
            });
        } else if (action === 'history') {
            const requestId = ++state.historyRequestId;
            await withButtonLoading(button, 'Loading...', async () => {
                const historyData = await getReportHistory(id, 90);
                if (requestId !== state.historyRequestId) {
                    return;
                }
                state.activeHistoryReportId = id;
                els.historyDomainTitle.textContent = `${historyData.domain} — 90-Day Trend`;
                els.historyPanel.classList.remove('hidden');
                const points = historyData?.history || [];
                if (points.length === 0) {
                    destroyChartById(els.historyChartCanvas.id);
                    els.historyChartBox.classList.add('hidden');
                    els.historyOfflineFallback.classList.add('hidden');
                    els.historyEmptyState.classList.remove('hidden');
                } else if (!isChartLibraryAvailable()) {
                    destroyChartById(els.historyChartCanvas.id);
                    renderHistoryOfflineFallback(points);
                    els.historyChartBox.classList.add('hidden');
                    els.historyEmptyState.classList.add('hidden');
                    els.historyOfflineFallback.classList.remove('hidden');
                } else {
                    renderHistoryChart(els.historyChartCanvas, points);
                    els.historyChartBox.classList.remove('hidden');
                    els.historyOfflineFallback.classList.add('hidden');
                    els.historyEmptyState.classList.add('hidden');
                }
                els.historyPanel.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
            });
        } else if (action === 'delete') {
            await withButtonLoading(button, 'Removing...', async () => {
                await deleteReport(id);
                state.reports = state.reports.filter((r) => String(r.id) !== String(id));
                renderWatchlist(state.reports);
                if (String(state.activeHistoryReportId) === String(id)) {
                    state.activeHistoryReportId = null;
                    destroyChartById(els.historyChartCanvas.id);
                    els.historyPanel.classList.add('hidden');
                }
                showToast('Report removed from watchlist', 'info');
            });
        }
    } catch (err) {
        handleActionError(err);
    }
}

function renderOpportunityBadge(position) {
    const pos = Number(position);
    if (pos <= 3) {
        return '<span class="badge badge-opp-high">Top 3 Gap</span>';
    }
    if (pos <= 10) {
        return '<span class="badge badge-opp-med">Page 1 Gap</span>';
    }
    return '<span class="badge badge-opp-low">Quick Win</span>';
}

function renderCompareResults(data) {
    const domains = data?.domains || [];
    const hostNames = domains.map((d) => d.domain);

    els.compareOverviewGrid.innerHTML = domains
        .map((d) => {
            const trustVal = d.domainTrust !== null && d.domainTrust !== undefined
                ? Number(d.domainTrust).toFixed(1)
                : 'N/A';
            return `
                <div class="card report-card">
                    <h3>${escapeHtml(d.domain)}</h3>
                    <div class="report-stats">
                        <div class="report-stat">
                            <div class="report-stat-label">Trust</div>
                            <div class="report-stat-val">${escapeHtml(trustVal)}</div>
                        </div>
                        <div class="report-stat">
                            <div class="report-stat-label">Global Rank</div>
                            <div class="report-stat-val">${d.globalRank ? `#${escapeHtml(formatNumber(d.globalRank))}` : 'N/A'}</div>
                        </div>
                        <div class="report-stat">
                            <div class="report-stat-label">Traffic</div>
                            <div class="report-stat-val">${escapeHtml(formatNumber(d.estOrganicTraffic))}</div>
                        </div>
                        <div class="report-stat">
                            <div class="report-stat-label">SEO Score</div>
                            <div class="report-stat-val">${escapeHtml(d.seoScore ?? 'N/A')}</div>
                        </div>
                        <div class="report-stat">
                            <div class="report-stat-label">Performance</div>
                            <div class="report-stat-val">${escapeHtml(d.performanceScore ?? 'N/A')}</div>
                        </div>
                        <div class="report-stat">
                            <div class="report-stat-label">Keywords</div>
                            <div class="report-stat-val">${escapeHtml(formatNumber(d.totalKeywords))}</div>
                        </div>
                    </div>
                </div>
            `;
        })
        .join('');

    els.sharedKeywordsHead.innerHTML = `
        <tr>
            <th>Keyword</th>
            ${hostNames.map((host) => `<th class="num">${escapeHtml(host)} Pos</th><th class="num">${escapeHtml(host)} Vol</th>`).join('')}
        </tr>
    `;

    const shared = data?.sharedKeywords || [];
    if (shared.length === 0) {
        els.sharedKeywordsBody.innerHTML = `
            <tr>
                <td colspan="${1 + hostNames.length * 2}" class="muted">No shared keywords found across all compared domains.</td>
            </tr>
        `;
    } else {
        els.sharedKeywordsBody.innerHTML = shared
            .map((row) => `
                <tr>
                    <td>${escapeHtml(row.keyword)}</td>
                    ${hostNames
                        .map((host) => {
                            const pos = row.positionsByDomain?.[host];
                            const vol = row.searchVolumesByDomain?.[host];
                            return `<td class="num">${pos !== undefined ? `#${escapeHtml(pos)}` : 'N/A'}</td><td class="num">${escapeHtml(formatNumber(vol))}</td>`;
                        })
                        .join('')}
                </tr>
            `)
            .join('');
    }

    const gaps = data?.keywordGaps || [];
    if (gaps.length === 0) {
        els.keywordGapsBody.innerHTML = `
            <tr>
                <td colspan="6" class="muted">No keyword gaps identified.</td>
            </tr>
        `;
    } else {
        els.keywordGapsBody.innerHTML = gaps
            .map((gap) => `
                <tr>
                    <td>${escapeHtml(gap.keyword)}</td>
                    <td class="mono text-sm">${escapeHtml(gap.competitorDomain)}</td>
                    <td class="num">#${escapeHtml(gap.competitorPosition)}</td>
                    <td>${renderOpportunityBadge(gap.competitorPosition)}</td>
                    <td class="num">${escapeHtml(formatNumber(gap.searchVolume))}</td>
                    <td class="num">${escapeHtml(formatNumber(gap.estTraffic))}</td>
                </tr>
            `)
            .join('');
    }

    els.compareEmptyState.classList.add('hidden');
    els.compareResults.classList.remove('hidden');
}

function normalizeCompareKey(raw) {
    return raw
        .trim()
        .toLowerCase()
        .replace(/^https?:\/\//, '')
        .split(/[/?#]/)[0]
        .replace(/:\d+$/, '')
        .replace(/\.+$/, '')
        .replace(/^www\./, '');
}

function setComparePresetsDisabled(disabled) {
    document.querySelectorAll('.compare-preset-chip').forEach((chip) => {
        chip.disabled = disabled;
    });
}

async function runCompare(rawDomains) {
    const domains = (rawDomains || []).map((d) => d.trim()).filter(Boolean);
    if (domains.length < 2) {
        showToast('Please enter at least 2 domains to compare', 'error');
        return;
    }

    const keys = domains.map(normalizeCompareKey);
    if (new Set(keys).size !== keys.length) {
        showToast('Please enter 2 or 3 unique domains to compare (duplicates found)', 'error');
        return;
    }

    const requestId = ++state.compareRequestId;
    els.compareEmptyState.classList.add('hidden');
    els.compareResults.classList.add('hidden');
    els.compareSkeleton.classList.remove('hidden');
    setComparePresetsDisabled(true);

    try {
        await withButtonLoading(els.compareSubmitBtn, 'Comparing...', async () => {
            const result = await compareDomains(domains);
            if (requestId !== state.compareRequestId) {
                return;
            }
            renderCompareResults(result);
        });
    } catch (err) {
        if (requestId === state.compareRequestId) {
            els.compareEmptyState.classList.remove('hidden');
            handleActionError(err);
        }
    } finally {
        if (requestId === state.compareRequestId) {
            els.compareSkeleton.classList.add('hidden');
            setComparePresetsDisabled(false);
        }
    }
}

function wireEvents() {
    setUnauthorizedHandler((message) => {
        syncSessionUi(message);
    });

    els.themeToggleBtn.addEventListener('click', () => {
        const isDark = document.documentElement.getAttribute('data-theme') === 'dark';
        applyTheme(isDark ? 'light' : 'dark');
    });

    document.querySelectorAll('.nav-tab').forEach((tab) => {
        tab.addEventListener('click', () => switchView(tab.dataset.view));
    });

    document.querySelectorAll('.auth-tab').forEach((tab) => {
        tab.addEventListener('click', () => switchAuthTab(tab.dataset.authTab));
    });

    els.logoutBtn.addEventListener('click', () => {
        clearSession();
        syncSessionUi();
        showToast('Logged out', 'info');
    });

    els.loginForm.addEventListener('submit', async (event) => {
        event.preventDefault();
        clearAuthFeedback();
        const email = els.loginEmail.value.trim();
        els.loginEmail.value = email;
        try {
            await withButtonLoading(els.loginSubmitBtn, 'Signing in...', async () => {
                const auth = await login(email, els.loginPassword.value);
                saveSession(auth.token, auth.email);
                els.loginPassword.value = '';
                syncSessionUi();
                showToast(`Welcome back, ${auth.email}`, 'success');
            });
        } catch (err) {
            showAuthFeedback(err.message, true);
        }
    });

    els.registerForm.addEventListener('submit', async (event) => {
        event.preventDefault();
        clearAuthFeedback();
        const email = els.registerEmail.value.trim();
        els.registerEmail.value = email;
        try {
            await withButtonLoading(els.registerSubmitBtn, 'Creating account...', async () => {
                const auth = await register(email, els.registerPassword.value);
                saveSession(auth.token, auth.email);
                els.registerPassword.value = '';
                syncSessionUi();
                showToast(`Account created for ${auth.email}`, 'success');
            });
        } catch (err) {
            showAuthFeedback(err.message, true);
        }
    });

    els.analyzeForm.addEventListener('submit', (event) => {
        event.preventDefault();
        runAnalyze(els.analyzeDomainInput.value.trim());
    });

    document.querySelectorAll('.sample-domain-chip').forEach((chip) => {
        chip.addEventListener('click', () => {
            const domain = chip.dataset.domain;
            els.analyzeDomainInput.value = domain;
            runAnalyze(domain);
        });
    });

    els.trackInWatchlistBtn.addEventListener('click', async () => {
        if (!state.currentDomain) {
            return;
        }
        try {
            await withButtonLoading(els.trackInWatchlistBtn, 'Saving...', async () => {
                await createReport(state.currentDomain, null);
                showToast(`${state.currentDomain} added to your watchlist`, 'success');
            });
        } catch (err) {
            handleActionError(err);
        }
    });

    els.keywordSearchInput.addEventListener('input', () => renderKeywordsTable());
    els.exportCsvBtn.addEventListener('click', exportKeywordsCsv);

    els.keywordsFilterForm.addEventListener('submit', async (event) => {
        event.preventDefault();
        try {
            await loadKeywordPage(0);
        } catch (err) {
            handleActionError(err);
        }
    });

    els.prevPageBtn.addEventListener('click', async () => {
        if (state.keywordPage > 0) {
            try {
                await loadKeywordPage(state.keywordPage - 1);
            } catch (err) {
                handleActionError(err);
            }
        }
    });

    els.nextPageBtn.addEventListener('click', async () => {
        if (state.keywordPage + 1 < state.keywordTotalPages) {
            try {
                await loadKeywordPage(state.keywordPage + 1);
            } catch (err) {
                handleActionError(err);
            }
        }
    });

    els.createReportForm.addEventListener('submit', async (event) => {
        event.preventDefault();
        const domain = els.reportDomainInput.value.trim();
        const label = els.reportLabelInput.value.trim();
        if (!domain) {
            return;
        }

        try {
            await withButtonLoading(els.createReportBtn, 'Adding...', async () => {
                const created = await createReport(domain, label);
                els.reportDomainInput.value = '';
                els.reportLabelInput.value = '';
                state.reports = [created, ...state.reports];
                renderWatchlist(state.reports);
                showToast(`Now tracking ${created.domain}`, 'success');
            });
        } catch (err) {
            handleActionError(err);
        }
    });

    els.watchlistContainer.addEventListener('click', handleWatchlistAction);
    els.closeHistoryBtn.addEventListener('click', () => {
        state.activeHistoryReportId = null;
        destroyChartById(els.historyChartCanvas.id);
        els.historyPanel.classList.add('hidden');
    });

    let resizeTimer = null;
    window.addEventListener('resize', () => {
        clearTimeout(resizeTimer);
        resizeTimer = setTimeout(() => {
            handleChartsResize();
        }, 120);
    });

    els.compareForm.addEventListener('submit', (event) => {
        event.preventDefault();
        const domains = [
            els.compareDomain1.value.trim(),
            els.compareDomain2.value.trim(),
            els.compareDomain3.value.trim(),
        ].filter(Boolean);
        runCompare(domains);
    });

    document.querySelectorAll('.compare-preset-chip').forEach((chip) => {
        chip.addEventListener('click', () => {
            const parts = (chip.dataset.domains || '').split(',').map((d) => d.trim()).filter(Boolean);
            els.compareDomain1.value = parts[0] || '';
            els.compareDomain2.value = parts[1] || '';
            els.compareDomain3.value = parts[2] || '';
            runCompare(parts);
        });
    });
}

initTheme();
wireEvents();
syncSessionUi();
