package com.rupeek.maid.service;

import com.rupeek.maid.domain.TimeSlot;
import com.rupeek.maid.domain.exception.ResourceNotFoundException;
import com.rupeek.maid.domain.exception.SlotUnavailableException;
import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.repository.MaidRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class AvailabilityService {

    private final MaidRepository maidRepository;
    private final Map<String, ReentrantLock> locks = new ConcurrentHashMap<>();

    public AvailabilityService(MaidRepository maidRepository) {
        this.maidRepository = maidRepository;
    }

    public boolean isAvailable(String maidId, TimeSlot slot) {
        ReentrantLock lock = lockFor(maidId);
        lock.lock();
        try {
            return maid(maidId).canServe(slot);
        } finally {
            lock.unlock();
        }
    }

    /** Atomically holds every slot, or none of them. */
    public void reserveAll(String maidId, List<TimeSlot> slots) {
        if (TimeSlot.anyOverlap(slots)) {
            throw new SlotUnavailableException(maidId, slots.get(0));
        }

        Maid maid = maid(maidId);
        ReentrantLock lock = lockFor(maidId);
        lock.lock();

        try {
            List<TimeSlot> reserved = new ArrayList<>(slots.size());
            for (TimeSlot slot : slots) {
                if (!maid.reserve(slot)) {
                    reserved.forEach(maid::release);
                    throw new SlotUnavailableException(maidId, slot);
                }
                reserved.add(slot);
            }
            maidRepository.save(maid);
        } finally {
            lock.unlock();
        }
    }

    /** Puts slots back on the market, e.g. after a cancellation. */
    public void releaseAll(String maidId, List<TimeSlot> slots) {
        Maid maid = maid(maidId);
        ReentrantLock lock = lockFor(maidId);
        lock.lock();
        try {
            slots.forEach(maid::release);
            maidRepository.save(maid);
        } finally {
            lock.unlock();
        }
    }

    private Maid maid(String maidId) {
        return maidRepository.findById(maidId)
                .orElseThrow(() -> new ResourceNotFoundException("Maid", maidId));
    }

    private ReentrantLock lockFor(String maidId) {
        return locks.computeIfAbsent(maidId, id -> new ReentrantLock());
    }
}
