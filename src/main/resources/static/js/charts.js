const chartInstances = new Map();
const lastRendered = {
    channel: null,
    history: null,
};
let lastChannelLegendPos = null;

function readThemeTokens() {
    const styles = getComputedStyle(document.documentElement);
    const read = (name, fallback) => styles.getPropertyValue(name).trim() || fallback;
    return {
        surface: read('--bg-surface', '#ffffff'),
        border: read('--border-subtle', '#e2e8f0'),
        textPrimary: read('--text-primary', '#0f172a'),
        textSecondary: read('--text-secondary', '#475569'),
        accent: read('--accent', '#2563eb'),
        success: read('--success', '#047857'),
        warning: read('--warning', '#b45309'),
        danger: read('--danger', '#dc2626'),
        purple: read('--purple', '#6d28d9'),
    };
}

export function destroyChartById(canvasId) {
    const existing = chartInstances.get(canvasId);
    if (existing) {
        existing.destroy();
        chartInstances.delete(canvasId);
    }
}

function getChartConstructor() {
    if (typeof Chart === 'undefined' || typeof Chart !== 'function') {
        return null;
    }
    return Chart;
}

export function isChartLibraryAvailable() {
    return getChartConstructor() !== null;
}

function channelLegendPosition() {
    return window.innerWidth < 520 ? 'bottom' : 'right';
}

function buildTooltipOptions(theme) {
    return {
        backgroundColor: theme.surface,
        titleColor: theme.textPrimary,
        bodyColor: theme.textSecondary,
        borderColor: theme.border,
        borderWidth: 1,
        padding: 10,
    };
}

export function renderChannelChart(canvas, channels = []) {
    const items = Array.isArray(channels) ? channels : [];
    lastRendered.channel = { canvas, channels: items };
    if (!canvas) {
        return false;
    }
    destroyChartById(canvas.id);

    const ChartCtor = getChartConstructor();
    if (items.length === 0 || !ChartCtor) {
        return false;
    }
    if (canvas.offsetParent === null) {
        return true;
    }

    const theme = readThemeTokens();
    const palette = [
        theme.accent,
        theme.success,
        theme.purple,
        theme.warning,
        theme.danger,
        '#0ea5e9',
    ];
    const legendPos = channelLegendPosition();
    lastChannelLegendPos = legendPos;

    const chart = new ChartCtor(canvas.getContext('2d'), {
        type: 'doughnut',
        data: {
            labels: items.map((item) => item.channel),
            datasets: [
                {
                    data: items.map((item) => item.percentage),
                    backgroundColor: palette.slice(0, items.length),
                    borderColor: theme.surface,
                    borderWidth: 2,
                },
            ],
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            plugins: {
                legend: {
                    position: legendPos,
                    labels: { color: theme.textPrimary, boxWidth: 12 },
                },
                tooltip: buildTooltipOptions(theme),
            },
        },
    });

    chartInstances.set(canvas.id, chart);
    return true;
}

export function renderHistoryChart(canvas, historyPoints = []) {
    const items = Array.isArray(historyPoints) ? historyPoints : [];
    lastRendered.history = { canvas, historyPoints: items };
    if (!canvas) {
        return false;
    }
    destroyChartById(canvas.id);

    const ChartCtor = getChartConstructor();
    if (items.length === 0 || !ChartCtor) {
        return false;
    }
    if (canvas.offsetParent === null) {
        return true;
    }

    const theme = readThemeTokens();
    const labels = items.map((pt) => {
        const d = new Date(pt.capturedAt);
        return Number.isNaN(d.getTime())
            ? String(pt.capturedAt)
            : d.toLocaleDateString(undefined, { month: 'short', day: 'numeric' });
    });

    const chart = new ChartCtor(canvas.getContext('2d'), {
        type: 'line',
        data: {
            labels,
            datasets: [
                {
                    label: 'SEO Score',
                    data: items.map((pt) => pt.seoScore),
                    borderColor: theme.success,
                    backgroundColor: 'transparent',
                    tension: 0.25,
                    spanGaps: true,
                    yAxisID: 'y',
                },
                {
                    label: 'Performance Score',
                    data: items.map((pt) => pt.performanceScore),
                    borderColor: theme.accent,
                    backgroundColor: 'transparent',
                    tension: 0.25,
                    spanGaps: true,
                    yAxisID: 'y',
                },
                {
                    label: 'Domain Trust (0-10)',
                    data: items.map((pt) => pt.domainTrust),
                    borderColor: theme.purple,
                    backgroundColor: 'transparent',
                    borderDash: [5, 4],
                    tension: 0.25,
                    spanGaps: true,
                    yAxisID: 'y1',
                },
            ],
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            interaction: { mode: 'index', intersect: false },
            plugins: {
                legend: {
                    labels: { color: theme.textPrimary },
                },
                tooltip: buildTooltipOptions(theme),
            },
            scales: {
                x: {
                    ticks: { color: theme.textSecondary },
                    grid: { color: theme.border },
                },
                y: {
                    type: 'linear',
                    position: 'left',
                    min: 0,
                    max: 100,
                    ticks: { color: theme.textSecondary },
                    grid: { color: theme.border },
                },
                y1: {
                    type: 'linear',
                    position: 'right',
                    min: 0,
                    max: 10,
                    ticks: { color: theme.purple },
                    grid: { drawOnChartArea: false },
                },
            },
        },
    });

    chartInstances.set(canvas.id, chart);
    return true;
}

export function refreshChartsTheme() {
    if (lastRendered.channel && lastRendered.channel.canvas?.offsetParent !== null) {
        renderChannelChart(lastRendered.channel.canvas, lastRendered.channel.channels);
    }
    if (lastRendered.history && lastRendered.history.canvas?.offsetParent !== null) {
        renderHistoryChart(lastRendered.history.canvas, lastRendered.history.historyPoints);
    }
}

export function handleChartsResize() {
    const nextLegendPos = channelLegendPosition();
    if (
        lastRendered.channel
        && lastRendered.channel.canvas?.offsetParent !== null
        && lastChannelLegendPos !== null
        && nextLegendPos !== lastChannelLegendPos
    ) {
        renderChannelChart(lastRendered.channel.canvas, lastRendered.channel.channels);
    }
    for (const chart of chartInstances.values()) {
        chart.resize();
    }
}

export function clearCharts() {
    for (const canvasId of [...chartInstances.keys()]) {
        destroyChartById(canvasId);
    }
    lastRendered.channel = null;
    lastRendered.history = null;
    lastChannelLegendPos = null;
}
