package com.suwako.forzeneffect;

public interface FrozenFlag {
    // One synced value: -1 while frozen, 0 initially, then the protection deadline in game ticks.
    long LOCKED = -1L;
    long forzen$state();
    void forzen$state(long value);

    default boolean forzen$isLocked() {
        return forzen$state() == LOCKED;
    }
}
