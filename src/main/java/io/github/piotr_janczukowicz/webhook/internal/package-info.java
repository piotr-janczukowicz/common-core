/**
 * The engine of a typed webhook receiver: the verification and decoding of a delivery into the record of its family,
 * the mapper of the payloads, the HMAC with a shared keyed prototype, the hexadecimal and the Standard Webhooks
 * signature checks and the constant-time comparison of a secret token. Only the webhook modules get this package.
 */
@NullMarked
package io.github.piotr_janczukowicz.webhook.internal;

import org.jspecify.annotations.NullMarked;
