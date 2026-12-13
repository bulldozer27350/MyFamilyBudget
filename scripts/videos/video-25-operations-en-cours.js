'use strict';
/**
 * Vidéo 2.5 — Opérations en cours (solde réel disponible)
 *
 * Ce que montre cette vidéo :
 *  - Différence entre Solde Banque (Relevé) et Solde Disponible Réel
 *  - Saisie manuelle d'un chèque émis non encore encaissé (150 €)
 *  - Impact immédiat sur la trésorerie disponible
 *  - Détour par Trésorerie pour marquer en direct une charge comme « certaine »
 *    (PROV-14), puis import des prévisions correspondantes dans les Opérations
 *    en cours (bouton + aperçu + sélection — PROV-19/PROV-21) et repères
 *    visuels sur la ligne importée (pastille d'origine, alertes charge
 *    modifiée/supprimée — PROV-22)
 *  - Présentation de l'import d'encours CB différé
 *
 * Usage : node scripts/videos/run.js 2.5
 */

const path = require('path');
const { createSession, finalizeVideo, detectServer } = require('./helpers/recorder');

const OUTPUT_DIR = path.join(__dirname, 'output');
const CSV_FILE = path.join(__dirname, 'csv', 'releve-nov-2026.csv');
const CERTAIN_CHARGE_LABEL = 'Assurance habitation';

async function resetApp(apiUrl) {
  try {
    const res = await fetch(`${apiUrl}/budget/reset`, {
      method: 'POST',
      signal: AbortSignal.timeout(3000),
    });
    if (res.ok) console.log(`[Video 2.5] App réinitialisée pour la démo.`);
  } catch (_) {}
}

async function seedImport(page, baseUrl) {
  await page.goto(`${baseUrl}/import.html`, { waitUntil: 'domcontentloaded' });
  const hasTx = await page.locator('tbody tr').first().isVisible().catch(() => false);
  if (hasTx) return;

  const fileInput = page.locator('input[type="file"][accept*=".csv"]');
  await fileInput.setInputFiles(CSV_FILE);
  const importBtn = page.locator('main button:has-text("Importer")');
  await importBtn.waitFor({ state: 'visible', timeout: 5000 });
  await importBtn.click();
  await page.locator('main :has-text("transaction(s) importée(s)")').first().waitFor({ state: 'visible', timeout: 5000 });
}

