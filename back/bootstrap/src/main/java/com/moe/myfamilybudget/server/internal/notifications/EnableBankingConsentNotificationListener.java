package com.moe.myfamilybudget.server.internal.notifications;

import com.moe.myfamilybudget.domain.notifications.model.NotificationMessage;
import com.moe.myfamilybudget.domain.notifications.port.NotificationChannel;
import com.moe.myfamilybudget.server.internal.enablebanking.EnableBankingConsentAlertEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Écoute les alertes d'échéance/expiration de consentement Enable Banking (EB-08)
 * et les diffuse sur les canaux de notification configurés, côté consommateur
 * final Notifications (ARCH-020).
 */
@Component
public class EnableBankingConsentNotificationListener {

    private final List<NotificationChannel> notificationChannels;

    public EnableBankingConsentNotificationListener(List<NotificationChannel> notificationChannels) {
        this.notificationChannels = notificationChannels;
    }

    @EventListener
    public void onConsentAlert(EnableBankingConsentAlertEvent event) {
        NotificationMessage message = new NotificationMessage(
                "enable-banking-consent",
                null,
                event.title(),
                event.body());
        for (NotificationChannel channel : notificationChannels) {
            channel.send(message);
        }
    }
}
