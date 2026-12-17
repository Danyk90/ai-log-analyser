package com.epam.loganalyser.server.domain;

import com.epam.loganalyser.server.domain.ErrorGroupChangedEvent.Change;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ErrorGroupChangedEventTest {

    @Test
    void nullFingerprintIsRejected() {
        assertThatThrownBy(() -> new ErrorGroupChangedEvent(null, Change.NEW_GROUP))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("fingerprint");
    }

    @Test
    void nullChangeIsRejected() {
        assertThatThrownBy(() -> new ErrorGroupChangedEvent("abc", null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("change");
    }

    @Test
    void eventsWithTheSameFingerprintAndChangeAreEqual() {
        ErrorGroupChangedEvent first = new ErrorGroupChangedEvent("abc", Change.OCCURRENCE);
        ErrorGroupChangedEvent second = new ErrorGroupChangedEvent("abc", Change.OCCURRENCE);

        assertThat(first).isEqualTo(second).hasSameHashCodeAs(second);
    }

    @Test
    void eventsDifferingInFingerprintOrChangeAreNotEqual() {
        ErrorGroupChangedEvent event = new ErrorGroupChangedEvent("abc", Change.ANALYZED);

        assertThat(event).isNotEqualTo(new ErrorGroupChangedEvent("def", Change.ANALYZED));
        assertThat(event).isNotEqualTo(new ErrorGroupChangedEvent("abc", Change.ANALYSIS_FAILED));
    }

    @Test
    void accessorsReturnTheComponents() {
        ErrorGroupChangedEvent event = new ErrorGroupChangedEvent("abc", Change.NEW_GROUP);

        assertThat(event.fingerprint()).isEqualTo("abc");
        assertThat(event.change()).isEqualTo(Change.NEW_GROUP);
    }
}
