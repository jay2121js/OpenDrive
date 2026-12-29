package com.jay21213.opendrive.Services;
import org.springframework.stereotype.Component;

@Component
public class OwnerLocks {
    private final Object[] locks = java.util.stream.IntStream.range(0,256).mapToObj(i -> new Object()).toArray();
    public Object forUser(String owner) { return locks[Math.floorMod(owner.hashCode(),locks.length)]; }
}
