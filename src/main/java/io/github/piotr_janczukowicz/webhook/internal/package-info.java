/**
 * The engine of a typed webhook receiver: the decoding of a delivery into the record of its family, the HMAC with a
 * shared keyed prototype, the Standard Webhooks signature check and the constant-time comparison of a secret token.
 * Only the webhook modules get this package.
 */
@NullMarked
package io.github.piotr_janczukowicz.webhook.internal;

import org.jspecify.annotations.NullMarked;
