/* Dashboard: draws the 7-day sales and purchases chart from data-* attributes
   rendered by Thymeleaf (labels separated by "|", values by ","). */
(function () {
    'use strict';

    const canvas = document.getElementById('trendChart');
    if (!canvas || !window.Chart) {
        return;
    }

    const labels = canvas.dataset.labels.split('|');
    const toNumbers = function (csv) { return csv.split(',').map(Number); };
    const rupees = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 });

    new Chart(canvas, {
        type: 'line',
        data: {
            labels: labels,
            datasets: [
                {
                    label: 'Sales',
                    data: toNumbers(canvas.dataset.sales),
                    borderColor: '#0b6e69',
                    backgroundColor: 'rgba(11, 110, 105, 0.12)',
                    fill: true,
                    tension: 0.3,
                    pointRadius: 3
                },
                {
                    label: 'Purchases',
                    data: toNumbers(canvas.dataset.purchases),
                    borderColor: '#d9822b',
                    backgroundColor: 'rgba(217, 130, 43, 0.10)',
                    tension: 0.3,
                    pointRadius: 3
                }
            ]
        },
        options: {
            maintainAspectRatio: false,
            interaction: { mode: 'index', intersect: false },
            plugins: {
                legend: { position: 'bottom', labels: { usePointStyle: true, boxWidth: 8 } },
                tooltip: { callbacks: { label: function (ctx) { return ctx.dataset.label + ': ' + rupees.format(ctx.parsed.y); } } }
            },
            scales: {
                y: { beginAtZero: true, ticks: { callback: function (value) { return rupees.format(value); } } },
                x: { grid: { display: false } }
            }
        }
    });
})();