// Trouve, sur la vue Trésorerie déjà affichée, la ligne de la charge récurrente
// CERTAIN_CHARGE_LABEL à utiliser pour la démonstration de l'import de
// prévisions (PROV-14/PROV-19/PROV-21), en préférant toujours réutiliser une
// ligne déjà existante plutôt que d'en créer une nouvelle.
//
// Nettoyage défensif en ouverture (sans narration, action immédiate) : si
// plusieurs lignes du même libellé coexistent — ex. une tentative interrompue
// lors d'une exécution précédente du script, l'app n'étant pas réinitialisée
// entre deux lancements — l'aperçu d'import les propose toutes, pré-cochées
// par défaut ; cliquer sur la première les désélectionne alors au lieu de la
// sélectionner, et c'est une autre ligne qui finit importée (voire aucune).
// On n'en garde donc jamais plus d'une.
async function getOrCreateCertainChargeRow(page, R, sectionCharges) {
  let duplicates = sectionCharges.locator('table tbody tr', { hasText: CERTAIN_CHARGE_LABEL });
  let extra = (await duplicates.count()) - 1;
  while (extra > 0) {
    await duplicates.last().locator('button[title="Supprimer la ligne"]').click();
    await page.waitForTimeout(250);
    duplicates = sectionCharges.locator('table tbody tr', { hasText: CERTAIN_CHARGE_LABEL });
    extra = (await duplicates.count()) - 1;
  }

  const existingCount = await sectionCharges.locator('table tbody tr', { hasText: CERTAIN_CHARGE_LABEL }).count();
  if (existingCount > 0) {
    const row = sectionCharges.locator('table tbody tr', { hasText: CERTAIN_CHARGE_LABEL }).first();
    await row.scrollIntoViewIfNeeded().catch(() => {});
    await R.clickOn(row);
    const drawer = page.locator('div[style*="z-index: 1000"]').first();
    await drawer.waitFor({ state: 'visible', timeout: 5000 });
    return drawer;
  }

  const btnAdd = sectionCharges.locator('button:has-text("Ajouter une dépense récurrente")').first();
  await R.moveTo(btnAdd);
  await R.highlight(btnAdd);
  await R.clickOn(btnAdd);
  await R.clearHighlights();

  const drawer = page.locator('div[style*="z-index: 1000"]').first();
  await drawer.waitFor({ state: 'visible', timeout: 5000 });

  const labelInput = drawer.locator('input[type="text"]').first();
  const monthlyInput = drawer.locator('input[type="number"]').first();

  await R.fillField(labelInput, CERTAIN_CHARGE_LABEL, { blur: true });
  await Promise.all([
    page.waitForResponse(
      resp => resp.request().method() === 'PUT' && resp.url().includes('/tresorerie/charges/'),
      { timeout: 5000 },
    ).catch(() => null),
    R.fillField(monthlyInput, '18', { blur: true }),
  ]);
  await page.waitForTimeout(300);

  // Ne conserver que le mois courant dans la grille des 12 mois d'échéance
  const currentMonthIdx = new Date().getMonth();
  const monthCheckboxes = drawer.locator('input[type="checkbox"]');
  const cbCount = await monthCheckboxes.count();
  for (let i = 0; i < cbCount; i++) {
    if (i !== currentMonthIdx) {
      const cb = monthCheckboxes.nth(i);
      if (await cb.isChecked().catch(() => false)) {
        await Promise.all([
          page.waitForResponse(
            resp => resp.request().method() === 'PUT' && resp.url().includes('/tresorerie/charges/'),
            { timeout: 3000 },
          ).catch(() => null),
          cb.click(),
        ]);
        await page.waitForTimeout(80);
      }
    }
  }
  await page.waitForTimeout(300);

  return drawer;
}

