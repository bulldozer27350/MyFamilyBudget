package com.moe.myfamilybudget.web.service;

import com.moe.myfamilybudget.domain.bankconnection.model.BankConsentResult;

/**
 * Port côté web permettant d'appliquer immédiatement un consentement bancaire
 * réussi dans l'installation courante de MyFamilyBudget (reconfiguration à
 * chaud en mémoire + écriture {@code .env} et clé privée + suivi d'échéance),
 * sans exposer {@code bank-pointage-core} au module {@code web}.
 */
public interface EnableBankingRuntimePort {

    void applyConsentResult(BankConsentResult result);
}
