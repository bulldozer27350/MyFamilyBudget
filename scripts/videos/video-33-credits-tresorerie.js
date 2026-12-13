'use strict';
/**
 * Vidéo 3.3 — Remboursements de crédits (charges liées aux prêts)
 *
 * Usage : node scripts/videos/run.js 3.3
 */

const path = require('path');
const fs   = require('fs');
const { createSession, finalizeVideo, detectServer } = require('./helpers/recorder');

const OUTPUT_DIR = path.join(__dirname, 'output');
const DEMO_JSON  = path.join(__dirname, '..', '..', 'data', 'budget-familial-demo.json');

async function loadDemoData(apiUrl) {
  if (!fs.existsSync(DEMO_JSON)) return;
  try {
    const body = fs.readFileSync(DEMO_JSON, 'utf8');
    const res = await fetch(`${apiUrl}/budget/import`, {
      method:  'POST',
      headers: { 'Content-Type': 'application/json' },
      body,
      signal: AbortSignal.timeout(3000),
    });
    if (res.ok) console.log(`[Video 3.3] Données de démo chargées.`);
  } catch (_) {}
}

async function scrollToCenter(page, locator) {
  try {
    await locator.evaluate(el => el.scrollIntoView({ behavior: 'smooth', block: 'center' }));
    await page.waitForTimeout(400);
  } catch (_) {}
}

async function runScenario(page, R) {
  console.log('▶ [Étape 1] Navigation vers cashflow.html');

  await page.goto(`${R.baseUrl}/cashflow.html`, { waitUntil: 'domcontentloaded' });
  await R.reinject();

  await R.subtitle(
    'Sophie et Thomas remboursent leur prêt immobilier :\n' +
    'les mensualités sont des charges à taux 0 % avec une date de fin.',
    4800,
  );

  const sectionCharges = page.getByText('Charges récurrentes', { exact: true }).locator('xpath=ancestor::div[.//table][1]');
  await sectionCharges.waitFor({ state: 'visible', timeout: 8000 }).catch(() => {});
  await page.waitForTimeout(800);
  await R.hideSubtitle();
  await page.waitForTimeout(300);

  // ── 2. Consultation du Prêt immobilier résidence principale dans le tiroir ───
  console.log('▶ [Étape 2] Ouverture du Prêt immobilier résidence principale');

  await scrollToCenter(page, sectionCharges);
  const rowLoan1 = sectionCharges.locator('table tbody tr', { hasText: 'Prêt immobilier' }).first();
  const drawer = page.locator('div[style*="z-index: 1000"]').first();

  if (await rowLoan1.isVisible().catch(() => false)) {
    await R.moveTo(rowLoan1);
    await R.highlight(rowLoan1);
    await R.clickOn(rowLoan1);
    await R.clearHighlights();
    await drawer.waitFor({ state: 'visible', timeout: 5000 });

    const endInput = drawer.locator('input[type="date"]').nth(1);
    await scrollToCenter(page, endInput);
    await R.moveTo(endInput);
    await R.highlight(endInput);
    await R.subtitle(
      'Avec 0 % de croissance et une date de fin, l\'application arrête\n' +
      'automatiquement cette mensualité de 980 € à l\'échéance du prêt.',
      5200,
    );
    await R.clearHighlights();

    const closeBtn = drawer.locator('button:has-text("Fermer")').first();
    await R.clickOn(closeBtn);
    await R.pause(300);
  }

  // ── 3. Ajout d'un Crédit agrandissement (fin en 2029) ─────────────────────
  console.log('▶ [Étape 3] Ajout du Crédit agrandissement');

  const btnAdd = sectionCharges.locator('button:has-text("Ajouter une dépense récurrente")').first();
  await R.moveTo(btnAdd);
  await R.highlight(btnAdd);
  await R.clickOn(btnAdd);
  await R.clearHighlights();
  await drawer.waitFor({ state: 'visible', timeout: 5000 });

  const labelInput = drawer.locator('input[type="text"]').first();
  await R.fillField(labelInput, 'Crédit agrandissement');

  const monthlyInput = drawer.locator('input[type="number"]').first();
  await R.fillField(monthlyInput, '350');

  // Croissance annuelle 0 % (2e input dans le bloc Montant)
  const growthInput = drawer.locator('div').filter({ hasText: /^Croissance annuelle %/ }).locator('input').first();
  if (await growthInput.isVisible().catch(() => false)) {
    await R.fillField(growthInput, '0');
  }

  // Début et Fin (input[type="date"])
  const startInput = drawer.locator('input[type="date"]').nth(0);
  const endInput2  = drawer.locator('input[type="date"]').nth(1);
  await scrollToCenter(page, startInput);
  await R.fillField(startInput, '2022-03-01');
  await R.fillField(endInput2, '2029-03-01', { blur: true });

  await R.subtitle(
    'Ce prêt se termine en mars 2029 : dès cette date,\n' +
    'l\'application libérera automatiquement 350 € de trésorerie par mois.',
    5200,
  );

  const closeBtn = drawer.locator('button:has-text("Fermer")').first();
  await R.moveTo(closeBtn);
  await R.clickOn(closeBtn);
  await R.pause(400);

  // ── 4. Observation sur le graphique ────────────────────────────────────────
  console.log('▶ [Étape 4] Impact sur la courbe après 2029');

  const canvasTreso = page.locator('canvas').first();
  await scrollToCenter(page, canvasTreso);
  await R.moveTo(canvasTreso);
  await R.highlight(canvasTreso);
  await R.zoomTo(canvasTreso, 1.2, 600);

  await R.subtitle(
    'Sur la courbe, la pente d\'accumulation s\'accélère nettement après 2029\n' +
    'grâce à la fin du crédit d\'agrandissement.',
    5200,
  );

  await R.clearHighlights();
  await R.zoomOut(500);
  await R.pause(400);

  // ── 5. Clôture ────────────────────────────────────────────────────────────
  console.log('▶ [Étape 5] Clôture');
  await page.evaluate(() => window.scrollTo({ top: 0, behavior: 'smooth' }));
  await R.pause(500);
  await R.subtitle(
    'Astuce : dans Patrimoine, le bouton « Ajouter à la Trésorerie » d\'un prêt\n' +
    'crée automatiquement cette charge avec ses dates et sa mensualité.',
    5500,
  );
  await R.pause(1200);
}

(async () => {
  console.log('⏺  Vidéo 3.3 — Remboursements de crédits (charges liées aux prêts)');
  const server = await detectServer();
  await loadDemoData(server.api);

  const { browser, context, page, recorder } = await createSession({
    outputDir: OUTPUT_DIR,
    baseUrl: server.front,
  });

  recorder.baseUrl = server.front;

  try {
    await runScenario(page, recorder);
  } catch (err) {
    console.error('Erreur pendant le scénario :', err);
  } finally {
    await finalizeVideo(context, page, 'video-33-credits-tresorerie.webm', OUTPUT_DIR);
    await browser.close();
  }
})();
