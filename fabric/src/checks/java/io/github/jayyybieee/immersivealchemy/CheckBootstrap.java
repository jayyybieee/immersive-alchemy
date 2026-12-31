package io.github.jayyybieee.immersivealchemy;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

final class CheckBootstrap {
    static void initialize() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
}
