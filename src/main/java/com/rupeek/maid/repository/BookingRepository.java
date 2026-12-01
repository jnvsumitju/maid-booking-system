package com.rupeek.maid.repository;

import com.rupeek.maid.domain.booking.Booking;

import java.util.List;
import java.util.Optional;

public interface BookingRepository {

    Booking save(Booking booking);

    Optional<Booking> findById(String id);

    List<Booking> findByCustomerId(String customerId);

    List<Booking> findByMaidId(String maidId);
}
