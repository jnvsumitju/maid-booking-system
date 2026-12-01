package com.rupeek.maid.service;

import com.rupeek.maid.bo.OnboardMaidBO;
import com.rupeek.maid.domain.exception.ResourceNotFoundException;
import com.rupeek.maid.domain.maid.Maid;
import com.rupeek.maid.domain.maid.MaidAvailability;
import com.rupeek.maid.repository.MaidRepository;
import com.rupeek.maid.utils.IdGenerator;
import org.springframework.stereotype.Service;

@Service
public class MaidService {

    private final MaidRepository maidRepository;
    private final IdGenerator idGenerator;

    public MaidService(MaidRepository maidRepository, IdGenerator idGenerator) {
        this.maidRepository = maidRepository;
        this.idGenerator = idGenerator;
    }

    public Maid onboard(OnboardMaidBO bo) {
        Maid maid = new Maid(idGenerator.newId("maid"), bo.name(), bo.gender(), bo.locality(),
                bo.services(), bo.hourlyRate(), bo.rating(),
                new MaidAvailability(bo.availabilityWindows()));
        return maidRepository.save(maid);
    }

    public Maid findById(String id) {
        return maidRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Maid", id));
    }
}
