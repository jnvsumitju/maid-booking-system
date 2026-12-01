package com.rupeek.maid.service.discovery;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.maid.Gender;
import com.rupeek.maid.domain.maid.ServiceType;

import java.util.Set;

/**
 * Immutable search request. Every field is optional: a {@code null} criterion is simply not
 * applied, so each filter stays independent of the others.
 */
public record SearchCriteria(String locality,
                             ServiceType serviceType,
                             TimeSlot slot,
                             Set<ServiceType> requiredSkills,
                             Double minRating,
                             Money maxHourlyRate,
                             Gender preferredGender,
                             MaidSort sort) {

    public SearchCriteria {
        requiredSkills = requiredSkills == null ? Set.of() : Set.copyOf(requiredSkills);
        sort = sort == null ? MaidSort.RATING_DESC : sort;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private String locality;
        private ServiceType serviceType;
        private TimeSlot slot;
        private Set<ServiceType> requiredSkills;
        private Double minRating;
        private Money maxHourlyRate;
        private Gender preferredGender;
        private MaidSort sort;

        public Builder locality(String locality) {
            this.locality = locality;
            return this;
        }

        public Builder serviceType(ServiceType serviceType) {
            this.serviceType = serviceType;
            return this;
        }

        public Builder slot(TimeSlot slot) {
            this.slot = slot;
            return this;
        }

        public Builder requiredSkills(Set<ServiceType> requiredSkills) {
            this.requiredSkills = requiredSkills;
            return this;
        }

        public Builder minRating(Double minRating) {
            this.minRating = minRating;
            return this;
        }

        public Builder maxHourlyRate(Money maxHourlyRate) {
            this.maxHourlyRate = maxHourlyRate;
            return this;
        }

        public Builder preferredGender(Gender preferredGender) {
            this.preferredGender = preferredGender;
            return this;
        }

        public Builder sort(MaidSort sort) {
            this.sort = sort;
            return this;
        }

        public SearchCriteria build() {
            return new SearchCriteria(locality, serviceType, slot, requiredSkills, minRating, maxHourlyRate,
                    preferredGender, sort);
        }
    }
}
