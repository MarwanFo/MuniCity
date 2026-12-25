package ma.municity.notification.service;

import ma.municity.notification.event.DomainEvent;

import java.util.UUID;

public interface NotificationJobQueue {
    void enqueue(UUID jobId, DomainEvent event);
}

