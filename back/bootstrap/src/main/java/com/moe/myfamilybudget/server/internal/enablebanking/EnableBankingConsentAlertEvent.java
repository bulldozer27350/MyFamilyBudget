package com.moe.myfamilybudget.server.internal.enablebanking;

/**
 * Événement émis lorsque le consentement DSP2 Enable Banking approche de son
 * échéance (90 jours) ou a expiré (EB-08).
 */
public record EnableBankingConsentAlertEvent(String title, String body) {
}
