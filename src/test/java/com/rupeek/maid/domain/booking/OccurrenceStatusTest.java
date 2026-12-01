package com.rupeek.maid.domain.booking;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

class OccurrenceStatusTest {

    @Test
    @DisplayName("an occurrence counts as active while it is unpaid or paid")
    void activeStatuses() {
        assertThat(OccurrenceStatus.PENDING_PAYMENT.isActive()).isTrue();
        assertThat(OccurrenceStatus.PAID.isActive()).isTrue();
        assertThat(OccurrenceStatus.COMPLETED.isActive()).isFalse();
        assertThat(OccurrenceStatus.CANCELLED.isActive()).isFalse();
    }

    @Test
    @DisplayName("an unpaid occurrence can only be paid or cancelled")
    void transitionsFromPendingPayment() {
        assertThat(OccurrenceStatus.PENDING_PAYMENT.canTransitionTo(OccurrenceStatus.PAID)).isTrue();
        assertThat(OccurrenceStatus.PENDING_PAYMENT.canTransitionTo(OccurrenceStatus.CANCELLED)).isTrue();
        assertThat(OccurrenceStatus.PENDING_PAYMENT.canTransitionTo(OccurrenceStatus.COMPLETED)).isFalse();
    }

    @Test
    @DisplayName("a paid occurrence can only be completed or cancelled")
    void transitionsFromPaid() {
        assertThat(OccurrenceStatus.PAID.canTransitionTo(OccurrenceStatus.COMPLETED)).isTrue();
        assertThat(OccurrenceStatus.PAID.canTransitionTo(OccurrenceStatus.CANCELLED)).isTrue();
        assertThat(OccurrenceStatus.PAID.canTransitionTo(OccurrenceStatus.PAID)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(OccurrenceStatus.class)
    @DisplayName("nothing leaves a terminal status")
    void terminalStatusesAreDeadEnds(OccurrenceStatus target) {
        assertThat(OccurrenceStatus.COMPLETED.canTransitionTo(target)).isFalse();
        assertThat(OccurrenceStatus.CANCELLED.canTransitionTo(target)).isFalse();
    }
}
