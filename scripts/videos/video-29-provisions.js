'use strict';
/**
 * Vidéo 2.9 — Dépenses périodiques et provisions
 *
 * Ce que montre cette vidéo :
 *  - Principe de la mensualisation des charges non mensuelles (assurance, taxe foncière, rattrapage d'impôt)
 *  - Définition des mois d'échéance dans Trésorerie (dueMonths) et montant par échéance
 *  - Rapprochement dans Pointage : bouton « Mettre de côté » pour les mois sans prélèvement
 *  - Suivi dans l'onglet « Provisions » de l'Analyse : solde cumulé, décaissements et sérénité
 *
 * Usage : node scripts/videos/run.js 2.9
 */

const path = require('path');
const fs = require('fs');
const { createSession, finalizeVideo, detectServer } = require('./helpers/recorder');

const OUTPUT_DIR = path.join(__dirname, 'output');
const DEMO_JSON = path.join(__dirname, '..', '..', 'data', 'budget-familial-demo.json');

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
    if (res.ok) console.log(`[Video 2.9] Données de démo chargées.`);
  } catch (_) {}
}

async function runScenario(page, R) {

  // ── 1. Introduction sur Trésorerie ─────────────────────────────────────────
  console.log('▶ [Étape 1] Navigation vers cashflow.html');
  await R.navigate('cashflow.html');
  await R.pause(500);

  await R.subtitle(
    'Certaines dépenses ne tombent qu\'une ou deux fois par an :\n' +
    'assurance auto, taxe foncière, révision de véhicule…',
    5000,
  );
  await R.pause(400);

  const chargesSection = page.locator(':has-text("Charges récurrentes")').first();
  await R.scrollTo(chargesSection);
  await R.moveTo(chargesSection);
  await R.zoomTo(chargesSection, 1.2, 600);

  await R.subtitle(
    'En renseignant les « Mois d\'échéance » (ex. 10 pour octobre),\n' +
    'vous lissez la dépense sur 12 mois dans votre budget tout en calculant l\'échéance réelle.',
    6000,
  );
  await R.zoomOut(500);
  await R.pause(500);

  // ── 2. Le Pointage : acter la mise de côté ─────────────────────────────────
  console.log('▶ [Étape 2] Pointage des mois hors échéance');
  await R.navigate('pointage.html');
  await R.pause(600);

  await R.subtitle(
    'Dans l\'onglet Pointage, les mois sans échéance réelle affichent « À provisionner ».\n' +
    'Le bouton « Mettre de côté » confirme que la somme mensuelle est épargnée.',
    6000,
  );
  await R.pause(500);

  const filterBtn = page.locator('button:has-text("À provisionner")').first();
  if (await filterBtn.isVisible()) {
    await R.moveTo(filterBtn);
    await R.highlight(filterBtn);
    await R.pause(800);
    await R.clearHighlights();
  }

  // ── 3. L'Analyse : tableau de bord des provisions ──────────────────────────
  console.log('▶ [Étape 3] Analyse des provisions');
  await R.navigate('analyse.html');
  await R.pause(600);

  const provTab = page.locator('button:has-text("Provisions")').first();
  if (await provTab.isVisible()) {
    await R.moveTo(provTab);
    await R.clickOn(provTab);
    await R.pause(700);

    await R.subtitle(
      'L\'onglet « 📦 Provisions » retrace l\'historique complet de votre cagnotte :\n' +
      'mois par mois, vous visualisez l\'épargne accumulée et le solde disponible pour l\'échéance.',
      6500,
    );
    await R.pause(600);
  }

  // ── 4. Clôture ─────────────────────────────────────────────────────────────
  console.log('▶ [Étape 4] Clôture');
  await R.subtitle(
    '💡 Grâce aux provisions, aucune grosse facture annuelle ne vient déséquilibrer\n' +
    'votre compte courant : vous abordez chaque échéance en toute sérénité !',
    6000,
  );
  await R.pause(1500);
}

// ─────────────────────────────────────────────────────────────────────────────
// Point d'entrée
// ─────────────────────────────────────────────────────────────────────────────
(async () => {
  console.log('⏺  Vidéo 2.9 — Dépenses périodiques et provisions');
  const server = await detectServer();
  await loadDemoData(server.api);

  const { browser, context, page, recorder } = await createSession({
    outputDir: OUTPUT_DIR,
    baseUrl: server.front,
  });

  try {
    await runScenario(page, recorder);
  } catch (err) {
    console.error('Erreur pendant le scénario :', err);
  } finally {
    await finalizeVideo(context, page, 'video-29-provisions.webm', OUTPUT_DIR);
    await browser.close();
  }
})();
