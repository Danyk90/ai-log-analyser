package com.epam.loganalyser.server.live;

import java.time.Instant;

/**
 * Payload of an {@code error-group} event on the live stream. The browser only needs to know what changed;
 * it reloads the page to show the new state.
 *
 * @param change one of {@link com.epam.loganalyser.server.domain.ErrorGroupChangedEvent.Change}
 */
public record LiveUpdate(String fingerprint, String change, Instant at) {
}
