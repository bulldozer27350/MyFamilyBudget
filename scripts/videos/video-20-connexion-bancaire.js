'use strict';
/**
 * Vidéo 2.0 — Connecter sa banque automatiquement (Enable Banking)
 *
 * Ce que montre cette vidéo :
 *  - Onglet Paramètres > Connexion bancaire (parcours guidé en 3 étapes)
 *  - Réception des 2 e-mails (1er mail MFB pour créer l'application, 2e mail Control Panel)
 *  - Les 2 authentifications fortes (activation sur Enable Banking puis consentement MFB)
 *  - Acceptation du certificat HTTPS local non signé (https://localhost:8443) :
 *    comportement normal du navigateur, 100 % local sur votre ordinateur
 *  - Synchronisation automatique des transactions dans Import
 *
 * Usage : node scripts/videos/run.js 2.0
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
    if (res.ok) console.log(`[Video 2.0] Données de démo chargées.`);
  } catch (_) {}
}

/**
 * Affiche une carte visuelle simulée dans la page pour les étapes externes
 * (boîte mail, authentification forte banque, avertissement certificat HTTPS local).
 * Nécessaire car Playwright ne filme pas les fenêtres externes ni les popups système.
 */
async function showVisualCard(page, R, { badge, title, lines, actionLabel, accent = '#2F5D50', dark = false }) {
  await page.evaluate(({ badge, title, lines, actionLabel, accent, dark }) => {
    const existing = document.getElementById('__eb_demo_card');
    if (existing) existing.remove();

    const backdrop = document.createElement('div');
    backdrop.id = '__eb_demo_card';
    backdrop.style.cssText =
      'position:fixed;inset:0;z-index:2147483640;display:flex;align-items:center;justify-content:center;' +
      'background:rgba(15,23,42,0.58);backdrop-filter:blur(3px);font-family:system-ui,-apple-system,sans-serif;';

    const cardBg = dark ? '#1f2937' : '#ffffff';
    const cardInk = dark ? '#f9fafb' : '#1f2937';
    const subInk = dark ? '#d1d5db' : '#4b5563';

    const listHtml = lines
      .map(l => `<p style="margin:6px 0;font-size:14px;line-height:1.5;color:${subInk};">${l}</p>`)
      .join('');

    const btnHtml = actionLabel
      ? `<div style="margin-top:18px;"><span style="display:inline-block;padding:9px 18px;border-radius:8px;background:${accent};color:#fff;font-weight:600;font-size:13.5px;">${actionLabel}</span></div>`
      : '';

    backdrop.innerHTML =
      `<div style="width:540px;max-width:90vw;background:${cardBg};color:${cardInk};border-radius:14px;padding:24px 28px;box-shadow:0 20px 50px rgba(0,0,0,0.35);border-top:5px solid ${accent};">` +
      `<div style="font-size:11.5px;font-weight:700;text-transform:uppercase;letter-spacing:.6px;color:${accent};margin-bottom:8px;">${badge}</div>` +
      `<h2 style="margin:0 0 12px 0;font-size:20px;line-height:1.3;">${title}</h2>` +
      listHtml +
      btnHtml +
      `</div>`;

    document.documentElement.appendChild(backdrop);
  }, { badge, title, lines, actionLabel, accent, dark });
  await R.reinject();
}

async function hideVisualCard(page) {
  await page.evaluate(() => {
    const el = document.getElementById('__eb_demo_card');
    if (el) el.remove();
  }).catch(() => {});
}

