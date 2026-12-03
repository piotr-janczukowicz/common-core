package io.github.piotr_janczukowicz.testsupport.webhook;

import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The components of a vendor's delivery record.
 *
 * @param eventName the value of the event header, or {@code null} when it is missing
 * @param deliveryId the id of the delivery, or {@code null} when it is not known
 * @param event the typed event
 * @param payload the body as a map
 * @param fallbackReason why a known event is kept as an unknown one, or {@code null} when it is not
 */
public record WebhookDeliveryView(
        @Nullable String eventName,
        @Nullable String deliveryId,
        Object event,
        Map<String, Object> payload,
        @Nullable String fallbackReason) {}
