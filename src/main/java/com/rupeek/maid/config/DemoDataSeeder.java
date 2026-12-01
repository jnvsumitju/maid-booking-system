package com.rupeek.maid.config;

import com.rupeek.maid.domain.maid.*;
import com.rupeek.maid.domain.Money;
import com.rupeek.maid.repository.MaidRepository;
import com.rupeek.maid.service.payment.gateway.WalletPaymentGateway;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Seeds a few maids with stable ids so the API can be exercised straight after startup.
 * Disable with {@code maid-booking.demo-data=false}.
 */
@Component
@ConditionalOnProperty(name = "maid-booking.demo-data", havingValue = "true", matchIfMissing = true)
public class DemoDataSeeder implements CommandLineRunner {

    private final MaidRepository maidRepository;
    private final WalletPaymentGateway wallet;

    public DemoDataSeeder(MaidRepository maidRepository, WalletPaymentGateway wallet) {
        this.maidRepository = maidRepository;
        this.wallet = wallet;
    }

    @Override
    public void run(String... args) {
        maidRepository.save(new Maid("maid-anita", "Anita", Gender.FEMALE, "indiranagar",
                Set.of(ServiceType.CLEANING, ServiceType.DISHWASHING), Money.of(250), 4.7,
                new MaidAvailability(allWeek(LocalTime.of(7, 0), LocalTime.of(19, 0)))));

        maidRepository.save(new Maid("maid-bhavya", "Bhavya", Gender.FEMALE, "indiranagar",
                Set.of(ServiceType.COOKING, ServiceType.CLEANING), Money.of(400), 4.2,
                new MaidAvailability(weekdays(LocalTime.of(8, 0), LocalTime.of(14, 0)))));

        maidRepository.save(new Maid("maid-chetan", "Chetan", Gender.MALE, "koramangala",
                Set.of(ServiceType.CLEANING, ServiceType.LAUNDRY), Money.of(200), 3.9,
                new MaidAvailability(allWeek(LocalTime.of(6, 0), LocalTime.of(22, 0)))));

        maidRepository.save(new Maid("maid-deepa", "Deepa", Gender.FEMALE, "koramangala",
                Set.of(ServiceType.BABYSITTING, ServiceType.ELDER_CARE, ServiceType.COOKING), Money.of(500), 4.9,
                new MaidAvailability(allWeek(LocalTime.of(9, 0), LocalTime.of(18, 0)))));

        wallet.credit("cust-1", Money.of(5_000));
    }

    private Set<AvailabilityWindow> allWeek(LocalTime from, LocalTime to) {
        return windows(from, to, DayOfWeek.values());
    }

    private Set<AvailabilityWindow> weekdays(LocalTime from, LocalTime to) {
        return windows(from, to, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY);
    }

    private Set<AvailabilityWindow> windows(LocalTime from, LocalTime to, DayOfWeek... days) {
        return Arrays.stream(days)
                .map(day -> new AvailabilityWindow(day, from, to))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
