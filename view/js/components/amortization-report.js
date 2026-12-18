/**
 * Tableau d'amortissement imprimable d'un prêt (export PDF via impression navigateur).
 *
 * Même principe que le bilan patrimonial (patrimoine-report.js) : le document est ouvert dans un
 * nouvel onglet et l'utilisateur choisit « Enregistrer en PDF » dans la boîte d'impression.
 * Le calcul est fait par amortization.js ; ce module ne fait que la mise en page.
 *
 * Le tableau est RECONSTITUÉ à partir des données saisies : il est indicatif et peut différer de
 * quelques euros du tableau contractuel de la banque (arrondis, conventions de calcul).
 */
(function (exports) {
  'use strict';

  // Résolu à l'appel (et non au chargement) : amortization.js peut être chargé après ce fichier.
  function engine() {
    if (exports.Amortization) return exports.Amortization;
    return typeof require === 'function' ? require('../amortization.js').Amortization : null;
  }

  const money = new Intl.NumberFormat('fr-FR', {
    style: 'currency',
    currency: 'EUR',
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  });
  const percent = new Intl.NumberFormat('fr-FR', {
    style: 'percent',
    minimumFractionDigits: 2,
    maximumFractionDigits: 3
  });

  function escapeHtml(str) {
    return String(str === null || str === undefined ? '' : str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function dateFR(iso) {
    if (!iso) return '—';
    const parts = String(iso).split('-');
    return parts.length === 3 ? `${parts[2]}/${parts[1]}/${parts[0]}` : iso;
  }
  function monthFR(iso) {
    if (!iso) return '—';
    const parts = String(iso).split('-');
    return parts.length >= 2 ? `${parts[1]}/${parts[0]}` : iso;
  }

  function kpi(label, value, note) {
    return `<div class="kpi"><div class="kpi-label">${escapeHtml(label)}</div>`
      + `<div class="kpi-value">${escapeHtml(value)}</div>`
      + (note ? `<div class="kpi-note">${escapeHtml(note)}</div>` : '')
      + '</div>';
  }

  function buildRowsHtml(schedule) {
    const { rows, summary } = schedule;
    const yearTotals = new Map(schedule.yearly.map(y => [y.year, y]));
    const html = [];
    rows.forEach((r, i) => {
      const classes = [];
      if (i < summary.paidCount) classes.push('paid');
      if (i === summary.paidCount) classes.push('next');
      const previous = rows[i - 1];
      if (previous && previous.phase === 1 && r.phase === 2) {
        html.push(`<tr class="step"><td colspan="8">À partir d'ici : nouvelle mensualité de ${escapeHtml(money.format(r.payment))} hors assurance (fin de la mensualité lissée)</td></tr>`);
      }
      html.push(`<tr class="${classes.join(' ')}">`
        + `<td class="c">${r.number !== null ? r.number : r.index}</td>`
        + `<td class="c">${escapeHtml(dateFR(r.date))}</td>`
        + `<td class="n">${escapeHtml(money.format(r.payment))}</td>`
        + `<td class="n">${escapeHtml(money.format(r.interest))}</td>`
        + `<td class="n">${escapeHtml(money.format(r.principal))}</td>`
        + `<td class="n">${escapeHtml(money.format(r.insurance))}</td>`
        + `<td class="n strong">${escapeHtml(money.format(r.total))}</td>`
        + `<td class="n">${escapeHtml(money.format(r.balanceAfter))}</td>`
        + '</tr>');
      if (r.extraPrincipal > 0) {
        html.push(`<tr class="early"><td colspan="8">Remboursement anticipé de ${escapeHtml(money.format(r.extraPrincipal))} le ${escapeHtml(dateFR(r.date))} : CRD ramené à ${escapeHtml(money.format(r.balanceAfter))}</td></tr>`);
      }
      const year = Number(r.date.slice(0, 4));
      const next = rows[i + 1];
      if (!next || Number(next.date.slice(0, 4)) !== year) {
        const y = yearTotals.get(year);
        html.push(`<tr class="year"><td colspan="2">Total ${year} (${y.count} éch.)</td>`
          + `<td class="n">${escapeHtml(money.format(y.interest + y.principal - y.early))}</td>`
          + `<td class="n">${escapeHtml(money.format(y.interest))}</td>`
          + `<td class="n">${escapeHtml(money.format(y.principal))}</td>`
          + `<td class="n">${escapeHtml(money.format(y.insurance))}</td>`
          + `<td class="n">${escapeHtml(money.format(y.total))}</td>`
          + `<td class="n">${escapeHtml(money.format(y.balanceEnd))}</td></tr>`);
      }
    });
    return html.join('');
  }

  /**
   * Construit le document HTML complet (chaîne autonome, feuille de style A4 incluse).
   *
   * @param {object} loan      la ligne de prêt
   * @param {object} schedule  résultat de Amortization.buildSchedule (ok === true)
   * @param {object} [opts]    { generatedAt: Date }
   */
  function buildAmortizationHTML(loan, schedule, opts) {
    const s = schedule.summary;
    const generatedAt = (opts && opts.generatedAt) || new Date();
    const dateGeneration = generatedAt.toLocaleDateString('fr-FR');
    const heureGeneration = generatedAt.toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' });
    const label = loan.label || 'Prêt';
    const rate = Number(loan.rate) || 0;

    const kpis = [
      kpi(s.mode === 'complet' ? 'Capital emprunté' : 'CRD au dernier relevé', money.format(s.initialBalance), s.mode === 'complet' ? '' : `au ${dateFR(loan.startDate)}`),
      kpi('Taux (hors assurance)', percent.format(rate)),
      kpi('Mensualité hors assurance', money.format(s.payment1), s.payment2 !== null ? `puis ${money.format(s.payment2)} à partir de ${monthFR(schedule.rows.find(r => r.phase === 2).date)}` : (s.paymentComputed ? 'calculée' : '')),
      kpi('Assurance mensuelle', money.format(Number(loan.insurance) || 0)),
      kpi('Échéances', s.totalInstallments ? `${s.count} / ${s.totalInstallments}` : String(s.count), `du ${monthFR(s.firstDate)} au ${monthFR(s.lastDate)}`),
      kpi('Intérêts totaux', money.format(s.totalInterest), s.mode === 'complet' ? '' : 'sur les échéances à venir'),
      kpi('Assurance totale', money.format(s.totalInsurance)),
      kpi('Coût total du crédit', money.format(s.totalInterest + s.totalInsurance), 'intérêts + assurance')
    ].join('');

    const today = [];
    today.push(`CRD estimé à ce jour : <strong>${escapeHtml(money.format(s.balanceToday))}</strong>`);
    if (s.nextIndex !== null) {
      const rank = s.nextNumber !== null && s.totalInstallments ? `n° ${s.nextNumber} sur ${s.totalInstallments}` : `n° ${s.nextIndex} du tableau`;
      today.push(`prochaine échéance : ${escapeHtml(rank)}, le ${escapeHtml(dateFR(s.nextDate))}`);
      today.push(`intérêts restants : ${escapeHtml(money.format(s.remainingInterest))}`);
    } else {
      today.push('prêt intégralement remboursé');
    }

    const early = s.earlyRepayment;
    const simulationBanner = early
      ? `<div class="warnings"><strong>Simulation</strong> — remboursement anticipé partiel de ${escapeHtml(money.format(early.amount))} à l'échéance du ${escapeHtml(dateFR(early.date))} (${early.mode === 'mensualite' ? 'durée conservée, mensualité recalculée' : 'mensualité conservée, durée réduite'}). Ce tableau n'est pas celui de votre contrat.</div>`
      : '';
    const notes = [
      'Taux fixe supposé ; intérêts du mois = capital restant dû × taux ÷ 12, arrondis au centime.',
      'Assurance supposée constante sur toute la durée.',
      'Dernière échéance ajustée pour solder exactement le capital.'
    ];
    if (s.mode === 'restant') {
      notes.push('Le CRD du relevé est considéré avant l\'échéance du mois du relevé ; les échéances déjà payées n\'apparaissent pas.');
    }
    if (s.payment2 !== null) {
      notes.push(`Mensualité lissée : ${money.format(s.payment1)} jusqu'au ${dateFR(s.stepDate)} inclus, puis ${money.format(s.payment2)} (recalculée pour solder le capital à la dernière échéance).`);
    }
    if (s.calibration) {
      notes.push(`Tableau recalé sur le relevé du ${dateFR(loan.startDate)} : l'écart d'origine de ${money.format(s.calibration.gapBefore)} avec le CRD théorique est imputé aux intérêts de la 1re échéance (+${money.format(s.calibration.adjustment)}), la 1re période durant en général plus d'un mois. Les CRD antérieurs au relevé sont une reconstitution.`);
    } else if (s.referenceCheck && s.referenceCheck.consistent) {
      const rc = s.referenceCheck;
      notes.push(`Contrôle du relevé du ${dateFR(rc.date)} : CRD saisi ${money.format(rc.declared)}, CRD théorique ${money.format(rc.theoretical)} (${rc.closest === 'before' ? 'avant' : 'après'} l'échéance du mois), écart ${money.format(rc.gap)}.`);
    }
    const toCheck = schedule.warnings.slice();
    if (s.referenceCheck && s.referenceCheck.message) toCheck.push(s.referenceCheck.message);
    const warningsHtml = toCheck.length
      ? `<div class="warnings"><strong>À vérifier</strong><ul>${toCheck.map(w => `<li>${escapeHtml(w)}</li>`).join('')}</ul></div>`
      : '';

    return `<!DOCTYPE html>
<html lang="fr">
<head>
<meta charset="utf-8">
<title>Tableau d'amortissement — ${escapeHtml(label)}</title>
<style>
  @page { size: A4 portrait; margin: 12mm; }
  * { box-sizing: border-box; -webkit-print-color-adjust: exact; print-color-adjust: exact; }
  body { font-family: Arial, Helvetica, sans-serif; color: #232A2E; font-size: 11px; margin: 0; padding: 16px; }
  h1 { font-family: Georgia, serif; font-size: 22px; margin: 0 0 2px; }
  .subtitle { color: #6B7278; font-size: 10px; margin-bottom: 12px; }
  .kpis { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; margin-bottom: 10px; }
  .kpi { border: 1px solid #DED6C4; border-radius: 6px; padding: 6px 8px; background: #F6F3EC; }
  .kpi-label { font-size: 9px; text-transform: uppercase; letter-spacing: 0.4px; color: #6B7278; }
  .kpi-value { font-size: 14px; font-weight: 700; margin-top: 2px; }
  .kpi-note { font-size: 9px; color: #6B7278; margin-top: 1px; }
  .today { border-left: 3px solid #2F5D50; padding: 4px 10px; margin: 8px 0 10px; background: #E3ECE8; }
  .warnings { border: 1px solid #93802E; background: #F0EAD3; border-radius: 6px; padding: 6px 10px; margin-bottom: 10px; font-size: 10px; }
  .warnings ul { margin: 4px 0 0; padding-left: 16px; }
  table { width: 100%; border-collapse: collapse; font-size: 9.5px; }
  thead { display: table-header-group; }
  th { background: #2F5D50; color: #fff; padding: 4px 5px; text-align: right; font-weight: 600; }
  th:first-child, th:nth-child(2) { text-align: center; }
  td { padding: 2.5px 5px; border-bottom: 1px solid #DED6C4; }
  td.c { text-align: center; }
  td.n { text-align: right; font-variant-numeric: tabular-nums; white-space: nowrap; }
  td.strong { font-weight: 700; }
  tr { page-break-inside: avoid; }
  tr.paid td { color: #6B7278; }
  tr.next td { background: #E3ECE8; font-weight: 700; }
  tr.year td { background: #EFEAE0; font-weight: 700; border-top: 1px solid #DED6C4; }
  tr.early td { background: rgba(40, 57, 74, 0.08); color: #28394A; font-weight: 700; text-align: center; padding: 4px; }
  tr.step td { background: #F0EAD3; color: #93802E; font-style: italic; text-align: center; padding: 4px; }
  .legend { font-size: 9.5px; color: #6B7278; margin: 6px 0 10px; }
  .notes { font-size: 9.5px; color: #6B7278; margin-top: 12px; }
  .notes ul { margin: 4px 0 0; padding-left: 16px; }
  .footer { margin-top: 14px; border-top: 1px solid #DED6C4; padding-top: 6px; font-size: 9px; color: #6B7278; }
  @media print { body { padding: 0; } }
</style>
</head>
<body>
  <h1>Tableau d'amortissement — ${escapeHtml(label)}</h1>
  <div class="subtitle">Généré le ${escapeHtml(dateGeneration)} à ${escapeHtml(heureGeneration)} — MyFamilyBudget (tableau reconstitué, indicatif : il peut différer du tableau contractuel de la banque)</div>
  <div class="kpis">${kpis}</div>
  <div class="today">${today.join(' — ')}</div>
  ${simulationBanner}${warningsHtml}
  <table>
    <thead><tr><th>N°</th><th>Date</th><th>Échéance hors ass.</th><th>Intérêts</th><th>Capital amorti</th><th>Assurance</th><th>Total à payer</th><th>CRD après échéance</th></tr></thead>
    <tbody>${buildRowsHtml(schedule)}</tbody>
  </table>
  <div class="legend">Lignes grisées : échéances déjà passées. Ligne surlignée : prochaine échéance.</div>
  <div class="notes"><strong>Hypothèses</strong><ul>${notes.map(n => `<li>${escapeHtml(n)}</li>`).join('')}</ul></div>
  <div class="footer">Document généré localement dans votre navigateur à partir des données saisies dans MyFamilyBudget.</div>
</body>
</html>`;
  }

  /**
   * Ouvre le tableau d'amortissement dans un nouvel onglet et déclenche la boîte d'impression.
   * @returns {boolean} false si le tableau ne peut pas être construit (message affiché).
   */
  function exportAmortizationPDF(loan, opts) {
    // `opts.schedule` : tableau déjà calculé (simulation de remboursement anticipé, par exemple).
    const schedule = (opts && opts.schedule) || engine().buildSchedule(loan, opts);
    if (!schedule.ok) {
      window.alert(schedule.reason);
      return false;
    }
    const html = buildAmortizationHTML(loan, schedule, opts);
    const printWindow = window.open('', '_blank', 'width=900,height=1000');
    if (!printWindow) {
      window.alert('Le navigateur a bloqué l\'ouverture de la fenêtre d\'impression. Autorisez les pop-ups pour cette page puis réessayez.');
      return false;
    }
    printWindow.document.open();
    printWindow.document.write(html);
    printWindow.document.close();
    printWindow.focus();
    // Laisse le temps au navigateur de mettre en page le document avant d'ouvrir la boîte d'impression.
    printWindow.setTimeout(() => {
      printWindow.print();
    }, 300);
    return true;
  }

  // ---------------------------------------------------------------------------
  // Export CSV (Excel français : séparateur « ; », virgule décimale, dates JJ/MM/AAAA)
  // ---------------------------------------------------------------------------

  function csvNumber(value) {
    return (Math.round((Number(value) || 0) * 100) / 100).toFixed(2).replace('.', ',');
  }

  function csvText(value) {
    const text = String(value === null || value === undefined ? '' : value);
    return /[";\r\n]/.test(text) ? '"' + text.replace(/"/g, '""') + '"' : text;
  }

  /**
   * Tableau d'amortissement au format CSV : UTF-8 avec BOM (accents corrects dans Excel), lignes en
   * CRLF. Les nombres ont 2 décimales avec une virgule, sans séparateur de milliers.
   *
   * @param {object} schedule  résultat de Amortization.buildSchedule (ok === true)
   */
  function buildAmortizationCSV(schedule) {
    const header = ['N°', 'Date', 'Échéance hors assurance', 'Intérêts', 'Capital amorti',
      'Remboursement anticipé', 'Assurance', 'Total à payer', 'CRD après échéance'];
    const lines = [header.map(csvText).join(';')];
    schedule.rows.forEach(r => {
      lines.push([
        r.number !== null ? r.number : r.index,
        dateFR(r.date),
        csvNumber(r.payment),
        csvNumber(r.interest),
        csvNumber(r.principal),
        csvNumber(r.extraPrincipal),
        csvNumber(r.insurance),
        csvNumber(r.total + r.extraPrincipal),
        csvNumber(r.balanceAfter)
      ].join(';'));
    });
    return '\uFEFF' + lines.join('\r\n') + '\r\n';
  }

  /** « Prêt immo — B » -> « pret-immo-b » (nom de fichier). */
  function fileSlug(label) {
    const slug = String(label || 'pret').normalize('NFD').replace(/[\u0300-\u036f]/g, '')
      .toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '');
    return slug || 'pret';
  }

  /**
   * Télécharge le tableau d'amortissement en CSV.
   * @returns {boolean} false si le tableau ne peut pas être construit (message affiché).
   */
  function exportAmortizationCSV(loan, opts) {
    const schedule = (opts && opts.schedule) || engine().buildSchedule(loan, opts);
    if (!schedule.ok) {
      window.alert(schedule.reason);
      return false;
    }
    const suffix = schedule.summary.earlyRepayment ? '-simulation' : '';
    const blob = new Blob([buildAmortizationCSV(schedule)], { type: 'text/csv;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `tableau-amortissement-${fileSlug(loan.label)}${suffix}.csv`;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    setTimeout(() => URL.revokeObjectURL(url), 1000);
    return true;
  }

  exports.buildAmortizationHTML = buildAmortizationHTML;
  exports.exportAmortizationPDF = exportAmortizationPDF;
  exports.buildAmortizationCSV = buildAmortizationCSV;
  exports.exportAmortizationCSV = exportAmortizationCSV;
  exports.amortizationFileSlug = fileSlug;
})(typeof window !== 'undefined' ? (window.BudgetApp = window.BudgetApp || {}) : module.exports);
