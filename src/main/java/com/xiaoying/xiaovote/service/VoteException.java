package com.xiaoying.xiaovote.service;

public class VoteException extends RuntimeException {

    private final boolean closed;

    public VoteException(String message) {
        this(message, false);
    }

    public VoteException(String message, boolean closed) {
        super(message);
        this.closed = closed;
    }

    public boolean isClosed() {
        return closed;
    }
}
