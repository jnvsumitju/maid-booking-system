package com.rupeek.maid.repository;

import com.rupeek.maid.domain.maid.Maid;

import java.util.List;
import java.util.Optional;

public interface MaidRepository {

    Maid save(Maid maid);

    Optional<Maid> findById(String id);

    List<Maid> findAll();

    List<Maid> findByLocality(String locality);
}
