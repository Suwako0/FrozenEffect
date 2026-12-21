package com.suwako.frozeneffect;

public interface FrozenFlag {
    // One synced value: -1 while frozen, 0 initially, then the protection deadline in game ticks.
    long LOCKED = -1L;
    long frozen$state();
    void frozen$state(long value);

    default boolean frozen$isLocked() {
        return frozen$state() == LOCKED;
    }
}
