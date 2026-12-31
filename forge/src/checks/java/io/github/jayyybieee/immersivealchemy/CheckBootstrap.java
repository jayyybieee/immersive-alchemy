package io.github.jayyybieee.immersivealchemy;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

public final class CheckBootstrap {
    public static void initialize() {
        SharedConstants.tryDetectVersion();
        try {
            Bootstrap.bootStrap();
        } catch (ExceptionInInitializerError error) {
            // Forge initializes its network hooks after the registries. A plain JavaExec lacks the event bus
            // transformer that supplies NetworkEvent's no-arg constructor.
            if (!(error.getCause() instanceof RuntimeException cause)
                    || !(cause.getCause() instanceof NoSuchMethodException missing)
                    || !"net.minecraftforge.network.NetworkEvent.<init>()".equals(missing.getMessage())) {
                throw error;
            }
        }
    }
}
