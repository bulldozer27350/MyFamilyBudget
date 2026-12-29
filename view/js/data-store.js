/**
 * Gestionnaire d'état centralisé, persistance localStorage et synchronisation inter-pages
 */
(function (exports) {
  'use strict';

  const STORAGE_KEY = exports.STORAGE_KEY || "budget_familial_data_v1";
  const CONSTANT_EUROS_KEY = "budget_familial_constant_euros";
  // CPT-20G : dernier cumul des comptes reçu du serveur, hors du jeu de données (jamais exporté).
  const RETAINED_BALANCE_KEY = "budget_familial_retained_balance";

  // Canal Broadcast pour la synchronisation multi-onglets / multi-fenêtres
  let broadcastChannel = null;
  try {
    if (typeof BroadcastChannel !== "undefined") {
      broadcastChannel = new BroadcastChannel("budget_familial_sync_channel");
    }
  } catch (e) {
    console.warn("BroadcastChannel non supporté", e);
  }

  // Événements d'écoute pour les changements d'état
  const listeners = new Set();
  let state = null;
  let saveTimeout = null;
  let statusMessage = "";
  function getNormalizeFn() {
    return exports.normalizeData || window.BudgetApp && window.BudgetApp.normalizeData || (d => d);
  }
  function getDefaultData() {
    return exports.DEFAULT_DATA || window.BudgetApp && window.BudgetApp.DEFAULT_DATA || {};
  }
  function loadInitialData() {
    if (state !== null) return state;
    const normalize = getNormalizeFn();
    const defaultData = getDefaultData();
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      state = normalize(raw ? JSON.parse(raw) : defaultData);
    } catch (err) {
      console.error("Erreur de chargement localStorage :", err);
      state = defaultData;
    }
    return state;
  }
  function notifyListeners() {
    listeners.forEach(listener => {
      try {
        listener(state);
      } catch (e) {
        console.error(e);
      }
    });
  }
  function scheduleSave() {
    if (saveTimeout) clearTimeout(saveTimeout);
    saveTimeout = setTimeout(() => {
      try {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
        statusMessage = "Enregistré dans ce navigateur";
        if (broadcastChannel) {
          broadcastChannel.postMessage({
            type: "DATA_UPDATED",
            data: state
          });
        }
      } catch (err) {
        statusMessage = "Échec de l'enregistrement";
        console.error("Erreur de sauvegarde localStorage :", err);
      }
      notifyListeners();
    }, 300);
  }

  // Écoute des modifications externes (autres onglets via storage event)
  if (typeof window !== 'undefined' && typeof window.addEventListener === 'function') {
    window.addEventListener("storage", e => {
      if (e.key === STORAGE_KEY && e.newValue) {
        try {
          const normalize = getNormalizeFn();
          state = normalize(JSON.parse(e.newValue));
          statusMessage = "Mis à jour depuis un autre onglet";
          notifyListeners();
        } catch (err) {
          console.error("Erreur lors de la synchro storage event :", err);
        }
      }
    });
    if (broadcastChannel) {
      broadcastChannel.onmessage = event => {
        if (event.data && event.data.type === "DATA_UPDATED" && event.data.data) {
          state = event.data.data;
          statusMessage = "Mis à jour (sync)";
          notifyListeners();
        }
      };
    }
  }

  // API Store
  const BudgetStore = {
    getData() {
      return loadInitialData();
    },
    getStatus() {
      return statusMessage;
    },
    /**
     * Mémorise le solde et la date pivot reçus du serveur avec la Vue d'ensemble, pour le mode
     * hors ligne. Un modèle sans solde efface la valeur précédente, devenue caduque.
     */
    rememberRetainedBalance(model) {
      if (typeof model?.pivotBalance !== "number") {
        this.forgetRetainedBalance();
        return;
      }
      try {
        localStorage.setItem(RETAINED_BALANCE_KEY, JSON.stringify({
          pivotBalance: model.pivotBalance,
          pivotDate: model.pivotDate || null,
          receivedAt: new Date().toISOString()
        }));
      } catch (e) {
        console.warn("Impossible de mémoriser le dernier solde connu", e);
      }
    },
    getRetainedBalance() {
      try {
        const cached = JSON.parse(localStorage.getItem(RETAINED_BALANCE_KEY));
        return typeof cached?.pivotBalance === "number" ? cached : null;
      } catch (e) {
        return null;
      }
    },
    /* À appeler quand le jeu de données est remplacé : l'ancien solde ne lui correspond plus. */
    forgetRetainedBalance() {
      try {
        localStorage.removeItem(RETAINED_BALANCE_KEY);
      } catch (e) {}
    },
    setData(newData) {
      const normalize = getNormalizeFn();
      state = normalize(newData);
      scheduleSave();
      notifyListeners();
    },
    update(key, fn) {
      const cur = loadInitialData();
      state = {
        ...cur,
        [key]: fn(cur[key])
      };
      scheduleSave();
      notifyListeners();
    },
    updatePath(path, fn) {
      const cur = loadInitialData();
      const keys = path.split(".");
      const clone = {
        ...cur
      };
      let cursor = clone;
      for (let i = 0; i < keys.length - 1; i++) {
        cursor[keys[i]] = {
          ...cursor[keys[i]]
        };
        cursor = cursor[keys[i]];
      }
      cursor[keys[keys.length - 1]] = fn(cursor[keys[keys.length - 1]]);
      state = clone;
      scheduleSave();
      notifyListeners();
    },
    setCell(path) {
      return (id, field, value) => {
        this.updatePath(path, list => (list || []).map(r => r.id === id ? {
          ...r,
          [field]: value
        } : r));
      };
    },
    addRow(path, factory) {
      this.updatePath(path, list => [...(list || []), factory()]);
    },
    removeRow(path) {
      return id => {
        this.updatePath(path, list => (list || []).filter(r => r.id !== id));
      };
    },
    async exportJSON() {
      const api = exports.BudgetApi || (typeof window !== "undefined" && window.BudgetApp && window.BudgetApp.BudgetApi);
      let data;
      try {
        data = api && typeof api.getBudgetFull === "function" ? await api.getBudgetFull() : this.getData();
      } catch (err) {
        console.error("Erreur de récupération des données serveur pour l'export, repli sur les données locales :", err);
        data = this.getData();
      }
      const blob = new Blob([JSON.stringify(data, null, 2)], {
        type: "application/json"
      });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = "budget-familial.json";
      a.click();
      URL.revokeObjectURL(url);
    },
    /**
     * @param {File} file
     * @param {Function} [callback] (success: boolean, message: string) => void
     * @param {Function} [onConfirmationNeeded] CPT-21C (back/doc/architecture/
     *   35-backlog-comptes-courants-multiples.md, section 3.8) : appelé (analysis, {confirm, cancel})
     *   si l'analyse préalable (CPT-21B) relève un compte inconnu ou une ambiguïté à trancher.
     *   confirm(choices) termine l'import, cancel() l'abandonne sans rien écrire. Si omis, l'import
     *   n'a pas lieu plutôt que de deviner un choix (pas de choix implicite face à une ambiguïté
     *   réelle).
     */
    importJSON(file, callback, onConfirmationNeeded) {
      if (!file) return;
      const reader = new FileReader();
      reader.onload = ev => {
        let parsed;
        try {
          parsed = JSON.parse(ev.target.result);
        } catch (err) {
          if (callback) callback(false, "Fichier JSON invalide.");
          return;
        }
        this.importParsedBudget(parsed, callback, onConfirmationNeeded);
      };
      reader.readAsText(file);
    },

    /**
     * CPT-21C (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.8) :
     * applique un budget déjà parsé en respectant le contrat analyze → confirm de CPT-21B. Rien
     * n'est écrit (ni localStorage, ni serveur) tant que confirm n'a pas répondu avec succès — c'est
     * la seule façon de garantir qu'une annulation par l'utilisateur ne laisse aucune trace ("aucune
     * écriture n'a lieu", section 3.8).
     * @param {Object} parsed
     * @param {Function} [callback]
     * @param {Function} [onConfirmationNeeded]
     */
    async importParsedBudget(parsed, callback, onConfirmationNeeded) {
      const api = exports.BudgetApi || (typeof window !== "undefined" && window.BudgetApp && window.BudgetApp.BudgetApi);
      if (typeof fetch === "undefined" || !api || typeof api.analyzeBudgetImport !== "function") {
        // Hors ligne / service API absent : aucune analyse possible, comportement historique.
        this.forgetRetainedBalance();
        this.setData(parsed);
        if (callback) callback(true, "Données importées avec succès");
        return;
      }
      let analysis = null;
      try {
        analysis = await api.analyzeBudgetImport(parsed);
      } catch (e) {
        analysis = null;
      }
      if (!analysis) {
        // Backend injoignable à l'analyse : repli sur l'import direct historique (hors ligne), même
        // principe que les autres replis de ce chantier (CPT-20D-2 et suivants) — aucune décision de
        // compte n'est de toute façon possible hors ligne.
        this.forgetRetainedBalance();
        this.setData(parsed);
        try {
          const apiBase = (typeof window !== "undefined" && window.API_BASE_URL) || '/api/v1';
          const res = await fetch(apiBase + "/budget/import", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(parsed)
          });
          if (res.ok) {
            // Le serveur est à jour : les vues relisent ses données sans rechargement de page.
            notifyListeners();
            if (callback) callback(true, "Données importées avec succès");
          } else if (callback) {
            callback(false, "Import local reussi, mais la synchronisation serveur a echoue (" + res.status + ")");
          }
        } catch (e2) {
          if (callback) callback(false, "Import local reussi, mais la synchronisation serveur a echoue (hors ligne ?)");
        }
        return;
      }
      const needsDecision = (analysis.unknownAccounts && analysis.unknownAccounts.length > 0)
        || !!analysis.fallbackAccountRequired;
      if (!needsDecision) {
        await this.confirmBudgetImport(parsed, {}, callback);
        return;
      }
      if (typeof onConfirmationNeeded !== "function") {
        if (callback) callback(false, "Cette sauvegarde nécessite de choisir des comptes avant import.");
        return;
      }
      onConfirmationNeeded(analysis, {
        confirm: choices => this.confirmBudgetImport(parsed, choices || {}, callback),
        cancel: () => { if (callback) callback(false, "Import annulé : rien n'a été écrit."); }
      });
    },

    /**
     * CPT-21C : termine l'import via POST /budget/import/confirm (CPT-21B, {@link BudgetApi#confirmBudgetImport})
     * et n'applique le résultat localement que si le serveur l'a accepté — jamais avant.
     * @param {Object} parsed
     * @param {{accountIdsToImport?: string[], fallbackAccountId?: string|null}} choices
     * @param {Function} [callback]
     */
    async confirmBudgetImport(parsed, choices, callback) {
      const api = exports.BudgetApi || (typeof window !== "undefined" && window.BudgetApp && window.BudgetApp.BudgetApi);
      let result = null;
      try {
        result = await api.confirmBudgetImport(parsed, choices);
      } catch (e) {
        result = null;
      }
      if (!result) {
        if (callback) callback(false, "L'import a été refusé par le serveur : rien n'a été écrit.");
        return;
      }
      this.forgetRetainedBalance();
      this.setData(result);
      if (callback) callback(true, "Données importées avec succès");
    },
    resetData() {
      const defaultData = getDefaultData();
      this.forgetRetainedBalance();
      this.setData(defaultData);
      if (typeof fetch !== "undefined") {
        const apiBase = window.API_BASE_URL || '/api/v1';
        fetch(apiBase + "/budget/reset", { method: "POST" }).then(res => {
          // Le serveur est à jour : les vues relisent ses données sans rechargement de page.
          if (res.ok) notifyListeners();
        }).catch(() => {});
      }
    },
    subscribe(listener) {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    /**
     * Le back-end vient d'accepter une écriture (ou un import / une réinitialisation) : prévient
     * les vues, sans rien modifier, pour qu'elles relisent le serveur maintenant à jour.
     */
    notifyRemoteChange() {
      notifyListeners();
    }
  };

  /**
   * Hook React principal pour se connecter au store.
   * Inclut également les projections financières calculées via useFinancialProjections.
   */
  function useBudgetStore() {
    const {
      useState,
      useEffect,
      useCallback
    } = React;
    const [data, setDataState] = useState(() => BudgetStore.getData());
    const [status, setStatus] = useState(() => BudgetStore.getStatus());
    const [useConstantEuros, setUseConstantEurosState] = useState(() => {
      try {
        return localStorage.getItem(CONSTANT_EUROS_KEY) === "true";
      } catch {
        return false;
      }
    });
    useEffect(() => {
      const unsubscribe = BudgetStore.subscribe(newData => {
        setDataState({
          ...newData
        });
        setStatus(BudgetStore.getStatus());
      });
      return unsubscribe;
    }, []);
    const setUseConstantEuros = useCallback(val => {
      setUseConstantEurosState(val);
      try {
        localStorage.setItem(CONSTANT_EUROS_KEY, String(val));
      } catch (e) {}
    }, []);

    // Récupère le hook de projections depuis BudgetApp (chargé après calculations.js)
    const useProjections = typeof window !== 'undefined' ? window.BudgetApp && window.BudgetApp.useFinancialProjections || (() => ({})) : () => ({});
    const projections = useProjections(data, useConstantEuros);
    const update = useCallback((key, fn) => BudgetStore.update(key, fn), []);
    const updatePath = useCallback((path, fn) => BudgetStore.updatePath(path, fn), []);
    const setCell = useCallback(path => BudgetStore.setCell(path), []);
    const addRow = useCallback((path, factory) => BudgetStore.addRow(path, factory), []);
    const removeRow = useCallback(path => BudgetStore.removeRow(path), []);
    const exportJSON = useCallback(() => BudgetStore.exportJSON(), []);
    const importJSON = useCallback(
      (file, cb, onConfirmationNeeded) => BudgetStore.importJSON(file, cb, onConfirmationNeeded),
      []
    );
    const resetData = useCallback(() => BudgetStore.resetData(), []);
    return {
      data,
      loaded: true,
      status,
      useConstantEuros,
      setUseConstantEuros,
      projections,
      update,
      updatePath,
      setCell,
      addRow,
      removeRow,
      exportJSON,
      importJSON,
      resetData
    };
  }
  exports.BudgetStore = BudgetStore;
  exports.useBudgetStore = useBudgetStore;
})(typeof window !== 'undefined' ? window.BudgetApp = window.BudgetApp || {} : module.exports);