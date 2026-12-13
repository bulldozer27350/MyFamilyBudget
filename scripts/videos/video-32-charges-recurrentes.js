'use strict';
/**
 * Vidéo 3.2 — Saisir ses charges récurrentes
 *
 * Ce que montre cette vidéo (entre autres) :
 *  - Tableau synthétique des charges récurrentes (Nom, Montant, Certaine, Commentaire)
 *  - Ouverture du tiroir latéral d'édition
 *  - Règle d'inflation par défaut vs charges figées (taux 0 %)
 *  - Grille des 12 mois d'échéance & calcul en direct du montant par échéance
 *  - Interrupteur « Charge certaine » (PROV-14) : éligibilité à l'import direct
 *    dans les Opérations en cours (voir vidéo 2.5)
 *
 * Usage : node scripts/videos/run.js 3.2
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
    if (res.ok) console.log(`[Video 3.2] Données de démo chargées.`);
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
    'Passons aux charges récurrentes :\ntout ce qui sort de votre compte chaque mois.',
    4500,
  );

  const sectionCharges = page.getByText('Charges récurrentes', { exact: true }).locator('xpath=ancestor::div[.//table][1]');
  await sectionCharges.waitFor({ state: 'visible', timeout: 8000 }).catch(() => {});
  await page.waitForTimeout(800);
  await R.hideSubtitle();
  await page.waitForTimeout(300);

  // ── 2. Tableau allégé & ajout d'une nouvelle charge via le tiroir ──────────
  console.log('▶ [Étape 2] Ajout d\'une charge dans le tiroir latéral');

  await scrollToCenter(page, sectionCharges);
  await R.moveTo(sectionCharges);
  await R.zoomTo(sectionCharges, 1.12, 600);

  await R.subtitle(
    'Le tableau affiche l\'essentiel : Nom, Montant, Certaine et Commentaire.\n' +
    'Cliquez sur une ligne ou sur « + Ajouter une dépense récurrente » pour ouvrir le tiroir.',
    5500,
  );

  const btnAdd = sectionCharges.locator('button:has-text("Ajouter une dépense récurrente")').first();
  await R.moveTo(btnAdd);
  await R.highlight(btnAdd);
  await R.clickOn(btnAdd);
  await R.clearHighlights();

  const drawer = page.locator('div[style*="z-index: 1000"]').first();
  await drawer.waitFor({ state: 'visible', timeout: 5000 });
  await R.zoomOut(400);
  await R.pause(300);

  // Bloc 1 : Libellé
  const labelInput = drawer.locator('input[type="text"]').first();
  await R.moveTo(labelInput);
  await R.fillField(labelInput, 'Électricité / Gaz');

  // Bloc 2 : Montant mensuel
  const monthlyInput = drawer.locator('input[type="number"]').first();
  await R.moveTo(monthlyInput);
  await R.fillField(monthlyInput, '120', { blur: true });

  await R.subtitle(
    'Règle d\'or : sans taux saisi, la charge suit l\'inflation (2 % par défaut).\n' +
    'Pour un montant fixe (ex. loyer ou crédit), mettez explicitement 0 %.',
    5500,
  );

  const closeBtn = drawer.locator('button:has-text("Fermer")').first();
  await R.moveTo(closeBtn);
  await R.clickOn(closeBtn);
  await R.pause(400);

  // ── 3. Ouverture d'une charge périodique existante (Taxe foncière) ─────────
  console.log('▶ [Étape 3] Mois d\'échéance et interrupteur Charge certaine');

  const rowTaxe = sectionCharges.locator('table tbody tr', { hasText: 'Taxe foncière' }).first();
  const targetRow = (await rowTaxe.isVisible().catch(() => false))
    ? rowTaxe
    : sectionCharges.locator('table tbody tr', { hasText: 'Assurances' }).first();

  if (await targetRow.isVisible().catch(() => false)) {
    await scrollToCenter(page, targetRow);
    await R.moveTo(targetRow);
    await R.highlight(targetRow);
    await R.subtitle(
      'Cliquons sur « Taxe foncière » pour configurer ses mois d\'échéance.',
      3800,
    );
    await R.clickOn(targetRow);
    await R.clearHighlights();
    await drawer.waitFor({ state: 'visible', timeout: 5000 });

    // Grille des 12 mois d'échéance
    const gridAnchor = drawer.getByText('Mois d\'échéance', { exact: true });
    await scrollToCenter(page, gridAnchor);
    await R.moveTo(gridAnchor);
    await R.subtitle(
      'Cochez les mois où la dépense est prélevée : le montant par échéance\n' +
      'est calculé en direct tout en conservant le lissage mensuel.',
      5500,
    );

    const selectAllBtn = drawer.locator('button:has-text("Tout sélectionner")').first();
    if (await selectAllBtn.isVisible().catch(() => false)) {
      await R.moveTo(selectAllBtn);
      await R.highlight(selectAllBtn);
      await R.pause(600);
      await R.clearHighlights();
    }

    // Interrupteur Charge certaine (PROV-14)
    const certainSwitch = drawer.locator('button[role="switch"]').first();
    await scrollToCenter(page, certainSwitch);
    await R.moveTo(certainSwitch);
    await R.highlight(certainSwitch);
    await R.subtitle(
      'L\'interrupteur « Charge certaine » indique que montant et date sont connus :\n' +
      'elle devient éligible à l\'import direct dans les Opérations en cours.',
      5800,
    );
    const isChecked = (await certainSwitch.getAttribute('aria-checked')) === 'true';
    if (!isChecked) {
      await Promise.all([
        page.waitForResponse(
          resp => resp.request().method() === 'PUT' && resp.url().includes('/tresorerie/charges/'),
          { timeout: 5000 },
        ).catch(() => null),
        R.clickOn(certainSwitch),
      ]);
    }
    await R.clearHighlights();

    await R.moveTo(closeBtn);
    await R.clickOn(closeBtn);
    await R.pause(400);
  }

  // ── 4. Graphique de trésorerie actualisé ───────────────────────────────────
  console.log('▶ [Étape 4] Graphique de trésorerie mis à jour');

  const canvasTreso = page.locator('canvas').first();
  await scrollToCenter(page, canvasTreso);
  await R.moveTo(canvasTreso);
  await R.highlight(canvasTreso);
  await R.zoomTo(canvasTreso, 1.2, 600);

  await R.subtitle(
    'La courbe de trésorerie prend en compte vos charges et vos revenus,\n' +
    'mettant en évidence votre capacité d\'épargne réelle.',
    5000,
  );

  await R.clearHighlights();
  await R.zoomOut(500);
  await R.pause(400);

  // ── 5. Clôture ────────────────────────────────────────────────────────────
  console.log('▶ [Étape 5] Clôture');
  await page.evaluate(() => window.scrollTo({ top: 0, behavior: 'smooth' }));
  await R.pause(500);
  await R.subtitle(
    'Charges courantes enregistrées !\n' +
    'Nous verrons ensuite comment gérer les mensualités de crédits.',
    4500,
  );
  await R.pause(1200);
}

(async () => {
  console.log('⏺  Vidéo 3.2 — Saisir ses charges récurrentes');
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
    await finalizeVideo(context, page, 'video-32-charges-recurrentes.webm', OUTPUT_DIR);
    await browser.close();
  }
})();
