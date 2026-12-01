package com.rupeek.maid.domain.exception;

public class InvalidStateTransitionException extends DomainException {
    public InvalidStateTransitionException(String entity, Object from, Object to) {
        super(entity + " cannot move from " + from + " to " + to);
    }

    public InvalidStateTransitionException(String message) {
        super(message);
    }
}
