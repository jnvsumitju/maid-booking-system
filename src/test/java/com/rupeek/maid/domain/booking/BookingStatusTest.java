package com.rupeek.maid.domain.booking;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

class BookingStatusTest {

    @Test
    @DisplayName("only COMPLETED and CANCELLED are terminal")
    void terminalStatuses() {
        assertThat(BookingStatus.PENDING_PAYMENT.isTerminal()).isFalse();
        assertThat(BookingStatus.CONFIRMED.isTerminal()).isFalse();
        assertThat(BookingStatus.COMPLETED.isTerminal()).isTrue();
        assertThat(BookingStatus.CANCELLED.isTerminal()).isTrue();
    }

    @Test
    @DisplayName("an unpaid booking can only be confirmed or cancelled")
    void transitionsFromPendingPayment() {
        assertThat(BookingStatus.PENDING_PAYMENT.canTransitionTo(BookingStatus.CONFIRMED)).isTrue();
        assertThat(BookingStatus.PENDING_PAYMENT.canTransitionTo(BookingStatus.CANCELLED)).isTrue();
        assertThat(BookingStatus.PENDING_PAYMENT.canTransitionTo(BookingStatus.COMPLETED)).isFalse();
        assertThat(BookingStatus.PENDING_PAYMENT.canTransitionTo(BookingStatus.PENDING_PAYMENT)).isFalse();
    }

    @Test
    @DisplayName("a confirmed booking can only be completed or cancelled")
    void transitionsFromConfirmed() {
        assertThat(BookingStatus.CONFIRMED.canTransitionTo(BookingStatus.COMPLETED)).isTrue();
        assertThat(BookingStatus.CONFIRMED.canTransitionTo(BookingStatus.CANCELLED)).isTrue();
        assertThat(BookingStatus.CONFIRMED.canTransitionTo(BookingStatus.PENDING_PAYMENT)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(BookingStatus.class)
    @DisplayName("nothing leaves a terminal status")
    void terminalStatusesAreDeadEnds(BookingStatus target) {
        assertThat(BookingStatus.COMPLETED.canTransitionTo(target)).isFalse();
        assertThat(BookingStatus.CANCELLED.canTransitionTo(target)).isFalse();
    }
}