async function runScenario(page, R) {

  // ── 1. Opérations en cours ─────────────────────────────────────────────────
  console.log('▶ [Étape 1] Opérations en cours');
  await R.navigate('pending.html');
  await R.subtitle(
    'Votre solde bancaire ne reflète pas toujours votre argent réellement disponible.',
    4500,
  );
  await R.pause(300);

  await R.subtitle(
    'Thomas a signé un chèque de 150 € chez le médecin que la banque n\'a pas encore débité.',
    5000,
  );
  await R.pause(500);

  // ── 2. Distinction Solde Banque vs Solde Disponible ────────────────────────
  console.log('▶ [Étape 2] Analyse des KPIs');
  const kpiBanque = page.locator(':has-text("Solde Banque (Relevé)")').first();
  await R.moveTo(kpiBanque);
  await R.zoomTo(kpiBanque, 1.25, 600);
  await R.subtitle('Le Solde Banque affiche ce qui figure actuellement sur le compte.', 3500);

  const kpiDispo = page.locator(':has-text("Solde Disponible Réel")').first();
  await R.moveTo(kpiDispo);
  await R.subtitle(
    'Le Solde Disponible Réel retranche les dépenses déjà engagées mais pas encore prélevées.',
    5500,
  );
  await R.zoomOut(500);
  await R.pause(400);

  // ── 3. Saisie d'un chèque émis ─────────────────────────────────────────────
  console.log('▶ [Étape 3] Nouvelle opération engagée');
  const addBtn = page.locator('button:has-text("Nouvelle opération")');
  await R.moveTo(addBtn);
  await R.highlight(addBtn);
  await R.subtitle('Thomas enregistre son chèque pour ne pas l\'oublier.', 3500);
  await R.clickOn(addBtn);
  await R.clearHighlights();

  // Attendre l'ouverture de la modale
  const modal = page.locator('form').first();
  await modal.waitFor({ state: 'visible', timeout: 5000 });
  await R.zoomTo(modal, 1.15, 600);

  // "Chèque" est déjà la valeur par défaut du type — on se contente de le
  // mettre en évidence pour montrer ce champ, sans re-sélectionner.
  const typeSelect = modal.locator('select').nth(1); // 2e select = Type d'opération
  await R.moveTo(typeSelect);
  await R.highlight(typeSelect);
  await R.subtitle('Type : Chèque — c\'est déjà la valeur par défaut.', 2500);
  await R.clearHighlights();
  await R.pause(300);

  // Libellé / Bénéficiaire — input avec placeholder "Dr Martin, Peintre..."
  const labelInput = modal.locator('input[placeholder*="Dr"]');
  await R.moveTo(labelInput);
  await R.subtitle('Bénéficiaire : Dr Lefebvre — consultation.', 3000);
  await R.fillField(labelInput, 'Dr Lefebvre — consultation');
  await R.pause(300);

  // Montant — le seul input[type="number"] dans la modale
  const amountInput = modal.locator('input[type="number"]').first();
  await R.moveTo(amountInput);
  await R.subtitle('Montant : 150 € (dépense engagée).', 3000);
  await R.fillField(amountInput, '150');
  await R.pause(400);

  // Enregistrer
  const saveBtn = modal.locator('button[type="submit"]');
  await R.moveTo(saveBtn);
  await R.clickOn(saveBtn);
  await R.zoomOut(500);
  await R.pause(600);

  // ── 4. Constat de la mise à jour du Solde Disponible ───────────────────────
  console.log('▶ [Étape 4] Mise à jour Solde Disponible');
  await R.moveTo(kpiDispo);
  await R.highlight(kpiDispo);
  await R.subtitle(
    'Le solde réel disponible a été immédiatement déduit de 150 €.',
    4500,
  );
  await R.subtitle(
    'C\'est ce montant qui fait foi pour savoir si vous passerez le mois sans découvert.',
    4500,
  );
  await R.clearHighlights();
  await R.pause(500);

  // ── 5a. Détour par Trésorerie : marquer une charge « certaine » ───────────
  console.log('▶ [Étape 5a] Vers Trésorerie — marquer une charge « certaine »');
  await R.subtitle(
    'Dans Trésorerie, une charge dont le montant et la date sont connus à l\'avance\n' +
    '(ex. une assurance) peut être marquée « certaine ».',
    5000,
  );

  const tresorerieNavLink = page.locator('a[href="cashflow.html"]').first();
  await R.moveTo(tresorerieNavLink);
  await R.highlight(tresorerieNavLink);
  await R.pause(600);
  await R.clickOn(tresorerieNavLink);
  await R.clearHighlights();
  await page.waitForURL('**/cashflow.html', { timeout: 5000 }).catch(() => {});
  await page.waitForLoadState('domcontentloaded');
  await R.pause(500);

  const sectionCharges = page.getByText('Charges récurrentes', { exact: true }).locator('xpath=ancestor::div[.//table][1]');
  const drawer = await getOrCreateCertainChargeRow(page, R, sectionCharges);

  const certainSwitch = drawer.locator('button[role="switch"]').first();
  await R.moveTo(certainSwitch);
  await R.highlight(certainSwitch);
  const alreadyChecked = (await certainSwitch.getAttribute('aria-checked')) === 'true';
  if (!alreadyChecked) {
    // On attend la confirmation serveur (PUT /tresorerie/charges/{id}) avant de
    // fermer le tiroir et quitter la page.
    await Promise.all([
      page.waitForResponse(
        resp => resp.request().method() === 'PUT' && resp.url().includes('/tresorerie/charges/'),
        { timeout: 5000 },
      ).catch(() => null),
      R.clickOn(certainSwitch),
    ]);
  }
  await R.clearHighlights();

  await R.subtitle(
    'Une charge certaine devient éligible à l\'import direct dans les\n' +
    'Opérations en cours, mois par mois.',
    5000,
  );

  const closeDrawerBtn = drawer.locator('button:has-text("Fermer")').first();
  if (await closeDrawerBtn.isVisible().catch(() => false)) {
    await R.clickOn(closeDrawerBtn);
  }

  // ── 5b. Retour sur Opérations en cours : import des prévisions ────────────
  //      (PROV-19/PROV-21/PROV-22)
  console.log('▶ [Étape 5b] Retour sur Opérations en cours — import des prévisions');
  const pendingNavLink = page.locator('a[href="pending.html"]').first();
  await R.moveTo(pendingNavLink);
  await R.highlight(pendingNavLink);
  await R.pause(500);
  await R.clickOn(pendingNavLink);
  await R.clearHighlights();
  await page.waitForURL('**/pending.html', { timeout: 5000 }).catch(() => {});
  await page.waitForLoadState('domcontentloaded');
  await R.pause(500);

  await R.subtitle(
    'Pas besoin de la ressaisir ici : le bouton « Importer les prévisions »\n' +
    's\'en charge, mois par mois.',
    4500,
  );

  const importPrevisionsBtn = page.locator('button:has-text("📋 Importer les prévisions")').first();
  await R.moveTo(importPrevisionsBtn);
  await R.highlight(importPrevisionsBtn);
  await R.pause(500);
  await R.clickOn(importPrevisionsBtn);
  await R.clearHighlights();

  const modalIntro = page.locator(':has-text("Charges périodiques certaines, dues en")').first();
  const modalOpened = await modalIntro.waitFor({ state: 'visible', timeout: 5000 }).then(() => true).catch(() => false);

  if (modalOpened) {
    await R.subtitle(
      'L\'aperçu ne propose que les charges marquées « Certaine », dues ce mois-ci\n' +
      'et pas encore importées — jamais rien d\'automatique.',
      5500,
    );

    const chargeOption = page.locator(`label:has-text("${CERTAIN_CHARGE_LABEL}")`).first();
    const hasCharge = await chargeOption.isVisible().catch(() => false);

    if (hasCharge) {
      await R.moveTo(chargeOption);
      await R.highlight(chargeOption);
      await R.clearHighlights();
      await R.pause(400);

      const confirmBtn = page.locator('button', { hasText: /^Importer \(\d+\)$/ }).first();
      await R.moveTo(confirmBtn);
      await R.subtitle('On sélectionne la ligne, puis on valide l\'import.', 3500);
      await R.clickOn(confirmBtn);
      await R.pause(900);

      // ── 5c. Repères visuels sur la ligne importée (PROV-22) ──────────────
      const importedBadge = page.locator(':has-text("Prévision importée")').first();
      const badgeVisible = await importedBadge.isVisible().catch(() => false);
      if (badgeVisible) {
        await R.moveTo(importedBadge);
        await R.highlight(importedBadge);
        await R.subtitle(
          'La pastille « 📋 Prévision importée » distingue ces opérations des saisies\n' +
          'manuelles, quel que soit leur type (CB, virement, prélèvement…).',
          5500,
        );
        await R.clearHighlights();
      }
    } else {
      const cancelBtn = page.locator('button:has-text("Annuler")').first();
      await R.clickOn(cancelBtn).catch(() => {});
    }
  }
  await R.pause(500);

  // ── 6. Import encours CB différée & Clôture ────────────────────────────────
  console.log('▶ [Étape 6] Encours CB & Clôture');
  const cbBtn = page.locator('button:has-text("Importer encours CB")');
  await R.moveTo(cbBtn);
  await R.highlight(cbBtn);
  await R.subtitle(
    '💡 Si vous avez une carte à débit différé, le bouton « Importer encours CB »\n' +
    'permet d\'intégrer directement le fichier fourni par votre banque.',
    5500,
  );
  await R.clearHighlights();
  await R.pause(1500);
}

// ─────────────────────────────────────────────────────────────────────────────
// Point d'entrée
// ─────────────────────────────────────────────────────────────────────────────
(async () => {
  console.log('⏺  Vidéo 2.5 — Opérations en cours (solde réel disponible)');
  const server = await detectServer();

  const { browser, context, page, recorder } = await createSession({
    outputDir: OUTPUT_DIR,
    baseUrl: server.front,
  });

  try {
    await seedImport(page, server.front);
    await runScenario(page, recorder);
  } catch (err) {
    console.error('Erreur pendant le scénario :', err);
  } finally {
    await finalizeVideo(context, page, 'video-25-operations-en-cours.webm', OUTPUT_DIR);
    await browser.close();
  }
})();
