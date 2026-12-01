package com.rupeek.maid.repository;

import com.rupeek.maid.domain.maid.Maid;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class InMemoryMaidRepository implements MaidRepository {

    private final Map<String, Maid> maids = new ConcurrentHashMap<>();

    @Override
    public Maid save(Maid maid) {
        maids.put(maid.id(), maid);

        return maid;
    }

    @Override
    public Optional<Maid> findById(String id) {
        return Optional.ofNullable(maids.get(id));
    }

    @Override
    public List<Maid> findAll() {
        return new ArrayList<>(maids.values());
    }

    @Override
    public List<Maid> findByLocality(String locality) {
        if (locality == null || locality.isBlank()) {
            return findAll();
        }

        String normalised = locality.trim().toLowerCase();

        return maids.values().stream().filter(m -> m.locality().equals(normalised)).toList();
    }
}
