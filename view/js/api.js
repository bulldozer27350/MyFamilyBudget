/**
 * Façade API (Pattern Strangler Fig)
 *
 * Point d'entrée asynchrone unique des composants React vers les règles métier et le
 * stockage. Toutes les méthodes retournent une Promise : le jour où le traitement passera
 * sur un back-end Java Spring Boot, seule l'implémentation interne changera (fetch),
 * pas les composants.
 *
 * Fonctionnalités déjà migrées : Vue d'ensemble, Trésorerie, Patrimoine, Retraite, Impôts, Paramètres, Import Bancaire.
 */
(function (exports) {
  'use strict';

  function app() {
    return typeof window !== 'undefined' ? window.BudgetApp || exports : exports;
  }

  /**
   * À appeler une fois qu'une écriture (POST / DELETE) est acceptée par le back-end.
   *
   * Les vues qui relisent le back-end s'abonnent au store local, qui les notifie AVANT que la
   * requête d'écriture n'ait abouti : elles relisent alors l'ancien état du serveur (ligne
   * ajoutée absente, ligne supprimée encore présente) jusqu'au prochain rechargement de la page.
   * Cette seconde notification, émise une fois le serveur à jour, déclenche la relecture utile.
   */
  function notifyServerSynced() {
    try {
      const store = app().BudgetStore;
      if (store && typeof store.notifyRemoteChange === 'function') store.notifyRemoteChange();
    } catch (e) {
      console.warn('notifyServerSynced', e);
    }
  }

  /**
   * Adresse et port du serveur Back-end
   */
  const API_BASE_URL = typeof window !== 'undefined'
    ? (window.API_BASE_URL || '/api/v1')
    : (typeof process !== 'undefined' && process?.env?.BACKEND_URL ? process.env.BACKEND_URL : '/api/v1');

  async function safeFetch(url, options = {}, timeoutMs = 5000) {
    if (typeof fetch === 'undefined') return null;
    try {
      let controller = null;
      let timer = null;
      if (typeof AbortController !== 'undefined') {
        controller = new AbortController();
        timer = setTimeout(() => controller.abort(), timeoutMs);
      }
      const res = await fetch(url, {
        ...options,
        signal: controller ? controller.signal : undefined
      });
      if (timer) clearTimeout(timer);
      return res;
    } catch (e) {
      return null;
    }
  }

  /**
   * Indique si le fallback silencieux vers le service JS local (service-metier.js /
   * localStorage) doit être désactivé. Piloté par window.DISABLE_JS_FALLBACK,
   * réglable dans config.js, pour lever toute ambiguïté sur l'origine réelle
   * (backend Spring Boot / H2 vs. store JS local) des données affichées.
   */
  function isJsFallbackDisabled() {
    return typeof window !== 'undefined' && window.DISABLE_JS_FALLBACK === true;
  }

  /**
   * Factorise le pattern « tenter le backend, sinon retomber sur le service JS local ».
   * @param {string} path Chemin relatif à API_BASE_URL (ex: '/overview')
   * @param {Function} fallbackFn Fonction synchrone retournant les données du service JS local
   * @param {string} [query] Query string éventuelle (ex: '?useConstantEuros=true')
   * @param {Function} [onBackend] Appelée avec le JSON quand c'est bien le serveur qui a répondu
   * @returns {Promise<Object>}
   */
  async function fetchJsonOrFallback(path, fallbackFn, query = '', onBackend = null) {
    if (typeof fetch !== 'undefined') {
      try {
        const res = await fetch(API_BASE_URL + path + query);
        if (res.ok) {
          const json = await res.json();
          if (onBackend) onBackend(json);
          return json;
        }
        if (isJsFallbackDisabled()) {
          throw new Error('Backend a répondu ' + res.status + ' pour ' + path);
        }
      } catch (e) {
        if (isJsFallbackDisabled()) {
          console.error('[DISABLE_JS_FALLBACK] Échec de ' + path + ', fallback JS désactivé.', e);
          throw e;
        }
      }
    } else if (isJsFallbackDisabled()) {
      throw new Error("fetch indisponible et fallback JS désactivé pour " + path);
    }
    return Promise.resolve(fallbackFn());
  }

  /**
   * Appel d'une fonctionnalité qui n'existe que côté serveur (pas de service JS local de repli) :
   * renvoie le JSON de la réponse, ou null si le back-end est injoignable ou répond une erreur.
   * L'appelant décide alors quoi afficher à la place.
   * @param {string} path Chemin relatif à API_BASE_URL
   * @param {RequestInit} [options]
   * @param {number} [timeoutMs]
   * @returns {Promise<Object|null>}
   */
  async function fetchJsonOrNull(path, options = {}, timeoutMs = 5000) {
    const res = await safeFetch(API_BASE_URL + path, options, timeoutMs);
    if (!res || !res.ok) return null;
    try {
      return await res.json();
    } catch (e) {
      return null;
    }
  }

  /**
   * Pousse une mutation d'Impôts vers le back-end (PUT /impots), avec mise en
   * file d'attente SyncStatus en cas d'échec (perte réseau, back-end indisponible…).
   * Le back-end (ImpotsServiceImpl#saveImpotsConfig) ne remplace que les clés
   * présentes dans le payload : on peut donc envoyer une seule liste, ou une
   * action ciblée ("updateSettings" / "resetDefaultTaxBrackets"), sans affecter
   * le reste de la configuration fiscale.
   * @param {Object} payload Corps de la requête PUT /impots
   * @param {string} description Libellé affiché en cas de mise en file d'attente
   * @returns {Promise<void>}
   */
  async function syncImpotsToBackend(payload, description) {
    if (typeof fetch === 'undefined') return;
    const url = API_BASE_URL + '/impots';
    try {
      const res = await fetch(url, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
      });
      if (!res.ok) throw new Error('HTTP ' + res.status);
    } catch (e) {
      if (app().SyncStatus) {
        app().SyncStatus.enqueue({
          tier: 'auto',
          method: 'PUT',
          url,
          body: payload,
          description
        });
      }
    }
  }

  const BudgetApi = {
    /**
     * État de disponibilité d'une mise à jour pour la distribution portable (voir
     * UpdateCheckController, back/bootstrap). Renvoie null en profil Docker (endpoint absent,
     * 404) ou si le serveur est injoignable : l'appelant doit alors simplement ne rien afficher.
     * @returns {Promise<Object|null>}
     */
    async getUpdateStatus() {
      return fetchJsonOrNull('/update-check');
    },

    /**
     * Déclenche la sauvegarde de précaution de la base (BACKUP TO côté H2, voir
     * PreUpdateBackupService) avant d'ouvrir le lien de téléchargement de la mise à jour.
     * @returns {Promise<{success: boolean, backupPath?: string}|null>} null si injoignable
     */
    async backupBeforeUpdate() {
      return fetchJsonOrNull('/update-check/backup', { method: 'POST' });
    },

    /**
     * Vue d'ensemble : KPIs, projections (trésorerie, patrimoine) et jauges FIRE.
     * @param {{useConstantEuros?: boolean}} [options]
     * @returns {Promise<Object>} modèle de lecture de la Vue d'ensemble
     */
    async getVueDensemble(options) {
      return fetchJsonOrFallback('/overview', () => app().OverviewService.buildOverview(options), '',
        model => { if (!isJsFallbackDisabled()) app().BudgetStore?.rememberRetainedBalance?.(model); });
    },

    /**
     * S'abonne aux changements des données de la Vue d'ensemble (autre onglet, import…).
     * Sera remplacé par du polling ou du websocket côté back-end.
     * @returns {Function} fonction de désabonnement
     */
    onVueDensembleChanged(listener) {
      return app().OverviewService.subscribeOverview(listener);
    },

    /**
     * Trésorerie : revenus, charges, dépenses ponctuelles, primes et courbe simplifiée.
     * @param {{useConstantEuros?: boolean}} [options]
     * @returns {Promise<Object>} modèle de lecture de l'onglet Trésorerie
     */
    async getTresorerie(options) {
      const query = options?.useConstantEuros ? '?useConstantEuros=true' : '';
      return fetchJsonOrFallback('/tresorerie', () => app().TresorerieService.buildTresorerie(options), query);
    },

    /**
     * Met à jour une cellule d'une ligne de Trésorerie.
     * @returns {Promise<void>}
     */
    async updateTresorerieLigne(listKey, id, field, value) {
      const p = Promise.resolve(app().TresorerieService.updateTresorerieLigne(listKey, id, field, value));
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/tresorerie/' + encodeURIComponent(listKey) + '/' + encodeURIComponent(id);
        const body = { field, value };
        try {
          const res = await fetch(url, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
          });
          if (res.status >= 400 && res.status < 500) {
            console.warn('[BudgetApi] Requête rejetée par le serveur (HTTP ' + res.status + '), non mise en file d\'attente :', url, body);
          } else if (!res.ok) {
            throw new Error('HTTP ' + res.status);
          } else {
            notifyServerSynced();
          }
        } catch (e) {
          if (app().SyncStatus) {
            app().SyncStatus.enqueue({
              tier: 'auto',
              method: 'PUT',
              url,
              body,
              description: 'Trésorerie (' + listKey + ') — modification de "' + field + '"'
            });
          }
        }
      }
      return p;
    },

    /**
     * Ajoute une ligne vide du type demandé (incomes, charges, oneoff, variableIncomes, variableOverrides).
     * @returns {Promise<void>}
     */
    async addTresorerieLigne(listKey, options) {
      const p = Promise.resolve(app().TresorerieService.addTresorerieLigne(listKey, options));
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/tresorerie/' + encodeURIComponent(listKey);
        const body = options || {};
        try {
          const res = await fetch(url, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
          });
          if (!res.ok) throw new Error('HTTP ' + res.status);
          notifyServerSynced();
        } catch (e) {
          if (app().SyncStatus) {
            app().SyncStatus.enqueue({
              tier: 'auto',
              method: 'POST',
              url,
              body,
              description: 'Trésorerie (' + listKey + ') — ajout d\'une ligne'
            });
          }
        }
      }
      return p;
    },

    /**
     * Supprime une ligne de Trésorerie.
     * @returns {Promise<void>}
     */
    async removeTresorerieLigne(listKey, id) {
      const p = Promise.resolve(app().TresorerieService.removeTresorerieLigne(listKey, id));
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/tresorerie/' + encodeURIComponent(listKey) + '/' + encodeURIComponent(id);
        try {
          const res = await fetch(url, { method: 'DELETE' });
          if (!res.ok) throw new Error('HTTP ' + res.status);
          notifyServerSynced();
        } catch (e) {
          if (app().SyncStatus) {
            app().SyncStatus.enqueue({
              tier: 'auto',
              method: 'DELETE',
              url,
              description: 'Trésorerie (' + listKey + ') — suppression d\'une ligne'
            });
          }
        }
      }
      return p;
    },

    /**
     * Applique une suggestion d'ajustement du montant mensuel (dérive budget vs réel).
     * @returns {Promise<void>}
     */
    async applyTresorerieAjustement(lineId, kind, newMonthly) {
      const p = Promise.resolve(app().TresorerieService.applyTresorerieAjustement(lineId, kind, newMonthly));
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/tresorerie/adjust';
        const body = { lineId, kind, newMonthly };
        try {
          const res = await fetch(url, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
          });
          if (!res.ok) throw new Error('HTTP ' + res.status);
          notifyServerSynced();
        } catch (e) {
          if (app().SyncStatus) {
            app().SyncStatus.enqueue({
              tier: 'auto',
              method: 'POST',
              url,
              body,
              description: 'Trésorerie — application d\'un ajustement de dérive'
            });
          }
        }
      }
      return p;
    },

    /**
     * S'abonne aux changements des données de Trésorerie (saisie, autre onglet, import…).
     * Sera remplacé par du polling ou du websocket côté back-end.
     * @returns {Function} fonction de désabonnement
     */
    onTresorerieChanged(listener) {
      return app().TresorerieService.subscribeTresorerie(listener);
    },

    /**
     * Patrimoine : placements, transferts, crédits, immobilier et courbe 3 scénarios.
     * @param {{useConstantEuros?: boolean}} [options]
     * @returns {Promise<Object>} modèle de lecture de l'onglet Patrimoine
     */
    async getPatrimoine(options) {
      const query = options?.useConstantEuros ? '?useConstantEuros=true' : '';
      return fetchJsonOrFallback('/patrimoine', () => app().PatrimoineService.buildPatrimoine(options), query);
    },

    /**
     * Crée une ligne Patrimoine non persistée (brouillon du tiroir Placement).
     * @returns {Promise<Object>}
     */
    async createPatrimoineLigne(listKey) {
      return Promise.resolve(app().PatrimoineService.createPatrimoineLigne(listKey));
    },

    /**
     * Met à jour une cellule d'une ligne de Patrimoine.
     *
     * @param {Object} [currentRow] La ligne telle que connue par la vue appelante (dernier
     *   GET /patrimoine reçu), utilisée comme filet de sécurité pour reconstituer le corps de
     *   la requête POST (remplacement complet de la ligne) si la ligne est absente du cache
     *   local `BudgetStore`. Voir la note ci-dessous : sans ce filet, une ligne connue du
     *   serveur mais jamais chargée dans ce cache local (import externe, autre appareil,
     *   navigation privée...) provoquait un no-op totalement silencieux.
     * @returns {Promise<void>}
     */
    async updatePatrimoineLigne(listKey, id, field, value, currentRow) {
      // Snapshot de la ligne AVANT modification locale : sert de référence pour
      // détecter, au moment d'un rejeu ultérieur (voir sync-status.js), si un
      // autre appareil a modifié cette même ligne pendant la coupure réseau.
      let beforeSnapshot = null;
      try {
        const beforeList = app().BudgetStore.getData()[listKey] || [];
        const beforeRow = beforeList.find(r => r.id === id);
        if (beforeRow) beforeSnapshot = JSON.parse(JSON.stringify(beforeRow));
        else if (currentRow) beforeSnapshot = JSON.parse(JSON.stringify(currentRow));
      } catch (e) {}

      await app().PatrimoineService.updatePatrimoineLigne(listKey, id, field, value);
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/patrimoine/' + encodeURIComponent(listKey);
        // IMPORTANT : `BudgetStore` (localStorage) est un cache JS local hérité de
        // l'implémentation pré-back-end (voir l'en-tête du fichier) : il n'est jamais
        // réhydraté depuis le serveur. Une ligne existante côté serveur mais jamais chargée
        // dans ce cache (import externe, autre appareil, onglet de navigation privée...) y
        // est absente. Sans filet de sécurité, `list.find(...)` renvoie alors `undefined`,
        // le `if (row)` échoue silencieusement, et AUCUNE requête n'est envoyée : la
        // modification est perdue sans erreur ni mise en file d'attente. On se rabat donc sur
        // `currentRow` (la ligne telle que connue par la vue depuis le dernier GET) pour
        // reconstituer une ligne complète et fiable à poster.
        const buildRow = () => {
          const list = app().BudgetStore.getData()[listKey] || [];
          const cached = list.find(r => r.id === id);
          if (cached) return cached;
          if (currentRow) return { ...currentRow, [field]: value };
          return null;
        };
        try {
          const row = buildRow();
          if (row) {
            const res = await fetch(url, {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify(row)
            });
            if (!res.ok) throw new Error('HTTP ' + res.status);
            notifyServerSynced();
          } else {
            console.warn('updatePatrimoineLigne: ligne introuvable (cache local et currentRow absents), synchronisation ignorée pour', listKey, id);
          }
        } catch (e) {
          console.error("Failed to sync updated patrimoine line to backend", e);
          // Remplacement complet de la ligne (pas juste le champ modifié) : mise en
          // file "à valider", jamais rejouée automatiquement. Voir la note sur le
          // niveau de risque des écritures dans sync-status.js.
          const row = buildRow();
          if (row && app().SyncStatus) {
            app().SyncStatus.enqueue({
              tier: 'validate',
              method: 'POST',
              url,
              body: row,
              description: 'Patrimoine (' + listKey + ') — modification de "' + field + '"',
              driftCheckUrl: API_BASE_URL + '/patrimoine',
              beforeSnapshot,
              driftListKey: listKey,
              driftEntityId: id
            });
          }
        }
      }
    },

    /**
     * Ajoute une ligne (placements, transfers, loans, realEstate).
     * Si `row` est fourni, il est persisté tel quel (création depuis le tiroir).
     * @returns {Promise<void>}
     */
    async addPatrimoineLigne(listKey, row) {
      await app().PatrimoineService.addPatrimoineLigne(listKey, row);
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/patrimoine/' + encodeURIComponent(listKey);
        let targetRow = row;
        try {
          if (!targetRow) {
            const list = app().BudgetStore.getData()[listKey] || [];
            targetRow = list[list.length - 1];
          }
          if (targetRow) {
            const res = await fetch(url, {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify(targetRow)
            });
            if (!res.ok) throw new Error('HTTP ' + res.status);
            notifyServerSynced();
          }
        } catch (e) {
          console.error("Failed to sync new patrimoine line to backend", e);
          if (targetRow && app().SyncStatus) {
            app().SyncStatus.enqueue({
              tier: 'auto',
              method: 'POST',
              url,
              body: targetRow,
              description: 'Patrimoine (' + listKey + ') — ajout d\'une ligne'
            });
          }
        }
      }
    },

    /**
     * Supprime une ligne de Patrimoine.
     * @returns {Promise<void>}
     */
    async removePatrimoineLigne(listKey, id) {
      await app().PatrimoineService.removePatrimoineLigne(listKey, id);
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/patrimoine/' + encodeURIComponent(listKey) + '/' + encodeURIComponent(id);
        try {
          const res = await fetch(url, { method: 'DELETE' });
          if (!res.ok) throw new Error('HTTP ' + res.status);
          notifyServerSynced();
        } catch (e) {
          console.error("Failed to sync deleted patrimoine line to backend", e);
          if (app().SyncStatus) {
            app().SyncStatus.enqueue({
              tier: 'auto',
              method: 'DELETE',
              url,
              description: 'Patrimoine (' + listKey + ') — suppression d\'une ligne'
            });
          }
        }
      }
    },

    /**
     * S'abonne aux changements des données de Patrimoine (saisie, autre onglet, import…).
     * Sera remplacé par du polling ou du websocket côté back-end.
     * @returns {Function} fonction de désabonnement
     */
    onPatrimoineChanged(listener) {
      return app().PatrimoineService.subscribePatrimoine(listener);
    },

    /**
     * Ajoute une valeur réelle constatée à l'historique d'un placement/compte (fenêtre dédiée
     * "Historique" de l'onglet Patrimoine). Le serveur génère l'identifiant de la ligne créée
     * (contrairement aux autres listes Patrimoine où l'id est généré côté client) : on attend
     * donc sa réponse avant d'insérer la ligne en local, pour rester avec un seul id valable
     * des deux côtés. Si le back-end est injoignable, on retombe sur une création 100% locale
     * (id généré côté client) pour ne pas bloquer la saisie hors-ligne — cette ligne sera à
     * resaisir manuellement une fois la connexion revenue, comme pour toute perte réseau
     * pendant une saisie non encore mise en file d'attente.
     * @param {string} placementId
     * @param {{date?:string, value?:number, notes?:string}} [entry]
     * @returns {Promise<Object>} la ligne d'historique créée
     */
    async addPlacementHistoryEntry(placementId, entry) {
      const draft = entry || app().PatrimoineService.newPlacementHistoryEntry();
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/patrimoine/placements/' + encodeURIComponent(placementId) + '/historique';
        try {
          const res = await fetch(url, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ date: draft.date, value: draft.value, notes: draft.notes })
          });
          if (!res.ok) throw new Error('HTTP ' + res.status);
          const saved = await res.json();
          return app().PatrimoineService.addPlacementHistoryEntry(placementId, saved);
        } catch (e) {
          console.error("Failed to sync new placement history entry to backend, saving locally only", e);
        }
      }
      return app().PatrimoineService.addPlacementHistoryEntry(placementId, draft);
    },

    /**
     * Met à jour une cellule d'une ligne d'historique d'un placement.
     * @returns {Promise<void>}
     */
    async updatePlacementHistoryEntry(placementId, entryId, field, value) {
      app().PatrimoineService.updatePlacementHistoryEntry(placementId, entryId, field, value);
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/patrimoine/placements/' + encodeURIComponent(placementId) + '/historique/' + encodeURIComponent(entryId);
        try {
          const res = await fetch(url, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ [field]: value })
          });
          if (!res.ok) throw new Error('HTTP ' + res.status);
        } catch (e) {
          console.error("Failed to sync updated placement history entry to backend", e);
          if (app().SyncStatus) {
            app().SyncStatus.enqueue({
              tier: 'auto',
              method: 'PUT',
              url,
              body: { [field]: value },
              description: 'Historique du placement — modification de "' + field + '"'
            });
          }
        }
      }
    },

    /**
     * Supprime une ligne d'historique d'un placement.
     * @returns {Promise<void>}
     */
    async removePlacementHistoryEntry(placementId, entryId) {
      app().PatrimoineService.removePlacementHistoryEntry(placementId, entryId);
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/patrimoine/placements/' + encodeURIComponent(placementId) + '/historique/' + encodeURIComponent(entryId);
        try {
          const res = await fetch(url, { method: 'DELETE' });
          if (!res.ok) throw new Error('HTTP ' + res.status);
        } catch (e) {
          console.error("Failed to sync deleted placement history entry to backend", e);
          if (app().SyncStatus) {
            app().SyncStatus.enqueue({
              tier: 'auto',
              method: 'DELETE',
              url,
              description: "Historique du placement — suppression d'une ligne"
            });
          }
        }
      }
    },

    /**
     * Chronologie (réel + 3 projections) d'un placement, pour la fenêtre dédiée "Historique".
     * Le paramètre useConstantEuros doit refléter le même réglage global que la vue
     * principale (toggle "Euros constants" de app-layout.js) : les 3 projections sont
     * déflatées en conséquence, les valeurs réelles saisies restent affichées telles quelles.
     * @param {string} placementId
     * @param {{useConstantEuros?: boolean}} [options]
     * @returns {Promise<Object|null>}
     */
    async getPlacementEvolution(placementId, options) {
      const query = options?.useConstantEuros ? '?useConstantEuros=true' : '';
      return fetchJsonOrFallback(
        '/patrimoine/placements/' + encodeURIComponent(placementId) + '/evolution',
        () => app().PatrimoineService.buildPlacementEvolution(placementId, options),
        query
      );
    },

    /**
     * Récupère les données de retraite
     * Tente d'abord le backend (source de vérité partagée entre appareils), puis
     * retombe sur le service JS local (localStorage) en cas d'échec, conformément
     * au pattern « Strangler Fig » déjà appliqué aux autres onglets migrés.
     * @returns {Promise<Object>} Données de retraite avec les projections calculées
     */
    async getRetraiteData() {
      return fetchJsonOrFallback('/retraite', () => {
        const getRetraiteDataFn = exports.getRetraiteDataFromService || window.BudgetApp?.getRetraiteDataFromService;
        return getRetraiteDataFn ? getRetraiteDataFn() : {};
      });
    },

    async getRetraite() {
      return this.getRetraiteData();
    },

    /**
     * Sauvegarde les données de retraite.
     * Sauvegarde d'abord dans le service JS local (localStorage, pour une réactivité
     * immédiate), puis synchronise vers le backend afin que les autres appareils
     * (ex. mobile via Tailscale) voient les mêmes données.
     * @param {Object} retirementData - Données de retraite à sauvegarder
     * @returns {Promise<void>}
     */
    async saveRetraiteData(retirementData) {
      // Snapshot AVANT sauvegarde locale, pour référence en cas de rejeu ultérieur.
      // Note : /retraite renvoie aussi des projections calculées (âge, simulations)
      // qui peuvent varier avec la date du jour même sans changement des paramètres
      // saisis. Si la reconnexion survient plusieurs jours après la coupure, cela
      // peut déclencher un faux positif de dérive (à affiner en Phase 3 si gênant,
      // en ne comparant que les champs réellement saisis par l'utilisateur).
      let beforeSnapshot = null;
      try {
        const getRetraiteDataFn = exports.getRetraiteDataFromService || window.BudgetApp?.getRetraiteDataFromService;
        beforeSnapshot = getRetraiteDataFn ? JSON.parse(JSON.stringify(getRetraiteDataFn())) : null;
      } catch (e) {}

      const saveRetraiteDataFn = exports.saveRetraiteDataToService || window.BudgetApp?.saveRetraiteDataToService;
      const localSave = saveRetraiteDataFn ? Promise.resolve(saveRetraiteDataFn(retirementData)) : Promise.resolve();
      await localSave;
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/retraite';
        try {
          const res = await fetch(url, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(retirementData)
          });
          if (!res.ok) throw new Error('HTTP ' + res.status);
        } catch (e) {
          console.error("Failed to sync retirement data to backend", e);
          // Remplacement complet de l'objet retraite : mise en file "à valider",
          // jamais rejouée automatiquement (voir sync-status.js).
          if (app().SyncStatus) {
            app().SyncStatus.enqueue({
              tier: 'validate',
              method: 'PUT',
              url,
              body: retirementData,
              description: 'Retraite — mise à jour des paramètres et hypothèses',
              driftCheckUrl: url,
              beforeSnapshot
            });
          }
        }
      }
    },

    async saveRetraite(retirementData) {
      return this.saveRetraiteData(retirementData);
    },

    /**
     * Impôts : foyer fiscal, barème progressif, simulateur PAS et ajustements réels.
     *
     * Applique la règle « le backend prime » (cf. getRetraiteData) pour les 4 listes
     * fiscales : sans ça, taxChildren (et les tranches / ajustements) ne vivaient que
     * dans le localStorage de l'appareil visité, d'où des écarts entre PC, navigation
     * privée et mobile (ex. KPI "+10% (3 enfants)" incohérent selon l'appareil). Un
     * Ctrl+Shift+R ne change rien à ça puisqu'il ne vide que le cache HTTP, pas le
     * localStorage. On ne touche pas à `settings`, renvoyé partiel par le back-end
     * (uniquement les champs utiles à l'onglet Impôts) — l'objet local complet reste
     * la source de vérité pour l'onglet Paramètres.
     * @returns {Promise<Object>} modèle de lecture de l'onglet Impôts
     */
    async getImpots() {
      const result = await fetchJsonOrFallback('/impots', () => app().ImpotsService.buildImpots());
      if (result) {
        // IMPORTANT : onImpotsChanged() (voir plus bas) écoute BudgetStore dans son
        // ensemble (subscribeImpots = BudgetStore.subscribe) et ImpotsView rappelle
        // getImpots() à chaque notification reçue. Sans la garde ci-dessous,
        // BudgetStore.update() notifie systématiquement (même à valeur inchangée),
        // ce qui redéclenche aussitôt un nouvel appel à getImpots() -> nouveaux
        // BudgetStore.update() -> nouvelle notification -> ... : boucle infinie qui
        // sature le CPU/mémoire du navigateur et matraque le backend de requêtes
        // (observé le 08/09 : lenteurs extrêmes, appli inutilisable). On ne met donc
        // à jour le store, et donc on ne notifie, que pour les listes réellement
        // différentes de ce qui y est déjà.
        const store = app().BudgetStore;
        const current = store.getData();
        const IMPOTS_KEYS = ['taxChildren', 'taxBrackets', 'taxRateOverrides', 'taxActualOverrides'];
        IMPOTS_KEYS.forEach(function (key) {
          const next = result[key] || [];
          if (JSON.stringify(current[key]) !== JSON.stringify(next)) {
            store.update(key, () => next);
          }
        });
      }
      return result;
    },

    /**
     * Met à jour une cellule d'une ligne d'Impôts.
     * @returns {Promise<void>}
     */
    async updateImpotsLigne(listKey, id, field, value) {
      app().ImpotsService.updateImpotsLigne(listKey, id, field, value);
      const list = app().BudgetStore.getData()[listKey] || [];
      await syncImpotsToBackend(
        { [listKey]: list },
        'Impôts (' + listKey + ') — modification de "' + field + '"'
      );
    },

    /**
     * Ajoute une ligne d'Impôts.
     * @returns {Promise<void>}
     */
    async addImpotsLigne(listKey, rowFactory) {
      app().ImpotsService.addImpotsLigne(listKey, rowFactory);
      const list = app().BudgetStore.getData()[listKey] || [];
      await syncImpotsToBackend(
        { [listKey]: list },
        'Impôts (' + listKey + ') — ajout d\'une ligne'
      );
    },

    /**
     * Supprime une ligne d'Impôts.
     * @returns {Promise<void>}
     */
    async removeImpotsLigne(listKey, id) {
      app().ImpotsService.removeImpotsLigne(listKey, id);
      const list = app().BudgetStore.getData()[listKey] || [];
      await syncImpotsToBackend(
        { [listKey]: list },
        'Impôts (' + listKey + ') — suppression d\'une ligne'
      );
    },

    /**
     * Met à jour les settings globaux liés aux impôts.
     * @returns {Promise<void>}
     */
    async updateImpotsSettings(field, value) {
      app().ImpotsService.updateImpotsSettings(field, value);
      await syncImpotsToBackend(
        { action: 'updateSettings', field, value },
        'Impôts — paramètre "' + field + '"'
      );
    },

    /**
     * Réinitialise les tranches au barème standard.
     * @returns {Promise<void>}
     */
    async resetDefaultTaxBrackets() {
      app().ImpotsService.resetDefaultTaxBrackets();
      await syncImpotsToBackend(
        { action: 'resetDefaultTaxBrackets' },
        'Impôts — réinitialisation du barème'
      );
    },

    /**
     * S'abonne aux changements des données d'Impôts (saisie, autre onglet, import…).
     * Sera remplacé par du polling ou du websocket côté back-end.
     * @returns {Function} fonction de désabonnement
     */
    onImpotsChanged(listener) {
      return app().ImpotsService.subscribeImpots(listener);
    },

    /**
     * Paramètres : settings généraux, date pivot, virement auto et catégories d'actifs.
     * @returns {Promise<Object>} modèle de lecture de l'onglet Paramètres
     */
    async getSettings() {
      return fetchJsonOrFallback('/settings', () => app().SettingsService.buildSettings());
    },

    /**
     * Met à jour un champ des settings.
     * @returns {Promise<void>}
     */
    async updateSettingsField(field, value) {
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/settings';
        const body = { field, value };
        try {
          const res = await fetch(url, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
          });
          if (res.status >= 400 && res.status < 500) {
            console.warn('[BudgetApi] Requête rejetée par le serveur (HTTP ' + res.status + '), non mise en file d\'attente :', url, body);
          } else if (!res.ok) {
            throw new Error('HTTP ' + res.status);
          }
        } catch (e) {
          console.error("Failed to update settings field on backend", e);
          if (app().SyncStatus) {
            app().SyncStatus.enqueue({
              tier: 'auto',
              method: 'PUT',
              url,
              body,
              description: 'Paramètres — modification de "' + field + '"'
            });
          }
        }
      }
      return Promise.resolve(app().SettingsService.updateSettingsField(field, value));
    },

    /**
     * Met à jour une cellule d'une catégorie d'actif.
     * @returns {Promise<void>}
     */
    async updateAssetCategory(id, field, value) {
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/settings';
        const body = { action: "updateAssetCategory", id, field, value };
        try {
          const res = await fetch(url, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
          });
          if (res.status >= 400 && res.status < 500) {
            console.warn('[BudgetApi] Requête rejetée par le serveur (HTTP ' + res.status + '), non mise en file d\'attente :', url, body);
          } else if (!res.ok) {
            throw new Error('HTTP ' + res.status);
          }
        } catch (e) {
          console.error("Failed to update asset category on backend", e);
          if (app().SyncStatus) {
            app().SyncStatus.enqueue({
              tier: 'auto',
              method: 'PUT',
              url,
              body,
              description: 'Paramètres — modification d\'une catégorie d\'actif'
            });
          }
        }
      }
      return Promise.resolve(app().SettingsService.updateAssetCategory(id, field, value));
    },

    /**
     * Ajoute une nouvelle catégorie d'actif.
     * @returns {Promise<void>}
     */
    async addAssetCategory(row) {
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/settings';
        const body = { action: "addAssetCategory", row };
        try {
          const res = await fetch(url, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
          });
          if (res.status >= 400 && res.status < 500) {
            console.warn('[BudgetApi] Requête rejetée par le serveur (HTTP ' + res.status + '), non mise en file d\'attente :', url, body);
          } else if (!res.ok) {
            throw new Error('HTTP ' + res.status);
          }
        } catch (e) {
          console.error("Failed to add asset category on backend", e);
          if (app().SyncStatus) {
            app().SyncStatus.enqueue({
              tier: 'auto',
              method: 'PUT',
              url,
              body,
              description: 'Paramètres — ajout d\'une catégorie d\'actif'
            });
          }
        }
      }
      return Promise.resolve(app().SettingsService.addAssetCategory(row));
    },

    /**
     * Supprime une catégorie d'actif.
     * @returns {Promise<void>}
     */
    async removeAssetCategory(id) {
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/settings';
        const body = { action: "removeAssetCategory", id };
        try {
          const res = await fetch(url, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
          });
          if (res.status >= 400 && res.status < 500) {
            console.warn('[BudgetApi] Requête rejetée par le serveur (HTTP ' + res.status + '), non mise en file d\'attente :', url, body);
          } else if (!res.ok) {
            throw new Error('HTTP ' + res.status);
          }
        } catch (e) {
          console.error("Failed to remove asset category on backend", e);
          if (app().SyncStatus) {
            app().SyncStatus.enqueue({
              tier: 'auto',
              method: 'PUT',
              url,
              body,
              description: 'Paramètres — suppression d\'une catégorie d\'actif'
            });
          }
        }
      }
      return Promise.resolve(app().SettingsService.removeAssetCategory(id));
    },

    /**
     * S'abonne aux changements des données de Paramètres (saisie, autre onglet, import…).
     * Sera remplacé par du polling ou du websocket côté back-end.
     * @returns {Function} fonction de désabonnement
     */
    onSettingsChanged(listener) {
      return app().SettingsService.subscribeSettings(listener);
    },

    /**
     * Comptes courants (CPT-01 à CPT-05,
     * back/doc/architecture/35-backlog-comptes-courants-multiples.md). Fonctionnalité backend
     * uniquement : le concept de compte courant n'existe pas dans le modèle JS local
     * (service-metier.js) — aucun repli local possible, un échec renvoie null/false à l'appelant
     * plutôt que de simuler silencieusement un succès.
     */

    /**
     * Liste les comptes courants (actifs et clos).
     * @returns {Promise<Array<{id:string, label:string, status:'ACTIF'|'CLOS'}>|null>} null si le backend est injoignable
     */
    async getAccounts() {
      return fetchJsonOrNull('/accounts');
    },

    /**
     * Crée un nouveau compte courant actif.
     * @param {string} label
     * @returns {Promise<{id:string, label:string, status:'ACTIF'|'CLOS'}|null>} le compte créé, ou null en cas d'échec (réseau, ou 400 si le libellé est absent/vide)
     */
    async createAccount(label) {
      return fetchJsonOrNull('/accounts', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ label })
      });
    },

    /**
     * Renomme un compte courant existant.
     * @param {string} accountId
     * @param {string} label
     * @returns {Promise<boolean>} true si le renommage a abouti (200), false sinon (400/404/réseau)
     */
    async renameAccount(accountId, label) {
      const res = await safeFetch(API_BASE_URL + '/accounts/' + encodeURIComponent(accountId), {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ label })
      });
      return !!(res && res.ok);
    },

    /**
     * Clôture un compte courant : bloque l'import manuel et automatique (section 3.2 du
     * document 35), sans restreindre la catégorisation, la ventilation, la suppression ou le
     * commentaire des transactions déjà présentes. Un compte clos peut être rouvert.
     * @param {string} accountId
     * @returns {Promise<boolean>} true si la clôture a abouti (200), false sinon (404/réseau)
     */
    async closeAccount(accountId) {
      const res = await safeFetch(API_BASE_URL + '/accounts/' + encodeURIComponent(accountId) + '/close', {
        method: 'POST'
      });
      return !!(res && res.ok);
    },

    /**
     * Rouvre un compte clos (réactive l'import manuel et automatique) ; le mapping Enable Banking
     * éventuel est conservé tel quel, aucun reconsentement DSP2 n'est nécessaire.
     * @param {string} accountId
     * @returns {Promise<boolean>} true si la réouverture a abouti (200), false sinon (404/réseau)
     */
    async reopenAccount(accountId) {
      const res = await safeFetch(API_BASE_URL + '/accounts/' + encodeURIComponent(accountId) + '/reopen', {
        method: 'POST'
      });
      return !!(res && res.ok);
    },

    /**
     * CPT-20C (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.7) :
     * renseigne en une seule fois les 4 réglages de solde d'un compte (remplacement complet, jamais
     * de mise à jour partielle — un champ omis efface le réglage existant côté backend).
     * @param {string} accountId
     * @param {{initialBalance?:number|null, pivotDate?:string|null, pivotMode?:'auto'|'manual'|null, balanceAtPivotDate?:number|null}} settings
     * @returns {Promise<boolean>} true si la mise à jour a abouti (200), false sinon (404/réseau)
     */
    async updateAccountBalanceSettings(accountId, settings) {
      const res = await safeFetch(API_BASE_URL + '/accounts/' + encodeURIComponent(accountId) + '/balance-settings', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          initialBalance: settings?.initialBalance ?? null,
          pivotDate: settings?.pivotDate ?? null,
          pivotMode: settings?.pivotMode ?? null,
          balanceAtPivotDate: settings?.balanceAtPivotDate ?? null
        })
      });
      return !!(res && res.ok);
    },

    /**
     * CPT-11D (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.5) :
     * réaffecte une sélection d'opérations en attente vers un autre compte, actif ou clos
     * (action « Changer de compte cible »). Même principe que {@link getAccounts}/
     * {@link closeAccount} ci-dessus : aucun repli local (le concept de compte n'existe pas dans
     * `service-metier.js`), un échec renvoie `false` plutôt que de simuler silencieusement un
     * succès. Aucune détection de doublon relancée côté backend (CPT-11C), à la différence du
     * déplacement d'une transaction ({@link moveBankTransactions}, CPT-10).
     * @param {string[]} pendingOperationIds - Identifiants des opérations en attente à réaffecter
     * @param {string} targetAccountId - Compte de destination
     * @returns {Promise<boolean>} true si la réaffectation a abouti (200), false sinon (400/réseau)
     */
    async reassignPendingOperationAccount(pendingOperationIds, targetAccountId) {
      const res = await safeFetch(API_BASE_URL + '/pending-operations/reassign-account', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ pendingOperationIds, targetAccountId })
      });
      return !!(res && res.ok);
    },

    /**
     * Import Bancaire : mapping, catégories, règles et transactions.
     * @returns {Promise<Object>} modèle de lecture de l'onglet Import
     */
    async getBankImport() {
      return fetchJsonOrFallback('/bank-import', () => app().BankImportService.buildBankImport());
    },

    /**
     * Étape 4 — Liste paginée des transactions bancaires, filtrée par état de catégorisation et par les
     * 4 filtres de colonne (libellé, date, montant, catégorie), triée (sortBy/sortDir), le tout appliqué
     * avant la pagination : les résultats d'un filtre ou l'ordre d'un tri, quelle que soit la colonne visée,
     * ne sont jamais répartis sur plusieurs pages distinctes de celles que cet appel retourne lui-même.
     * Appelle GET /bank-import/transactions?page=&size=&categorized=&search=&dateFilter=&amountFilter=&categoryFilter=&sortBy=&sortDir=
     * (endpoint relationnel). En mode hors-ligne (pas de fetch disponible) ou si le backend est indisponible,
     * retourne une page synthétisée depuis le modèle local complet.
     *
     * @param {boolean|null} categorized     true : catégorisées seulement ; false : non catégorisées ; null/undefined : toutes.
     * @param {number}       page            Numéro de page, 0-based (défaut 0).
     * @param {number}       size            Taille de page (défaut 100, max 500).
     * @param {string|null}  [search]        Filtre texte sur le libellé (insensible à la casse, sous-chaîne) ; null/undefined/vide : pas de filtre.
     * @param {string|null}  [dateFilter]    Filtre texte sur la date affichée (format JJ/MM/AAAA, sous-chaîne) ; null/undefined/vide : pas de filtre.
     * @param {string|null}  [amountFilter]  Filtre texte sur le montant (sous-chaîne de sa représentation décimale) ; null/undefined/vide : pas de filtre.
     * @param {string|null}  [categoryFilter] Filtre sur la catégorie (identifiant de catégorie, ou jeton réservé
     *                                        "__none__"/"__split__") ; null/undefined/vide : pas de filtre.
     * @param {string|null}  [sortBy]        Colonne de tri ("date", "label" ou "amount") ; toute autre valeur
     *                                        (y compris null/undefined/vide, ou "categoryId", non triable)
     *                                        retombe sur le tri par défaut (date décroissante).
     * @param {string|null}  [sortDir]       Sens du tri ("asc" ou "desc" ; toute autre valeur équivaut à "desc").
     * @returns {Promise<{transactions: Array, page: number, size: number, totalElements: number, totalPages: number}>}
     */
    async findBankTransactions(categorized, page = 0, size = 100, search = null, dateFilter = null,
        amountFilter = null, categoryFilter = null, sortBy = null, sortDir = null, accountId = null) {
      const trimmedSearch = (search || '').trim();
      const trimmedDateFilter = (dateFilter || '').trim();
      const trimmedAmountFilter = (amountFilter || '').trim();
      const trimmedCategoryFilter = (categoryFilter || '').trim();
      const trimmedAccountId = (accountId || '').trim();
      if (typeof fetch !== 'undefined') {
        const params = new URLSearchParams({ page: String(page), size: String(size) });
        if (categorized !== null && categorized !== undefined) {
          params.set('categorized', String(categorized));
        }
        if (trimmedSearch) {
          params.set('search', trimmedSearch);
        }
        if (trimmedDateFilter) {
          params.set('dateFilter', trimmedDateFilter);
        }
        if (trimmedAmountFilter) {
          params.set('amountFilter', trimmedAmountFilter);
        }
        if (trimmedCategoryFilter) {
          params.set('categoryFilter', trimmedCategoryFilter);
        }
        if (sortBy) {
          params.set('sortBy', sortBy);
        }
        if (sortDir) {
          params.set('sortDir', sortDir);
        }
        if (trimmedAccountId) {
          params.set('accountId', trimmedAccountId);
        }
        try {
          const res = await safeFetch(API_BASE_URL + '/bank-import/transactions?' + params.toString());
          if (res && res.ok) return res.json();
        } catch (e) {
          console.warn('findBankTransactions: appel backend échoué, fallback local', e);
        }
      }
      // Fallback local : filtrage + pagination simulés depuis le modèle complet
      const full = await app().BankImportService.buildBankImport();
      let txs = full.transactions || [];
      if (categorized === true)       txs = txs.filter(t => !!(t.categoryId || (t.splits && t.splits.length > 0)));
      else if (categorized === false) txs = txs.filter(t => !t.categoryId && !(t.splits && t.splits.length > 0));
      if (trimmedSearch) {
        const needle = trimmedSearch.toLowerCase();
        txs = txs.filter(t => (t.label || '').toLowerCase().includes(needle));
      }
      if (trimmedDateFilter) {
        const needle = trimmedDateFilter.toLowerCase();
        txs = txs.filter(t => (t.date || '').split('-').reverse().join('/').toLowerCase().includes(needle));
      }
      if (trimmedAmountFilter) {
        const needle = trimmedAmountFilter.replace(',', '.').replace(/[\s€]/g, '');
        txs = txs.filter(t => String(t.amount).includes(needle));
      }
      if (trimmedCategoryFilter) {
        const hasSplits = t => Array.isArray(t.splits) && t.splits.length > 0;
        if (trimmedCategoryFilter === '__none__') {
          txs = txs.filter(t => !t.categoryId && !hasSplits(t));
        } else if (trimmedCategoryFilter === '__split__') {
          txs = txs.filter(t => hasSplits(t));
        } else {
          txs = txs.filter(t => t.categoryId === trimmedCategoryFilter
            || (hasSplits(t) && t.splits.some(s => s.categoryId === trimmedCategoryFilter)));
        }
      }
      // Tri : même whitelist que le serveur (voir JpaBankStore#SORTABLE_COLUMNS) ; une colonne non reconnue
      // (dont "categoryId", non triable) retombe sur le tri par défaut, déjà appliqué par buildBankImport().
      const sortableFields = { date: 'date', label: 'label', amount: 'amount' };
      const sortField = sortableFields[sortBy];
      if (sortField) {
        const dir = sortDir === 'asc' ? 1 : -1;
        txs = [...txs].sort((a, b) => {
          const va = a[sortField], vb = b[sortField];
          const cmp = sortField === 'amount' ? (Number(va) || 0) - (Number(vb) || 0) : String(va).localeCompare(String(vb), 'fr');
          return dir * cmp;
        });
      }
      const totalElements = txs.length;
      const totalPages = Math.max(1, Math.ceil(totalElements / size));
      const safePage = Math.min(page, totalPages - 1);
      return {
        transactions: txs.slice(safePage * size, safePage * size + size),
        page: safePage,
        size,
        totalElements,
        totalPages
      };
    },

    /**
     * Met à jour le mapping de colonnes pour l'import bancaire.
     * @returns {Promise<void>}
     */
    async updateBankImportMapping(newMapping) {
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/bank-import/mapping';
        const body = newMapping || {};
        try {
          const res = await safeFetch(url, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
          });
          if (res && res.ok) {
            app().BankImportService.updateBankImportMapping(newMapping);
            return;
          }
        } catch (e) {
          console.error("Échec mise à jour du mapping d'import sur le backend", e);
        }
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'PUT',
            url,
            body,
            description: 'Import bancaire — mise à jour du mapping'
          });
        }
      }
      return Promise.resolve(app().BankImportService.updateBankImportMapping(newMapping));
    },

    /**
     * Ajoute une nouvelle catégorie d'import bancaire.
     * @returns {Promise<void>}
     */
    async addBankImportCategory(category) {
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/bank-import/categories';
        const body = category || {};
        try {
          const res = await safeFetch(url, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
          });
          if (res && res.ok) {
            app().BankImportService.addBankImportCategory(category);
            return;
          }
        } catch (e) {
          console.error("Échec ajout catégorie sur le backend", e);
        }
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'POST',
            url,
            body,
            description: 'Import bancaire — ajout d\'une catégorie'
          });
        }
      }
      return Promise.resolve(app().BankImportService.addBankImportCategory(category));
    },

    /**
     * Met à jour une catégorie d'import bancaire.
     * @returns {Promise<void>}
     */
    async updateBankImportCategory(id, field, value) {
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/bank-import/categories/' + encodeURIComponent(id);
        const body = { field, value };
        try {
          const res = await safeFetch(url, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
          });
          if (res && res.ok) {
            app().BankImportService.updateBankImportCategory(id, field, value);
            return;
          }
        } catch (e) {
          console.error("Échec mise à jour catégorie sur le backend", e);
        }
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'PUT',
            url,
            body,
            description: 'Import bancaire — modification d\'une catégorie'
          });
        }
      }
      return Promise.resolve(app().BankImportService.updateBankImportCategory(id, field, value));
    },

    /**
     * Supprime une catégorie d'import bancaire.
     * @returns {Promise<void>}
     */
    async removeBankImportCategory(id) {
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/bank-import/categories/' + encodeURIComponent(id);
        try {
          const res = await safeFetch(url, { method: 'DELETE' });
          if (res && res.ok) {
            app().BankImportService.removeBankImportCategory(id);
            return;
          }
        } catch (e) {
          console.error("Échec suppression catégorie sur le backend", e);
        }
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'DELETE',
            url,
            description: 'Import bancaire — suppression d\'une catégorie'
          });
        }
      }
      return Promise.resolve(app().BankImportService.removeBankImportCategory(id));
    },

    /**
     * Ajoute une nouvelle règle de catégorisation.
     * @returns {Promise<void>}
     */
    async addBankImportRule(rule) {
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/bank-import/rules';
        const body = rule || {};
        try {
          const res = await safeFetch(url, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
          });
          if (res && res.ok) {
            app().BankImportService.addBankImportRule(rule);
            return;
          }
        } catch (e) {
          console.error("Échec ajout règle sur le backend", e);
        }
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'POST',
            url,
            body,
            description: 'Import bancaire — ajout d\'une règle de catégorisation'
          });
        }
      }
      return Promise.resolve(app().BankImportService.addBankImportRule(rule));
    },

    /**
     * Met à jour une règle de catégorisation.
     * @returns {Promise<void>}
     */
    async updateBankImportRule(id, field, value) {
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/bank-import/rules/' + encodeURIComponent(id);
        const body = { field, value };
        try {
          const res = await safeFetch(url, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
          });
          if (res && res.ok) {
            app().BankImportService.updateBankImportRule(id, field, value);
            return;
          }
        } catch (e) {
          console.error("Échec mise à jour règle sur le backend", e);
        }
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'PUT',
            url,
            body,
            description: 'Import bancaire — modification d\'une règle de catégorisation'
          });
        }
      }
      return Promise.resolve(app().BankImportService.updateBankImportRule(id, field, value));
    },

    /**
     * Supprime une règle de catégorisation.
     * @returns {Promise<void>}
     */
    async removeBankImportRule(id) {
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/bank-import/rules/' + encodeURIComponent(id);
        try {
          const res = await safeFetch(url, { method: 'DELETE' });
          if (res && res.ok) {
            app().BankImportService.removeBankImportRule(id);
            return;
          }
        } catch (e) {
          console.error("Échec suppression règle sur le backend", e);
        }
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'DELETE',
            url,
            description: 'Import bancaire — suppression d\'une règle de catégorisation'
          });
        }
      }
      return Promise.resolve(app().BankImportService.removeBankImportRule(id));
    },

    /**
     * Réapplique les règles aux transactions non catégorisées.
     * @returns {Promise<void>}
     */
    async recalculateBankImportRules() {
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/bank-import/rules/recalculate';
        try {
          const res = await safeFetch(url, { method: 'POST' });
          if (res && res.ok) {
            app().BankImportService.recalculateBankImportRules();
            return;
          }
        } catch (e) {
          console.error("Échec recalcul des règles sur le backend", e);
        }
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'POST',
            url,
            description: 'Import bancaire — recalcul des règles de catégorisation'
          });
        }
      }
      return Promise.resolve(app().BankImportService.recalculateBankImportRules());
    },

    /**
     * Met à jour la catégorie d'une transaction et optionnellement crée une règle.
     * @returns {Promise<void>}
     */
    async setBankImportTransactionCategory(txId, categoryId, ruleKeyword) {
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/bank-import/transactions/' + encodeURIComponent(txId) + '/category';
        const body = { categoryId, ruleKeyword };
        try {
          const res = await safeFetch(url, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
          });
          if (res && res.ok) {
            app().BankImportService.setBankImportTransactionCategory(txId, categoryId, ruleKeyword);
            return;
          }
        } catch (e) {
          console.error("Échec catégorisation transaction sur le backend", e);
        }
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'PUT',
            url,
            body,
            description: 'Import bancaire — catégorisation d\'une transaction'
          });
        }
      }
      return Promise.resolve(app().BankImportService.setBankImportTransactionCategory(txId, categoryId, ruleKeyword));
    },

    /**
     * Met à jour la ventilation (splits) d'une transaction bancaire.
     * @param {string} txId - Identifiant de la transaction
     * @param {Array} splits - Liste des sous-lignes ventilées
     * @returns {Promise<void>}
     */
    async updateBankTransactionSplits(txId, splits) {
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/bank/transactions/' + encodeURIComponent(txId) + '/splits';
        const body = splits || [];
        try {
          const res = await safeFetch(url, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
          });
          if (res && res.ok) {
            app().BankImportService.updateBankTransactionSplits(txId, splits);
            return;
          }
        } catch (e) {
          console.error("Failed to update transaction splits on backend", e);
        }
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'PUT',
            url,
            body,
            description: 'Import bancaire — ventilation d\'une transaction'
          });
        }
      }
      return Promise.resolve(app().BankImportService.updateBankTransactionSplits(txId, splits));
    },

    /**
     * CPT-09 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.4) :
     * met à jour le commentaire libre d'une transaction bancaire, quel que soit le statut
     * (actif/clos) du compte auquel elle est rattachée, au même titre que la catégorisation.
     * @param {string} txId - Identifiant de la transaction
     * @param {string} comment - Commentaire libre (chaîne vide pour l'effacer)
     * @returns {Promise<void>}
     */
    async setBankTransactionComment(txId, comment) {
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/bank-import/transactions/' + encodeURIComponent(txId) + '/comment';
        const body = { comment: comment || '' };
        try {
          const res = await safeFetch(url, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
          });
          if (res && res.ok) {
            app().BankImportService.setBankTransactionComment(txId, comment);
            return;
          }
        } catch (e) {
          console.error("Échec mise à jour du commentaire de transaction sur le backend", e);
        }
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'PUT',
            url,
            body,
            description: 'Import bancaire — commentaire d\'une transaction'
          });
        }
      }
      return Promise.resolve(app().BankImportService.setBankTransactionComment(txId, comment));
    },

    /**
     * CPT-08 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.4) :
     * supprime définitivement une transaction bancaire, quel que soit le statut (actif/clos) du
     * compte auquel elle est rattachée. Opération destructive, sans corbeille ni état
     * intermédiaire : à n'appeler qu'après confirmation explicite côté IHM.
     * @param {string} txId - Identifiant de la transaction
     * @returns {Promise<void>}
     */
    async deleteBankTransaction(txId) {
      if (typeof fetch !== 'undefined') {
        const url = API_BASE_URL + '/bank-import/transactions/' + encodeURIComponent(txId);
        try {
          const res = await safeFetch(url, { method: 'DELETE' });
          if (res && res.ok) {
            app().BankImportService.deleteBankTransaction(txId);
            return;
          }
        } catch (e) {
          console.error("Échec suppression transaction sur le backend", e);
        }
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'DELETE',
            url,
            description: 'Import bancaire — suppression d\'une transaction'
          });
        }
      }
      return Promise.resolve(app().BankImportService.deleteBankTransaction(txId));
    },

    /**
     * CPT-10 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.3) :
     * déplace une sélection de transactions vers un autre compte, actif ou clos. Comme
     * {@link getAccounts}/{@link closeAccount} ci-dessus, fonctionnalité liée aux comptes : aucun
     * repli local (`service-metier.js` ne modélise pas l'`accountId` des transactions), un échec
     * renvoie `null` plutôt que de simuler silencieusement un succès.
     * @param {string[]} transactionIds - Identifiants des transactions à déplacer
     * @param {string} targetAccountId - Compte de destination
     * @param {Object<string,string>} [resolutions] - Résolution ("merge"|"abandon"|"force") par
     *        transaction en conflit de doublon détecté dans le compte de destination
     * @returns {Promise<{moved:string[], conflicts:Array<{transactionId:string, existingTransaction:Object}>}|null>}
     *          null si le backend est injoignable ou le compte de destination inconnu
     */
    async moveBankTransactions(transactionIds, targetAccountId, resolutions) {
      return fetchJsonOrNull('/bank-import/transactions/move', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          transactionIds,
          targetAccountId,
          resolutions: resolutions || undefined
        })
      });
    },

    /**
     * Force l'import d'une transaction marquée comme doublon.
     * @returns {Promise<void>}
     */
    async forceImportBankTransaction(tx) {
      if (typeof fetch !== 'undefined') {
        try {
          const res = await safeFetch(API_BASE_URL + '/bank-import/transactions/force', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(tx || {})
          });
          if (res && res.ok) {
            app().BankImportService.forceImportBankTransaction(tx);
            return;
          }
        } catch (e) {
          console.error("Échec import forcé de la transaction sur le backend", e);
        }
        // Volontairement non mise en file d'attente : "forcer l'import" est une décision
        // explicite de contournement de la détection de doublon, prise à un instant donné.
        // La rejouer automatiquement plus tard, sur un état qui a pu changer entretemps
        // (doublon déjà résolu autrement), risquerait de créer un vrai doublon en base.
        // On se contente de signaler visuellement le passage hors-ligne ; l'utilisateur
        // devra relancer l'action lui-même une fois reconnecté.
        if (app().SyncStatus) app().SyncStatus.reportFailure();
      }
      return Promise.resolve(app().BankImportService.forceImportBankTransaction(tx));
    },

    /**
     * Convertit un fichier Excel (.xls ou .xlsx) en texte CSV via le backend.
     * @param {File} file - Fichier Excel à convertir
     * @returns {Promise<string>} Contenu CSV converti
     */
    async convertExcelToCsv(file) {
      if (typeof fetch !== 'undefined') {
        const formData = new FormData();
        formData.append('file', file);
        const res = await fetch(API_BASE_URL + '/bank/convert-excel', {
          method: 'POST',
          body: formData
        });
        if (!res.ok) {
          const msg = await res.text();
          throw new Error(msg || res.statusText || 'Erreur de conversion Excel');
        }
        return await res.text();
      }
      throw new Error("Conversion Excel non supportée dans cet environnement");
    },

    /**
     * Importe des transactions depuis un fichier CSV traité.
     * @returns {Promise<Object>} Résumé de l'import
     */
    async importBankTransactions(rawRows, colRoles, mapping, accountId) {
      if (typeof fetch !== 'undefined') {
        try {
          // CPT-07 (back/doc/architecture/35-backlog-comptes-courants-multiples.md) : accountId absent
          // (pas encore de compte déclaré) -> le backend n'y applique ni validation ni rattachement.
          const res = await safeFetch(API_BASE_URL + '/bank-import/import', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ rawRows, colRoles, mapping, accountId })
          });
          if (res && res.ok) {
            const summary = await res.json();
            // Important : on ne rejoue PAS l'import côté local (app().BankImportService.importBankTransactions)
            // ici. Ce service génère ses propres identifiants via uid(), indépendamment des identifiants
            // générés côté serveur pour les mêmes lignes. Les deux copies (locale et backend) portant des IDs
            // différents pour les mêmes transactions, tout écran qui fusionne apiData.transactions et
            // data.bankImport.transactions par id (ex: pending-view.js) comptait deux fois chaque transaction
            // importée sur l'appareil ayant fait l'import, faussant le solde. L'écran d'import se resynchronise
            // de toute façon juste après via BudgetApi.getBankImport(), donc ce miroir local était à la fois
            // inutile et nuisible.
            return summary;
          }
        } catch (e) {
          console.error("Échec import bancaire sur le backend", e);
        }
        // Volontairement non mise en file d'attente : rejouer un import CSV brut plus tard
        // créerait un second import (avec de nouveaux ids serveur) des mêmes lignes, en plus
        // de la copie déjà présente dans le service JS local (voir commentaire ci-dessus) —
        // un vrai risque de doublon, pas juste apparent. L'utilisateur doit relancer l'import
        // lui-même une fois reconnecté ; il verra le même écran d'aperçu qu'au premier essai.
        if (app().SyncStatus) app().SyncStatus.reportFailure();
      }
      return Promise.resolve(app().BankImportService.importBankTransactions(rawRows, colRoles, mapping));
    },

    /**
     * Déclenche une synchronisation manuelle des comptes Enable Banking (DSP2) côté backend.
     * @returns {Promise<Object>} Résumé de la synchronisation (par compte)
     * @throws {Error} avec le message serveur si la synchronisation n'est pas configurée
     *                  (certificat/application_id absents) ou a échoué
     */
    async syncEnableBanking() {
      if (typeof fetch === 'undefined') {
        throw new Error("Synchronisation Enable Banking non disponible dans cet environnement");
      }
      const res = await safeFetch(API_BASE_URL + '/bank-import/enable-banking/sync', { method: 'POST' });
      let body = null;
      try {
        body = res ? await res.json() : null;
      } catch (e) {
        // Réponse non-JSON (ex : backend injoignable) : on retombe sur le message générique ci-dessous.
      }
      if (!res || !res.ok) {
        const message = (body && body.error) ? body.error : "Échec de la synchronisation Enable Banking";
        throw new Error(message);
      }
      return body;
    },

    async getBankConnectionStatus() {
      const res = await safeFetch(API_BASE_URL + '/bank-connection/status');
      if (!res || !res.ok) throw new Error("Impossible de récupérer l'état de la connexion bancaire");
      return res.json();
    },

    async startBankConnectionSignIn(email) {
      const res = await safeFetch(API_BASE_URL + '/bank-connection/onboarding/start-signin', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email })
      });
      const body = await res.json().catch(() => ({}));
      if (!res || !res.ok) throw new Error(body.error || "Échec de l'envoi de l'email de connexion");
      return body;
    },

    async registerBankConnectionApplication() {
      const res = await safeFetch(API_BASE_URL + '/bank-connection/onboarding/register-application', {
        method: 'POST'
      });
      const body = await res.json().catch(() => ({}));
      if (!res || !res.ok) throw new Error(body.error || "Échec de la création de l'application Enable Banking");
      return body;
    },

    async listBankConnectionBanks(country = 'FR') {
      const res = await safeFetch(API_BASE_URL + '/bank-connection/banks?country=' + encodeURIComponent(country));
      const body = await res.json().catch(() => ({}));
      if (!res || !res.ok) throw new Error(body.error || "Impossible de charger la liste des banques");
      return body.banks || [];
    },

    // aspspName/aspspCountry omis (renouvellement en un clic, EB-09) : le serveur reprend alors
    // directement la dernière banque avec laquelle un consentement a réussi (voir
    // BankConnectionApiServiceImpl#startBankConnectionConsent côté back/web).
    async startBankConnectionConsent(aspspName, aspspCountry) {
      const requestBody = {};
      if (aspspName) requestBody.aspspName = aspspName;
      if (aspspCountry) requestBody.aspspCountry = aspspCountry;
      const res = await safeFetch(API_BASE_URL + '/bank-connection/consent/start', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(requestBody)
      });
      const body = await res.json().catch(() => ({}));
      if (!res || !res.ok) throw new Error(body.error || "Impossible de démarrer le consentement bancaire");
      return body;
    },

    async getBankConnectionSyncSettings() {
      const res = await safeFetch(API_BASE_URL + '/bank-connection/sync-settings');
      if (!res || !res.ok) throw new Error("Impossible de charger les réglages de synchronisation");
      return res.json();
    },

    async updateBankConnectionSyncSettings(settings) {
      const res = await safeFetch(API_BASE_URL + '/bank-connection/sync-settings', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(settings)
      });
      const body = await res.json().catch(() => ({}));
      if (!res || !res.ok) throw new Error(body.error || "Impossible d'enregistrer les réglages de synchronisation");
      return body;
    },

    async resetBankConnection() {
      const res = await safeFetch(API_BASE_URL + '/bank-connection/reset', { method: 'POST' });
      const body = await res.json().catch(() => ({}));
      if (!res || !res.ok) throw new Error(body.error || "Impossible de réinitialiser la connexion bancaire");
      return body;
    },

    // CPT-07, reste à faire (back/doc/architecture/35-backlog-comptes-courants-multiples.md) : associe un
    // compte Enable Banking (par son libellé) à un compte courant interne déjà créé depuis la vue Import.
    async linkBankConnectionAccount(label, accountId) {
      const res = await safeFetch(API_BASE_URL + '/bank-connection/accounts/link', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ label, accountId })
      });
      const body = await res.json().catch(() => ({}));
      if (!res || !res.ok) throw new Error(body.error || "Impossible d'associer ce compte");
      return body;
    },

    /**
     * S'abonne aux changements des données d'Import Bancaire (saisie, autre onglet, import…).
     * Sera remplacé par du polling ou du websocket côté back-end.
     * @returns {Function} fonction de désabonnement
     */
    onBankImportChanged(listener) {
      return app().BankImportService.subscribeBankImport(listener);
    },

    /**
     * Récupère le modèle de lecture des opérations en cours (chèques émis, CB différées & rapprochement).
     * @returns {Promise<Object>} Modèle de lecture
     */
    async getPendingOperations() {
      const localFallback = (typeof app === 'function' && app().PendingOperationsService)
        ? app().PendingOperationsService.buildPendingOperations()
        : {};
      try {
        const res = await safeFetch(API_BASE_URL + '/pending-operations');
        if (res && res.ok) {
          const data = await res.json();
          const backendOps = Array.isArray(data?.pendingOperations) ? data.pendingOperations : [];
          const localOps = Array.isArray(localFallback?.pendingOperations) ? localFallback.pendingOperations : [];
          const mergedOpsMap = new Map();
          localOps.forEach(op => { if (op && op.id) mergedOpsMap.set(op.id, op); });
          backendOps.forEach(op => { if (op && op.id) mergedOpsMap.set(op.id, op); });
          return {
            ...localFallback,
            ...data,
            pendingOperations: Array.from(mergedOpsMap.values())
          };
        }
      } catch (e) {}
      return Promise.resolve(localFallback);
    },

    /**
     * Enregistre ou met à jour une opération en cours.
     * @param {Object} opData Données de l'opération
     * @param {string} [opId] Identifiant existant en cas de modification
     * @returns {Promise<Object>} Opération enregistrée
     */
    async savePendingOperation(opData, opId) {
      const localResult = app().PendingOperationsService.savePendingOperation(opData, opId);
      const url = API_BASE_URL + '/pending-operations/force';
      try {
        const res = await safeFetch(url, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(localResult)
        });
        if (!res || !res.ok) throw new Error('HTTP ' + (res ? res.status : 'réseau indisponible'));
      } catch (e) {
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'POST',
            url,
            body: localResult,
            description: 'Opérations en cours — enregistrement d\'une opération'
          });
        }
      }
      return Promise.resolve(localResult);
    },

    /**
     * Supprime une opération en cours.
     * @param {string} opId Identifiant de l'opération
     * @returns {Promise<Array>} Liste mise à jour des opérations en cours
     */
    async deletePendingOperation(opId) {
      const url = API_BASE_URL + '/pending-operations/ignore';
      const body = { id: opId, operationId: opId };
      try {
        const res = await safeFetch(url, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(body)
        });
        if (!res || !res.ok) throw new Error('HTTP ' + (res ? res.status : 'réseau indisponible'));
      } catch (e) {
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'POST',
            url,
            body,
            description: 'Opérations en cours — suppression d\'une opération'
          });
        }
      }
      return Promise.resolve(app().PendingOperationsService.deletePendingOperation(opId));
    },

    /**
     * Remet une opération rapprochée en circulation (déliaison), de façon définitive jusqu'à un
     * nouveau rapprochement : le lien ne doit pas se recréer de lui-même après coup.
     * @param {string} opId Identifiant de l'opération
     * @returns {Promise<Array>} Liste mise à jour des opérations en cours
     */
    async unlinkPendingOperation(opId) {
      const localResult = app().PendingOperationsService.unlinkPendingOperation(opId);
      const url = API_BASE_URL + '/pending-operations/unlink';
      const body = { id: opId, operationId: opId };
      try {
        const res = await safeFetch(url, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(body)
        });
        if (!res || !res.ok) throw new Error('HTTP ' + (res ? res.status : 'réseau indisponible'));
      } catch (e) {
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'POST',
            url,
            body,
            description: 'Opérations en cours — déliaison d\'une opération'
          });
        }
      }
      return Promise.resolve(localResult);
    },

    /**
     * Lie manuellement une opération en cours à une transaction bancaire (rapprochement).
     *
     * ⚠️ Persistance locale uniquement : cet appel n'atteint pas le backend (pas d'endpoint
     * `/pending-operations/link`), il ne fait que garder le cache localStorage cohérent. La
     * persistance réelle du statut "cleared"/linkedTxId sur le serveur passe par
     * `savePendingOperation` (voir handleLinkTransaction dans pending-view.js), et la
     * catégorisation de la transaction bancaire par `setBankImportTransactionCategory` /
     * `updateBankTransactionSplits`, qui sont eux bien reliés au backend.
     * @param {string} opId Identifiant de l'opération
     * @param {string} txId Identifiant de la transaction bancaire
     * @param {string} txDate Date de la transaction bancaire
     * @param {"pending"|"import"|null} [categorizationChoice] Côté retenu par l'opérateur en cas de conflit de catégorisation
     * @returns {Promise<Array>} Liste mise à jour des opérations en cours
     */
    async linkPendingOperation(opId, txId, txDate, categorizationChoice) {
      return Promise.resolve(app().PendingOperationsService.linkPendingOperation(opId, txId, txDate, categorizationChoice));
    },

    /**
     * Déclenche l'algorithme de rapprochement automatique.
     * Seules les paires (opération en attente / transaction bancaire) dont la catégorisation est déjà
     * identique des deux côtés sont rapprochées automatiquement. Les paires dont les catégories
     * diffèrent (y compris quand un seul des deux côtés est catégorisé) sont volontairement laissées
     * "en attente" : elles apparaissent dans needsReviewCount et doivent être traitées via le
     * rapprochement manuel, qui proposera un choix à l'opérateur.
     * @returns {Promise<{matchCount: number, needsReviewCount: number, updatedOperations: Array}>}
     */
    async autoMatchPendingOperations() {
      if (typeof fetch !== 'undefined') {
        try {
          const res = await fetch(API_BASE_URL + '/pending-operations/reconcile', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({})
          });
          if (res.ok) {
            const result = await res.json().catch(() => ({}));
            const updated = await this.getPendingOperations();
            return {
              matchCount: Number(result.matchCount) || 0,
              needsReviewCount: Number(result.needsReviewCount) || 0,
              updatedOperations: updated.pendingOperations || []
            };
          }
        } catch (e) {}
        // Volontairement non mise en file d'attente : le rapprochement automatique dépend de
        // l'état courant des opérations et transactions au moment où il est déclenché. Le
        // rejouer plus tard sur un état qui a évolué entretemps n'a pas de sens - l'utilisateur
        // doit relancer l'action lui-même une fois reconnecté.
        if (app().SyncStatus) app().SyncStatus.reportFailure();
      }
      return Promise.resolve(app().PendingOperationsService.autoMatchPendingOperations());
    },

    /**
     * Importe des opérations CB différées depuis un relevé CSV.
     * @param {Array} rawRows Lignes CSV
     * @param {Array} colRoles Rôles assignés aux colonnes
     * @param {Object} config Paramètres de format de date et d'extraction de date d'achat
     * @returns {Promise<Object>} Résumé de l'import
     */
    async importPendingCB(rawRows, colRoles, config) {
      if (typeof fetch !== 'undefined') {
        try {
          const res = await fetch(API_BASE_URL + '/pending-operations/import-cb', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ rawRows, colRoles, config })
          });
          if (res.ok) return await res.json();
        } catch (e) {}
        // Volontairement non mise en file d'attente : même raisonnement que importBankTransactions
        // (rejouer un import CSV brut plus tard créerait un second import des mêmes lignes).
        if (app().SyncStatus) app().SyncStatus.reportFailure();
      }
      return Promise.resolve(app().PendingOperationsService.importPendingCB(rawRows, colRoles, config));
    },

    /**
     * Fusionne une opération manuelle avec une opération issue du relevé bancaire.
     * @param {string} manualOpId Identifiant de l'opération manuelle
     * @param {Object} bankOp Données de l'opération bancaire
     * @returns {Promise<void>}
     */
    async mergePendingOperation(manualOpId, bankOp) {
      if (typeof fetch !== 'undefined') {
        try {
          const res = await fetch(API_BASE_URL + '/pending-operations/merge', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ manualOpId, bankOp })
          });
          if (res.ok) return;
        } catch (e) {}
        // Volontairement non mise en file d'attente : cette fusion cible un appariement
        // opération/transaction précis, qui peut ne plus être pertinent si l'état a changé
        // pendant la coupure (rapprochement automatique entretemps, par exemple).
        if (app().SyncStatus) app().SyncStatus.reportFailure();
      }
      if (app().PendingOperationsService && app().PendingOperationsService.mergePendingOperation) {
        return Promise.resolve(app().PendingOperationsService.mergePendingOperation(manualOpId, bankOp));
      }
      return Promise.resolve();
    },

    /**
     * Force l'import d'une opération en doublon.
     * @param {Object} op Opération
     * @returns {Promise<Object>} Opération importée
     */
    async forceImportPendingOperation(op) {
      if (typeof fetch !== 'undefined') {
        try {
          const res = await fetch(API_BASE_URL + '/pending-operations/force', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(op)
          });
          if (res.ok) return;
        } catch (e) {}
        // Volontairement non mise en file d'attente : même raisonnement que
        // forceImportBankTransaction (décision explicite de contournement de doublon).
        if (app().SyncStatus) app().SyncStatus.reportFailure();
      }
      return Promise.resolve(app().PendingOperationsService.forceImportPendingOperation(op));
    },

    /**
     * S'abonne aux changements des opérations en cours.
     * @param {Function} listener
     * @returns {Function} fonction de désabonnement
     */
    onPendingOperationsChanged(listener) {
      return app().PendingOperationsService.subscribePendingOperations(listener);
    },

    /**
     * PROV-18 (voir doc/architecture/29-backlog-import-previsions-operations-en-cours.md) :
     * aperçu, pour un mois donné, des charges de Trésorerie éligibles à l'import dans les
     * opérations en cours (certaines, dues ce mois-ci, pas déjà importées). Fonctionnalité
     * backend uniquement : TreasuryImportEligibilityFactory (PROV-17) vit exclusivement côté
     * intégrateur, il n'existe donc aucun équivalent JS local vers lequel replier en cas d'échec.
     * @param {string} monthISO Mois cible au format YYYY-MM
     * @returns {Promise<{monthISO: string, eligibleCharges: Array}|null>} null si le backend est injoignable
     */
    async getTreasuryImportPreview(monthISO) {
      return fetchJsonOrNull('/pending-operations/import-preview/' + encodeURIComponent(monthISO));
    },

    /**
     * PROV-19 (voir doc/architecture/29-backlog-import-previsions-operations-en-cours.md) :
     * importe, pour un mois donné, les charges de Trésorerie sélectionnées par leur identifiant
     * (crée une opération en cours par charge, origin = "treasury-import"). Comme pour l'aperçu
     * ci-dessus, aucun repli JS local : un échec renvoie null, à l'appelant de gérer l'absence de
     * réponse plutôt que de recréer silencieusement les opérations plus tard (l'import de
     * prévisions est une action explicite, jamais rejouée automatiquement).
     * @param {string} monthISO Mois cible au format YYYY-MM
     * @param {Array<string>} chargeIds Identifiants des charges sélectionnées pour l'import
     * @returns {Promise<{imported: Array, skipped: Array<string>}|null>} null si le backend est injoignable
     */
    async importTreasuryCharges(monthISO, chargeIds) {
      return fetchJsonOrNull('/pending-operations/import-treasury', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ monthISO, chargeIds })
      });
    },

    /**
     * Récupère les données de Pointage.
     * @returns {Promise<Object>}
     */
    async getPointage() {
      const res = await fetchJsonOrFallback('/pointage', () => app().PointageService.buildPointage());
      // GET /pointage ne renvoie pas les operations en cours (gerees par /pending-operations et
      // le store local) : on les complete pour que le panneau de pointage les voie toujours.
      if (res && !Array.isArray(res.pendingOperations)) {
        const local = app().PendingOperationsService.buildPendingOperations();
        return { ...res, pendingOperations: local.pendingOperations || [] };
      }
      return res;
    },

    /**
     * Sauvegarde les rapprochements de pointage pour un mois donné.
     * @returns {Promise<Array>}
     */
    async savePointageMatching(monthISO, newLinks) {
      const localResult = app().PointageService.savePointageMatching(monthISO, newLinks);
      if (typeof fetch === 'undefined') return localResult;
      const url = API_BASE_URL + '/pointage/matchings/' + encodeURIComponent(monthISO);
      const body = { links: newLinks };
      try {
        const res = await safeFetch(url, {
          method: 'PUT',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(body)
        });
        if (!res || !res.ok) throw new Error('HTTP ' + (res ? res.status : 'réseau indisponible'));
        // Le serveur est à jour : Pointage et Analyse relisent maintenant l'état persisté.
        notifyServerSynced();
      } catch (e) {
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'PUT',
            url,
            body,
            description: 'Pointage — enregistrement du mois ' + monthISO
          });
        }
      }
      return localResult;
    },

    /**
     * Bascule ou définit l'état de provision ("mis de côté") d'une ligne pour un mois.
     * @param {string} monthISO
     * @param {string} budgetLineId
     * @param {boolean} [provisioned]
     * @returns {Promise<Object>}
     */
    async setPointageProvision(monthISO, budgetLineId, provisioned) {
      if (typeof fetch === 'undefined') return { monthISO, budgetLineId, provisioned: !provisioned };
      const url = API_BASE_URL + '/pointage/provisions/' + encodeURIComponent(monthISO) + '/' + encodeURIComponent(budgetLineId);
      const body = provisioned !== undefined ? { provisioned } : {};
      try {
        const res = await safeFetch(url, {
          method: 'PUT',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(body)
        });
        if (!res || !res.ok) throw new Error('HTTP ' + (res ? res.status : 'réseau indisponible'));
        const json = await res.json();
        notifyServerSynced();
        return json;
      } catch (e) {
        if (app().SyncStatus) {
          app().SyncStatus.enqueue({
            tier: 'auto',
            method: 'PUT',
            url,
            body,
            description: 'Provision ' + budgetLineId + ' (' + monthISO + ')'
          });
        }
        return { monthISO, budgetLineId, provisioned };
      }
    },

    /**
     * S'abonne aux changements de pointage.
     * @param {Function} listener
     * @returns {Function} fonction de désabonnement
     */
    onPointageChanged(listener) {
      return app().PointageService.subscribePointage(listener);
    },

    /**
     * Récupère les données d'Analyse (Réel vs Prévisionnel, atterrissage, dérives).
     * @returns {Promise<Object>}
     */
    async getAnalyse(monthsBack) {
      const query = monthsBack !== undefined && monthsBack !== null ? '?monthsBack=' + monthsBack : '';
      return fetchJsonOrFallback('/analyse', () => app().AnalyseService.buildAnalyse(), query);
    },

    /**
     * S'abonne aux changements d'Analyse.
     * @param {Function} listener
     * @returns {Function} fonction de désabonnement
     */
    onAnalyseChanged(listener) {
      return app().AnalyseService.subscribeAnalyse(listener);
    },

    /**
     * Taux publics (épargne réglementée, crédit immobilier, courbe BCE) : dernier instantané
     * connu du serveur, sans appel réseau externe. Fonctionnalité serveur uniquement.
     * @returns {Promise<Object|null>} null si le back-end est indisponible
     */
    async getTauxMarche() {
      return fetchJsonOrNull('/taux-marche');
    },

    /**
     * Demande au serveur d'interroger les sources publiques puis renvoie l'instantané mis à jour.
     * Délai large : trois sources sont appelées successivement.
     * @returns {Promise<Object|null>}
     */
    async refreshTauxMarche() {
      return fetchJsonOrNull('/taux-marche/refresh', { method: 'POST' }, 40000);
    },

    /**
     * Analyse des prêts en cours (rembourser ? renégocier ?). Fonctionnalité serveur uniquement.
     * @returns {Promise<Object|null>} null si le back-end est indisponible
     */
    async getAnalysePrets() {
      return fetchJsonOrNull('/analyse/prets');
    },

    /**
     * Hypothèses de l'analyse des prêts : valeurs en vigueur et valeurs par défaut.
     * @returns {Promise<{values: Object, defaults: Object}|null>}
     */
    async getAnalysePretsParametres() {
      return fetchJsonOrNull('/analyse/prets/parametres');
    },

    /**
     * Enregistre les hypothèses de l'analyse des prêts. Rejette avec le message du serveur
     * (400 : valeur hors plage) pour que l'interface puisse l'afficher tel quel.
     * @param {Object} values Hypothèses (taux en fractions)
     * @returns {Promise<{values: Object, defaults: Object}>}
     */
    async saveAnalysePretsParametres(values) {
      const res = await safeFetch(API_BASE_URL + '/analyse/prets/parametres', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(values)
      });
      if (!res) throw new Error('Serveur injoignable : hypothèses non enregistrées.');
      let body = null;
      try {
        body = await res.json();
      } catch (e) {
        // Corps absent ou non JSON : on se contente du code HTTP.
      }
      if (!res.ok) throw new Error((body && body.message) || 'Enregistrement refusé (HTTP ' + res.status + ').');
      return body;
    },

    /**
     * Suggestions de taux de rendement (pessimiste / correct / optimiste) par placement, à partir
     * des taux publics. Lecture seule, fonctionnalité serveur uniquement.
     * @param {number} [amplitude] Écart pessimiste/optimiste en fraction (0.01 = 1 pt)
     * @returns {Promise<Object|null>} null si le back-end est indisponible
     */
    async getSuggestionsTaux(amplitude) {
      const query = amplitude !== undefined && amplitude !== null ? '?amplitude=' + encodeURIComponent(amplitude) : '';
      return fetchJsonOrNull('/patrimoine/suggestions-taux' + query);
    },

    /**
     * Paramètres de notification (seuils et activation par section) : valeurs en vigueur et
     * valeurs par défaut.
     * @returns {Promise<{values: Object, defaults: Object}|null>}
     */
    async getNotificationsParametres() {
      return fetchJsonOrNull('/notifications/parametres');
    },

    /**
     * Enregistre les paramètres de notification. Rejette avec le message du serveur (400 :
     * seuil hors plage) pour que l'interface puisse l'afficher tel quel.
     * @param {Object} values
     * @returns {Promise<{values: Object, defaults: Object}>}
     */
    async saveNotificationsParametres(values) {
      const res = await safeFetch(API_BASE_URL + '/notifications/parametres', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(values)
      });
      if (!res) throw new Error('Serveur injoignable : paramètres non enregistrés.');
      let body = null;
      try {
        body = await res.json();
      } catch (e) {
        // Corps absent ou non JSON : on se contente du code HTTP.
      }
      if (!res.ok) throw new Error((body && body.message) || 'Enregistrement refusé (HTTP ' + res.status + ').');
      return body;
    },

    /**
     * Déclenche immédiatement un contrôle de toutes les règles de notification actives (bouton
     * "Vérifier").
     * @returns {Promise<{alertsSent: number}>}
     */
    async verifyNotifications() {
      const res = await safeFetch(API_BASE_URL + '/notifications/verifier', { method: 'POST' }, 15000);
      if (!res || !res.ok) throw new Error('Serveur injoignable : vérification impossible.');
      try {
        return await res.json();
      } catch (e) {
        return { alertsSent: 0 };
      }
    },

    /**
     * Clé publique VAPID à utiliser par le navigateur pour s'abonner au push (voir
     * push-notifications.js). null si les clés VAPID ne sont pas configurées côté serveur.
     * @returns {Promise<{publicKey: string|null}|null>}
     */
    async getPushPublicKey() {
      return fetchJsonOrNull('/notifications/push/cle-publique');
    },

    /**
     * Enregistre un abonnement Web Push (tel que renvoyé par PushSubscription.toJSON()).
     * @param {{endpoint: string, keys: {p256dh: string, auth: string}}} subscriptionJson
     * @returns {Promise<void>}
     */
    async registerPushSubscription(subscriptionJson) {
      const res = await safeFetch(API_BASE_URL + '/notifications/push/abonnement', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(subscriptionJson)
      });
      if (!res || !res.ok) throw new Error('Abonnement push non enregistré côté serveur.');
    },

    /**
     * Supprime un abonnement Web Push.
     * @param {string} endpoint
     * @returns {Promise<void>}
     */
    async unregisterPushSubscription(endpoint) {
      await safeFetch(API_BASE_URL + '/notifications/push/abonnement?endpoint=' + encodeURIComponent(endpoint), {
        method: 'DELETE'
      });
    },

    /**
     * Exporte l'intégralité du modèle de données (Sauvegarde).
     *
     * Interroge le back-end (GET /budget), seule source qui agrège aussi les domaines
     * gérés hors de BudgetStore (Banque/Pointage, Opérations en cours...). Replie sur
     * l'état local (BudgetStore) uniquement si le serveur est injoignable (mode hors
     * ligne) : l'export est alors potentiellement incomplet pour ces domaines.
     * @returns {Promise<Object>}
     */
    async getBudgetFull() {
      return fetchJsonOrFallback('/budget', () => app().BudgetStore.getData());
    },

    /**
     * CPT-21B/CPT-21C (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.8) :
     * analyse une sauvegarde avant import, sans rien écrire — relève les comptes qu'elle référence
     * et qui n'existent pas encore en base, ainsi que le besoin éventuel de désigner un compte de
     * repli pour les lignes sans compte (plusieurs comptes actifs en base, ou aucun). Fonctionnalité
     * backend uniquement, même principe que {@link getAccounts} : aucun repli local possible (le
     * concept de compte n'existe pas dans service-metier.js).
     * @param {Object} budgetData Le budget JSON complet (même forme que {@link getBudgetFull}).
     * @returns {Promise<{unknownAccounts:Array<{id:string,label:string,transactionCount:number,pendingOperationCount:number}>, fallbackAccountRequired:boolean, unassignedTransactionCount:number, unassignedPendingOperationCount:number}|null>} null si le backend est injoignable
     */
    async analyzeBudgetImport(budgetData) {
      return fetchJsonOrNull('/budget/import/analyze', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(budgetData)
      }, 15000);
    },

    /**
     * CPT-21B/CPT-21C (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.8) :
     * importe une sauvegarde selon les choix de comptes issus de {@link analyzeBudgetImport} (tout
     * ou rien). `choices.accountIdsToImport` liste les comptes inconnus à créer (les autres sont
     * ignorés avec leurs lignes) ; `choices.fallbackAccountId` désigne le compte des lignes sans
     * compte quand l'analyse l'exige.
     * @param {Object} budgetData
     * @param {{accountIdsToImport?: string[], fallbackAccountId?: string|null}} [choices]
     * @returns {Promise<Object|null>} le budget importé (même forme que {@link getBudgetFull}), ou
     *   null si le serveur a refusé (400, choix invalide) ou est injoignable — rien n'est alors écrit.
     */
    async confirmBudgetImport(budgetData, choices = {}) {
      return fetchJsonOrNull('/budget/import/confirm', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          budget: budgetData,
          accountIdsToImport: choices.accountIdsToImport || [],
          fallbackAccountId: choices.fallbackAccountId ?? null
        })
      }, 15000);
    },

    /**
     * Importe un jeu de données JSON complet dans le store front et vers le back-end PersistenceManager.
     * @param {Object|string} jsonData
     * @returns {Promise<Object>}
     */
    async importJSON(jsonData) {
      const data = typeof jsonData === 'string' ? JSON.parse(jsonData) : jsonData;
      app().BudgetStore.forgetRetainedBalance?.();
      app().BudgetStore.setData(data);
      if (typeof fetch !== 'undefined') {
        try {
          await fetch(API_BASE_URL + '/budget/import', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(data)
          });
          notifyServerSynced();
        } catch (e) {
          // Mode client seul / hors-ligne
        }
      }
      return data;
    },

    /**
     * Réinitialise l'ensemble des données aux valeurs par défaut.
     * @returns {Promise<Object>}
     */
    async resetData() {
      const defaultData = JSON.parse(JSON.stringify(app().DEFAULT_DATA || {}));
      app().BudgetStore.forgetRetainedBalance?.();
      app().BudgetStore.setData(defaultData);
      if (typeof fetch !== 'undefined') {
        try {
          await fetch(API_BASE_URL + '/budget/reset', { method: 'POST' });
          notifyServerSynced();
        } catch (e) {
          // Mode client seul / hors-ligne
        }
      }
      return defaultData;
    }
  };

  // Export de computeRetirementProjection pour compatibilité avec retraite-view.js
  exports.computeRetirementProjection = exports.computeRetirementProjection || (typeof window !== 'undefined' ? window.BudgetApp?.computeRetirementProjection : undefined);
  
  exports.BudgetApi = BudgetApi;
})(typeof window !== 'undefined' ? window.BudgetApp = window.BudgetApp || {} : module.exports);