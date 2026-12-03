package com.bookworm.support;

/** Reports whether a container runtime is reachable. A seam so the guard can be tested without one. */
@FunctionalInterface
public interface ContainerRuntimeProbe {

    boolean isAvailable();
}