async function runScenario(page, R) {
  // État simulé de l'API bank-connection pour dérouler les 3 étapes réelles dans l'IHM MFB
  const ebState = {
    signedIn: false,
    hasApplication: false,
    appActive: false,
    connected: false,
    email: null,
  };

  await page.route('**/api/v1/bank-connection/**', async route => {
    const url = route.request().url();
    const method = route.request().method();

    if (url.endsWith('/status')) {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          signedIn: ebState.signedIn,
          hasApplication: ebState.hasApplication,
          email: ebState.email,
          connected: ebState.connected,
          syncConfigured: ebState.connected,
          unavailableReason: ebState.connected ? null : 'Connexion bancaire non finalisée',
          accounts: ebState.connected ? [{ label: 'Compte Courant •••• 4821' }] : [],
          consentExpiresAt: ebState.connected ? '2027-03-13T20:00:00Z' : null,
          consentDaysRemaining: ebState.connected ? 90 : null,
          consentExpiringSoon: false,
          consentExpired: false,
        }),
      });
    }

    if (url.endsWith('/sync-settings')) {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          syncOnStartup: false,
          periodicSyncEnabled: true,
          periodicSyncIntervalHours: 6,
        }),
      });
    }

    if (url.endsWith('/onboarding/start-signin') && method === 'POST') {
      const payload = JSON.parse(route.request().postData() || '{}');
      ebState.email = payload.email || 'thomas.martin@exemple.fr';
      return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ ok: true }) });
    }

    if (url.endsWith('/onboarding/register-application') && method === 'POST') {
      ebState.hasApplication = true;
      return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ ok: true }) });
    }

    if (url.includes('/banks')) {
      if (!ebState.appActive) {
        return route.fulfill({
          status: 403,
          contentType: 'application/json',
          body: JSON.stringify({ error: 'Enable Banking a répondu avec le statut 403 : Application is not active' }),
        });
      }
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          banks: [
            { name: 'Crédit Agricole', country: 'FR' },
            { name: 'BoursoBank', country: 'FR' },
            { name: 'BNP Paribas', country: 'FR' },
          ],
        }),
      });
    }

    if (url.endsWith('/consent/start') && method === 'POST') {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({ authorizationUrl: 'about:blank#mock-bank-consent' }),
      });
    }

    return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ ok: true }) });
  });

  // ── 1. Ouverture de Paramètres > Connexion bancaire ────────────────────────
  console.log('▶ [Étape 1] Paramètres > Connexion bancaire');
  await R.navigate('settings.html?tab=bankConnection');
  await R.pause(600);

  await R.subtitle(
    'MyFamilyBudget permet de récupérer automatiquement vos opérations bancaires\n' +
    'en passant par le partenaire agréé Enable Banking.',
    5500,
  );
  await R.subtitle(
    'La mise en place se fait une seule fois en 3 étapes :\n' +
    'retenez bien qu\'il y aura 2 e-mails et 2 authentifications fortes à valider.',
    5800,
  );

  // ── 2. Étape 1 : Saisie de l'adresse email & 1er e-mail ────────────────────
  console.log('▶ [Étape 2] Étape 1 — Email et 1er mail');
  const emailInput = page.locator('input[type="email"]').first();
  if (await emailInput.isVisible().catch(() => false)) {
    await R.moveTo(emailInput);
    await R.highlight(emailInput);
    await R.fillField(emailInput, 'thomas.martin@exemple.fr');
    await R.clearHighlights();

    const sendBtn = page.locator('button:has-text("Envoyer le lien")').first();
    await R.moveTo(sendBtn);
    await R.highlight(sendBtn);
    await R.clickOn(sendBtn);
    await R.clearHighlights();
  }

  await showVisualCard(page, R, {
    badge: 'Boîte mail — E-mail n° 1 sur 2',
    title: 'Lien de vérification Enable Banking (création d\'application)',
    lines: [
      '1. Ouvrez le <strong>premier e-mail</strong> reçu à votre adresse.',
      '2. Cliquez sur le lien : une page de confirmation s\'affiche 2 secondes puis vous ramène automatiquement dans MyFamilyBudget.',
    ],
    actionLabel: '✓ Email vérifié — Retour sur MyFamilyBudget',
  });
  await R.subtitle(
    'E-mail n° 1 : cliquez sur le lien reçu pour créer votre application personnelle.\n' +
    'Vous revenez automatiquement sur MyFamilyBudget.',
    5500,
  );
  await hideVisualCard(page);

  // Mise à jour vers l'étape 2 dans MFB
  ebState.signedIn = true;
  ebState.hasApplication = true;
  await page.reload({ waitUntil: 'domcontentloaded' });
  await R.reinject();
  await R.pause(600);

  // ── 3. Étape 2 : Control Panel, 2e e-mail & 1re authentification forte ─────
  console.log('▶ [Étape 3] Étape 2 — Control Panel (2e mail + 1re auth forte)');
  const detailsToggle = page.locator('summary, button:has-text("Pourquoi"), :has-text("Pourquoi ces étapes")').first();
  if (await detailsToggle.isVisible().catch(() => false)) {
    await R.moveTo(detailsToggle);
    await R.highlight(detailsToggle);
    await R.subtitle(
      'Votre application est créée mais inactive : il faut maintenant l\'activer\n' +
      'sur le Control Panel Enable Banking en y associant un premier compte.',
      5500,
    );
    await R.clearHighlights();
  }

  await showVisualCard(page, R, {
    badge: 'Boîte mail — E-mail n° 2 sur 2',
    title: 'Connexion au Control Panel Enable Banking',
    lines: [
      'En cliquant sur <strong>Ouvrir le Control Panel Enable Banking</strong>, saisissez de nouveau votre adresse email.',
      'Vous recevrez un <strong>second e-mail</strong> pour ouvrir votre espace Enable Banking.',
    ],
    actionLabel: 'Ouvrir l\'espace Enable Banking',
    accent: '#1d4ed8',
  });
  await R.subtitle(
    'E-mail n° 2 : le Control Panel Enable Banking vous demande de vous connecter\n' +
    'via un second lien envoyé par mail.',
    5200,
  );

  await showVisualCard(page, R, {
    badge: 'Enable Banking — Authentification forte n° 1 sur 2',
    title: 'Associer un compte dans Enable Banking (« Link accounts »)',
    lines: [
      'Dans le menu <strong>Applications</strong>, cliquez sur <strong>Link accounts</strong>.',
      'Sélectionnez votre banque et validez la <strong>première authentification forte</strong> (appli bancaire / SMS). Cela active votre application.',
    ],
    actionLabel: 'Application activée ✓',
    accent: '#1d4ed8',
  });
  await R.subtitle(
    'Authentification forte n° 1 : sur Enable Banking, cliquez sur « Link accounts »\n' +
    'et validez votre banque pour activer l\'application.',
    5800,
  );
  await hideVisualCard(page);

  // Passage à l'étape 3 (application active)
  ebState.appActive = true;
  const verifyBtn = page.locator('button:has-text("Vérifier l\'activation")').first();
  if (await verifyBtn.isVisible().catch(() => false)) {
    await R.moveTo(verifyBtn);
    await R.highlight(verifyBtn);
    await R.clickOn(verifyBtn);
    await R.clearHighlights();
    await R.pause(500);
  } else {
    await page.reload({ waitUntil: 'domcontentloaded' });
    await R.reinject();
  }

  // ── 4. Étape 3 : Consentement dans MFB, 2e auth forte & certificat 8443 ────
  console.log('▶ [Étape 4] Étape 3 — 2e auth forte & certificat local HTTPS');
  const bankSelect = page.locator('select').last();
  if (await bankSelect.isVisible().catch(() => false)) {
    await R.moveTo(bankSelect);
    await R.highlight(bankSelect);
    await R.subtitle(
      'De retour dans MyFamilyBudget, la liste des banques est débloquée.\n' +
      'Choisissez votre banque et lancez la connexion.',
      5000,
    );
    await R.clearHighlights();
  }

  await showVisualCard(page, R, {
    badge: 'Votre banque — Authentification forte n° 2 sur 2',
    title: 'Autoriser MyFamilyBudget à lire vos transactions',
    lines: [
      'Votre banque vous demande une <strong>seconde authentification forte</strong> pour délivrer le consentement DSP2 à MyFamilyBudget (valable 90 jours).',
      'Cette autorisation est en lecture seule : aucun virement n\'est possible.',
    ],
    actionLabel: 'Valider le consentement bancaire',
  });
  await R.subtitle(
    'Authentification forte n° 2 : validez l\'autorisation côté banque\n' +
    'pour que MyFamilyBudget puisse recevoir vos opérations.',
    5500,
  );

  await showVisualCard(page, R, {
    badge: 'Dernière étape — Avertissement navigateur normal (100 % local)',
    title: '⚠️ « Votre connexion n\'est pas privée » (https://localhost:8443)',
    lines: [
      'Au retour de la banque, le navigateur affiche un avertissement car MyFamilyBudget utilise un <strong>certificat local non signé</strong> sur <code>https://localhost:8443</code>.',
      '<strong>C\'est tout à fait normal :</strong> vos données ne quittent pas votre ordinateur. Cliquez sur <em>Paramètres avancés</em> puis <em>Continuer vers localhost</em>.',
    ],
    actionLabel: 'Paramètres avancés → Continuer vers localhost (100 % local)',
    accent: '#b45309',
    dark: true,
  });
  await R.subtitle(
    'Important : acceptez le certificat local non signé sur https://localhost:8443.\n' +
    'C\'est normal : tout reste bien en local sur votre ordinateur.',
    6500,
  );
  await hideVisualCard(page);

  // État final connecté
  ebState.connected = true;
  await page.goto(`${R.baseUrl}/settings.html?tab=bankConnection&bankConnected=true`, { waitUntil: 'domcontentloaded' });
  await R.reinject();
  await R.pause(800);

  await R.subtitle(
    'Après 2 secondes de confirmation, vous êtes redirigé ici :\n' +
    'votre compte bancaire est connecté et prêt pour la synchronisation !',
    5500,
  );

  // ── 5. Synchronisation dans Import ─────────────────────────────────────────
  console.log('▶ [Étape 5] Synchronisation dans import.html');
  const importLink = page.locator('a[href="import.html"]').first();
  if (await importLink.isVisible().catch(() => false)) {
    await R.moveTo(importLink);
    await R.clickOn(importLink);
    await page.waitForLoadState('domcontentloaded');
    await R.reinject();
    await R.pause(600);
  } else {
    await R.navigate('import.html');
  }

  await R.subtitle(
    'Dans l\'onglet Import, vos transactions peuvent désormais être synchronisées\n' +
    'automatiquement sans avoir à télécharger de fichier CSV.',
    5500,
  );
  await R.pause(1200);
}

(async () => {
  console.log('⏺  Vidéo 2.0 — Connecter sa banque automatiquement (Enable Banking)');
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
    await finalizeVideo(context, page, 'video-20-connexion-bancaire.webm', OUTPUT_DIR);
    await browser.close();
  }
})();
