package com.rupeek.maid.domain.exception;

public class ResourceNotFoundException extends DomainException {
    public ResourceNotFoundException(String type, String id) {
        super(type + " not found: " + id);
    }
}
