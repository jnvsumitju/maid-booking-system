package com.rupeek.maid.repository;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.booking.Booking;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.rupeek.maid.testsupport.BookingBuilder.aBooking;
import static com.rupeek.maid.testsupport.Slots.onMonday;
import static org.assertj.core.api.Assertions.assertThat;

class InMemoryBookingRepositoryTest {

    private final BookingRepository repository = new InMemoryBookingRepository();

    @Test
    @DisplayName("a saved booking is returned and can be found by id")
    void savesAndFindsById() {
        Booking booking = aBooking().withId("bkg-1").build();

        assertThat(repository.save(booking)).isSameAs(booking);
        assertThat(repository.findById("bkg-1")).contains(booking);
    }

    @Test
    @DisplayName("saving the same booking again keeps one entry, with the latest state")
    void saveIsAnUpsert() {
        Booking booking = aBooking().withId("bkg-1").build();
        repository.save(booking);

        booking.recordPayment(1, "pay-1");
        repository.save(booking);

        assertThat(repository.findByCustomerId("cust-1")).hasSize(1);
        assertThat(repository.findById("bkg-1")).map(Booking::status)
                .contains(com.rupeek.maid.domain.booking.BookingStatus.CONFIRMED);
    }

    @Test
    @DisplayName("an unknown id is empty, not null")
    void unknownIdIsEmpty() {
        assertThat(repository.findById("ghost")).isEmpty();
    }

    @Test
    @DisplayName("bookings are listed per customer")
    void findsByCustomer() {
        repository.save(aBooking().withId("bkg-1").forCustomer("cust-1").build());
        repository.save(aBooking().withId("bkg-2").forCustomer("cust-1")
                .withOccurrence(onMonday(14, 16), Money.of(300)).build());
        repository.save(aBooking().withId("bkg-3").forCustomer("cust-2").build());

        assertThat(repository.findByCustomerId("cust-1")).extracting(Booking::id)
                .containsExactlyInAnyOrder("bkg-1", "bkg-2");
        assertThat(repository.findByCustomerId("cust-2")).extracting(Booking::id).containsExactly("bkg-3");
        assertThat(repository.findByCustomerId("cust-9")).isEmpty();
    }

    @Test
    @DisplayName("bookings are listed per maid")
    void findsByMaid() {
        repository.save(aBooking().withId("bkg-1").forMaid("maid-1").build());
        repository.save(aBooking().withId("bkg-2").forMaid("maid-2").build());

        assertThat(repository.findByMaidId("maid-1")).extracting(Booking::id).containsExactly("bkg-1");
        assertThat(repository.findByMaidId("maid-9")).isEmpty();
    }
}
